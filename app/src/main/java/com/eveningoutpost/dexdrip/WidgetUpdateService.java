package com.eveningoutpost.dexdrip;

import android.app.Service;
import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import com.eveningoutpost.dexdrip.carblookup.GlucoseWidget;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserError.Log;

public class WidgetUpdateService extends Service {
    private static final String TAG = "WidgetUpdateService";

    private static final Class<?>[] WIDGETS = {xDripWidget.class, xDripWidgetExtended.class, GlucoseWidget.class};

    private static volatile boolean running = false;

    private boolean isRegistered = false;

    /** Starts the minute by minute refresh if it has stopped, so a widget can't keep showing an old age. */
    public static void keepRunning() {
        if (!running) staticRefreshWidgets();
    }

    public static void staticRefreshWidgets()
    {
        try {
            Context context = xdrip.getAppContext();
            for (final Class<?> widget : WIDGETS) {
                if (idsOf(context, widget).length > 0) {
                    context.startService(new Intent(context, WidgetUpdateService.class));
                    return;
                }
            }
        } catch (Exception e)
        {
            Log.e(TAG,"Got exception in staticRefreshWidgets: "+e);
        }
    }

    private BroadcastReceiver broadcastReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            final PowerManager.WakeLock wl = JoH.getWakeLock("xdrip-widget-bcast", 20000);
            //Log.d(TAG, "onReceive("+intent.getAction()+")");
            if (intent.getAction().compareTo(Intent.ACTION_TIME_TICK) == 0) {
                updateCurrentBgInfo();
            } else if (intent.getAction().compareTo(Intent.ACTION_SCREEN_ON) == 0) {
                enableClockTicks();
                updateCurrentBgInfo();
            } else if (intent.getAction().compareTo(Intent.ACTION_SCREEN_OFF) == 0) {
                disableClockTicks();
            }
            JoH.releaseWakeLock(wl);
        }
    };

    public WidgetUpdateService() {}
    @Override
    public IBinder onBind(Intent intent) { throw new UnsupportedOperationException("Not yet implemented"); }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        PowerManager pm = (PowerManager) getSystemService(Service.POWER_SERVICE);
        Log.d(TAG, "onCreate");
        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && pm.isInteractive()) ||
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP && pm.isScreenOn()))
            enableClockTicks();
        else
            disableClockTicks();
    }

    private void enableClockTicks() {
        Log.d(TAG, "enableClockTicks");
        IntentFilter intentFilter = new IntentFilter();
        intentFilter.addAction(Intent.ACTION_TIME_TICK);
        intentFilter.addAction(Intent.ACTION_SCREEN_ON);
        intentFilter.addAction(Intent.ACTION_SCREEN_OFF);
        if (isRegistered)
            unregisterReceiver(broadcastReceiver);
        registerReceiver(broadcastReceiver, intentFilter);
        isRegistered = true;
    }

    private void disableClockTicks() {
        Log.d(TAG, "disableClockTicks");
        IntentFilter intentFilter = new IntentFilter();
        intentFilter.addAction(Intent.ACTION_SCREEN_ON);
        intentFilter.addAction(Intent.ACTION_SCREEN_OFF);
        if (isRegistered)
            unregisterReceiver(broadcastReceiver);
        registerReceiver(broadcastReceiver, intentFilter);
        isRegistered = true;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        updateCurrentBgInfo();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        running = false;
        if (broadcastReceiver != null) {
            unregisterReceiver(broadcastReceiver);
            isRegistered = false;
        }
    }

    public void updateCurrentBgInfo() {
        Log.d(TAG, "Sending update flag to widget");

        for (final Class<?> widget : WIDGETS) {
            final int[] ids = idsOf(getApplication(), widget);
            if (ids.length == 0) continue;
            final Intent intent = new Intent(this, widget);
            intent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
            sendBroadcast(intent);
        }
    }

    private static int[] idsOf(final Context context, final Class<?> widget) {
        return AppWidgetManager.getInstance(context).getAppWidgetIds(new ComponentName(context, widget));
    }
}

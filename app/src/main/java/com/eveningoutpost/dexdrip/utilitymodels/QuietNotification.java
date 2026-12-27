package com.eveningoutpost.dexdrip.utilitymodels;

import static com.eveningoutpost.dexdrip.utilitymodels.Notifications.ongoingNotificationId;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.UserError;

/**
 * The one quiet line shown instead of the glucose notification when that is turned off. Android
 * needs some notification while xDrip runs in the background, or it may stop xDrip.
 */
public final class QuietNotification {

    public static final String PREF_GLUCOSE_VIEW = "notification_glucose_view";
    private static final String TAG = "QuietNotification";

    private QuietNotification() {
    }

    /** True when glucose is not to be shown in the notification shade. */
    public static boolean isOn() {
        return !Pref.getBoolean(PREF_GLUCOSE_VIEW, true);
    }

    static Notification build(final Context context) {
        createChannel(context);
        final PendingIntent open = PendingIntent.getActivity(context, Constants.QUIET_NOTIFICATION_OPEN_ID,
                new Intent(context, Home.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        // not through XdripNotification, which would put it back on the glucose channel
        return new Notification.Builder(context, NotificationChannels.QUIET_ONGOING_CHANNEL)
                .setSmallIcon(R.drawable.ic_action_communication_invert_colors_on)
                .setContentTitle(context.getString(R.string.quiet_notification_text))
                .setContentIntent(open)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_SECRET)
                .setOngoing(true)
                .setShowWhen(false)
                .setLocalOnly(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    private static void createChannel(final Context context) {
        // "low" and not "min": Android asks for at least that from a service that keeps running
        final NotificationChannel channel = new NotificationChannel(NotificationChannels.QUIET_ONGOING_CHANNEL,
                NotificationChannels.getString(NotificationChannels.QUIET_ONGOING_CHANNEL), NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null, null);
        channel.enableVibration(false);
        channel.setShowBadge(false);
        channel.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
        context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    /** Swaps what is on show straight after the setting changes. Does database work. */
    public static void settingChanged(final Context context) {
        try {
            final long end = System.currentTimeMillis() + Constants.MINUTE_IN_MS * 5;
            final BgGraphBuilder graph = new BgGraphBuilder(context, end - Constants.HOUR_IN_MS * 3 - Constants.MINUTE_IN_MS * 10, end);
            context.getSystemService(NotificationManager.class)
                    .notify(ongoingNotificationId, new Notifications().createOngoingNotification(graph, context));
        } catch (RuntimeException e) {
            UserError.Log.e(TAG, "Could not change the ongoing notification: " + e);
        }
    }
}

package com.eveningoutpost.dexdrip.carblookup;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

import com.eveningoutpost.dexdrip.models.JoH;

/** Makes the monthly summary when its alarm goes off, and handles its notification's Download. */
public class MonthlySummaryReceiver extends BroadcastReceiver {

    static final String ACTION_CHECK = "com.eveningoutpost.dexdrip.carblookup.MONTHLY_SUMMARY_CHECK";
    static final String ACTION_DOWNLOAD = "com.eveningoutpost.dexdrip.carblookup.MONTHLY_SUMMARY_DOWNLOAD";
    static final String EXTRA_FILE = "file";
    private static final int MOST_MS = 60_000;

    @Override
    public void onReceive(final Context context, final Intent intent) {
        final String action = intent != null ? intent.getAction() : null;
        final Context app = context.getApplicationContext();
        if (ACTION_CHECK.equals(action)) {
            run(() -> MonthlySummaryMaker.check(app, JoH.tsl()));
        } else if (ACTION_DOWNLOAD.equals(action)) {
            run(() -> MonthlySummaryMaker.download(app, intent.getStringExtra(EXTRA_FILE)));
        }
    }

    private void run(final Runnable task) {
        final PowerManager.WakeLock awake = JoH.getWakeLock("monthly-summary", MOST_MS);
        final PendingResult result = goAsync();
        Background.run(() -> {
            try {
                task.run();
            } finally {
                JoH.releaseWakeLock(awake);
                if (result != null) result.finish();
            }
        });
    }
}

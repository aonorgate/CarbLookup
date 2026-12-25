package com.eveningoutpost.dexdrip.carblookup;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.models.JoH;

/** Runs the missed dose check when its alarm goes off, and handles the reminder's "Not needed". */
public class MissedDoseReceiver extends BroadcastReceiver {

    static final String ACTION_CHECK = "com.eveningoutpost.dexdrip.carblookup.MISSED_DOSE_CHECK";
    static final String ACTION_NOT_NEEDED = "com.eveningoutpost.dexdrip.carblookup.MISSED_DOSE_NOT_NEEDED";

    @Override
    public void onReceive(final Context context, final Intent intent) {
        final String action = intent != null ? intent.getAction() : null;
        if (ACTION_NOT_NEEDED.equals(action)) {
            MissedDoseCheck.dismiss();
        } else if (ACTION_CHECK.equals(action)) {
            final Context app = context.getApplicationContext();
            final PendingResult result = goAsync();
            Background.run(() -> {
                try {
                    MissedDoseCheck.check(new MealRepository(app), JoH.tsl());
                } finally {
                    if (result != null) result.finish();
                }
            });
        }
    }
}

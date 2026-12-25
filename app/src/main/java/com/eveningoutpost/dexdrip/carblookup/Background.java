package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.xdrip;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Runs Carb Lookup's history searches off the main thread, one at a time. */
final class Background {

    private static final Executor EXECUTOR = Executors.newSingleThreadExecutor();

    private Background() {
    }

    static void run(final Runnable task) {
        final Runnable guarded = () -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                // these are only hints and reminders: never worth crashing over
                UserError.Log.e("CarbLookup", "Background task failed: " + e);
            }
        };
        if (xdrip.isRunningTest()) {
            task.run(); // in order, and with failures showing
        } else {
            EXECUTOR.execute(guarded);
        }
    }
}

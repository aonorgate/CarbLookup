package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.app.AlertDialog;

import com.eveningoutpost.dexdrip.R;

import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

/** Changes the time in a window for logging something, as a user would. */
public final class TimeButtonFixture {

    private TimeButtonFixture() {
    }

    /** @param steps buttons of the time box to tap, in order, before Done */
    public static void step(final Activity activity, final int... steps) {
        final AlertDialog box = open(activity);
        for (final int step : steps) box.findViewById(step).performClick();
        close(box, AlertDialog.BUTTON_POSITIVE);
    }

    static AlertDialog open(final Activity activity) {
        activity.findViewById(R.id.windowTimeButton).performClick();
        return ShadowAlertDialog.getLatestAlertDialog();
    }

    static void close(final AlertDialog box, final int button) {
        box.getButton(button).performClick();
        ShadowLooper.idleMainLooper();
        ShadowAlertDialog.reset(); // so that a test can tell whether anything else is asked
    }
}

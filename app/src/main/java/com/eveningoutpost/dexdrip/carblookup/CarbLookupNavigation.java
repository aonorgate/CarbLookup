package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.content.Intent;

import com.eveningoutpost.dexdrip.Home;

/** Moves between the carb lookup screens and the xDrip home chart. */
final class CarbLookupNavigation {

    private CarbLookupNavigation() {
    }

    /** Close the carb lookup screens and show the home chart, e.g. once a meal is logged. */
    static void returnToChart(final Activity activity) {
        final Intent home = new Intent(activity, Home.class);
        home.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activity.startActivity(home);
        activity.finish();
    }
}

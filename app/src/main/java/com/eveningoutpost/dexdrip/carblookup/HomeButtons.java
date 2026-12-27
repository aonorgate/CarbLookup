package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.content.Intent;

import com.eveningoutpost.dexdrip.PhoneKeypadInputActivity;
import com.eveningoutpost.dexdrip.R;

/** The Dose, Meal, Snack and Favourites buttons along the bottom of the chart screen. */
public final class HomeButtons {

    private HomeButtons() {
    }

    public static void attach(final Activity activity) {
        // the full entry window, so blood tests are reached from here as well
        open(activity, R.id.homeDoseButton, PhoneKeypadInputActivity.class);
        open(activity, R.id.homeMealButton, CarbLookupActivity.class);
        open(activity, R.id.homeSnackButton, SnackLogActivity.class);
        open(activity, R.id.homeFavouritesButton, FavoriteItemsActivity.class);
    }

    private static void open(final Activity activity, final int button, final Class<? extends Activity> screen) {
        activity.findViewById(button).setOnClickListener(v -> activity.startActivity(new Intent(activity, screen)));
    }
}

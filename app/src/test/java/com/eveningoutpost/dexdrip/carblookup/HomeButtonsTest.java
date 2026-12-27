package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.PhoneKeypadInputActivity;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;

import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;

public class HomeButtonsTest extends RobolectricTestWithConfig {

    private Activity activity;

    @Before
    public void showButtons() {
        activity = Robolectric.buildActivity(Activity.class).create().get();
        activity.setContentView(R.layout.carblookup_home_buttons);
        HomeButtons.attach(activity);
    }

    @Test
    public void eachButton_opensItsScreen() {
        assertOpens(R.id.homeDoseButton, "Dose", PhoneKeypadInputActivity.class);
        assertOpens(R.id.homeMealButton, "Meal", CarbLookupActivity.class);
        assertOpens(R.id.homeSnackButton, "Snack", SnackLogActivity.class);
        assertOpens(R.id.homeFavouritesButton, "Favourites", FavoriteItemsActivity.class);
    }

    @Test
    @Config(qualifiers = "land")
    public void landscape_hasTheSameButtons() {
        eachButton_opensItsScreen();
    }

    private void assertOpens(final int button, final String label, final Class<?> screen) {
        final TextView view = activity.findViewById(button);
        assertThat(view.getText().toString()).isEqualTo(label);
        view.performClick();
        final Intent opened = shadowOf(activity).getNextStartedActivity();
        assertThat(opened.getComponent().getClassName()).isEqualTo(screen.getName());
    }
}

package com.eveningoutpost.dexdrip;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;

/**
 * The insulin popup opened from the meal page: it must hand the dose back and never log it.
 */
public class PhoneKeypadDoseOnlyTest extends RobolectricTestWithConfig {

    @Before
    public void setUpInsulins() {
        InsulinManager.getDefaultInstance();
        Pref.setBoolean("multiple_insulin_types", true);
        PhoneKeypadInputActivity.resetValues();
    }

    private static PhoneKeypadInputActivity open(final Intent intent) {
        final ActivityController<PhoneKeypadInputActivity> c =
                Robolectric.buildActivity(PhoneKeypadInputActivity.class, intent);
        return c.create().start().resume().get();
    }

    private static Intent doseOnly() {
        return new Intent().putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_ONLY, true);
    }

    private static String shown(final Activity a) {
        return ((TextView) a.findViewById(R.id.dialed_no_textview)).getText().toString();
    }

    @Test
    public void tick_returnsDoseAndLogsNothing() {
        final PhoneKeypadInputActivity a = open(doseOnly());
        a.findViewById(R.id.six_button).performClick();
        a.findViewById(R.id.dialed_no_textview).performClick();

        assertThat(a.isFinishing()).isTrue();
        assertThat(shadowOf(a).getResultCode()).isEqualTo(Activity.RESULT_OK);
        final Intent result = shadowOf(a).getResultIntent();
        assertThat(result.getDoubleArrayExtra(PhoneKeypadInputActivity.EXTRA_DOSE_UNITS)).isEqualTo(new double[]{6});
        assertThat(result.getStringArrayExtra(PhoneKeypadInputActivity.EXTRA_DOSE_INSULINS)[0])
                .isEqualTo(InsulinManager.getProfile(0).getName());
        assertThat(shadowOf(a).getNextStartedActivity()).isNull(); // Home is what logs a treatment
    }

    @Test
    public void onlyInsulinIsOffered() {
        final PhoneKeypadInputActivity a = open(doseOnly());
        assertThat(a.findViewById(R.id.carbstabbutton).getVisibility()).isEqualTo(View.GONE);
        assertThat(a.findViewById(R.id.bloodtesttabbutton).getVisibility()).isEqualTo(View.GONE);
        assertThat(a.findViewById(R.id.timetabbutton).getVisibility()).isEqualTo(View.GONE);
        assertThat(a.findViewById(R.id.btnKeypadSpeak).getVisibility()).isEqualTo(View.INVISIBLE);
    }

    @Test
    public void tickWithNothingEntered_doesNothing() {
        final PhoneKeypadInputActivity a = open(doseOnly());
        a.findViewById(R.id.dialed_no_textview).performClick();
        assertThat(a.isFinishing()).isFalse();
    }

    @Test
    public void currentDoseIsShownForEditing() {
        final PhoneKeypadInputActivity a = open(doseOnly()
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_INSULINS, new String[]{InsulinManager.getProfile(0).getName()})
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_UNITS, new double[]{4.5}));
        assertThat(shown(a)).startsWith("4.5 ");
    }

    @Test
    public void normalPopupAndMealPopup_doNotShareValues() {
        final PhoneKeypadInputActivity normal = open(new Intent());
        normal.findViewById(R.id.insulintabbutton).performClick();
        normal.findViewById(R.id.nine_button).performClick(); // left unsubmitted

        final PhoneKeypadInputActivity meal = open(doseOnly());
        assertThat(shown(meal)).startsWith(" ");
        meal.findViewById(R.id.six_button).performClick();

        final PhoneKeypadInputActivity again = open(new Intent());
        again.findViewById(R.id.insulintabbutton).performClick();
        assertThat(shown(again)).startsWith("9 ");
        PhoneKeypadInputActivity.resetValues();
    }
}

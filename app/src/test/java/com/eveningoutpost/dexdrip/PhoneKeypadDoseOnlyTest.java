package com.eveningoutpost.dexdrip;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;

/**
 * The entry window opened from the meal page: it must hand the dose back and never log it.
 */
public class PhoneKeypadDoseOnlyTest extends RobolectricTestWithConfig {

    @Before
    public void setUpInsulins() {
        InsulinManager.getDefaultInstance();
        Pref.setBoolean("multiple_insulin_types", true);
    }

    @After
    public void restoreSettings() {
        Pref.removeItem("multiple_insulin_types");
    }

    private static PhoneKeypadInputActivity open(final Intent intent) {
        return Robolectric.buildActivity(PhoneKeypadInputActivity.class, intent).setup().get();
    }

    private static Intent doseOnly() {
        return new Intent().putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_ONLY, true);
    }

    private static TextView logButton(final Activity a) {
        return a.findViewById(R.id.entryLogButton);
    }

    @Test
    public void add_returnsDoseAndLogsNothing() {
        final PhoneKeypadInputActivity a = open(doseOnly());
        EntryWindowTest.tapAmount(a, "6");
        final String insulin = InsulinManager.getProfile(0).getName();
        assertThat(logButton(a).getText().toString()).isEqualTo("Add 6 U " + insulin + " to meal");
        logButton(a).performClick();

        assertThat(a.isFinishing()).isTrue();
        assertThat(shadowOf(a).getResultCode()).isEqualTo(Activity.RESULT_OK);
        final Intent result = shadowOf(a).getResultIntent();
        assertThat(result.getDoubleArrayExtra(PhoneKeypadInputActivity.EXTRA_DOSE_UNITS)).isEqualTo(new double[]{6});
        assertThat(result.getStringArrayExtra(PhoneKeypadInputActivity.EXTRA_DOSE_INSULINS)).isEqualTo(new String[]{insulin});
        assertThat(shadowOf(a).getNextStartedActivity()).isNull(); // Home is what logs a treatment
    }

    @Test
    public void onlyInsulinIsOffered() {
        final PhoneKeypadInputActivity a = open(doseOnly());
        for (final int id : new int[]{R.id.entryTabs, R.id.windowTimeButton, R.id.btnKeypadSpeak}) {
            assertThat(a.findViewById(id).getVisibility()).isEqualTo(View.GONE);
        }
        assertThat(((TextView) a.findViewById(R.id.windowTitle)).getText().toString()).isEqualTo("Insulin with this meal");
    }

    @Test
    public void nothingEntered_cannotBeAdded() {
        final PhoneKeypadInputActivity a = open(doseOnly());
        assertThat(logButton(a).isEnabled()).isFalse();
        logButton(a).performClick();
        assertThat(a.isFinishing()).isFalse();
    }

    @Test
    public void currentDoseIsShownForEditing() {
        final PhoneKeypadInputActivity a = open(doseOnly()
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_INSULINS, new String[]{InsulinManager.getProfile(0).getName()})
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_UNITS, new double[]{4.5}));
        assertThat(logButton(a).getText().toString()).startsWith("Add 4.5 U ");
    }
}

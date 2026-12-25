package com.eveningoutpost.dexdrip.carblookup;

import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.MINUTE;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.RAPID;
import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;

import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.PhoneKeypadInputActivity;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowActivity;

import java.util.List;

public class DoseLogActivityTest extends RobolectricTestWithConfig {

    private final long now = JoH.tsl();

    @Before
    public void clear() {
        MealHistoryFixture.reset();
    }

    @After
    public void restoreSettings() {
        MealHistoryFixture.restore();
    }

    private static List<Treatments> treatments() {
        return new Select().from(Treatments.class).orderBy("timestamp desc").execute();
    }

    private static DoseLogActivity open(final long mealTime) {
        return Robolectric.buildActivity(DoseLogActivity.class,
                DoseLogActivity.intent(xdrip.getAppContext(), mealTime)).setup().get();
    }

    private static ShadowActivity.IntentForResult enter(final DoseLogActivity activity, final double units) {
        final ShadowActivity.IntentForResult popup = shadowOf(activity).getNextStartedActivityForResult();
        shadowOf(activity).clearNextStartedActivities();
        shadowOf(activity).receiveResult(popup.intent, Activity.RESULT_OK, new Intent()
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_INSULINS, new String[]{RAPID})
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_UNITS, new double[]{units}));
        return popup;
    }

    @Test
    public void popupStartsEmptyAndNothingIsSavedBeforeLog() {
        final DoseLogActivity activity = open(0);
        final ShadowActivity.IntentForResult popup = enter(activity, 6);
        assertThat(popup.intent.getBooleanExtra(PhoneKeypadInputActivity.EXTRA_DOSE_ONLY, false)).isTrue();
        assertThat(popup.intent.hasExtra(PhoneKeypadInputActivity.EXTRA_DOSE_UNITS)).isFalse();
        assertThat(((TextView) activity.findViewById(R.id.doseTextView)).getText().toString()).isEqualTo("6 U " + RAPID);
        assertThat(treatments()).isEmpty();
        activity.findViewById(R.id.doseCancelButton).performClick();
        assertThat(activity.isFinishing()).isTrue();
        assertThat(treatments()).isEmpty();
    }

    @Test
    public void doubleTapLogsOnce() {
        final DoseLogActivity activity = open(0);
        enter(activity, 6);
        activity.findViewById(R.id.doseLogButton).performClick();
        activity.findViewById(R.id.doseLogButton).performClick();
        assertThat(treatments()).hasSize(1);
        assertThat(treatments().get(0).insulin).isEqualTo(6.0);
        assertThat(Math.abs(treatments().get(0).timestamp - now)).isLessThan(MINUTE);
        assertThat(activity.isFinishing()).isTrue();
        assertThat(shadowOf(activity).getNextStartedActivity()).isNull(); // not the xDrip chart
    }

    @Test
    public void closingThePopupClosesTheBox() {
        final DoseLogActivity activity = open(0);
        shadowOf(activity).receiveResult(shadowOf(activity).getNextStartedActivityForResult().intent,
                Activity.RESULT_CANCELED, null);
        assertThat(activity.isFinishing()).isTrue();
    }

    @Test
    public void startsAtTheMealTimeAndCanBeChanged() {
        final long mealTime = now - 25 * MINUTE;
        final DoseLogActivity activity = open(mealTime);
        enter(activity, 6);
        final EditText time = activity.findViewById(R.id.logTimeEditText);
        final RadioGroup choices = activity.findViewById(R.id.logTimeChoices);
        assertThat(time.getText().toString()).isEqualTo(ClockTime.format(mealTime));
        assertThat(choices.getCheckedRadioButtonId()).isEqualTo(View.NO_ID);

        choices.check(R.id.logTime15);
        assertThat(time.getText().toString()).isEmpty();
        assertThat(choices.getCheckedRadioButtonId()).isEqualTo(R.id.logTime15);
        activity.findViewById(R.id.doseLogButton).performClick();
        assertThat(Math.abs(treatments().get(0).timestamp - (now - 15 * MINUTE))).isLessThan(MINUTE);
    }

    @Test
    public void keepsTheMealTimeWhenUnchanged() {
        final long mealTime = now - 25 * MINUTE;
        final DoseLogActivity activity = open(mealTime);
        enter(activity, 6);
        activity.findViewById(R.id.doseLogButton).performClick();
        assertThat(treatments().get(0).timestamp).isEqualTo(mealTime + MealLogService.DOSE_OFFSET_MS);
    }

    @Test
    public void refusesABadTime() {
        final DoseLogActivity activity = open(0);
        enter(activity, 6);
        ((EditText) activity.findViewById(R.id.logTimeEditText)).setText("25:00");
        activity.findViewById(R.id.doseLogButton).performClick();
        assertThat(treatments()).isEmpty();
        assertThat(activity.isFinishing()).isFalse();
    }

    @Test
    public void saysWhatIsAlreadyLogged() {
        final long logged = now - 10 * MINUTE;
        MealHistoryFixture.dose(logged, 5, RAPID);
        MealHistoryFixture.dose(now - 45 * MINUTE, 3, RAPID);
        final DoseLogActivity activity = open(0);
        enter(activity, 6);
        final TextView line = activity.findViewById(R.id.alreadyLoggedTextView);
        assertThat(line.getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(line.getText().toString()).isEqualTo("Already logged: 5 U at " + ClockTime.format(logged));

        // for a meal, any dose that would count for it
        final DoseLogActivity forMeal = open(now - 20 * MINUTE);
        enter(forMeal, 6);
        assertThat(((TextView) forMeal.findViewById(R.id.alreadyLoggedTextView)).getText().toString())
                .startsWith("Already logged: 3 U at ");
    }

    @Test
    public void noRecentDose_saysNothing() {
        MealHistoryFixture.dose(now - 31 * MINUTE, 5, RAPID);
        final DoseLogActivity activity = open(0);
        enter(activity, 6);
        assertThat(activity.findViewById(R.id.alreadyLoggedTextView).getVisibility()).isEqualTo(View.GONE);
    }

    @Test
    public void doseSurvivesRotation() {
        final ActivityController<DoseLogActivity> first = Robolectric.buildActivity(DoseLogActivity.class,
                DoseLogActivity.intent(xdrip.getAppContext(), 0)).setup();
        enter(first.get(), 6);
        ((RadioGroup) first.get().findViewById(R.id.logTimeChoices)).check(R.id.logTime30);
        final Bundle state = new Bundle();
        first.saveInstanceState(state);
        final DoseLogActivity activity = Robolectric.buildActivity(DoseLogActivity.class,
                DoseLogActivity.intent(xdrip.getAppContext(), 0)).setup(state).get();
        assertThat(shadowOf(activity).getNextStartedActivityForResult()).isNull();
        activity.findViewById(R.id.doseLogButton).performClick();
        assertThat(Math.abs(treatments().get(0).timestamp - (now - 30 * MINUTE))).isLessThan(MINUTE);
    }
}

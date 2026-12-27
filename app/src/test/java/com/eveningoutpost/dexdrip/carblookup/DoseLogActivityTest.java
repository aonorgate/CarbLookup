package com.eveningoutpost.dexdrip.carblookup;

import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.MINUTE;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.RAPID;
import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.activeandroid.query.Select;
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
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

import java.util.List;

public class DoseLogActivityTest extends RobolectricTestWithConfig {

    private final long now = JoH.tsl();

    @Before
    public void clear() {
        MealHistoryFixture.reset();
        ShadowAlertDialog.reset();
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

    private static void enter(final DoseLogActivity activity, final String units) {
        final ViewGroup rows = activity.findViewById(R.id.entryAmounts);
        for (int i = 0; i < rows.getChildCount(); i++) {
            final ViewGroup row = (ViewGroup) rows.getChildAt(i);
            for (int j = 0; j < row.getChildCount(); j++) {
                if (((TextView) row.getChildAt(j)).getText().toString().equals(units)) row.getChildAt(j).performClick();
            }
        }
    }

    private static void log(final DoseLogActivity activity) {
        activity.findViewById(R.id.entryLogButton).performClick();
        final AlertDialog question = ShadowAlertDialog.getLatestAlertDialog(); // yesterday, just after midnight
        if (question != null && question.isShowing()) question.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
    }

    private static String text(final Activity activity, final int view) {
        return ((TextView) activity.findViewById(view)).getText().toString();
    }

    @Test
    public void opensEmptyAndNothingIsSavedBeforeLog() {
        final DoseLogActivity activity = open(0);
        assertThat(activity.findViewById(R.id.entryTabs).getVisibility()).isEqualTo(View.GONE);
        assertThat(activity.findViewById(R.id.timeStepper).getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(activity.findViewById(R.id.entryLogButton).isEnabled()).isFalse();
        enter(activity, "6");
        assertThat(text(activity, R.id.entryLogButton)).startsWith("Log 6 U ");
        assertThat(treatments()).isEmpty();
        activity.onBackPressed();
        assertThat(activity.isFinishing()).isTrue();
        assertThat(treatments()).isEmpty();
    }

    @Test
    public void oneTapLogsOnce() {
        final DoseLogActivity activity = open(0);
        enter(activity, "6");
        activity.findViewById(R.id.entryLogButton).performClick();
        activity.findViewById(R.id.entryLogButton).performClick();
        assertThat(treatments()).hasSize(1);
        assertThat(treatments().get(0).insulin).isEqualTo(6.0);
        assertThat(Math.abs(treatments().get(0).timestamp - now)).isLessThan(MINUTE);
        assertThat(activity.isFinishing()).isTrue();
        assertThat(shadowOf(activity).getNextStartedActivity()).isNull(); // not the xDrip chart
    }

    @Test
    public void startsAtTheMealTimeAndCanBeChanged() {
        final long mealTime = now - 25 * MINUTE;
        final DoseLogActivity activity = open(mealTime);
        assertThat(text(activity, R.id.timeStepperValue)).startsWith(ClockTime.format(mealTime));
        enter(activity, "6");
        activity.findViewById(R.id.timeStepperForward).performClick();
        activity.findViewById(R.id.timeStepperForward).performClick();
        log(activity);
        assertThat(Math.abs(treatments().get(0).timestamp - (now - 15 * MINUTE))).isLessThan(MINUTE);
    }

    @Test
    public void keepsTheMealTimeWhenUnchanged() {
        final long mealTime = now - 25 * MINUTE;
        final DoseLogActivity activity = open(mealTime);
        enter(activity, "6");
        log(activity);
        assertThat(treatments().get(0).timestamp).isEqualTo(mealTime + MealLogService.DOSE_OFFSET_MS);
    }

    @Test
    public void saysWhatIsAlreadyLogged() {
        final long logged = now - 10 * MINUTE;
        MealHistoryFixture.dose(logged, 5, RAPID);
        MealHistoryFixture.dose(now - 45 * MINUTE, 3, RAPID);
        final DoseLogActivity activity = open(0);
        assertThat(activity.findViewById(R.id.alreadyLoggedTextView).getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(text(activity, R.id.alreadyLoggedTextView)).isEqualTo("Already logged: 5 U at " + ClockTime.format(logged));

        // for a meal, any dose that would count for it
        assertThat(text(open(now - 20 * MINUTE), R.id.alreadyLoggedTextView)).startsWith("Already logged: 3 U at ");
    }

    @Test
    public void noRecentDose_saysNothing() {
        MealHistoryFixture.dose(now - 31 * MINUTE, 5, RAPID);
        assertThat(open(0).findViewById(R.id.alreadyLoggedTextView).getVisibility()).isEqualTo(View.GONE);
    }

    @Test
    public void doseAndTimeSurviveRotation() {
        final long mealTime = now - 25 * MINUTE;
        final ActivityController<DoseLogActivity> first = Robolectric.buildActivity(DoseLogActivity.class,
                DoseLogActivity.intent(xdrip.getAppContext(), mealTime)).setup();
        enter(first.get(), "6");
        first.get().findViewById(R.id.timeStepperBack).performClick();
        final Bundle state = new Bundle();
        first.saveInstanceState(state);
        final DoseLogActivity activity = Robolectric.buildActivity(DoseLogActivity.class,
                DoseLogActivity.intent(xdrip.getAppContext(), mealTime)).setup(state).get();
        log(activity);
        assertThat(Math.abs(treatments().get(0).timestamp - (now - 30 * MINUTE))).isLessThan(MINUTE);
    }
}

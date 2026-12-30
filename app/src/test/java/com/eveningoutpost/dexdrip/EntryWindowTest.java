package com.eveningoutpost.dexdrip;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.carblookup.TimeButtonFixture;
import com.eveningoutpost.dexdrip.insulin.Insulin;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.wearintegration.WatchUpdaterService;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The entry window opened from the chart screen. */
public class EntryWindowTest extends RobolectricTestWithConfig {

    private static final String RAPID = "Novorapid";
    private static final String LONG_ACTING = "Lantus";
    private static final String BUTTON = "Log "; // no approval needed (fork)
    private final List<Insulin> disabled = new ArrayList<>();

    @Before
    public void twoInsulins() {
        ShadowAlertDialog.reset();
        InsulinManager.getDefaultInstance();
        Pref.setBoolean("multiple_insulin_types", true);
        Pref.setString("units", "mmol");
        for (final Insulin insulin : InsulinManager.getAllProfiles()) {
            final boolean wanted = insulin.getName().equals(RAPID) || insulin.getName().equals(LONG_ACTING);
            if (!wanted) insulin.disable();
            else insulin.enable();
        }
    }

    @After
    public void restoreSettings() {
        for (final String setting : new String[]{"multiple_insulin_types", "units", "carblookup_large_dose_units"}) {
            Pref.removeItem(setting);
        }
        InsulinManager.getDefaultInstance();
    }

    private static PhoneKeypadInputActivity open() {
        return Robolectric.buildActivity(PhoneKeypadInputActivity.class).setup().get();
    }

    static void tapAmount(final Activity activity, final String amount) {
        final TextView button = findText(activity.findViewById(R.id.entryAmounts), amount);
        assertThat(button).isNotNull();
        button.performClick();
    }

    private static TextView findText(final View view, final String text) {
        if (view instanceof TextView && ((TextView) view).getText().toString().equals(text)) return (TextView) view;
        if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                final TextView found = findText(((ViewGroup) view).getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void tap(final Activity activity, final int... buttons) {
        for (final int button : buttons) activity.findViewById(button).performClick();
    }

    private static String logText(final Activity activity) {
        return ((TextView) activity.findViewById(R.id.entryLogButton)).getText().toString();
    }

    private static boolean showsKeypad(final Activity activity) {
        final boolean keypad = activity.findViewById(R.id.entryKeypad).getVisibility() == View.VISIBLE;
        assertThat(activity.findViewById(R.id.entryAmounts).getVisibility()).isEqualTo(keypad ? View.GONE : View.VISIBLE);
        return keypad;
    }

    /** What was sent to the chart screen, or null. */
    private static String sent(final Activity activity) {
        final Intent intent = shadowOf(activity).getNextStartedActivity();
        return intent == null ? null : intent.getStringExtra(WatchUpdaterService.WEARABLE_VOICE_PAYLOAD);
    }

    private static void answer(final int button) {
        ShadowAlertDialog.getLatestAlertDialog().getButton(button).performClick();
        ShadowLooper.idleMainLooper();
    }

    @Test
    public void opensEmptyOnRapidInsulinEveryTime() {
        final PhoneKeypadInputActivity first = open();
        tap(first, R.id.carbstabbutton);
        tapAmount(first, "40");
        first.finish(); // closed without logging

        final PhoneKeypadInputActivity activity = open();
        assertThat(activity.findViewById(R.id.insulintabbutton).isSelected()).isTrue();
        assertThat(((TextView) activity.findViewById(R.id.multi_button1)).getText().toString()).isEqualTo(RAPID);
        assertThat(activity.findViewById(R.id.multi_button1).isSelected()).isTrue();
        assertThat(showsKeypad(activity)).isFalse();
        assertThat(activity.findViewById(R.id.entryLogButton).isEnabled()).isFalse();
        tap(activity, R.id.entryLogButton);
        assertThat(activity.isFinishing()).isFalse();
        for (int i = 1; i <= 12; i++) { // nothing picked or suggested
            assertThat(findText(activity.findViewById(R.id.entryAmounts), String.valueOf(i)).isSelected()).isFalse();
        }
    }

    @Test
    public void insulinAndCarbsAreSentOnceWithoutATime() {
        final PhoneKeypadInputActivity activity = open();
        tapAmount(activity, "5");
        tap(activity, R.id.carbstabbutton);
        tapAmount(activity, "40");
        assertThat(logText(activity)).isEqualTo(BUTTON + "5 U " + RAPID + " + 40 g carbs");
        tap(activity, R.id.entryLogButton, R.id.entryLogButton);
        assertThat(sent(activity)).isEqualTo("40.0 g carbs 5.0 " + RAPID + " 5.0 units ");
        assertThat(sent(activity)).isNull();
        assertThat(activity.isFinishing()).isTrue();
    }

    @Test
    public void tappingAnAmountAgainClearsIt() {
        final PhoneKeypadInputActivity activity = open();
        tapAmount(activity, "5");
        tapAmount(activity, "5");
        assertThat(activity.findViewById(R.id.entryLogButton).isEnabled()).isFalse();
    }

    @Test
    public void otherAmountOpensTheKeypadEmpty() {
        final PhoneKeypadInputActivity activity = open();
        tapAmount(activity, "5");
        tapAmount(activity, "Other amount");
        assertThat(showsKeypad(activity)).isTrue();
        assertThat(activity.findViewById(R.id.entryLogButton).isEnabled()).isFalse();
        tap(activity, R.id.star_button, R.id.star_button, R.id.five_button); // "0.5"
        assertThat(logText(activity)).isEqualTo(BUTTON + "0.5 U " + RAPID);
        tap(activity, R.id.backspace_button, R.id.backspace_button, R.id.backspace_button, R.id.seven_button,
                R.id.star_button, R.id.five_button);

        // back on the usual amounts it is still there to see
        tap(activity, R.id.multi_button1);
        assertThat(showsKeypad(activity)).isFalse();
        assertThat(findText(activity.findViewById(R.id.entryAmounts), "7.5 U (change)")).isNotNull();
    }

    @Test
    public void typesNoMoreThanTwoDecimals() { // the chart screen would read a third as another number
        final PhoneKeypadInputActivity activity = open();
        tapAmount(activity, "Other amount");
        tap(activity, R.id.one_button, R.id.star_button, R.id.two_button, R.id.five_button, R.id.seven_button);
        assertThat(logText(activity)).isEqualTo(BUTTON + "1.25 U " + RAPID);
    }

    @Test
    public void longActingAndBloodTestGoStraightToTheKeypad() {
        final PhoneKeypadInputActivity activity = open();
        tapAmount(activity, "5");
        tap(activity, R.id.multi_button2);
        assertThat(showsKeypad(activity)).isTrue();
        tap(activity, R.id.one_button, R.id.four_button, R.id.bloodtesttabbutton);
        assertThat(showsKeypad(activity)).isTrue();
        tap(activity, R.id.six_button, R.id.star_button, R.id.two_button);
        assertThat(logText(activity)).isEqualTo("Check 5 U " + RAPID + " + 14 U " + LONG_ACTING + " + blood test 6.2");
        tap(activity, R.id.entryLogButton);
        assertThat(sent(activity)).isEqualTo("6.2 blood 5.0 " + RAPID + " 14.0 " + LONG_ACTING + " 19.0 units ");
    }

    @Test
    public void oneInsulinOnly_hasNoInsulinButtonsAndSendsPlainUnits() {
        Pref.setBoolean("multiple_insulin_types", false);
        final PhoneKeypadInputActivity activity = open();
        assertThat(activity.findViewById(R.id.multi_button1).getVisibility()).isEqualTo(View.GONE);
        tapAmount(activity, "5");
        assertThat(logText(activity)).isEqualTo(BUTTON + "5 U");
        tap(activity, R.id.entryLogButton);
        assertThat(sent(activity)).isEqualTo("5.0 units ");
    }

    @Test
    public void bloodTestShowsItsUnit() {
        Pref.setString("units", "mgdl");
        final PhoneKeypadInputActivity activity = open();
        tap(activity, R.id.bloodtesttabbutton, R.id.one_button, R.id.two_button, R.id.zero_button);
        assertThat(((TextView) activity.findViewById(R.id.entryAmount)).getText().toString()).isEqualTo("120 mg/dl");
    }

    @Test
    public void aLargeRapidDoseAsksOnce_longActingNever() {
        final PhoneKeypadInputActivity activity = open();
        tap(activity, R.id.multi_button2, R.id.four_button, R.id.zero_button);
        tap(activity, R.id.multi_button1);
        tapAmount(activity, "Other amount");
        tap(activity, R.id.two_button, R.id.one_button, R.id.entryLogButton);
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertThat(shadowOf(dialog).getMessage().toString()).isEqualTo("21 U is over your 20 U check for rapid insulin.");
        assertThat(sent(activity)).isNull();
        answer(AlertDialog.BUTTON_NEGATIVE);
        assertThat(activity.isFinishing()).isFalse();
        tap(activity, R.id.entryLogButton);
        answer(AlertDialog.BUTTON_POSITIVE);
        assertThat(sent(activity)).startsWith("21.0 " + RAPID);

        ShadowAlertDialog.reset();
        final PhoneKeypadInputActivity longActing = open();
        tap(longActing, R.id.multi_button2, R.id.four_button, R.id.zero_button, R.id.entryLogButton);
        assertThat(ShadowAlertDialog.getLatestAlertDialog()).isNull();
        assertThat(sent(longActing)).isNotNull();
    }

    @Test
    public void theLargeDoseLimitIsASetting() {
        Pref.setString("carblookup_large_dose_units", "4");
        final PhoneKeypadInputActivity activity = open();
        tapAmount(activity, "5");
        tap(activity, R.id.entryLogButton);
        assertThat(sent(activity)).isNull();
        assertThat(ShadowAlertDialog.getLatestAlertDialog()).isNotNull();
    }

    @Test
    public void lotsOfCarbsAreAskedAboutAndTooManyRefused() {
        final PhoneKeypadInputActivity activity = open();
        tap(activity, R.id.carbstabbutton);
        tapAmount(activity, "Other amount");
        tap(activity, R.id.four_button, R.id.zero_button, R.id.one_button, R.id.entryLogButton);
        assertThat(ShadowAlertDialog.getLatestAlertDialog()).isNull();
        assertThat(sent(activity)).isNull();
        tap(activity, R.id.backspace_button, R.id.backspace_button, R.id.zero_button, R.id.zero_button, R.id.entryLogButton);
        assertThat(ShadowAlertDialog.getLatestAlertDialog()).isNotNull();
        answer(AlertDialog.BUTTON_POSITIVE);
        assertThat(sent(activity)).startsWith("400.0 g carbs");
    }

    @Test
    public void aChangedTimeIsSentWithTheAmounts() {
        final PhoneKeypadInputActivity activity = open();
        tapAmount(activity, "5");
        TimeButtonFixture.step(activity, R.id.timeStepperBack, R.id.timeStepperBack);
        final long expected = System.currentTimeMillis() - 10 * 60_000;
        tap(activity, R.id.entryLogButton);
        if (ShadowAlertDialog.getLatestAlertDialog() != null) answer(AlertDialog.BUTTON_POSITIVE); // just after midnight
        assertThat(sent(activity)).startsWith(
                new SimpleDateFormat("HH.mm", Locale.ENGLISH).format(expected) + " time 5.0 ");
    }

    @Test
    public void amountsAndTimeSurviveRotation() {
        final ActivityController<PhoneKeypadInputActivity> first =
                Robolectric.buildActivity(PhoneKeypadInputActivity.class).setup();
        tapAmount(first.get(), "Other amount");
        tap(first.get(), R.id.seven_button);
        TimeButtonFixture.step(first.get(), R.id.timeStepperBackHour);
        final String time = ((TextView) first.get().findViewById(R.id.windowTimeButton)).getText().toString();
        final Bundle state = new Bundle();
        first.saveInstanceState(state);
        final PhoneKeypadInputActivity activity =
                Robolectric.buildActivity(PhoneKeypadInputActivity.class).setup(state).get();
        assertThat(showsKeypad(activity)).isTrue();
        assertThat(logText(activity)).isEqualTo(BUTTON + "7 U " + RAPID);
        assertThat(time).isNotEqualTo("Now");
        assertThat(((TextView) activity.findViewById(R.id.windowTimeButton)).getText().toString()).isEqualTo(time);
    }
}

package com.eveningoutpost.dexdrip;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;
import android.view.View;

import androidx.preference.PreferenceManager;

import com.activeandroid.query.Delete;
import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.insulin.Insulin;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.PersistentStore;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.wearintegration.WatchUpdaterService;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;

import java.util.ArrayList;
import java.util.List;

/** Entries from the window opened on the chart screen, through to the saved treatment. */
public class EntryLogsAtOnceTest extends RobolectricTestWithConfig {

    private static final String RAPID = "Novorapid";
    private static final String LONG_ACTING = "Lantus";

    private final List<ActivityController<Home>> launched = new ArrayList<>();

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application);
        PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext()).edit().clear().commit();
        Home.resetFollowerCacheForTests();
        Pref.setBoolean("warning_agreed_to", true);
        Pref.setBoolean("I_understand", true);
        Pref.setString("units", "mmol");
        InsulinManager.getDefaultInstance();
        Pref.setBoolean("multiple_insulin_types", true);
        for (final Insulin insulin : InsulinManager.getAllProfiles()) {
            if (insulin.getName().equals(RAPID) || insulin.getName().equals(LONG_ACTING)) insulin.enable();
            else insulin.disable();
        }
        new Delete().from(Treatments.class).execute();
        shadowOf(app()).clearNextStartedActivities();
    }

    @After
    public void tearDown() {
        for (final ActivityController<Home> controller : launched) controller.pause().stop().destroy();
        new Delete().from(Treatments.class).execute();
        PersistentStore.removeItem("home-internal-token");
        PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext()).edit().clear().commit();
        InsulinManager.getDefaultInstance();
        Home.resetFollowerCacheForTests();
        Home.get_follower();
    }

    private static Application app() {
        return RuntimeEnvironment.application;
    }

    private ActivityController<Home> launch(final Intent intent) {
        final ActivityController<Home> controller = Robolectric.buildActivity(Home.class, intent).setup();
        launched.add(controller);
        return controller;
    }

    private static List<Treatments> treatments() {
        return new Select().from(Treatments.class).execute();
    }

    /** Opens the window, taps the buttons and Log, and returns what it sends to the chart screen. */
    private static Intent enter(final int... buttons) {
        final PhoneKeypadInputActivity window = Robolectric.buildActivity(PhoneKeypadInputActivity.class).setup().get();
        for (final int button : buttons) {
            if (button < 0) EntryWindowTest.tapAmount(window, String.valueOf(-button));
            else window.findViewById(button).performClick();
        }
        window.findViewById(R.id.entryLogButton).performClick();
        return shadowOf(window).getNextStartedActivity();
    }

    private static boolean waitingForApproval(final ActivityController<Home> home) {
        return home.get().findViewById(R.id.approveTreatment).getVisibility() == View.VISIBLE;
    }

    @Test
    public void insulinAndCarbsAreSavedOnce_evenWhenTheScreenIsRebuilt() {
        final ActivityController<Home> home = launch(enter(-5, R.id.carbstabbutton, -40));
        assertThat(treatments()).hasSize(1);
        assertThat(treatments().get(0).insulin).isEqualTo(5.0);
        assertThat(treatments().get(0).carbs).isEqualTo(40.0);
        assertThat(treatments().get(0).getInsulinInjections().get(0).getInsulin()).isEqualTo(RAPID);
        assertThat(Math.abs(treatments().get(0).timestamp - JoH.tsl())).isLessThan(60_000L);
        assertThat(waitingForApproval(home)).isFalse();

        home.recreate();
        assertThat(treatments()).hasSize(1);
        assertThat(waitingForApproval(home)).isFalse();
    }

    @Test
    public void openedFromRecentApps_isNotSavedAgain() {
        launch(enter(-5).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY));
        assertThat(treatments()).isEmpty();
    }

    @Test
    public void twoInsulinsKeepTheirOwnAmounts() {
        launch(enter(-5, R.id.multi_button2, R.id.one_button, R.id.four_button, R.id.star_button, R.id.five_button));
        final Treatments dose = treatments().get(0);
        assertThat(dose.insulin).isEqualTo(19.5);
        assertThat(dose.getInsulinInjections()).hasSize(2);
        assertThat(dose.getInsulinInjections().get(0).getUnits()).isEqualTo(5.0);
        assertThat(dose.getInsulinInjections().get(1).getInsulin()).isEqualTo(LONG_ACTING);
        assertThat(dose.getInsulinInjections().get(1).getUnits()).isEqualTo(14.5);
    }

    @Test
    public void entriesOneAfterAnotherDoNotMix() {
        final ActivityController<Home> home = launch(enter(-5, R.id.carbstabbutton, -40));
        home.newIntent(enter(-3));
        assertThat(treatments()).hasSize(2);
        assertThat(treatments().get(1).insulin).isEqualTo(3.0);
        assertThat(treatments().get(1).carbs).isEqualTo(0.0);
    }

    @Test
    public void amountsLeftWaitingAreNotLoggedWithTheEntry() {
        Home.startHomeWithExtra(app(), WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, "9 units 70 carbs 08.00 time");
        final ActivityController<Home> home = launch(shadowOf(app()).getNextStartedActivity());
        assertThat(waitingForApproval(home)).isTrue();
        home.newIntent(enter(-3));
        assertThat(treatments()).hasSize(1);
        assertThat(treatments().get(0).insulin).isEqualTo(3.0);
        assertThat(treatments().get(0).carbs).isEqualTo(0.0);
        assertThat(Math.abs(treatments().get(0).timestamp - JoH.tsl())).isLessThan(60_000L);
    }

    @Test
    public void aBloodTestStillWaitsForTheTick() {
        final ActivityController<Home> home =
                launch(enter(-5, R.id.bloodtesttabbutton, R.id.six_button, R.id.star_button, R.id.two_button));
        assertThat(treatments()).isEmpty();
        assertThat(waitingForApproval(home)).isTrue();
    }

    @Test
    public void amountsThatDoNotMatchWaitForTheTick() {
        Home.startHomeWithExtra(app(), WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, "5.0 units ",
                Home.entryCheck(50, 0, 0, false), "50 U");
        final ActivityController<Home> home = launch(shadowOf(app()).getNextStartedActivity());
        assertThat(treatments()).isEmpty();
        assertThat(waitingForApproval(home)).isTrue();
    }

    @Test
    public void aSingleInsulinIsSavedToo() {
        Pref.setBoolean("multiple_insulin_types", false);
        launch(enter(-5));
        assertThat(treatments().get(0).insulin).isEqualTo(5.0);
    }
}

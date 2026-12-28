package com.eveningoutpost.dexdrip.carblookup;

import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.HOUR;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.LONG_ACTING;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.MINUTE;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.RAPID;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.dose;
import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.PersistentStore;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowAlarmManager;

import java.util.ArrayList;
import java.util.Calendar;

public class MissedDoseCheckTest extends RobolectricTestWithConfig {

    private final long now = JoH.tsl();
    private final long due = now + MissedDoseCheck.CHECK_DELAY_MS + 5 * Constants.SECOND_IN_MS;
    private CarbLookupDatabase database;
    private MealRepository repository;
    private MealLogService service;

    @Before
    public void setUpMeals() {
        MealHistoryFixture.reset();
        PersistentStore.setString(MissedDoseCheck.STORE_PENDING, "");
        Pref.setBoolean(MissedDoseCheck.PREF_ENABLED, true);
        notifications().cancelAll();
        shadowOf(alarms()).getScheduledAlarms().clear();
        database = CarbLookupDatabase.createInMemoryInstance(RuntimeEnvironment.getApplication());
        repository = new MealRepository(database);
        service = new MealLogService(repository);
    }

    @After
    public void closeDatabase() {
        MealHistoryFixture.restore();
        database.close();
    }

    private static NotificationManager notifications() {
        return (NotificationManager) xdrip.getAppContext().getSystemService(Context.NOTIFICATION_SERVICE);
    }

    private static AlarmManager alarms() {
        return (AlarmManager) xdrip.getAppContext().getSystemService(Context.ALARM_SERVICE);
    }

    private static long checkAlarmTime() {
        for (final ShadowAlarmManager.ScheduledAlarm alarm : shadowOf(alarms()).getScheduledAlarms()) {
            if (MissedDoseReceiver.ACTION_CHECK.equals(shadowOf(alarm.operation).getSavedIntent().getAction())) {
                return alarm.triggerAtTime;
            }
        }
        throw new AssertionError("no check is scheduled");
    }

    private MealSummary log(final String mealTime, final double carbs, final long at) {
        return service.logMeal("Test", carbs, new ArrayList<>(), null, mealTime, at);
    }

    private static Notification reminder() {
        return shadowOf(notifications()).getNotification(Constants.MISSED_DOSE_NOTIFICATION_ID);
    }

    private static String title() {
        return reminder().extras.getString(Notification.EXTRA_TITLE);
    }

    private static boolean isWaiting() {
        return !PersistentStore.getString(MissedDoseCheck.STORE_PENDING).isEmpty();
    }

    @Test
    public void remindsOnceWithBothChoices() {
        log("lunch", 45, now);
        assertThat(checkAlarmTime() - now).isAtLeast(15 * MINUTE);
        assertThat(checkAlarmTime() - now).isLessThan(16 * MINUTE);

        MissedDoseCheck.check(repository, now + 14 * MINUTE);
        assertThat(reminder()).isNull();
        assertThat(isWaiting()).isTrue();

        MissedDoseCheck.check(repository, due);
        assertThat(title()).isEqualTo("No insulin logged for lunch (45 g)");
        assertThat(reminder().actions).hasLength(2);
        assertThat(reminder().actions[0].title.toString()).isEqualTo("Add dose");
        assertThat(reminder().actions[1].title.toString()).isEqualTo("Not needed");
        assertThat(isWaiting()).isFalse();

        final Intent addDose = shadowOf(reminder().actions[0].actionIntent).getSavedIntent();
        assertThat(addDose.getLongExtra(DoseLogActivity.EXTRA_MEAL_TIME, 0)).isEqualTo(now);

        new MissedDoseReceiver().onReceive(xdrip.getAppContext(),
                shadowOf(reminder().actions[1].actionIntent).getSavedIntent());
        assertThat(reminder()).isNull();
        MissedDoseCheck.check(repository, due + HOUR);
        assertThat(reminder()).isNull();
        assertThat(Treatments.latestForGraph(100, now - HOUR, now + HOUR)).hasSize(1);
    }

    @Test
    public void quietWhenTheMealHasADose() {
        log("dinner", 45, now);
        dose(now + 1000, 5, RAPID); // logged right after the meal, as the meal page does
        MissedDoseCheck.check(repository, due);
        assertThat(reminder()).isNull();
        assertThat(isWaiting()).isFalse();
    }

    @Test
    public void doseUpToAnHourBeforeTheMealCounts() {
        log("dinner", 45, now);
        final Treatments early = dose(now - 61 * MINUTE, 5, RAPID);
        dose(now, 14, LONG_ACTING);
        MissedDoseCheck.check(repository, due);
        assertThat(reminder()).isNotNull();

        MissedDoseCheck.dismiss();
        log("dinner", 45, now);
        early.timestamp = now - 59 * MINUTE;
        early.save();
        MissedDoseCheck.check(repository, due);
        assertThat(reminder()).isNull();
    }

    @Test
    public void severalMealsGiveOneReminder() {
        log("lunch", 30, now);
        log("lunch", 15, now + 10 * MINUTE);
        MissedDoseCheck.check(repository, due);
        assertThat(title()).isEqualTo("No insulin logged for lunch (45 g)");
        MissedDoseCheck.dismiss();
        MissedDoseCheck.check(repository, due + 20 * MINUTE);
        assertThat(reminder()).isNull();
    }

    @Test
    public void onlyRecentMainMealsWithCarbsAreChecked() {
        log("snack", 20, now);
        log("lunch", 0, now);
        log("lunch", 45, now - 2 * HOUR - MINUTE);
        assertThat(isWaiting()).isFalse();
    }

    @Test
    public void anyMealGoesByTheClock() {
        final int[] hours = {8, 12, 18, 15, 23};
        final boolean[] checked = {true, true, true, false, false};
        for (int i = 0; i < hours.length; i++) {
            PersistentStore.setString(MissedDoseCheck.STORE_PENDING, "");
            final Calendar time = Calendar.getInstance();
            time.set(2026, Calendar.MAY, 31, hours[i], 0, 0);
            final MealSummary meal = MealHistoryFixture.meal("any", time.getTimeInMillis(), MealHistoryFixture.item("Soup", 20));
            meal.id = 1;
            MissedDoseCheck.mealLogged(meal, time.getTimeInMillis());
            assertThat(isWaiting()).isEqualTo(checked[i]);
        }
    }

    @Test
    public void everyWayToLogAMealIsChecked() {
        // the meal page and the favourites list
        log("breakfast", 20, now);
        assertThat(isWaiting()).isTrue();
        PersistentStore.setString(MissedDoseCheck.STORE_PENDING, "");
        // the recipe page, which gives no meal type
        service.logMeal("Recipe", 20, new ArrayList<>(), null, "any", System.currentTimeMillis());
        final int byClock = MealType.indexForHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY));
        assertThat(isWaiting()).isEqualTo(byClock != 4);
    }

    @Test
    public void deletedMealsAreForgotten() {
        repository.deleteMeal(log("lunch", 45, now).id);
        MissedDoseCheck.check(repository, due);
        assertThat(reminder()).isNull();

        Treatments.delete_by_uuid(log("lunch", 45, now).treatmentUuid, false);
        MissedDoseCheck.check(repository, due);
        assertThat(reminder()).isNull();
        assertThat(isWaiting()).isFalse();
    }

    @Test
    public void settingTurnsItOff() {
        log("lunch", 45, now);
        Pref.setBoolean(MissedDoseCheck.PREF_ENABLED, false);
        MissedDoseCheck.check(repository, due);
        assertThat(reminder()).isNull();
        log("lunch", 45, now);
        assertThat(isWaiting()).isFalse();
    }

    @Test
    public void setsItsAlarmAgainAfterARestart() {
        log("lunch", 45, now);
        shadowOf(alarms()).getScheduledAlarms().clear();
        MissedDoseCheck.resume();
        assertThat(checkAlarmTime() - now).isAtLeast(14 * MINUTE);
        // the phone was off for the rest of the afternoon
        MissedDoseCheck.check(repository, now + 5 * HOUR);
        assertThat(reminder()).isNull();
    }

    @Test
    public void loggingARapidDoseClearsTheReminder() {
        log("lunch", 45, now);
        MissedDoseCheck.check(repository, due);
        service.logDose(MealDose.fromArrays(new String[]{LONG_ACTING}, new double[]{14}), now);
        assertThat(reminder()).isNotNull();
        service.logDose(MealDose.fromArrays(new String[]{RAPID}, new double[]{5}), now);
        assertThat(reminder()).isNull();
    }
}

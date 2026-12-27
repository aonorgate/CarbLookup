package com.eveningoutpost.dexdrip.carblookup;

import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.RAPID;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.item;
import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;

import com.activeandroid.query.Delete;
import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.utilitymodels.NotificationChannels;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utilitymodels.UndoRedo;
import com.eveningoutpost.dexdrip.utilitymodels.UploaderQueue;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.shadows.ShadowNotificationManager;
import org.robolectric.shadows.ShadowPendingIntent;

import java.util.Collections;
import java.util.List;

public class UndoLoggedTest extends RobolectricTestWithConfig {

    private final long now = JoH.tsl();
    private Context context;
    private MealRepository repository;
    private MealLogService service;

    @Before
    public void openDatabase() {
        context = xdrip.getAppContext();
        CarbLookupDatabase.resetInstanceForTesting();
        MealHistoryFixture.reset();
        while (UndoRedo.undoListHasItems()) UndoRedo.undoNextItem(); // left by other tests
        while (UndoRedo.redoListHasItems()) UndoRedo.redoNextItem();
        while (UndoRedo.undoListHasItems()) UndoRedo.undoNextItem();
        MealHistoryFixture.reset();
        notifications().cancelAll();
        repository = new MealRepository(context);
        for (final MealSummary meal : repository.getAllMeals()) repository.deleteMeal(meal.id);
        service = new MealLogService(repository);
    }

    @After
    public void closeDatabase() {
        CarbLookupDatabase.resetInstanceForTesting();
        MealHistoryFixture.restore();
        Pref.removeItem("cloud_storage_api_enable");
        notifications().cancelAll();
    }

    private NotificationManager notifications() {
        return (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    private List<Notification> shown() {
        final ShadowNotificationManager manager = shadowOf(notifications());
        return manager.getAllNotifications();
    }

    private static List<Treatments> treatments() {
        return new Select().from(Treatments.class).orderBy("timestamp asc").execute();
    }

    private String logDose(final double units, final long at) {
        final MealDose dose = MealDose.fromArrays(new String[]{RAPID}, new double[]{units});
        final String uuid = service.logDose(dose, at);
        UndoLogged.offer(null, uuid, dose.describe(), at);
        return uuid;
    }

    private MealSummary logMeal(final double carbs, final long at) {
        final MealSummary meal = service.logMeal("Dinner 17:15", carbs, Collections.singletonList(item("Pasta", carbs)),
                null, "dinner", at);
        UndoLogged.offer(meal, null, MealLogService.describe(context, carbs, null), at);
        return meal;
    }

    private MealSummary logMealWithDose() {
        final MealSummary meal = service.logMeal("Dinner 17:15", 60, Collections.singletonList(item("Pasta", 60)),
                null, "dinner", now);
        final MealDose dose = MealDose.fromArrays(new String[]{RAPID}, new double[]{5});
        UndoLogged.offer(meal, service.logDose(dose, now), MealLogService.describe(context, 60, dose), now);
        return meal;
    }

    private void tapUndo(final Notification notification) {
        final ShadowPendingIntent undo = shadowOf(notification.actions[0].actionIntent);
        new UndoLoggedReceiver().onReceive(context, undo.getSavedIntent());
    }

    @Test
    public void saysWhatWasLoggedQuietlyAndForTenMinutes() {
        logDose(5, now);
        final Notification notification = shown().get(0);
        assertThat(shadowOf(notification).getContentTitle().toString())
                .isEqualTo("Logged 5 U " + RAPID + " at " + ClockTime.format(now));
        assertThat(notification.actions[0].title.toString()).isEqualTo("Undo");
        assertThat(notification.getTimeoutAfter()).isEqualTo(10 * MealHistoryFixture.MINUTE);
        assertThat(notifications().getNotificationChannel(notification.getChannelId()).getImportance())
                .isEqualTo(NotificationManager.IMPORTANCE_LOW);
    }

    @Test
    public void undoRemovesThatDose_notTheLastThingLogged() {
        final String first = logDose(5, now - 60_000);
        final String second = logDose(3, now);
        assertThat(shown()).hasSize(2);
        final Notification older = shown().stream()
                .filter(n -> shadowOf(n).getContentTitle().toString().contains("5 U")).findFirst().get();
        tapUndo(older);
        assertThat(Treatments.byuuid(first)).isNull();
        assertThat(Treatments.byuuid(second)).isNotNull();
        assertThat(shown()).hasSize(1);

        final Intent again = shadowOf(older.actions[0].actionIntent).getSavedIntent();
        assertThat(UndoLogged.undo(context, again)).isFalse(); // already gone
        assertThat(treatments()).hasSize(1);
    }

    @Test
    public void undoRemovesMealAndDoseAndTheHistoryEntry() {
        logMealWithDose();
        assertThat(treatments()).hasSize(2);
        assertThat(repository.getAllMeals()).hasSize(1);
        assertThat(shadowOf(shown().get(0)).getContentTitle().toString()).contains("60 g carbs + 5 U " + RAPID);
        tapUndo(shown().get(0));
        assertThat(treatments()).isEmpty();
        assertThat(repository.getAllMeals()).isEmpty();
    }

    @Test
    public void theArrowsOnTheChartTakeMealDoseAndHistoryTogether() {
        final String earlier = logDose(2, now - 3_600_000);
        logMealWithDose();
        assertThat(UndoRedo.undoNextItem()).isTrue();
        assertThat(treatments()).hasSize(1);
        assertThat(treatments().get(0).uuid).isEqualTo(earlier);
        assertThat(repository.getAllMeals()).isEmpty();
        assertThat(shown()).hasSize(1); // the meal's Undo has gone too

        assertThat(UndoRedo.redoNextItem()).isTrue();
        assertThat(UndoRedo.redoListHasItems()).isFalse();
        assertThat(treatments()).hasSize(3); // the dose is not merged into the meal
        final Treatments meal = treatments().get(1);
        assertThat(meal.carbs).isEqualTo(60.0);
        assertThat(meal.insulin).isEqualTo(0.0);
        assertThat(meal.notes).contains("Pasta");
        assertThat(treatments().get(2).insulin).isEqualTo(5.0);
        assertThat(treatments().get(2).getInsulinInjections()).hasSize(1);
        final MealSummary restored = repository.getMealByTreatment(meal.uuid);
        assertThat(restored.items).hasSize(1);
        assertThat(restored.savedAt).isEqualTo(now);

        assertThat(UndoRedo.undoNextItem()).isTrue();
        assertThat(treatments()).hasSize(1);
        assertThat(repository.getAllMeals()).isEmpty();
    }

    @Test
    public void undoStillWorksAfterTheAppHasRestarted() {
        final MealSummary meal = logMeal(40, now);
        final Notification notification = shown().get(0);
        // the chart's undo list lives in memory: leave it empty, with the treatment as it was
        final String json = Treatments.byuuid(meal.treatmentUuid).toJSON();
        while (UndoRedo.undoListHasItems()) UndoRedo.undoNextItem();
        while (UndoRedo.redoListHasItems()) UndoRedo.redoNextItem();
        while (UndoRedo.undoListHasItems()) UndoRedo.undoNextItem();
        assertThat(Treatments.restore(json)).isTrue();
        assertThat(UndoRedo.undoListHasItems()).isFalse();

        tapUndo(notification);
        assertThat(treatments()).isEmpty();
    }

    @Test
    public void theChannelSurvivesTheCleanUpWhenXdripStarts() {
        // xDrip deletes channels it doesn't know, and Android takes their notifications with them
        assertThat(NotificationChannels.getString(NotificationChannels.UNDO_LOGGED_CHANNEL))
                .isNotEqualTo(NotificationChannels.UNDO_LOGGED_CHANNEL);
    }

    @Test
    public void aMealWithNoCarbsCanBeUndone() {
        logMeal(0, now);
        assertThat(repository.getAllMeals()).hasSize(1);
        tapUndo(shown().get(0));
        assertThat(repository.getAllMeals()).isEmpty();
    }

    @Test
    public void undoIsSentToNightscoutWhetherOrNotTheUploadHasGone() {
        Pref.setBoolean("cloud_storage_api_enable", true);
        for (final boolean uploaded : new boolean[]{false, true}) {
            new Delete().from(UploaderQueue.class).execute();
            final String uuid = logDose(5, now);
            UploaderQueue.newEntry("insert", Treatments.byuuid(uuid));
            if (uploaded) pending(uuid).get(0).completed(UploaderQueue.NIGHTSCOUT_RESTAPI);
            tapUndo(shown().get(0));
            final List<UploaderQueue> left = pending(uuid);
            assertThat(left.get(left.size() - 1).action).isEqualTo("delete"); // waits for a connection
            assertThat(left).hasSize(uploaded ? 1 : 2);
        }
    }

    private static List<UploaderQueue> pending(final String uuid) {
        final List<UploaderQueue> entries =
                UploaderQueue.getPendingbyType("Treatments", UploaderQueue.NIGHTSCOUT_RESTAPI);
        entries.removeIf(entry -> !uuid.equals(entry.reference_uuid));
        return entries;
    }
}

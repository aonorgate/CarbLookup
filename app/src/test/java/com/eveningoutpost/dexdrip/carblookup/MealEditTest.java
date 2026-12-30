package com.eveningoutpost.dexdrip.carblookup;

import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.DAY;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.MINUTE;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.RAPID;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.item;
import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.PhoneKeypadInputActivity;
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
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowToast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Correcting a logged meal, from its notification or Meal History. */
public class MealEditTest extends RobolectricTestWithConfig {

    private final long at = ClockTime.toMinute(JoH.tsl()) - 10 * MINUTE;
    private Context context;
    private MealRepository repository;
    private MealLogService service;

    @Before
    public void openDatabase() {
        context = xdrip.getAppContext();
        CarbLookupDatabase.resetInstanceForTesting();
        MealHistoryFixture.reset();
        while (UndoRedo.undoListHasItems()) UndoRedo.undoNextItem(); // left by other tests
        notifications().cancelAll();
        ShadowAlertDialog.reset();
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
        return shadowOf(notifications()).getAllNotifications();
    }

    private static List<Treatments> treatments() {
        return new Select().from(Treatments.class).orderBy("timestamp asc").execute();
    }

    private static MealDose dose(final double units) {
        return MealDose.fromArrays(new String[]{RAPID}, new double[]{units});
    }

    /** Pasta and garlic bread, 80 g, logged as the meal page does it. */
    private MealSummary logMeal(final long time, final MealDose dose) {
        final MealSummary meal = service.logMeal(MealTitle.clockName(context, "dinner", time), "Date night", 80, false,
                Arrays.asList(item("Pasta", 60), item("Garlic bread", 20)), "with wine", "dinner", time);
        MealLogging.finish(context, service, null, meal, 80, dose, time, "");
        return meal;
    }

    private ActivityController<CarbLookupActivity> open(final MealSummary meal) {
        return Robolectric.buildActivity(CarbLookupActivity.class, CarbLookupActivity.editIntent(context, meal.id)).setup();
    }

    private static String text(final Activity page, final int view) {
        return ((TextView) page.findViewById(view)).getText().toString();
    }

    private static void removeFood(final Activity page, final int position) {
        final ViewGroup foods = page.findViewById(R.id.currentMealItems);
        foods.getChildAt(position).findViewById(R.id.removeMealComponentButton).performClick();
    }

    private static void save(final Activity page) {
        page.findViewById(R.id.logMealButton).performClick();
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static void enterDose(final CarbLookupActivity page, final double units) {
        page.onActivityResult(CarbLookupActivity.REQUEST_INSULIN_DOSE, Activity.RESULT_OK, new Intent()
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_INSULINS, new String[]{RAPID})
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_UNITS, new double[]{units}));
    }

    @Test
    public void estimatedCanBeAddedAndTakenOffLater() {
        final MealSummary meal = logMeal(at, null);
        final CarbLookupActivity page = open(meal).get();
        page.findViewById(R.id.estimatedButton).performClick();
        assertThat(text(page, R.id.logMealButton)).contains("~80 g");
        save(page);
        final MealSummary marked = repository.getAllMeals().get(0);
        assertThat(marked.estimated).isTrue();
        assertThat(treatments()).hasSize(1);
        assertThat(Estimated.in(treatments().get(0).notes)).isTrue();

        final CarbLookupActivity again = open(marked).get();
        assertThat(text(again, R.id.logMealButton)).contains("~80 g");
        again.findViewById(R.id.estimatedButton).performClick();
        save(again);
        assertThat(repository.getAllMeals().get(0).estimated).isFalse();
        assertThat(Estimated.in(treatments().get(0).notes)).isFalse();
    }

    @Test
    public void theNotificationOffersEditForAMealButNotForADose() {
        final MealSummary meal = logMeal(at, dose(8));
        final Notification notification = shown().get(0);
        assertThat(notification.actions).hasLength(2);
        assertThat(notification.actions[1].title.toString()).isEqualTo("Edit");
        assertThat(shadowOf(notification.actions[1].actionIntent).getSavedIntent()
                .filterEquals(CarbLookupActivity.editIntent(context, meal.id))).isTrue();

        notifications().cancelAll();
        UndoLogged.offer(null, service.logDose(dose(3), at), "3 U", at);
        assertThat(shown().get(0).actions).hasLength(1);
    }

    @Test
    public void opensWithEverythingThatWasLoggedAndChangesNothingUntilSaved() {
        final MealSummary meal = logMeal(at, dose(8));
        final Activity page = open(meal).get();
        final String clock = TimeStepper.clock(context, at, JoH.tsl());
        assertThat(page.findViewById(R.id.editingMealTextView).getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(text(page, R.id.mealTitleEditText)).isEqualTo("Date night");
        assertThat(text(page, R.id.mealNotesEditText)).isEqualTo("with wine");
        assertThat(text(page, R.id.mealTimeButton)).isEqualTo("Dinner " + clock);
        assertThat(text(page, R.id.insulinDoseButton)).isEqualTo("8 U " + RAPID);
        assertThat(text(page, R.id.logMealButton)).isEqualTo("Save\n80 g + 8 U\nat " + clock);
        assertThat(((ViewGroup) page.findViewById(R.id.currentMealItems)).getChildCount()).isEqualTo(2);

        removeFood(page, 0);
        page.finish();
        assertThat(treatments()).hasSize(2);
        assertThat(repository.getMealById(meal.id).items).hasSize(2);
    }

    @Test
    public void savingPutsTheCorrectedMealAndDoseInPlaceOfTheOriginal() {
        final MealSummary original = logMeal(at, dose(8));
        final CarbLookupActivity page = open(original).get();
        removeFood(page, 1);
        enterDose(page, 6);
        page.setMealTime(2, at - 5 * MINUTE);
        save(page);

        assertThat(page.isFinishing()).isTrue();
        assertThat(ShadowToast.getTextOfLatestToast()).isEqualTo("Meal changed: Date night + 6 U " + RAPID);
        assertThat(repository.getAllMeals()).hasSize(1);
        final MealSummary meal = repository.getMealById(repository.getAllMeals().get(0).id);
        assertThat(meal.items).hasSize(1);
        assertThat(meal.mealTime).isEqualTo("lunch");
        assertThat(meal.notes).isEqualTo("with wine");
        assertThat(meal.savedAt).isEqualTo(at - 5 * MINUTE);

        final List<Treatments> logged = treatments();
        assertThat(logged).hasSize(2);
        assertThat(logged.get(0).uuid).isEqualTo(meal.treatmentUuid);
        assertThat(logged.get(0).carbs).isEqualTo(60.0);
        assertThat(logged.get(0).notes).doesNotContain("Garlic");
        assertThat(logged.get(1).insulin).isEqualTo(6.0);
        assertThat(logged.get(1).timestamp).isEqualTo(meal.savedAt + MealLogService.DOSE_OFFSET_MS);
    }

    @Test
    public void afterSavingThereIsOneNotificationAndOneUndo() {
        final CarbLookupActivity page = open(logMeal(at, dose(8))).get();
        removeFood(page, 1);
        save(page);
        assertThat(shown()).hasSize(1);
        assertThat(shadowOf(shown().get(0)).getContentTitle().toString()).contains("60 g carbs + 8 U");
        assertThat(UndoRedo.undoNextItem()).isTrue();
        assertThat(treatments()).isEmpty();
        assertThat(repository.getAllMeals()).isEmpty();
        assertThat(UndoRedo.undoListHasItems()).isFalse(); // nothing left behind for the original
    }

    @Test
    public void aDoseCanBeRemovedAndStaysRemovedWhenThePhoneIsTurned() {
        final MealSummary meal = logMeal(at, dose(8));
        final ActivityController<CarbLookupActivity> first = open(meal);
        first.get().findViewById(R.id.insulinDoseButton).performClick();
        final AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertThat(shadowOf(dialog).getMessage().toString()).doesNotContain("Not logged");
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        removeFood(first.get(), 1);
        final Bundle state = new Bundle();
        first.saveInstanceState(state);

        final Activity page = Robolectric.buildActivity(CarbLookupActivity.class,
                CarbLookupActivity.editIntent(context, meal.id)).setup(state).get();
        assertThat(text(page, R.id.insulinDoseButton)).isEqualTo("Add insulin");
        assertThat(text(page, R.id.logMealButton)).startsWith("Save\n60 g\nat ");
        save(page);
        assertThat(treatments()).hasSize(1);
        assertThat(treatments().get(0).carbs).isEqualTo(60.0);
    }

    @Test
    public void aDoseLoggedOnItsOwnIsLeftAloneAndPointedOut() {
        final MealSummary meal = logMeal(at, null);
        final String own = service.logDose(dose(7), at + 4 * MINUTE);
        final Activity page = open(meal).get();
        assertThat(text(page, R.id.insulinDoseButton)).isEqualTo("Add insulin");
        page.findViewById(R.id.insulinDoseButton).performClick();
        assertThat(shadowOf(ShadowAlertDialog.getLatestAlertDialog()).getMessage().toString()).startsWith("7 U of rapid");
        assertThat(shadowOf(page).getNextStartedActivityForResult()).isNull();
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertThat(shadowOf(page).getNextStartedActivityForResult().requestCode)
                .isEqualTo(CarbLookupActivity.REQUEST_INSULIN_DOSE);
        save(page);
        assertThat(treatments()).hasSize(2);
        assertThat(Treatments.byuuid(own).insulin).isEqualTo(7.0);
    }

    @Test
    public void dosesOfTwoMealsAtTheSameMinuteAreNotMixedUp() {
        final MealSummary first = logMeal(at, dose(8));
        logMeal(at, dose(3));
        final MealEdit edit = MealEdit.of(repository, first.id);
        assertThat(edit.dose).isNull();
        assertThat(edit.otherUnits).isEqualTo(11.0);
        save(open(first).get());
        assertThat(treatments()).hasSize(4);
        assertThat(repository.getAllMeals()).hasSize(2);
    }

    @Test
    public void aDoseMergedIntoTheMealByASyncIsKept() {
        final MealSummary meal = logMeal(at, null);
        final Treatments merged = Treatments.byuuid(meal.treatmentUuid);
        merged.insulin = 8;
        merged.save();
        save(open(meal).get());
        assertThat(treatments()).hasSize(2);
        assertThat(treatments().get(0).insulin).isEqualTo(0.0);
        assertThat(treatments().get(1).insulin).isEqualTo(8.0);
    }

    @Test
    public void theOriginalStaysWhenTheCorrectedMealIsRefused() {
        final MealSummary meal = logMeal(at, dose(8));
        final CarbLookupActivity page = open(meal).get();
        final Intent huge = new Intent();
        ProductDetailContract.putProductResult(huge, "Rice", null, null, 28, 1500, 420);
        page.onActivityResult(1002, Activity.RESULT_OK, huge);
        save(page);
        assertThat(page.isFinishing()).isFalse();
        assertThat(treatments()).hasSize(2);
        assertThat(repository.getMealById(meal.id)).isNotNull();
    }

    @Test
    public void aMealUndoneOrChangedElsewhereIsNotLoggedAgain() {
        final MealSummary meal = logMeal(at, dose(8));
        final Activity first = open(meal).get();
        final Activity second = open(meal).get();
        save(first);
        save(second);
        assertThat(second.isFinishing()).isTrue();
        assertThat(ShadowToast.getTextOfLatestToast()).startsWith("Not saved");
        assertThat(treatments()).hasSize(2);
        assertThat(repository.getAllMeals()).hasSize(1);
        assertThat(open(meal).get().isFinishing()).isTrue(); // the notification or page was out of date
    }

    @Test
    public void anOlderMealShowsItsDateAndKeepsItsTime() {
        final long older = at - 3 * DAY;
        final CarbLookupActivity page = open(logMeal(older, dose(8))).get();
        assertThat(text(page, R.id.mealTimeButton))
                .isEqualTo("Dinner " + ClockTime.format(older) + " on " + ClockTime.day(older));
        page.findViewById(R.id.mealTimeButton).performClick();
        final AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertThat(dialog.findViewById(R.id.timeStepper).getVisibility()).isEqualTo(View.GONE);
        dialog.findViewById(R.id.mealLunch).performClick();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        save(page);
        assertThat(repository.getAllMeals().get(0).savedAt).isEqualTo(older);
        assertThat(repository.getAllMeals().get(0).mealTime).isEqualTo("lunch");
        assertThat(treatments()).hasSize(2);
    }

    @Test
    public void nightscoutIsToldToDeleteTheOriginalAndNothingElse() {
        Pref.setBoolean("cloud_storage_api_enable", true);
        final MealSummary meal = logMeal(at, null);
        final Activity page = open(meal).get();
        removeFood(page, 1);
        save(page);
        final String corrected = repository.getAllMeals().get(0).treatmentUuid;
        final List<String> deleted = new ArrayList<>();
        for (final UploaderQueue entry : UploaderQueue.getPendingbyType("Treatments", UploaderQueue.NIGHTSCOUT_RESTAPI)) {
            if (entry.action.equals("delete")) deleted.add(entry.reference_uuid);
        }
        assertThat(deleted).contains(meal.treatmentUuid);
        assertThat(deleted).doesNotContain(corrected);
    }
}

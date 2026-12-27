package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.PhoneKeypadInputActivity;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.api.FoodDbSource;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.db.RecipeRepository;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbCategory;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbItem;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowActivity.IntentForResult;
import org.robolectric.shadows.ShadowAlertDialog;

import java.util.Calendar;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

public class CarbLookupActivityTest extends RobolectricTestWithConfig {

    @Before
    public void resetOverrides() {
        TestCarbLookupActivity.mealRepositoryOverride = null;
        TestCarbLookupActivity.recipeRepositoryOverride = null;
        TestCarbLookupActivity.mealLogServiceOverride = null;
        TestCarbLookupActivity.sourceOverride = FoodDbSource.WORLD;
        TestCarbLookupActivity.hourOverride = 12;
        TestCarbLookupActivity.currentTimeOverride = null;
    }

    @After
    public void restoreSettings() {
        MealHistoryFixture.restore();
    }

    @Test
    public void currentMeal_survivesRecreation() {
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);
        TestCarbLookupActivity.currentTimeOverride = timestampAt(2026, Calendar.MAY, 31, 12, 0);
        ActivityController<TestCarbLookupActivity> first = Robolectric.buildActivity(TestCarbLookupActivity.class).setup();
        first.get().onActivityResult(1002, Activity.RESULT_OK, toastResult());
        ((EditText) first.get().findViewById(R.id.mealNotesEditText)).setText("with butter");
        first.get().setMealTime(1, timestampAt(2026, Calendar.MAY, 31, 9, 15));
        Bundle state = new Bundle();
        first.saveInstanceState(state);

        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class).setup(state).get();

        assertEquals(1, items(activity).getChildCount());
        assertEquals("Toast", itemName(activity, 0));
        assertEquals("18.5 g carbs", ((TextView) activity.findViewById(R.id.carbsResultTextView)).getText().toString());
        assertEquals("with butter", ((EditText) activity.findViewById(R.id.mealNotesEditText)).getText().toString());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.mealNotesEditText).getVisibility());
        assertEquals("Breakfast 09:15", text(activity, R.id.mealTimeButton));
    }

    @Test
    public void logMeal_afterMidnightUsesYesterdayForLateEveningTime() {
        CapturingMealLogService service = new CapturingMealLogService(mock(MealRepository.class));
        TestCarbLookupActivity activity = activityWithMealAt(service, timestampAt(2026, Calendar.JUNE, 1, 0, 10));
        activity.setMealTime(2, timestampAt(2026, Calendar.MAY, 31, 23, 50));

        activity.findViewById(R.id.logMealButton).performClick();
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        assertTrue(shadowOf(dialog).getMessage().toString().contains("yesterday at 23:50"));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();

        assertEquals(timestampAt(2026, Calendar.MAY, 31, 23, 50), service.loggedTimestamp);
    }

    @Test
    public void logMeal_asksAboutALargeMeal() {
        CapturingMealLogService service = new CapturingMealLogService(mock(MealRepository.class));
        TestCarbLookupActivity activity = activityWithMealAt(service, timestampAt(2026, Calendar.MAY, 31, 12, 0));
        Intent large = new Intent();
        ProductDetailContract.putProductResult(large, "Pasta", "", "", 70.0, 200, 140);
        activity.onActivityResult(1002, Activity.RESULT_OK, large);

        activity.findViewById(R.id.logMealButton).performClick();
        assertEquals(0, service.logCalls);
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, service.logCalls);
    }

    @Test
    public void logMeal_refusesTimeLaterToday() {
        CapturingMealLogService service = new CapturingMealLogService(mock(MealRepository.class));
        TestCarbLookupActivity activity = activityWithMealAt(service, timestampAt(2026, Calendar.MAY, 31, 14, 0));
        activity.setMealTime(2, timestampAt(2026, Calendar.MAY, 31, 18, 0));

        activity.findViewById(R.id.logMealButton).performClick();

        assertNull(ShadowAlertDialog.getLatestAlertDialog());
        assertEquals(0, service.logCalls);
    }

    @Test
    public void logMeal_allowsTimeWithinTheNextHour() {
        CapturingMealLogService service = new CapturingMealLogService(mock(MealRepository.class));
        TestCarbLookupActivity activity = activityWithMealAt(service, timestampAt(2026, Calendar.MAY, 31, 12, 0));
        activity.setMealTime(2, timestampAt(2026, Calendar.MAY, 31, 12, 30));

        logMeal(activity);

        assertEquals(timestampAt(2026, Calendar.MAY, 31, 12, 30), service.loggedTimestamp);
    }

    @Test
    public void logMeal_keepsMealWhenCarbsAreRefused() {
        CapturingMealLogService service = new CapturingMealLogService(mock(MealRepository.class));
        service.refuse = true;
        TestCarbLookupActivity activity = activityWithMealAt(service, timestampAt(2026, Calendar.MAY, 31, 12, 0));

        logMeal(activity);

        assertEquals(1, service.logCalls);
        assertEquals(1, items(activity).getChildCount());
    }

    /** One tap is enough unless something looks wrong. */
    private void logMeal(TestCarbLookupActivity activity) {
        ShadowAlertDialog.reset();
        activity.findViewById(R.id.logMealButton).performClick();
        assertNull(ShadowAlertDialog.getLatestAlertDialog());
        shadowOf(Looper.getMainLooper()).idle();
    }

    private TestCarbLookupActivity activityWithMealAt(MealLogService service, long now) {
        TestCarbLookupActivity.currentTimeOverride = now;
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);
        TestCarbLookupActivity.mealLogServiceOverride = service;
        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class)
                .create()
                .start()
                .resume()
                .get();
        activity.onActivityResult(1002, Activity.RESULT_OK, toastResult());
        return activity;
    }

    private Intent toastResult() {
        Intent productResult = new Intent();
        ProductDetailContract.putProductResult(productResult,
                "Toast", "Bakery", "12345", 45.0, 41.1, 18.5);
        return productResult;
    }

    @Test
    public void itemSearchButton_startsFoodSearchPicker() {
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);

        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class)
                .create()
                .start()
                .resume()
                .get();

        activity.findViewById(R.id.itemSearchButton).performClick();

        IntentForResult started = shadowOf(activity).getNextStartedActivityForResult();
        assertNotNull(started);
        assertEquals(FoodSearchActivity.class.getName(), started.intent.getComponent().getClassName());
        assertEquals(CarbLookupActivity.REQUEST_ITEM_SEARCH, started.requestCode);
    }

    @Test
    public void openingCarbLookup_keepsTheKeyboardAwayAndNotesFolded() {
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);
        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class).setup().get();
        shadowOf(Looper.getMainLooper()).idle();
        assertFalse(activity.getCurrentFocus() instanceof EditText);
        assertEquals("New meal", ((EditText) activity.findViewById(R.id.mealTitleEditText)).getHint().toString());
        assertFalse(activity.findViewById(R.id.logMealButton).isEnabled());

        assertEquals(View.GONE, activity.findViewById(R.id.mealNotesEditText).getVisibility());
        activity.findViewById(R.id.addNoteButton).performClick();
        assertEquals(View.VISIBLE, activity.findViewById(R.id.mealNotesEditText).getVisibility());
        assertEquals(View.GONE, activity.findViewById(R.id.addNoteButton).getVisibility());
    }

    @Test
    public void logButton_saysWhatItWillLogAndWhen() {
        TestCarbLookupActivity activity = openWithMeal(new CapturingMealLogService(mock(MealRepository.class)));
        assertEquals("Log 18.5 g carbs at 14:07", text(activity, R.id.logMealButton));
        activity.onActivityResult(CarbLookupActivity.REQUEST_INSULIN_DOSE, Activity.RESULT_OK, doseResult(6));
        activity.setMealTime(3, timestampAt(2026, Calendar.MAY, 30, 23, 50));
        assertEquals("Log 18.5 g carbs + 6 U " + InsulinManager.getProfile(0).getName() + " at 23:50 yesterday",
                text(activity, R.id.logMealButton));
        assertEquals("Dinner 23:50 yesterday", text(activity, R.id.mealTimeButton));
    }

    @Test
    public void mealAndTimeAreChosenInOneBox() {
        TestCarbLookupActivity.currentTimeOverride = null; // the box steps from the real time
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);
        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class).setup().get();
        activity.findViewById(R.id.mealTimeButton).performClick();
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        dialog.findViewById(R.id.mealDinner).performClick();
        dialog.findViewById(R.id.timeStepperBackHour).performClick();
        long expected = System.currentTimeMillis() - 60 * 60_000L;
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(text(activity, R.id.mealTimeButton).startsWith("Dinner "));
        assertTrue(text(activity, R.id.mealTimeButton).contains(ClockTime.format(expected))
                || text(activity, R.id.mealTimeButton).contains(ClockTime.format(expected - 60_000L)));
    }

    private static android.view.ViewGroup items(Activity activity) {
        return activity.findViewById(R.id.currentMealItems);
    }

    private static String itemName(Activity activity, int position) {
        return ((TextView) items(activity).getChildAt(position).findViewById(R.id.mealComponentNameTextView))
                .getText().toString();
    }

    private static String text(Activity activity, int view) {
        return ((TextView) activity.findViewById(view)).getText().toString();
    }

    /** Taps a choice in More. */
    private static void more(Activity activity, int label) {
        activity.findViewById(R.id.moreButton).performClick();
        ListView choices = ShadowAlertDialog.getLatestAlertDialog().getListView();
        for (int i = 0; i < choices.getAdapter().getCount(); i++) {
            if (choices.getAdapter().getItem(i).equals(activity.getString(label))) {
                shadowOf(choices).performItemClick(i);
                shadowOf(Looper.getMainLooper()).idle();
                return;
            }
        }
        throw new AssertionError("not in More");
    }

    @Test
    public void itemSearchResult_launchesProductDetailForBarcode() {
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);
        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class)
                .create()
                .start()
                .resume()
                .get();

        Intent data = new Intent();
        data.putExtra(FoodSearchActivity.EXTRA_BARCODE, "5000169105306");
        activity.onActivityResult(CarbLookupActivity.REQUEST_ITEM_SEARCH, Activity.RESULT_OK, data);

        IntentForResult started = shadowOf(activity).getNextStartedActivityForResult();
        assertNotNull(started);
        assertEquals(ProductDetailActivity.class.getName(), started.intent.getComponent().getClassName());
        assertEquals("5000169105306", started.intent.getStringExtra(ProductDetailActivity.EXTRA_BARCODE));
    }

    @Test
    public void commonFoodsPicker_hasGroupedRowsBackButtonAndStartsProductDetail() {
        TestCarbLookupActivity.sourceOverride = FoodDbSource.US;
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);
        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class)
                .create()
                .start()
                .resume()
                .get();

        more(activity, R.string.carblookup_common_foods);
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        assertEquals("Common foods - Open Food Facts US", shadowOf(dialog).getTitle().toString());
        View categoryRow = dialog.getListView().getAdapter().getView(0, null, dialog.getListView());
        assertNotNull(categoryRow.getBackground());
        assertEquals("Starches, grains & breads",
                ((TextView) categoryRow.findViewById(R.id.standardFoodCategoryNameTextView)).getText().toString());
        assertEquals("20 items",
                ((TextView) categoryRow.findViewById(R.id.standardFoodCategoryCountTextView)).getText().toString());

        dialog.getListView().performItemClick(categoryRow, 0, 0L);
        dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        assertEquals("Starches, grains & breads", shadowOf(dialog).getTitle().toString());
        View foodRow = dialog.getListView().getAdapter().getView(0, null, dialog.getListView());
        assertNotNull(foodRow.getBackground());
        assertEquals("Rice, white, cooked",
                ((TextView) foodRow.findViewById(R.id.standardFoodNameTextView)).getText().toString());
        assertEquals("Back", dialog.getButton(AlertDialog.BUTTON_NEUTRAL).getText().toString());

        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
        dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertEquals("Common foods - Open Food Facts US", shadowOf(dialog).getTitle().toString());

        dialog.getListView().performItemClick(categoryRow, 0, 0L);
        dialog = ShadowAlertDialog.getLatestAlertDialog();
        foodRow = dialog.getListView().getAdapter().getView(0, null, dialog.getListView());
        dialog.getListView().performItemClick(foodRow, 0, 0L);

        IntentForResult started = shadowOf(activity).getNextStartedActivityForResult();
        assertNotNull(started);
        assertEquals(ProductDetailActivity.class.getName(), started.intent.getComponent().getClassName());
        assertEquals("Rice, white, cooked", started.intent.getStringExtra(ProductDetailActivity.EXTRA_PRODUCT_NAME));
        assertTrue(started.intent.getBooleanExtra(ProductDetailActivity.EXTRA_STANDARD_CARB_ITEM, false));
    }

    @Test
    public void commonFoodsPicker_displaysLiquidPortionsInMilliliters() {
        TestCarbLookupActivity.sourceOverride = FoodDbSource.US;
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);
        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class)
                .create()
                .start()
                .resume()
                .get();

        more(activity, R.string.carblookup_common_foods);
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        int dairyPosition = findCategoryPosition(dialog, StandardCarbCategory.DAIRY);
        View dairyRow = dialog.getListView().getAdapter().getView(dairyPosition, null, dialog.getListView());
        dialog.getListView().performItemClick(dairyRow, dairyPosition, dairyPosition);

        dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        assertEquals("Dairy & alternatives", shadowOf(dialog).getTitle().toString());
        int milkPosition = findFoodPosition(dialog, "2% milk");
        View milkRow = dialog.getListView().getAdapter().getView(milkPosition, null, dialog.getListView());

        assertEquals("2% milk",
                ((TextView) milkRow.findViewById(R.id.standardFoodNameTextView)).getText().toString());
        assertEquals("4.8g carbs per 100ml",
                ((TextView) milkRow.findViewById(R.id.standardFoodCarbsTextView)).getText().toString());
        assertEquals("Small 100ml",
                ((TextView) milkRow.findViewById(R.id.standardFoodSmallTextView)).getText().toString());
        assertEquals("Medium 200ml",
                ((TextView) milkRow.findViewById(R.id.standardFoodMediumTextView)).getText().toString());
        assertEquals("Large 300ml",
                ((TextView) milkRow.findViewById(R.id.standardFoodLargeTextView)).getText().toString());

        dialog.getListView().performItemClick(milkRow, milkPosition, milkPosition);

        IntentForResult started = shadowOf(activity).getNextStartedActivityForResult();
        assertNotNull(started);
        assertEquals("2% milk", started.intent.getStringExtra(ProductDetailActivity.EXTRA_PRODUCT_NAME));
        assertEquals("ml", started.intent.getStringExtra(ProductDetailActivity.EXTRA_PORTION_UNIT));
        assertEquals(200.0, started.intent.getDoubleExtra(ProductDetailActivity.EXTRA_PORTION_GRAMS, 0.0), 0.01);
    }

    @Test
    public void mealHistoryReuseResult_addsSavedMealItemsToCurrentMeal() {
        MealRepository mealRepository = mock(MealRepository.class);
        RecipeRepository recipeRepository = mock(RecipeRepository.class);
        when(mealRepository.getMealById(99L)).thenReturn(buildMeal(99L));
        TestCarbLookupActivity.mealRepositoryOverride = mealRepository;
        TestCarbLookupActivity.recipeRepositoryOverride = recipeRepository;

        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class)
                .create()
                .start()
                .resume()
                .get();

        activity.handleMealHistoryReuseResult(99L);

        TextView carbsTotal = activity.findViewById(R.id.carbsResultTextView);
        assertEquals(1, items(activity).getChildCount());
        assertEquals("18.5 g carbs", carbsTotal.getText().toString());
    }

    @Test
    public void favoriteResult_addsFavoriteItemToCurrentMeal() {
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);
        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class)
                .create()
                .start()
                .resume()
                .get();

        Intent favoriteResult = new Intent();
        favoriteResult.putExtra(FavoriteItemsActivity.EXTRA_FAVORITE_ID, 7L);
        favoriteResult.putExtra(FavoriteItemsActivity.EXTRA_PRODUCT_NAME, "Toast");
        favoriteResult.putExtra(FavoriteItemsActivity.EXTRA_BRAND, "Bakery");
        favoriteResult.putExtra(FavoriteItemsActivity.EXTRA_BARCODE, "12345");
        favoriteResult.putExtra(FavoriteItemsActivity.EXTRA_CARBS_PER_100G, 45.0);
        favoriteResult.putExtra(FavoriteItemsActivity.EXTRA_PORTION_GRAMS, 40.0);

        activity.handleFavoriteResult(favoriteResult);

        TextView carbsTotal = activity.findViewById(R.id.carbsResultTextView);
        assertEquals(1, items(activity).getChildCount());
        assertEquals("Toast", itemName(activity, 0));
        Bundle state = new Bundle();
        activity.onSaveInstanceState(state);
        assertTrue(state.toString().contains("\"favoriteId\":7"));
        assertEquals("18 g carbs", carbsTotal.getText().toString());
    }

    @Test
    public void addTemplateButton_passesCurrentMealItemsToRecipeEditor() {
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);
        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class)
                .create()
                .start()
                .resume()
                .get();

        Intent productResult = new Intent();
        ProductDetailContract.putProductResult(productResult,
                "Toast", "Bakery", "12345", 45.0, 41.1, 18.5);
        activity.onActivityResult(1002, Activity.RESULT_OK, productResult);

        more(activity, R.string.carblookup_add_template);

        Intent started = shadowOf(activity).getNextStartedActivity();
        assertNotNull(started);
        assertEquals(RecipeEditActivity.class.getName(), started.getComponent().getClassName());
        java.util.List<com.eveningoutpost.dexdrip.carblookup.model.RecipeItem> seedItems =
            RecipeEditActivity.seedItemsFromIntent(started);
        assertEquals(1, seedItems.size());
        assertEquals("Toast", seedItems.get(0).productName);
        assertEquals("Bakery", seedItems.get(0).brand);
        assertEquals("12345", seedItems.get(0).barcode);
        assertEquals(45.0, seedItems.get(0).carbsPer100g, 0.01);
        assertEquals(41.1, seedItems.get(0).itemWeightGrams, 0.01);
        assertEquals(18.5, seedItems.get(0).itemCarbsGrams, 0.01);
    }

    @Test
    public void mealTime_defaultsToSnackBetweenMealWindows() {
        TestCarbLookupActivity.hourOverride = 15;
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);

        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class)
                .create()
                .start()
                .resume()
                .get();

        assertTrue(text(activity, R.id.mealTimeButton).startsWith("Snack "));
    }

    @Test
    public void mealClockTime_defaultsToCurrentTime() {
        TestCarbLookupActivity.currentTimeOverride = timestampAt(2026, Calendar.MAY, 31, 14, 7);
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);

        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class)
                .create()
                .start()
                .resume()
                .get();

        assertEquals("Lunch 14:07", text(activity, R.id.mealTimeButton));
    }

    @Test
    public void logMeal_usesEditedClockTimeForSavedTimestamp() {
        CapturingMealLogService mealLogService = new CapturingMealLogService(mock(MealRepository.class));
        TestCarbLookupActivity.currentTimeOverride = timestampAt(2026, Calendar.MAY, 31, 14, 7);
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);
        TestCarbLookupActivity.mealLogServiceOverride = mealLogService;
        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class)
                .create()
                .start()
                .resume()
                .get();

        Intent productResult = new Intent();
        ProductDetailContract.putProductResult(productResult,
                "Toast", "Bakery", "12345", 45.0, 41.1, 18.5);
        activity.onActivityResult(1002, Activity.RESULT_OK, productResult);
        activity.setMealTime(1, timestampAt(2026, Calendar.MAY, 31, 9, 15));

        logMeal(activity);
        activity.findViewById(R.id.logMealButton).performClick(); // a second tap

        assertEquals(1, mealLogService.logCalls);
        assertEquals(timestampAt(2026, Calendar.MAY, 31, 9, 15), mealLogService.loggedTimestamp);
        assertTrue(mealLogService.loggedMealName.endsWith("09:15"));
        assertEquals("breakfast", mealLogService.loggedMealTime);

        // logging a meal closes carb lookup and goes back to the chart
        assertTrue(activity.isFinishing());
        Intent next = shadowOf(activity).getNextStartedActivity();
        assertNotNull(next);
        assertEquals(com.eveningoutpost.dexdrip.Home.class.getName(), next.getComponent().getClassName());
        assertTrue((next.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TOP) != 0);
    }

    @Test
    public void mealTitle_hintIsTheAutomaticOneAndOnlyATypedOneIsLogged() {
        CapturingMealLogService service = new CapturingMealLogService(mock(MealRepository.class));
        TestCarbLookupActivity activity = activityWithMealAt(service, timestampAt(2026, Calendar.MAY, 31, 12, 0));
        EditText title = activity.findViewById(R.id.mealTitleEditText);
        assertEquals("Toast", title.getHint().toString());
        assertEquals("", title.getText().toString());
        logMeal(activity);
        assertEquals("", service.loggedTitle);

        activity = activityWithMealAt(service, timestampAt(2026, Calendar.MAY, 31, 12, 0));
        ((EditText) activity.findViewById(R.id.mealTitleEditText)).setText(" Late lunch ");
        logMeal(activity);
        assertEquals("Late lunch", service.loggedTitle);
        assertTrue(service.loggedMealName.endsWith("12:00"));
    }

    @Test
    public void typedMealTitle_isKeptWhenFoodIsAddedAndOnRotationAndGoesWhenCleared() {
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);
        ActivityController<TestCarbLookupActivity> first = Robolectric.buildActivity(TestCarbLookupActivity.class).setup();
        ((EditText) first.get().findViewById(R.id.mealTitleEditText)).setText("Late lunch");
        first.get().onActivityResult(1002, Activity.RESULT_OK, toastResult());
        Bundle state = new Bundle();
        first.saveInstanceState(state);

        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class).setup(state).get();
        EditText title = activity.findViewById(R.id.mealTitleEditText);
        assertEquals("Late lunch", title.getText().toString());
        assertEquals("Toast", title.getHint().toString());

        more(activity, R.string.carblookup_clear_meal);
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("", title.getText().toString());
    }

    private static Intent doseResult(double units) {
        return new Intent()
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_INSULINS,
                        new String[]{InsulinManager.getProfile(0).getName()})
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_UNITS, new double[]{units});
    }

    private TestCarbLookupActivity openWithMeal(CapturingMealLogService service) {
        InsulinManager.getDefaultInstance();
        Pref.setBoolean("multiple_insulin_types", true);
        TestCarbLookupActivity.currentTimeOverride = timestampAt(2026, Calendar.MAY, 31, 14, 7);
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);
        TestCarbLookupActivity.mealLogServiceOverride = service;
        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class)
                .create().start().resume().get();
        Intent productResult = new Intent();
        ProductDetailContract.putProductResult(productResult, "Toast", "Bakery", "12345", 45.0, 41.1, 18.5);
        activity.onActivityResult(1002, Activity.RESULT_OK, productResult);
        return activity;
    }

    private static String doseButtonText(Activity activity) {
        return ((Button) activity.findViewById(R.id.insulinDoseButton)).getText().toString();
    }

    @Test
    public void insulinButton_opensDosePopupInHandBackMode() {
        TestCarbLookupActivity activity = openWithMeal(new CapturingMealLogService(mock(MealRepository.class)));
        activity.findViewById(R.id.insulinDoseButton).performClick();

        IntentForResult started = shadowOf(activity).getNextStartedActivityForResult();
        assertEquals(PhoneKeypadInputActivity.class.getName(), started.intent.getComponent().getClassName());
        assertEquals(CarbLookupActivity.REQUEST_INSULIN_DOSE, started.requestCode);
        assertTrue(started.intent.getBooleanExtra(PhoneKeypadInputActivity.EXTRA_DOSE_ONLY, false));
    }

    @Test
    public void insulinDose_isLoggedOnlyWithTheMeal() {
        CapturingMealLogService service = new CapturingMealLogService(mock(MealRepository.class));
        TestCarbLookupActivity activity = openWithMeal(service);
        activity.onActivityResult(CarbLookupActivity.REQUEST_INSULIN_DOSE, Activity.RESULT_OK, doseResult(6));
        assertTrue(doseButtonText(activity).startsWith("6 U "));
        assertEquals(0, service.doseCalls);

        logMeal(activity);

        assertEquals(1, service.logCalls);
        assertEquals(1, service.doseCalls);
        assertEquals(6.0, service.doseUnits, 0.001);
        assertEquals(service.loggedTimestamp, service.doseMealTimestamp);
    }

    @Test
    public void insulinDose_removedOrCleared_isNotLogged() {
        CapturingMealLogService service = new CapturingMealLogService(mock(MealRepository.class));
        TestCarbLookupActivity activity = openWithMeal(service);
        activity.onActivityResult(CarbLookupActivity.REQUEST_INSULIN_DOSE, Activity.RESULT_OK, doseResult(6));
        activity.findViewById(R.id.insulinDoseButton).performClick();
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(activity.getString(R.string.carblookup_add_insulin), doseButtonText(activity));

        activity.onActivityResult(CarbLookupActivity.REQUEST_INSULIN_DOSE, Activity.RESULT_OK, doseResult(6));
        more(activity, R.string.carblookup_clear_meal);
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(activity.getString(R.string.carblookup_add_insulin), doseButtonText(activity));
        assertEquals(0, service.doseCalls);
    }

    @Test
    public void insulinDose_blocksMealTimeTooFarAhead() {
        CapturingMealLogService service = new CapturingMealLogService(mock(MealRepository.class));
        TestCarbLookupActivity activity = openWithMeal(service);
        activity.onActivityResult(CarbLookupActivity.REQUEST_INSULIN_DOSE, Activity.RESULT_OK, doseResult(6));
        activity.setMealTime(2, timestampAt(2026, Calendar.MAY, 31, 18, 0));
        AlertDialog before = ShadowAlertDialog.getLatestAlertDialog();
        activity.findViewById(R.id.logMealButton).performClick();

        assertTrue(before == ShadowAlertDialog.getLatestAlertDialog()); // no confirm offered
        assertEquals(0, service.logCalls);
        assertEquals(0, service.doseCalls);
        assertTrue(doseButtonText(activity).startsWith("6 U ")); // still waiting
    }

    private MealSummary buildMeal(long mealId) {
        MealSummary meal = new MealSummary();
        meal.id = mealId;
        meal.name = "Reusable Meal";
        meal.savedAt = 1000L;
        meal.totalCarbs = 18.5;
        meal.itemCount = 1;

        MealItem item = new MealItem();
        item.productName = "Toast";
        item.carbsPer100g = 45.0;
        item.portionGrams = 41.1;
        item.carbsForPortion = 18.5;
        meal.items.add(item);
        return meal;
    }

    @Test
    public void similarMealLine_showsForAMealLikeAnEarlierOneAndHidesWhenCleared() {
        MealHistoryFixture.reset();
        long now = com.eveningoutpost.dexdrip.models.JoH.tsl();
        long lastTime = now - 2 * MealHistoryFixture.DAY;
        MealRepository repository = mock(MealRepository.class);
        MealSummary earlier = MealHistoryFixture.meal("lunch", lastTime, MealHistoryFixture.item("Soup", 20));
        when(repository.getMealsWithItemsSince(org.mockito.ArgumentMatchers.anyLong()))
                .thenReturn(java.util.Collections.singletonList(earlier));
        when(repository.getMealById(7L)).thenReturn(earlier);
        MealHistoryFixture.dose(lastTime, 4, MealHistoryFixture.RAPID);
        MealHistoryFixture.readingsAfter(lastTime);
        TestCarbLookupActivity.mealRepositoryOverride = repository;
        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class).setup().get();
        TextView line = activity.findViewById(R.id.similarMealTextView);
        assertEquals(View.GONE, line.getVisibility());

        activity.handleMealHistoryReuseResult(7L);

        assertEquals(View.VISIBLE, line.getVisibility());
        assertTrue(line.getText().toString().contains("20 g, 4 U"));
        assertFalse(line.isClickable());
    }

    @Test
    public void usualFoods_addTheirItemsInOneTapAndTakeThemOffAgain() {
        MealRepository repository = mock(MealRepository.class);
        MealSummary soup = MealHistoryFixture.meal("lunch", 2_000L, MealHistoryFixture.item("Soup", 20));
        soup.id = 7L;
        MealSummary earlierSoup = MealHistoryFixture.meal("lunch", 1_000L, MealHistoryFixture.item("Soup", 15));
        when(repository.getMealsWithItemsSince(org.mockito.ArgumentMatchers.anyLong()))
                .thenReturn(java.util.Arrays.asList(soup, earlierSoup));
        when(repository.getMealById(7L)).thenReturn(soup);
        TestCarbLookupActivity.mealRepositoryOverride = repository;
        TestCarbLookupActivity activity = Robolectric.buildActivity(TestCarbLookupActivity.class).setup().get();
        shadowOf(Looper.getMainLooper()).idle();
        android.view.ViewGroup row = (android.view.ViewGroup) ((android.view.ViewGroup) activity.findViewById(R.id.usualFoodsGrid)).getChildAt(0);
        assertEquals("Usual at lunch", text(activity, R.id.usualFoodsHeading));
        assertEquals(View.VISIBLE, activity.findViewById(R.id.usualFoodsView).getVisibility());
        assertFalse(row.getChildAt(0).isSelected());
        Button button = (Button) row.getChildAt(0);
        assertEquals("Soup\n20 g carbs", button.getText().toString());

        button.performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, items(activity).getChildCount());
        assertEquals("Add insulin", doseButtonText(activity));
        row = (android.view.ViewGroup) ((android.view.ViewGroup) activity.findViewById(R.id.usualFoodsGrid)).getChildAt(0);
        assertTrue(row.getChildAt(0).isSelected());
        row.getChildAt(0).performClick();
        assertEquals(0, items(activity).getChildCount());

        activity.setMealTime(1, System.currentTimeMillis());
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(View.GONE, activity.findViewById(R.id.usualFoodsView).getVisibility()); // none for breakfast
    }

    @Test
    public void openedAgain_keepsAMealBeingBuiltButStartsAnEmptyOneForNow() {
        TestCarbLookupActivity.mealRepositoryOverride = mock(MealRepository.class);
        TestCarbLookupActivity.recipeRepositoryOverride = mock(RecipeRepository.class);
        TestCarbLookupActivity.currentTimeOverride = timestampAt(2026, Calendar.MAY, 31, 12, 0);
        ActivityController<TestCarbLookupActivity> controller =
                Robolectric.buildActivity(TestCarbLookupActivity.class).setup();
        assertEquals("Lunch 12:00", text(controller.get(), R.id.mealTimeButton));

        TestCarbLookupActivity.hourOverride = 18;
        TestCarbLookupActivity.currentTimeOverride = timestampAt(2026, Calendar.MAY, 31, 18, 5);
        controller.newIntent(new Intent());
        assertEquals("Dinner 18:05", text(controller.get(), R.id.mealTimeButton));

        controller.get().onActivityResult(1002, Activity.RESULT_OK, toastResult());
        TestCarbLookupActivity.hourOverride = 22;
        controller.newIntent(new Intent());
        assertEquals("Dinner 18:05", text(controller.get(), R.id.mealTimeButton));
        assertEquals(1, items(controller.get()).getChildCount());
    }

    private int findCategoryPosition(AlertDialog dialog, StandardCarbCategory category) {
        for (int i = 0; i < dialog.getListView().getAdapter().getCount(); i++) {
            if (category == dialog.getListView().getAdapter().getItem(i)) {
                return i;
            }
        }
        throw new AssertionError("Missing category: " + category);
    }

    private int findFoodPosition(AlertDialog dialog, String foodName) {
        for (int i = 0; i < dialog.getListView().getAdapter().getCount(); i++) {
            Object item = dialog.getListView().getAdapter().getItem(i);
            if (item instanceof StandardCarbItem && foodName.equals(((StandardCarbItem) item).name)) {
                return i;
            }
        }
        throw new AssertionError("Missing food: " + foodName);
    }

    private long timestampAt(int year, int month, int day, int hour, int minute) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(year, month, day, hour, minute, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    private static class CapturingMealLogService extends MealLogService {
        boolean refuse;
        int logCalls;
        long loggedTimestamp;
        String loggedMealName;
        String loggedTitle;
        String loggedMealTime;
        int doseCalls;
        double doseUnits;
        long doseMealTimestamp;

        @Override
        String logDose(MealDose dose, long mealTimestamp) {
            doseCalls++;
            doseUnits = dose.totalUnits();
            doseMealTimestamp = mealTimestamp;
            return "dose-uuid";
        }

        CapturingMealLogService(MealRepository mealRepository) {
            super(mealRepository);
        }

        @Override
        MealSummary logMeal(String mealName, String title, double totalCarbs, List<MealItem> items, String notes,
                String mealTime, long timestamp) {
            logCalls++;
            loggedTitle = title;
            loggedTimestamp = timestamp;
            loggedMealName = mealName;
            loggedMealTime = mealTime;
            if (refuse) {
                return null;
            }
            return buildMeal(mealName, totalCarbs, timestamp, items, notes, mealTime);
        }
    }

    public static class TestCarbLookupActivity extends CarbLookupActivity {
        static MealRepository mealRepositoryOverride;
        static RecipeRepository recipeRepositoryOverride;
        static MealLogService mealLogServiceOverride;
        static FoodDbSource sourceOverride;
        static int hourOverride;
        static Long currentTimeOverride;

        void handleMealHistoryReuseResult(long mealId) {
            Intent data = new Intent();
            data.putExtra(MealDetailActivity.EXTRA_REUSE_MEAL_ID, mealId);
            onActivityResult(1005, Activity.RESULT_OK, data);
        }

        void handleFavoriteResult(Intent data) {
            onActivityResult(1004, Activity.RESULT_OK, data);
        }

        @Override
        protected MealRepository createMealRepository() {
            return mealRepositoryOverride != null ? mealRepositoryOverride : super.createMealRepository();
        }

        @Override
        protected RecipeRepository createRecipeRepository() {
            return recipeRepositoryOverride != null ? recipeRepositoryOverride : super.createRecipeRepository();
        }

        @Override
        protected MealLogService createMealLogService(MealRepository mealRepository) {
            return mealLogServiceOverride != null ? mealLogServiceOverride : super.createMealLogService(mealRepository);
        }

        @Override
        protected FoodDbSource createFoodDbSource() {
            return sourceOverride != null ? sourceOverride : super.createFoodDbSource();
        }

        @Override
        protected int getCurrentHourOfDay() {
            return hourOverride;
        }

        @Override
        protected long getCurrentTimeMillis() {
            return currentTimeOverride != null ? currentTimeOverride : super.getCurrentTimeMillis();
        }
    }
}

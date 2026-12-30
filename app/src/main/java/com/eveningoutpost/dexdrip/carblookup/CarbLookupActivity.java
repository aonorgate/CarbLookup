package com.eveningoutpost.dexdrip.carblookup;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase;
import com.eveningoutpost.dexdrip.carblookup.db.FavoriteItemRepository;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.db.RecipeRepository;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.carblookup.model.PortionResult;
import com.eveningoutpost.dexdrip.carblookup.utils.CarbLookupCalculator;
import com.eveningoutpost.dexdrip.insulin.reminder.ReminderDoseLogger;
import com.eveningoutpost.dexdrip.models.UserError;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

public class CarbLookupActivity extends AppCompatActivity {

    private static final String EXTRA_EDIT_MEAL_ID = "edit_meal_id";
    private static final String STATE_MEAL_ITEMS = "carblookup_meal_items";
    private static final String STATE_EDITING_INDEX = "carblookup_editing_index";
    private static final String STATE_DOSE_INSULINS = "carblookup_dose_insulins";
    private static final String STATE_DOSE_UNITS = "carblookup_dose_units";
    private static final int REQUEST_PRODUCT_DETAIL = 1002;
    private static final int REQUEST_TEMPLATE_PICK = 1003;
    private static final int REQUEST_FAVORITE_PICK = 1004;
    private static final int REQUEST_MEAL_HISTORY = 1005;
    static final int REQUEST_ITEM_SEARCH = 1006;
    static final int REQUEST_INSULIN_DOSE = 1007;
    private static final String STATE_MEAL_TIME = "meal_time_index";
    private static final String STATE_ESTIMATED = "meal_estimated";
    private static final String STATE_TIMESTAMP = "meal_timestamp";

    private EditText mealTitleEditText;
    private EditText mealNotesEditText;
    private Button mealTimeButton;
    private Button logMealButton;
    private LinearLayout itemsView;
    private int mealTimeIndex; // in MealType.KEYS
    private long mealTimestamp;
    private double totalCarbs = 0.0;
    private boolean estimated;
    private MealRepository mealRepository;
    private RecipeRepository templateRepository;
    private FavoriteItemRepository favoriteRepository;
    private MealLogService mealLogService;
    private MealItemFactory mealItemFactory;
    private final FoodScanner scanner = new FoodScanner(this, R.string.carblookup_scan_food_prompt, true);
    private final CurrentMeal currentMeal = new CurrentMeal();
    private MealItemAdapter mealItemAdapter;
    private Button insulinDoseButton;
    private TextView similarMealTextView;
    private int hintsRequest; // so a slow search never replaces the answer to a newer one
    private MealDose pendingDose; // entered but not logged; only logged together with the meal
    private MealEdit editing; // the logged meal being corrected, or null for a new one

    /** Opens a page of its own, so a meal already being built is left as it was. */
    static Intent editIntent(Context context, long mealId) {
        return new Intent(context, CarbLookupActivity.class)
                .setData(Uri.fromParts("carblookup-edit", String.valueOf(mealId), null)) // so notifications don't share it
                .putExtra(EXTRA_EDIT_MEAL_ID, mealId);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_carb_lookup);

        mealTitleEditText = findViewById(R.id.mealTitleEditText);
        mealNotesEditText = findViewById(R.id.mealNotesEditText);
        mealTimeButton = findViewById(R.id.mealTimeButton);
        logMealButton = findViewById(R.id.logMealButton);
        itemsView = findViewById(R.id.currentMealItems);
        // wraps, and Enter still means done
        mealTitleEditText.setHorizontallyScrolling(false);
        mealTitleEditText.setMaxLines(2);
        mealRepository = createMealRepository();
        templateRepository = createRecipeRepository();
        favoriteRepository = createFavoriteItemRepository();
        mealItemFactory = new MealItemFactory();
        mealLogService = createMealLogService(mealRepository);
        mealItemAdapter = new MealItemAdapter(this, currentMeal.getItems(),
                (item, position) -> editMealItem(position),
                (item, position) -> removeMealItem(position));
        similarMealTextView = findViewById(R.id.similarMealTextView);
        mealTimeIndex = defaultMealTimeIndex();
        resetMealTimeToNow();

        mealTimeButton.setOnClickListener(v -> chooseMealTime());
        findViewById(R.id.scanButton).setOnClickListener(v -> scanner.scan());
        findViewById(R.id.itemSearchButton).setOnClickListener(v -> launchItemSearch());
        findViewById(R.id.favoritesButton).setOnClickListener(v -> pickFavorite());
        findViewById(R.id.commonFoodsButton).setOnClickListener(v -> showCommonFoods());
        findViewById(R.id.savedRecipesButton).setOnClickListener(v -> pickSavedRecipe());
        findViewById(R.id.moreButton).setOnClickListener(v -> showMore());
        findViewById(R.id.addNoteButton).setOnClickListener(v -> {
            showNotes();
            mealNotesEditText.requestFocus();
            ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                    .showSoftInput(mealNotesEditText, InputMethodManager.SHOW_IMPLICIT);
        });
        findViewById(R.id.estimatedButton).setOnClickListener(v -> setEstimated(!estimated));
        logMealButton.setOnClickListener(v -> confirmAndSaveMeal());
        insulinDoseButton = findViewById(R.id.insulinDoseButton);
        insulinDoseButton.setOnClickListener(v -> onInsulinDoseButton());
        setPendingDose(null);
        setEstimated(false);

        long editMealId = getIntent().getLongExtra(EXTRA_EDIT_MEAL_ID, 0L);
        if (editMealId != 0L && !beginEdit(editMealId, savedInstanceState == null)) {
            Toast.makeText(this, R.string.carblookup_meal_not_found, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        restoreCurrentMeal(savedInstanceState);
        updateMealDisplay();
    }

    /** @param show false when what was on the page is about to be restored */
    private boolean beginEdit(long mealId, boolean show) {
        editing = MealEdit.of(mealRepository, mealId);
        if (editing == null) {
            return false;
        }
        findViewById(R.id.editingMealTextView).setVisibility(View.VISIBLE);
        if (show) {
            MealSummary meal = editing.meal;
            mealTitleEditText.setText(MealTitle.typed(this, meal));
            if (meal.notes != null && !meal.notes.trim().isEmpty()) {
                mealNotesEditText.setText(meal.notes);
                showNotes();
            }
            mealTimeIndex = MealType.index(meal.mealTime);
            mealTimestamp = meal.savedAt;
            currentMeal.addAll(mealItemFactory.copyMealItems(meal.items));
            setPendingDose(editing.dose);
            setEstimated(meal.estimated);
        }
        return true;
    }

    /** The less used ways to add food, and the rest. */
    private void showMore() {
        final int[] labels = {R.string.carblookup_type_it_in, R.string.carblookup_add_template,
                R.string.carblookup_view_saved_meals, R.string.carblookup_clear_meal};
        final Runnable[] actions = {this::launchManualEntry, this::launchRecipeEditor,
                this::viewMealHistory, this::confirmClearMeal};
        final String[] names = new String[labels.length];
        for (int i = 0; i < labels.length; i++) names[i] = getString(labels[i]);
        new AlertDialog.Builder(this)
                .setItems(names, (dialog, which) -> actions[which].run())
                .show();
    }

    /** Notes stay folded away until there are some. */
    private void showNotes() {
        findViewById(R.id.addNoteButton).setVisibility(View.GONE);
        mealNotesEditText.setVisibility(View.VISIBLE);
    }

    private void clearNotes() {
        mealNotesEditText.setText("");
        mealNotesEditText.setVisibility(View.GONE);
        findViewById(R.id.addNoteButton).setVisibility(View.VISIBLE);
    }

    /** Which meal it is, and when, in one box. */
    private void chooseMealTime() {
        final View view = getLayoutInflater().inflate(R.layout.carblookup_meal_time, null);
        final TimeStepper stepper = new TimeStepper(this, view.findViewById(R.id.timeStepper), null, () -> { });
        stepper.set(mealTimestamp);
        // the time of an older meal is out of the stepper's reach, but its type can still be changed
        final boolean old = getCurrentTimeMillis() - mealTimestamp > TimeStepper.MAX_BACK_MS;
        view.findViewById(R.id.timeStepper).setVisibility(old ? View.GONE : View.VISIBLE);
        final int[] picked = {mealTimeIndex};
        MealType.bindButtons(view, mealTimeIndex, index -> picked[0] = index);
        new AlertDialog.Builder(this)
                .setTitle(R.string.carblookup_meal_and_time)
                .setView(view)
                .setPositiveButton(R.string.carblookup_done, (dialog, which) ->
                        setMealTime(picked[0], old ? mealTimestamp : stepper.timestamp()))
                .setNegativeButton(R.string.carblookup_cancel, null)
                .show();
    }

    void setMealTime(final int index, final long timestamp) {
        mealTimeIndex = index;
        mealTimestamp = ClockTime.toMinute(timestamp);
        showMealTime();
        refreshHints();
    }

    private String mealTimeName() {
        return getString(MealType.NAMES[mealTimeIndex]);
    }

    private void showMealTime() {
        mealTimeButton.setText(mealTimeIndex == 0 ? mealClock() : mealTimeName() + " " + mealClock());
        showLogButton();
    }

    /** e.g. "17:40", "23:50 yesterday" or "18:30 on 24 Dec". */
    private String mealClock() {
        return TimeStepper.clock(this, mealTimestamp, getCurrentTimeMillis());
    }

    private void showLogButton() {
        logMealButton.setEnabled(!currentMeal.isEmpty());
        if (currentMeal.isEmpty()) {
            logMealButton.setText(R.string.carblookup_add_some_food);
            return;
        }
        String amount = MealLogService.amounts(this, totalCarbs, estimated, pendingDose);
        logMealButton.setText(Look.larger(getString(R.string.carblookup_log_meal_format,
                getString(editing != null ? R.string.carblookup_save : R.string.carblookup_log), amount, mealClock()), amount));
    }

    /** Opened again, from the glucose notification: carry on with a meal, or start one for now. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (editing == null && currentMeal.isEmpty() && pendingDose == null) {
            setMealTime(defaultMealTimeIndex(), getCurrentTimeMillis());
        }
    }

    /** Keeps the meal through rotation, and when Android closes the app behind the scanner. */
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_MEAL_ITEMS, new Gson().toJson(currentMeal.getItems().toArray(new MealItem[0])));
        outState.putInt(STATE_EDITING_INDEX, currentMeal.editingItemIndex());
        outState.putBoolean(STATE_ESTIMATED, estimated);
        outState.putInt(STATE_MEAL_TIME, mealTimeIndex);
        outState.putLong(STATE_TIMESTAMP, mealTimestamp);
        if (pendingDose != null) {
            outState.putStringArray(STATE_DOSE_INSULINS, pendingDose.insulinNames());
            outState.putDoubleArray(STATE_DOSE_UNITS, pendingDose.unitsPerInsulin());
        }
    }

    private void restoreCurrentMeal(Bundle state) {
        if (state != null) {
            setEstimated(state.getBoolean(STATE_ESTIMATED));
            mealTimeIndex = state.getInt(STATE_MEAL_TIME, mealTimeIndex);
            mealTimestamp = state.getLong(STATE_TIMESTAMP, mealTimestamp);
            MealDose dose = MealDose.fromArrays(state.getStringArray(STATE_DOSE_INSULINS),
                    state.getDoubleArray(STATE_DOSE_UNITS));
            if (dose != null) {
                setPendingDose(dose);
            }
        }
        String json = state != null ? state.getString(STATE_MEAL_ITEMS) : null;
        if (json == null) {
            return;
        }
        try {
            currentMeal.restore(Arrays.asList(new Gson().fromJson(json, MealItem[].class)),
                    state.getInt(STATE_EDITING_INDEX, -1));
        } catch (JsonParseException e) {
            UserError.Log.e("CarbLookupActivity", "Could not restore the current meal: " + e);
        }
    }

    /** The typed title and note come back after onCreate. */
    @Override
    protected void onRestoreInstanceState(@NonNull Bundle state) {
        super.onRestoreInstanceState(state);
        if (mealNotesEditText.length() > 0) {
            showNotes();
        }
    }

    private int defaultMealTimeIndex() {
        return MealType.indexForHour(getCurrentHourOfDay());
    }

    protected int getCurrentHourOfDay() {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(getCurrentTimeMillis());
        return calendar.get(Calendar.HOUR_OF_DAY);
    }

    protected MealLogService createMealLogService(MealRepository mealRepository) {
        return new MealLogService(mealRepository);
    }

    protected MealRepository createMealRepository() {
        return new MealRepository(this);
    }

    protected RecipeRepository createRecipeRepository() {
        return new RecipeRepository(CarbLookupDatabase.getInstance(this));
    }

    protected FavoriteItemRepository createFavoriteItemRepository() {
        return new FavoriteItemRepository(this);
    }

    private void launchManualEntry() {
        currentMeal.beginNewItem();
        startActivityForResult(ProductDetailContract.manualEntry(this), REQUEST_PRODUCT_DETAIL);
    }

    private void launchItemSearch() {
        currentMeal.beginNewItem();
        startActivityForResult(new Intent(this, FoodSearchActivity.class), REQUEST_ITEM_SEARCH);
    }

    private void pickSavedRecipe() {
        startActivityForResult(new Intent(this, RecipeListActivity.class), REQUEST_TEMPLATE_PICK);
    }

    private void showCommonFoods() {
        currentMeal.beginNewItem();
        startActivityForResult(new Intent(this, CommonFoodsActivity.class), REQUEST_PRODUCT_DETAIL);
    }

    private void editMealItem(int position) {
        if (!currentMeal.beginEditItem(position)) {
            return;
        }
        startActivityForResult(ProductDetailContract.forMealItem(this, currentMeal.getItem(position)),
                REQUEST_PRODUCT_DETAIL);
    }

    private void removeMealItem(int position) {
        MealItem removedItem = currentMeal.remove(position);
        if (removedItem == null) {
            return;
        }
        updateMealDisplay();
        Toast.makeText(this,
                getString(R.string.carblookup_removed_format, removedItem.productName),
                Toast.LENGTH_SHORT).show();
    }

    private void onInsulinDoseButton() {
        if (pendingDose == null) {
            if (editing != null && editing.otherUnits > 0) {
                confirmAnotherDose();
            } else {
                openDosePopup();
            }
            return;
        }
        MealLogging.askAboutDose(this, pendingDose, getString(editing != null
                        ? R.string.carblookup_dose_changes_on_save : R.string.carblookup_dose_not_logged_yet),
                this::openDosePopup, () -> setPendingDose(null));
    }

    /** So that a dose logged on its own isn't logged again with the corrected meal. */
    private void confirmAnotherDose() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.carblookup_dose_already_logged_title)
                .setMessage(getString(R.string.carblookup_dose_already_logged,
                        ReminderDoseLogger.formatUnits(editing.otherUnits)))
                .setPositiveButton(R.string.carblookup_add_insulin, (dialog, which) -> openDosePopup())
                .setNegativeButton(R.string.carblookup_cancel, null)
                .show();
    }

    private void openDosePopup() {
        startActivityForResult(MealDose.popupIntent(this, pendingDose), REQUEST_INSULIN_DOSE);
    }

    private void setPendingDose(MealDose dose) {
        pendingDose = dose;
        insulinDoseButton.setText(dose == null ? getString(R.string.carblookup_add_insulin) : dose.describe());
        Look.outline(insulinDoseButton, dose != null, R.color.look_insulin);
        showLogButton();
    }

    private void setEstimated(boolean on) {
        estimated = on;
        Estimated.show(findViewById(R.id.estimatedButton), on);
        showLogButton();
    }

    private void confirmAndSaveMeal() {
        if (currentMeal.isEmpty()) {
            Toast.makeText(this, R.string.carblookup_no_items_added, Toast.LENGTH_SHORT).show();
            return;
        }
        if (timeTooFarAhead()) {
            return;
        }
        final boolean yesterday = editing == null && mealTimestamp < getCurrentTimeMillis() && !isToday(mealTimestamp);
        MealLogging.confirm(this, totalCarbs, estimated, pendingDose,
                yesterday ? ClockTime.format(mealTimestamp) : null, this::saveMeal);
    }

    private void saveMeal() {
        if (currentMeal.isEmpty()) {
            return;
        }
        if (timeTooFarAhead()) {
            return;
        }
        if (editing != null && !editing.isStillLogged()) {
            // logging it now would leave the same meal and dose in twice
            Toast.makeText(this, R.string.carblookup_edit_meal_gone, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        String mealName = MealTitle.clockName(this, selectedMealTimeKey(), mealTimestamp);
        String notes = mealNotesEditText.getText().toString().trim();
        MealSummary logged = mealLogService.logMeal(mealName, typedTitle(), totalCarbs, estimated, currentMeal.getItems(),
                notes.isEmpty() ? null : notes, selectedMealTimeKey(), mealTimestamp);
        if (logged == null) {
            // keep the meal on screen so it can be corrected and logged again
            MealLogging.sayNotLogged(this);
            return;
        }

        MealDose dose = pendingDose;
        setPendingDose(null);
        setEstimated(false);
        String saved = MealLogging.finish(this, mealLogService, editing, logged, totalCarbs, dose, mealTimestamp,
                getString(editing != null ? R.string.carblookup_meal_changed_format : R.string.carblookup_meal_saved_format,
                        MealTitle.of(this, logged)));
        // Increment use count for any favourites used in this meal.
        for (MealItem item : currentMeal.getItems()) {
            if (item.favoriteId > 0) {
                favoriteRepository.incrementUseCount(item.favoriteId);
            }
        }

        currentMeal.clear();
        mealTitleEditText.setText("");
        clearNotes();
        resetMealTimeToNow();
        updateMealDisplay();
        Toast.makeText(this, saved, Toast.LENGTH_LONG).show();
        if (editing != null) {
            finish(); // back to where it was opened from
        } else {
            CarbLookupNavigation.returnToChart(this);
        }
    }

    private String typedTitle() {
        return MealTitle.oneLine(mealTitleEditText.getText().toString());
    }

    private String selectedMealTimeKey() {
        return MealType.KEYS[mealTimeIndex];
    }

    /** True, with a message, when xDrip would refuse the meal or its dose. */
    private boolean timeTooFarAhead() {
        if (mealTimestamp - getCurrentTimeMillis() <= ClockTime.MAX_FUTURE_MS) {
            return MealLogging.doseTooFarAhead(this, pendingDose, mealTimestamp, getCurrentTimeMillis());
        }
        Toast.makeText(this, R.string.toast_treatment_more_than_one_hour_in_the_future, Toast.LENGTH_LONG).show();
        return true;
    }

    private boolean isToday(long timestamp) {
        return ClockTime.isSameDay(timestamp, getCurrentTimeMillis());
    }

    private void resetMealTimeToNow() {
        mealTimestamp = ClockTime.toMinute(getCurrentTimeMillis());
    }

    protected long getCurrentTimeMillis() {
        return System.currentTimeMillis();
    }

    private void launchRecipeEditor() {
        startActivity(RecipeEditActivity.newRecipeWithItems(this,
                mealItemFactory.toRecipeItems(currentMeal.getItems()), selectedMealTimeKey()));
    }

    private void pickFavorite() {
        Intent intent = new Intent(this, FavoriteItemsActivity.class);
        intent.putExtra(FavoriteItemsActivity.EXTRA_PICK_MODE, true);
        startActivityForResult(intent, REQUEST_FAVORITE_PICK);
    }

    private void confirmClearMeal() {
        if (currentMeal.isEmpty() && pendingDose == null && typedTitle().isEmpty()
                && mealNotesEditText.getText().toString().trim().isEmpty()) {
            Toast.makeText(this, R.string.carblookup_no_items_added, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.carblookup_clear_meal_title)
                .setMessage(R.string.carblookup_clear_meal_message)
                .setPositiveButton(R.string.carblookup_clear, (dialog, which) -> clearCurrentMeal())
                .setNegativeButton(R.string.carblookup_cancel, null)
                .show();
    }

    private void clearCurrentMeal() {
        currentMeal.clear();
        setPendingDose(null);
        setEstimated(false);
        mealTitleEditText.setText("");
        clearNotes();
        resetMealTimeToNow();
        updateMealDisplay();
        Toast.makeText(this, R.string.carblookup_meal_cleared, Toast.LENGTH_SHORT).show();
    }

    private void viewMealHistory() {
        startActivityForResult(new Intent(this, MealHistoryActivity.class), REQUEST_MEAL_HISTORY);
    }

    private void updateMealDisplay() {
        totalCarbs = currentMeal.totalCarbs();
        itemsView.removeAllViews();
        for (int i = 0; i < currentMeal.getItems().size(); i++) {
            itemsView.addView(mealItemAdapter.getView(i, null, itemsView));
        }
        findViewById(R.id.emptyCurrentMealTextView).setVisibility(currentMeal.isEmpty() ? View.VISIBLE : View.GONE);
        showMealTime();
        String automaticTitle = MealTitle.fromFoods(this, currentMeal.getItems());
        mealTitleEditText.setHint(automaticTitle != null ? automaticTitle : getString(R.string.carblookup_new_meal));
        refreshHints();
    }

    /** What happened after the last meal like this one. */
    private void refreshHints() {
        final int request = ++hintsRequest;
        final List<MealItem> items = new ArrayList<>(currentMeal.getItems());
        final double carbs = totalCarbs;
        final String mealTime = selectedMealTimeKey();
        final long now = getCurrentTimeMillis();
        if (items.isEmpty() || editing != null) { // a logged meal would only be compared with itself
            showSimilarMeal(null);
            return;
        }
        Background.run(() -> {
            final SimilarMeal similar = SimilarMeal.find(mealRepository, items, carbs, mealTime, now);
            final String text = similar != null ? similar.describe(this, now) : null;
            runOnUiThread(() -> {
                if (request == hintsRequest) {
                    showSimilarMeal(text);
                }
            });
        });
    }

    private void showSimilarMeal(String text) {
        similarMealTextView.setText(text);
        similarMealTextView.setVisibility(text != null ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (scanner.onActivityResult(requestCode, resultCode, data, barcode -> {
            currentMeal.beginNewItem();
            startActivityForResult(ProductDetailContract.forBarcode(this, barcode), REQUEST_PRODUCT_DETAIL);
        })) {
            return;
        }

        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQUEST_PRODUCT_DETAIL && resultCode == RESULT_OK && data != null) {
            MealItem item = mealItemFactory.fromProductResult(data);
            if (currentMeal.addOrUpdate(item)) {
                Toast.makeText(this, R.string.carblookup_item_updated, Toast.LENGTH_SHORT).show();
            }
            updateMealDisplay();
        } else if (requestCode == REQUEST_TEMPLATE_PICK && resultCode == RESULT_OK && data != null) {
            long recipeId = data.getLongExtra(RecipeListActivity.EXTRA_RECIPE_ID, 0L);
            double portions = data.getDoubleExtra(RecipeDetailActivity.EXTRA_PORTIONS, 1.0);
            addTemplateToCurrentMeal(recipeId, portions);
        } else if (requestCode == REQUEST_FAVORITE_PICK && resultCode == RESULT_OK && data != null) {
            addFavoriteToCurrentMeal(data);
        } else if (requestCode == REQUEST_MEAL_HISTORY && resultCode == RESULT_OK && data != null) {
            long reuseMealId = data.getLongExtra(MealDetailActivity.EXTRA_REUSE_MEAL_ID, 0L);
            if (reuseMealId != 0L) {
                reuseMealItems(reuseMealId);
            }
        } else if (requestCode == REQUEST_INSULIN_DOSE && resultCode == RESULT_OK) {
            MealDose dose = MealDose.fromResult(data);
            if (dose != null) {
                setPendingDose(dose);
            }
        } else if (requestCode == REQUEST_ITEM_SEARCH && resultCode == RESULT_OK && data != null) {
            String barcode = data.getStringExtra(FoodSearchActivity.EXTRA_BARCODE);
            if (barcode != null && !barcode.trim().isEmpty()) {
                startActivityForResult(ProductDetailContract.forBarcode(this, barcode), REQUEST_PRODUCT_DETAIL);
            }
        }
    }

    private void addTemplateToCurrentMeal(long recipeId, double portions) {
        if (recipeId == 0L) {
            Toast.makeText(this, R.string.carblookup_invalid_recipe, Toast.LENGTH_SHORT).show();
            return;
        }
        if (portions <= 0.0) {
            Toast.makeText(this, R.string.carblookup_invalid_portions, Toast.LENGTH_SHORT).show();
            return;
        }
        PortionResult result = templateRepository.getCarbsBreakdownForPortions(recipeId, portions);
        if (result == null || !result.isRecipeFound()) {
            Toast.makeText(this, R.string.carblookup_recipe_not_found, Toast.LENGTH_SHORT).show();
            return;
        }
        int before = currentMeal.getItems().size();
        if (result.getItems() != null) {
            for (com.eveningoutpost.dexdrip.carblookup.model.PortionItemResult itemResult : result.getItems()) {
                currentMeal.add(mealItemFactory.fromPortionItemResult(itemResult));
            }
        }
        if (currentMeal.getItems().size() > before) {
            templateRepository.incrementUseCount(recipeId);
            updateMealDisplay();
            Toast.makeText(this, getString(R.string.carblookup_template_added_format, result.getRecipeName()), Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.carblookup_add_ingredient, Toast.LENGTH_SHORT).show();
        }
    }

    private void addFavoriteToCurrentMeal(Intent data) {
        String name = data.getStringExtra(FavoriteItemsActivity.EXTRA_PRODUCT_NAME);
        String brand = data.getStringExtra(FavoriteItemsActivity.EXTRA_BRAND);
        String barcode = data.getStringExtra(FavoriteItemsActivity.EXTRA_BARCODE);
        double carbsPer100g = data.getDoubleExtra(FavoriteItemsActivity.EXTRA_CARBS_PER_100G, 0.0);
        double portionGrams = data.getDoubleExtra(FavoriteItemsActivity.EXTRA_PORTION_GRAMS, 0.0);

        if (portionGrams <= 0) {
            currentMeal.beginNewItem();
            long favoriteId = data.getLongExtra(FavoriteItemsActivity.EXTRA_FAVORITE_ID, 0L);
            startActivityForResult(ProductDetailContract.forFavoriteWithoutPortion(this, name, brand,
                barcode, carbsPer100g, favoriteId), REQUEST_PRODUCT_DETAIL);
            return;
        }

        MealItem item = new MealItem();
        item.productName = name;
        item.brand = brand;
        item.barcode = barcode;
        item.carbsPer100g = carbsPer100g;
        item.portionGrams = portionGrams;
        item.portionSizeGrams = portionGrams;
        item.carbsForPortion = CarbLookupCalculator.calculateCarbs(carbsPer100g, portionGrams);
        item.favoriteId = data.getLongExtra(FavoriteItemsActivity.EXTRA_FAVORITE_ID, 0L);
        currentMeal.add(item);
        updateMealDisplay();
    }

    private void reuseMealItems(long mealId) {
        MealSummary meal = mealRepository.getMealById(mealId);
        if (meal == null || meal.items == null || meal.items.isEmpty()) {
            Toast.makeText(this, R.string.carblookup_no_item_details, Toast.LENGTH_SHORT).show();
            return;
        }
        String title = MealTitle.typed(this, meal);
        if (title != null && currentMeal.isEmpty() && typedTitle().isEmpty()) {
            mealTitleEditText.setText(title);
        }
        currentMeal.addAll(mealItemFactory.copyMealItems(meal.items));
        updateMealDisplay();
        Toast.makeText(this, getString(R.string.carblookup_template_added_format, MealTitle.of(this, meal)), Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
            @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        scanner.onPermissionResult(requestCode, grantResults);
    }
}

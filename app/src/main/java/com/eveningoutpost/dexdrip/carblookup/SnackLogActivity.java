package com.eveningoutpost.dexdrip.carblookup;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.TextUtils;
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
import com.eveningoutpost.dexdrip.carblookup.api.FoodDbSource;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbItem;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbRepository;
import com.eveningoutpost.dexdrip.carblookup.utils.CarbLookupCalculator;
import com.eveningoutpost.dexdrip.carblookup.utils.DecimalInput;
import com.google.gson.Gson;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Logs a snack over whatever app is open: usual snacks in one tap, or just grams of carbs, with
 * insulin if wanted. Nothing is saved until Log is tapped.
 */
public class SnackLogActivity extends AppCompatActivity {

    private static final String SNACK = "snack";
    private static final String STATE_CHOSEN = "snack_chosen";
    private static final String STATE_INSULINS = "snack_insulins";
    private static final String STATE_UNITS = "snack_units";
    private static final int REQUEST_DOSE = 1;
    private static final int REQUEST_SEARCH = 2;
    private static final int REQUEST_FOOD = 3;
    private static final double INVALID = -1;
    /** In place of a meal, for a food that was searched for or scanned. */
    private static final long ADDED = -1;

    /** A usual snack that has been picked, or one food that was added, with its portions as edited here. */
    private static final class Chosen {
        long mealId;
        List<MealItem> items;
    }

    private final List<Chosen> chosen = new ArrayList<>();
    private final FoodScanner scanner = new FoodScanner(this, R.string.carblookup_scan_food_prompt, true);
    private MealRepository mealRepository;
    private TimeStepper time;
    private List<UsualFood> usual = Collections.emptyList();
    private TextView totalView;
    private LinearLayout choicesView;
    private LinearLayout itemsView;
    private EditText carbsEditText;
    private Button insulinButton;
    private Button logButton;
    private MealDose dose;
    private boolean logged;

    static Intent intent(final Context context) {
        return new Intent(context, SnackLogActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    }

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_snack_log);
        Look.placeWindow(this, 660);
        mealRepository = createMealRepository();
        choicesView = findViewById(R.id.snackChoices);
        itemsView = findViewById(R.id.snackItems);
        carbsEditText = findViewById(R.id.snackCarbsEditText);
        insulinButton = findViewById(R.id.snackInsulinButton);
        logButton = findViewById(R.id.snackLogButton);
        totalView = findViewById(R.id.snackTotal);
        makeRoomForKeyboard();
        findViewById(R.id.snackSearchButton).setOnClickListener(v ->
                startActivityForResult(new Intent(this, FoodSearchActivity.class)
                        .putExtra(FoodSearchActivity.EXTRA_WITH_COMMON_FOODS, true), REQUEST_SEARCH));
        findViewById(R.id.snackScanButton).setOnClickListener(v -> scanner.scan());
        findViewById(R.id.snackOtherButton).setOnClickListener(v -> {
            showOtherAmount();
            carbsEditText.requestFocus();
            ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                    .showSoftInput(carbsEditText, InputMethodManager.SHOW_IMPLICIT);
        });
        findViewById(R.id.snackCancelButton).setOnClickListener(v -> finishAndRemoveTask());
        insulinButton.setOnClickListener(v -> onInsulinButton());
        logButton.setOnClickListener(v -> confirmAndLog());
        onTextChanged(carbsEditText, this::showTotal);

        if (savedInstanceState != null) {
            final Chosen[] saved = new Gson().fromJson(savedInstanceState.getString(STATE_CHOSEN), Chosen[].class);
            if (saved != null) chosen.addAll(Arrays.asList(saved));
            dose = MealDose.fromArrays(savedInstanceState.getStringArray(STATE_INSULINS),
                    savedInstanceState.getDoubleArray(STATE_UNITS));
        }
        time = new TimeStepper(this, savedInstanceState, this::showTotal);
        showItems();
        showDose();
        AlreadyLogged.show(this, findViewById(R.id.alreadyLoggedTextView), 0);
        loadUsualSnacks();
    }

    /** The time buttons give way to the amount being typed while the keyboard is open. */
    private void makeRoomForKeyboard() {
        final View times = findViewById(R.id.timeStepper);
        final int keyboard = Math.round(100 * getResources().getDisplayMetrics().density); // at least
        final View window = findViewById(android.R.id.content);
        window.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            final int visibility = bottom - top < getWindow().getAttributes().height - keyboard ? View.GONE : View.VISIBLE;
            if (times.getVisibility() == visibility) return;
            times.post(() -> {
                times.setVisibility(visibility);
                final View typing = getCurrentFocus();
                if (typing != null) typing.post(() -> typing.requestRectangleOnScreen(
                        new Rect(0, 0, typing.getWidth(), typing.getHeight())));
            });
        });
    }

    private void showOtherAmount() {
        findViewById(R.id.snackOtherButton).setVisibility(View.GONE);
        carbsEditText.setVisibility(View.VISIBLE);
    }

    /** Typed carbs come back after onCreate. */
    @Override
    protected void onRestoreInstanceState(@NonNull final Bundle state) {
        super.onRestoreInstanceState(state);
        if (carbsEditText.length() > 0) showOtherAmount();
    }

    protected MealRepository createMealRepository() {
        return new MealRepository(this);
    }

    @Override
    protected void onSaveInstanceState(@NonNull final Bundle outState) {
        super.onSaveInstanceState(outState);
        time.save(outState);
        outState.putString(STATE_CHOSEN, new Gson().toJson(chosen.toArray(new Chosen[0])));
        if (dose != null) {
            outState.putStringArray(STATE_INSULINS, dose.insulinNames());
            outState.putDoubleArray(STATE_UNITS, dose.unitsPerInsulin());
        }
    }

    private void loadUsualSnacks() {
        final long now = System.currentTimeMillis();
        Background.run(() -> {
            final List<UsualFood> found = UsualFood.find(mealRepository, SNACK, now);
            runOnUiThread(() -> {
                usual = found;
                showChoices();
            });
        });
    }

    private void showChoices() {
        UsualFoodGrid.show(this, choicesView, usual, food -> find(food.lastMeal.id) != null, this::toggle);
    }

    private Chosen find(final long mealId) {
        for (final Chosen choice : chosen) {
            if (choice.mealId == mealId) return choice;
        }
        return null;
    }

    /** Adds the snack, or takes it off again. */
    private void toggle(final UsualFood food) {
        final Chosen existing = find(food.lastMeal.id);
        if (existing != null) {
            chosen.remove(existing);
        } else {
            final Chosen choice = new Chosen();
            choice.mealId = food.lastMeal.id;
            choice.items = new MealItemFactory().copyMealItems(food.lastMeal.items);
            chosen.add(choice);
        }
        showChoices();
        showItems();
    }

    private void showItems() {
        itemsView.removeAllViews();
        for (final Chosen choice : chosen) {
            for (final MealItem item : choice.items) addItemRow(choice, item);
        }
        showTotal();
    }

    /** Usual snacks are taken off by tapping them again, foods added here with their own button. */
    private void addItemRow(final Chosen choice, final MealItem item) {
        final boolean countable = item.carbsPer100g > 0 && item.portionGrams > 0 && item.portionSizeGrams > 0;
        final View row = getLayoutInflater().inflate(
                countable ? R.layout.carblookup_snack_item_portions : R.layout.carblookup_snack_item, itemsView, false);
        final View remove = row.findViewById(R.id.snackItemRemove);
        remove.setVisibility(choice.mealId == ADDED ? View.VISIBLE : View.GONE);
        remove.setContentDescription(getString(R.string.carblookup_remove_food_format, item.productName));
        remove.setOnClickListener(v -> {
            chosen.remove(choice);
            showItems();
        });
        // a food without a portion only has its carbs to change
        final boolean byPortion = item.carbsPer100g > 0 && item.portionGrams > 0;
        ((TextView) row.findViewById(R.id.snackItemName)).setText(item.productName);
        ((TextView) row.findViewById(R.id.snackItemUnit)).setText(
                byPortion ? R.string.carblookup_grams : R.string.carblookup_grams_of_carbs);
        final EditText amount = row.findViewById(R.id.snackItemAmount);
        amount.setSaveEnabled(false); // the rows share an id; their values are saved with the items
        if (item.carbsForPortion != INVALID) {
            amount.setText(PortionCount.text(byPortion ? item.portionGrams : item.carbsForPortion));
        }
        if (countable) {
            row.findViewById(R.id.portionNumberEditText).setSaveEnabled(false);
            new PortionCount(row.findViewById(R.id.portionCountRow), amount).showSize(item.portionSizeGrams);
        }
        onTextChanged(amount, () -> {
            final String text = amount.getText().toString();
            if (byPortion) {
                final double grams = FavoriteQuickLog.parseGrams(text);
                if (grams > 0) item.portionGrams = grams;
                item.carbsForPortion = grams > 0
                        ? CarbLookupCalculator.calculateCarbs(item.carbsPer100g, grams) : INVALID;
            } else {
                item.carbsForPortion = parseCarbs(text, INVALID);
            }
            if (item.giEstimate > 0 && item.carbsForPortion >= 0) {
                item.glEstimate = item.giEstimate * item.carbsForPortion / 100.0;
            }
            showTotal();
        });
        itemsView.addView(row);
    }

    /** Grams of carbs; {@link #INVALID} when it isn't a number that makes sense. */
    private static double parseCarbs(final String text, final double whenEmpty) {
        if (text.trim().isEmpty()) return whenEmpty;
        try {
            final double carbs = DecimalInput.parse(text);
            return carbs >= 0 ? carbs : INVALID;
        } catch (NumberFormatException e) {
            return INVALID;
        }
    }

    private double typedCarbs() {
        return parseCarbs(carbsEditText.getText().toString(), 0);
    }

    /** What to save. Carbs typed on their own are saved without any food. */
    private List<MealItem> items() {
        final List<MealItem> items = new ArrayList<>();
        for (final Chosen choice : chosen) items.addAll(choice.items);
        if (!items.isEmpty() && typedCarbs() > 0) {
            final MealItem other = new MealItem();
            other.productName = getString(R.string.carblookup_other_carbs);
            other.carbsForPortion = typedCarbs();
            items.add(other);
        }
        return items;
    }

    /** {@link #INVALID} while there is nothing to log or something can't be read. */
    private double totalCarbs() {
        final double typed = typedCarbs();
        final List<MealItem> items = items();
        if (typed == INVALID || (items.isEmpty() && typed == 0)) return INVALID;
        for (final MealItem item : items) {
            if (item.carbsForPortion == INVALID) return INVALID;
        }
        return items.isEmpty() ? Math.round(typed * 10.0) / 10.0 : CarbLookupCalculator.totalMealCarbs(items);
    }

    private void showTotal() {
        final double total = totalCarbs();
        totalView.setText(Look.amount(getString(R.string.carblookup_quick_log_carbs_format,
                FavoriteQuickLog.number(total == INVALID ? 0 : total))));
        logButton.setEnabled(total != INVALID);
        logButton.setText(total == INVALID ? getString(R.string.carblookup_choose_a_snack)
                : getString(R.string.carblookup_log_format, MealLogService.describe(this, total, dose)));
        // a stray tap must not lose what was entered
        setFinishOnTouchOutside(chosen.isEmpty() && carbsEditText.length() == 0 && dose == null);
    }

    private void onInsulinButton() {
        if (dose == null) {
            openDosePopup();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(dose.describe())
                .setPositiveButton(R.string.carblookup_dose_change, (dialog, which) -> openDosePopup())
                .setNegativeButton(R.string.carblookup_dose_remove, (dialog, which) -> {
                    dose = null;
                    showDose();
                })
                .setNeutralButton(R.string.carblookup_cancel, null)
                .show();
    }

    private void openDosePopup() {
        startActivityForResult(MealDose.popupIntent(this, dose), REQUEST_DOSE);
    }

    @Override
    protected void onActivityResult(final int requestCode, final int resultCode, final Intent data) {
        if (scanner.onActivityResult(requestCode, resultCode, data, this::openFood)) return;
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_SEARCH && resultCode == RESULT_OK && data != null) {
            openCommonFood(data.getStringExtra(FoodSearchActivity.EXTRA_COMMON_FOOD));
            openFood(data.getStringExtra(FoodSearchActivity.EXTRA_BARCODE));
        } else if (requestCode == REQUEST_FOOD && resultCode == RESULT_OK && data != null) {
            addFood(new MealItemFactory().fromProductResult(data));
        }
        final MealDose entered = requestCode == REQUEST_DOSE && resultCode == RESULT_OK ? MealDose.fromResult(data) : null;
        if (entered != null) {
            dose = entered;
            showDose();
        }
    }

    private void openFood(final String barcode) {
        if (barcode == null || barcode.trim().isEmpty()) return;
        openProductPage(ProductDetailContract.forBarcode(this, barcode));
    }

    private void openCommonFood(final String name) {
        if (name == null) return;
        for (final StandardCarbItem food : StandardCarbRepository.forSource(FoodDbSource.current())) {
            if (food.name.equals(name)) {
                openProductPage(ProductDetailContract.forStandardCarbItem(this, food));
                return;
            }
        }
    }

    private void openProductPage(final Intent page) {
        startActivityForResult(page.putExtra(ProductDetailActivity.EXTRA_FOR_SNACK, true), REQUEST_FOOD);
    }

    /** Only joins the list: nothing is logged until Log is tapped. */
    private void addFood(final MealItem item) {
        final Chosen choice = new Chosen();
        choice.mealId = ADDED;
        choice.items = new ArrayList<>(Collections.singletonList(item));
        chosen.add(choice);
        showItems();
        final View row = itemsView.getChildAt(itemsView.getChildCount() - 1);
        row.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(final View v, final int left, final int top, final int right, final int bottom,
                                       final int oldLeft, final int oldTop, final int oldRight, final int oldBottom) {
                row.removeOnLayoutChangeListener(this);
                row.post(() -> row.requestRectangleOnScreen(new Rect(0, 0, row.getWidth(), row.getHeight())));
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(final int requestCode, @NonNull final String[] permissions,
                                           @NonNull final int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        scanner.onPermissionResult(requestCode, grantResults);
    }

    private void showDose() {
        insulinButton.setText(dose == null ? getString(R.string.carblookup_add_insulin) : dose.describe());
        Look.outline(insulinButton, dose != null, R.color.look_insulin);
        showTotal();
    }

    private void confirmAndLog() {
        final double total = totalCarbs();
        if (total == INVALID) return;
        if (MealLogService.isTooLarge(total)) {
            Toast.makeText(this, getString(R.string.carblookup_meal_too_large, MealLogService.MAX_MEAL_CARBS_G),
                    Toast.LENGTH_LONG).show();
            return;
        }
        final List<String> questions = new ArrayList<>();
        if (time.isYesterday()) {
            questions.add(getString(R.string.carblookup_confirm_log_yesterday, ClockTime.format(time.timestamp())));
        }
        if (MealLogService.isLarge(total)) {
            questions.add(getString(R.string.carblookup_confirm_large_meal, MealLogService.LARGE_MEAL_CARBS_G));
        }
        if (questions.isEmpty()) {
            log(total);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.carblookup_log_question_format, MealLogService.describe(this, total, dose)))
                .setMessage(TextUtils.join("\n\n", questions))
                .setPositiveButton(R.string.carblookup_log, (dialog, which) -> log(total))
                .setNegativeButton(R.string.carblookup_cancel, null)
                .show();
    }

    private void log(final double total) {
        if (logged) return;
        final long timestamp = time.timestamp();
        if (dose != null && timestamp + MealLogService.DOSE_OFFSET_MS
                > System.currentTimeMillis() + ClockTime.MAX_FUTURE_MS) {
            Toast.makeText(this, R.string.carblookup_dose_time_ahead, Toast.LENGTH_LONG).show();
            return;
        }
        logged = true; // a second tap must not log it twice
        final MealLogService service = new MealLogService(mealRepository);
        final MealSummary meal = service.logMeal(MealTitle.clockName(this, SNACK, timestamp), total, items(), null,
                SNACK, timestamp);
        if (meal == null) {
            logged = false;
            Toast.makeText(this, R.string.carblookup_meal_not_logged, Toast.LENGTH_LONG).show();
            return;
        }
        String done = getString(R.string.carblookup_quick_log_done_format, MealTitle.of(this, meal), FavoriteQuickLog.number(total));
        String doseUuid = null;
        if (dose != null) {
            doseUuid = service.logDose(dose, timestamp);
            done = doseUuid != null ? done + " + " + dose.describe()
                    : getString(R.string.carblookup_dose_log_failed, dose.describe());
        }
        UndoLogged.offer(meal, doseUuid, MealLogService.describe(this, total, doseUuid != null ? dose : null), timestamp);
        Toast.makeText(getApplicationContext(), done, Toast.LENGTH_LONG).show();
        finishAndRemoveTask(); // back to the app that was open
    }

    private static void onTextChanged(final EditText view, final Runnable action) {
        view.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(final CharSequence s, final int start, final int count, final int after) {
            }

            @Override
            public void onTextChanged(final CharSequence s, final int start, final int before, final int count) {
            }

            @Override
            public void afterTextChanged(final Editable s) {
                action.run();
            }
        });
    }
}

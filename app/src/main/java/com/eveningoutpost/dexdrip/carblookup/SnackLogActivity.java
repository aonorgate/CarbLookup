package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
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
 * Logs a snack over whatever app is open: picked from the ones logged before, searched for, scanned,
 * or just grams of carbs, with insulin if wanted. Nothing is saved until Log is tapped.
 */
public class SnackLogActivity extends AppCompatActivity {

    private static final String SNACK = MealType.SNACK;
    private static final String STATE_CHOSEN = "snack_chosen";
    private static final String STATE_INSULINS = "snack_insulins";
    private static final String STATE_UNITS = "snack_units";
    private static final String STATE_ESTIMATED = "snack_estimated";
    private static final String STATE_OTHER = "snack_other_shown";
    private static final int REQUEST_DOSE = 1;
    private static final int REQUEST_SEARCH = 2;
    private static final int REQUEST_FOOD = 3;
    private static final double INVALID = -1;
    /** In place of a meal, for a food that was searched for or scanned. */
    private static final long ADDED = -1;

    /** An earlier snack that has been picked, or one food that was added, with its portions as edited here. */
    private static final class Chosen {
        long mealId;
        List<MealItem> items;
    }

    private final List<Chosen> chosen = new ArrayList<>();
    private final FoodScanner scanner = new FoodScanner(this, R.string.carblookup_scan_food_prompt, true);
    private MealRepository mealRepository;
    private TimeButton time;
    private List<EarlierSnack> earlier = Collections.emptyList();
    private LinearLayout addedView;
    private LinearLayout earlierView;
    private View otherCard;
    private EditText carbsEditText;
    private Button insulinButton;
    private Button logButton;
    private MealDose dose;
    private boolean estimated;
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
        addedView = findViewById(R.id.snackAdded);
        earlierView = findViewById(R.id.snackEarlier);
        otherCard = findViewById(R.id.snackOtherCard);
        carbsEditText = findViewById(R.id.snackCarbsEditText);
        insulinButton = findViewById(R.id.snackInsulinButton);
        logButton = findViewById(R.id.snackLogButton);
        findViewById(R.id.snackSearchButton).setOnClickListener(v ->
                startActivityForResult(new Intent(this, FoodSearchActivity.class)
                        .putExtra(FoodSearchActivity.EXTRA_WITH_COMMON_FOODS, true), REQUEST_SEARCH));
        findViewById(R.id.snackScanButton).setOnClickListener(v -> scanner.scan());
        findViewById(R.id.snackOtherButton).setOnClickListener(v -> {
            otherCard.setVisibility(View.VISIBLE);
            carbsEditText.requestFocus();
            carbsEditText.post(() -> scrollTo(otherCard));
            ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                    .showSoftInput(carbsEditText, InputMethodManager.SHOW_IMPLICIT);
        });
        findViewById(R.id.snackOtherRemove).setOnClickListener(v -> {
            carbsEditText.setText("");
            otherCard.setVisibility(View.GONE);
        });
        findViewById(R.id.estimatedButton).setOnClickListener(v -> setEstimated(!estimated));
        insulinButton.setOnClickListener(v -> onInsulinButton());
        logButton.setOnClickListener(v -> confirmAndLog());
        TextChange.listen(carbsEditText, this::showTotal);

        if (savedInstanceState != null) {
            final Chosen[] saved = new Gson().fromJson(savedInstanceState.getString(STATE_CHOSEN), Chosen[].class);
            if (saved != null) chosen.addAll(Arrays.asList(saved));
            dose = MealDose.fromArrays(savedInstanceState.getStringArray(STATE_INSULINS),
                    savedInstanceState.getDoubleArray(STATE_UNITS));
            estimated = savedInstanceState.getBoolean(STATE_ESTIMATED);
            if (savedInstanceState.getBoolean(STATE_OTHER)) otherCard.setVisibility(View.VISIBLE);
        }
        time = TimeButton.inHeader(this, R.string.carblookup_filter_snack, this::finishAndRemoveTask,
                savedInstanceState, () -> { });
        setEstimated(estimated);
        showSnacks();
        showDose();
        AlreadyLogged.show(this, findViewById(R.id.alreadyLoggedTextView), 0);
        loadEarlierSnacks();
    }

    protected MealRepository createMealRepository() {
        return new MealRepository(this);
    }

    @Override
    protected void onSaveInstanceState(@NonNull final Bundle outState) {
        super.onSaveInstanceState(outState);
        time.save(outState);
        outState.putBoolean(STATE_ESTIMATED, estimated);
        outState.putBoolean(STATE_OTHER, otherCard.getVisibility() == View.VISIBLE);
        outState.putString(STATE_CHOSEN, new Gson().toJson(chosen.toArray(new Chosen[0])));
        if (dose != null) {
            outState.putStringArray(STATE_INSULINS, dose.insulinNames());
            outState.putDoubleArray(STATE_UNITS, dose.unitsPerInsulin());
        }
    }

    private void loadEarlierSnacks() {
        final long now = System.currentTimeMillis();
        Background.run(() -> {
            final List<EarlierSnack> found = EarlierSnack.find(mealRepository, now);
            runOnUiThread(() -> {
                earlier = found;
                findViewById(R.id.snackNoneYet).setVisibility(found.isEmpty() ? View.VISIBLE : View.GONE);
                showSnacks();
            });
        });
    }

    private void setEstimated(final boolean on) {
        estimated = on;
        Estimated.show(findViewById(R.id.estimatedButton), on);
        showTotal();
    }

    private Chosen find(final long mealId) {
        for (final Chosen choice : chosen) {
            if (choice.mealId == mealId) return choice;
        }
        return null;
    }

    /** Adds the snack, or takes it off again. */
    private void toggle(final EarlierSnack snack) {
        final Chosen existing = find(snack.last.id);
        if (existing != null) {
            chosen.remove(existing);
        } else {
            final Chosen choice = new Chosen();
            choice.mealId = snack.last.id;
            choice.items = new MealItemFactory().copyMealItems(snack.last.items);
            chosen.add(choice);
        }
        showSnacks();
    }

    /** What was added here, then the earlier snacks, with the picked ones open. */
    private void showSnacks() {
        addedView.removeAllViews();
        earlierView.removeAllViews();
        final List<Chosen> added = new ArrayList<>(chosen);
        for (final EarlierSnack snack : earlier) {
            if (earlierView.getChildCount() == 0 || (!snack.often && wasOften(snack))) {
                addHeading(snack.often ? R.string.carblookup_often_now : R.string.carblookup_earlier_snacks);
            }
            final Chosen choice = find(snack.last.id);
            added.remove(choice);
            addCard(earlierView, snack.last.items, choice, v -> toggle(snack));
        }
        for (final Chosen choice : added) addCard(addedView, choice.items, choice, null);
        showTotal();
    }

    private boolean wasOften(final EarlierSnack snack) {
        return earlier.get(earlier.indexOf(snack) - 1).often;
    }

    private void addHeading(@StringRes final int text) {
        final TextView heading = new TextView(this, null, 0, R.style.LookHeading);
        heading.setText(text);
        earlierView.addView(heading);
    }

    /**
     * Earlier snacks are picked and taken off again by tapping them; foods added here have a button for that.
     *
     * @param choice the snack as picked, or null
     * @param onTap  null for a food added here
     */
    private void addCard(final LinearLayout list, final List<MealItem> last, final Chosen choice, final View.OnClickListener onTap) {
        final View card = getLayoutInflater().inflate(R.layout.carblookup_snack_card, list, false);
        Look.outline(card, choice != null, R.color.look_carbs);
        final List<MealItem> items = choice != null ? choice.items : last;
        final List<String> names = new ArrayList<>(), portions = new ArrayList<>();
        for (final MealItem item : items) {
            names.add(item.productName);
            if (item.portionGrams <= 0) continue;
            final String portion = PortionCount.describe(this, item.portionGrams, item.portionSizeGrams);
            portions.add(portion != null ? portion
                    : getString(R.string.carblookup_grams_spaced_format, PortionCount.text(item.portionGrams)));
        }
        final String name = TextUtils.join(" + ", names);
        ((TextView) card.findViewById(R.id.snackCardName)).setText(name);
        // once open, the boxes under it say how much
        Look.showOrHide(card.findViewById(R.id.snackCardPortion), choice != null ? "" : TextUtils.join(" + ", portions));
        showCarbs(card, items);
        if (onTap != null) {
            card.findViewById(R.id.snackCardHeading).setOnClickListener(onTap);
        } else {
            final View remove = card.findViewById(R.id.snackCardRemove);
            remove.setVisibility(View.VISIBLE);
            remove.setContentDescription(getString(R.string.carblookup_remove_food_format, name));
            remove.setOnClickListener(v -> {
                chosen.remove(choice);
                showSnacks();
            });
        }
        if (choice != null) {
            for (final MealItem item : items) addItem(card, items, item);
        }
        list.addView(card);
    }

    private void showCarbs(final View card, final List<MealItem> items) {
        double carbs = 0;
        for (final MealItem item : items) carbs += Math.max(0, item.carbsForPortion);
        ((TextView) card.findViewById(R.id.snackCardCarbs)).setText(
                getString(R.string.carblookup_grams_spaced_format, FavoriteQuickLog.number(carbs)));
    }

    /** How much of one food in a picked snack. */
    private void addItem(final View card, final List<MealItem> items, final MealItem item) {
        final LinearLayout list = card.findViewById(R.id.snackCardItems);
        final View row = getLayoutInflater().inflate(R.layout.carblookup_snack_item, list, false);
        // a food without a portion only has its carbs to change
        final boolean byPortion = item.carbsPer100g > 0 && item.portionGrams > 0;
        Look.showOrHide(row.findViewById(R.id.snackItemName), items.size() > 1 ? item.productName : "");
        ((TextView) row.findViewById(R.id.snackItemUnit)).setText(
                byPortion ? R.string.carblookup_grams : R.string.carblookup_grams_of_carbs);
        final EditText amount = row.findViewById(R.id.snackItemAmount);
        amount.setSaveEnabled(false); // the rows share an id; their values are saved with the items
        amount.setContentDescription(item.productName);
        if (item.carbsForPortion != INVALID) {
            amount.setText(PortionCount.text(byPortion ? item.portionGrams : item.carbsForPortion));
        }
        if (byPortion && item.portionSizeGrams > 0) {
            row.findViewById(R.id.portionNumberEditText).setSaveEnabled(false);
            new PortionCount(row.findViewById(R.id.portionCountRow), amount).showSize(item.portionSizeGrams);
        }
        TextChange.listen(amount, () -> {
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
            showCarbs(card, items);
            showTotal();
        });
        list.addView(row);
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
        logButton.setEnabled(total != INVALID);
        logButton.setText(total == INVALID ? getString(R.string.carblookup_choose_a_snack)
                : getString(R.string.carblookup_log_format, MealLogService.amounts(this, total, estimated, dose)));
        // a stray tap must not lose what was entered
        setFinishOnTouchOutside(chosen.isEmpty() && carbsEditText.length() == 0 && dose == null);
    }

    private void onInsulinButton() {
        if (dose == null) {
            openDosePopup();
            return;
        }
        MealLogging.askAboutDose(this, dose, null, this::openDosePopup, () -> {
            dose = null;
            showDose();
        });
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
        showSnacks();
        final View row = addedView.getChildAt(addedView.getChildCount() - 1);
        row.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(final View v, final int left, final int top, final int right, final int bottom,
                                       final int oldLeft, final int oldTop, final int oldRight, final int oldBottom) {
                row.removeOnLayoutChangeListener(this);
                row.post(() -> scrollTo(row));
            }
        });
    }

    private static void scrollTo(final View view) {
        view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(), view.getHeight()));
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
        MealLogging.confirm(this, total, estimated, dose,
                time.isYesterday() ? ClockTime.format(time.timestamp()) : null, () -> log(total));
    }

    private void log(final double total) {
        if (logged) return;
        final long timestamp = time.timestamp();
        if (MealLogging.doseTooFarAhead(this, dose, timestamp, System.currentTimeMillis())) return;
        logged = true; // a second tap must not log it twice
        final MealLogService service = new MealLogService(mealRepository);
        final MealSummary meal = service.logMeal(MealTitle.clockName(this, SNACK, timestamp), null, total, estimated,
                items(), null, SNACK, timestamp);
        if (meal == null) {
            logged = false;
            MealLogging.sayNotLogged(this);
            return;
        }
        final String done = MealLogging.finish(this, service, null, meal, total, dose, timestamp,
                getString(R.string.carblookup_quick_log_done_format, MealTitle.of(this, meal), meal.carbsText()));
        Toast.makeText(getApplicationContext(), done, Toast.LENGTH_LONG).show();
        finishAndRemoveTask(); // back to the app that was open
    }
}

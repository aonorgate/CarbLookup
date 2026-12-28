package com.eveningoutpost.dexdrip.carblookup;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ListView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.db.FavoriteItemRepository;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.model.FavoriteItem;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.models.JoH;

import java.util.Calendar;
import java.util.Collections;
import java.util.List;

public class FavoriteItemsActivity extends AppCompatActivity {

    public static final String EXTRA_PICK_MODE = "PICK_MODE";
    public static final String EXTRA_PRODUCT_NAME = "PRODUCT_NAME";
    public static final String EXTRA_BRAND = "BRAND";
    public static final String EXTRA_BARCODE = "BARCODE";
    public static final String EXTRA_CARBS_PER_100G = "CARBS_PER_100G";
    public static final String EXTRA_PORTION_GRAMS = "PORTION_GRAMS";
    public static final String EXTRA_FAVORITE_ID = "FAVORITE_ID";

    private FavoriteItemRepository repository;
    private FavoriteItemAdapter adapter;
    private List<FavoriteItem> items;
    private boolean pickMode;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_favorite_items);
        JoH.fixActionBar(this);
        setTitle(R.string.carblookup_title_favorites);

        pickMode = getIntent().getBooleanExtra(EXTRA_PICK_MODE, false);
        repository = createFavoriteItemRepository();

        ListView listView = findViewById(R.id.favoritesListView);
        listView.setEmptyView(findViewById(R.id.emptyTextView));

        items = repository.getAll();
        adapter = new FavoriteItemAdapter(this, items, new FavoriteItemAdapter.FavoriteItemActionListener() {
            @Override
            public void onSelect(FavoriteItem item) {
                onRowTapped(item);
            }

            @Override
            public void onEdit(FavoriteItem item) {
                launchAsProductDetail(item);
            }

            @Override
            public void onDelete(FavoriteItem item) {
                confirmDeleteFavorite(item);
            }

            @Override
            public void onQuickLog(FavoriteItem item) {
                confirmQuickLog(item);
            }
        });
        listView.setAdapter(adapter);

        listView.setOnItemClickListener((parent, view, position, id) -> onRowTapped(items.get(position)));

        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            confirmDeleteFavorite(items.get(position));
            return true;
        });
    }

    protected FavoriteItemRepository createFavoriteItemRepository() {
        return new FavoriteItemRepository(this);
    }

    protected MealLogService createMealLogService() {
        return new MealLogService(new MealRepository(this));
    }

    protected long getCurrentTimeMillis() {
        return System.currentTimeMillis();
    }

    // From the meal page a tap adds the favourite to that meal; opened on its own, a tap logs it
    private void onRowTapped(FavoriteItem item) {
        if (pickMode) {
            returnFavorite(item);
        } else {
            confirmQuickLog(item);
        }
    }

    /** One confirm step: the portion is filled in from the favourite and can be changed. */
    void confirmQuickLog(FavoriteItem item) {
        final int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);
        final EditText grams = new EditText(this);
        grams.setId(R.id.quickLogGrams);
        grams.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        grams.setHint(R.string.carblookup_quick_log_grams_hint);
        grams.setSelectAllOnFocus(true);
        final View count = getLayoutInflater().inflate(R.layout.carblookup_portion_count, box, false);
        count.findViewById(R.id.portionCountLabel).setVisibility(View.GONE); // no room for it here
        box.addView(count);
        new PortionCount(count, grams).setSize(item.defaultPortionGrams);
        final TextView carbs = new TextView(this);
        carbs.setTextSize(18);
        carbs.setTextColor(getColor(R.color.look_carbs));
        carbs.setTypeface(carbs.getTypeface(), android.graphics.Typeface.BOLD);
        box.addView(grams, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(carbs);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.carblookup_quick_log_title, item.productName))
                .setView(box)
                .setPositiveButton(R.string.carblookup_quick_log, (d, w) ->
                        quickLog(item, FavoriteQuickLog.parseGrams(grams.getText().toString())))
                .setNegativeButton(R.string.carblookup_cancel, null)
                .create();
        final Runnable update = () -> {
            final double portion = FavoriteQuickLog.parseGrams(grams.getText().toString());
            String summary = "";
            if (portion > 0) {
                final double portionCarbs = FavoriteQuickLog.toMealItem(item, portion).carbsForPortion;
                summary = getString(R.string.carblookup_quick_log_carbs_format, FavoriteQuickLog.number(portionCarbs));
                if (MealLogService.isLarge(portionCarbs)) {
                    summary += "\n" + getString(R.string.carblookup_confirm_large_meal, MealLogService.LARGE_MEAL_CARBS_G);
                }
            }
            carbs.setText(summary);
            final Button log = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (log != null) log.setEnabled(portion > 0);
        };
        grams.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                update.run();
            }
        });
        dialog.setOnShowListener(d -> update.run());
        dialog.show();
    }

    /** Logs the favourite as a meal of its own, exactly as saving it from the meal page would. */
    void quickLog(FavoriteItem item, double portionGrams) {
        if (portionGrams <= 0) return;
        final long now = getCurrentTimeMillis();
        final Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(now);
        final int meal = FavoriteQuickLog.mealTimeIndexForHour(calendar.get(Calendar.HOUR_OF_DAY));
        final String mealName = MealTitle.clockName(this, FavoriteQuickLog.MEAL_KEYS[meal], now);
        final MealItem mealItem = FavoriteQuickLog.toMealItem(item, portionGrams);
        if (MealLogService.isTooLarge(mealItem.carbsForPortion)) {
            Toast.makeText(this, getString(R.string.carblookup_meal_too_large, MealLogService.MAX_MEAL_CARBS_G),
                    Toast.LENGTH_LONG).show();
            return;
        }
        final MealSummary logged = createMealLogService().logMeal(mealName, mealItem.carbsForPortion,
                Collections.singletonList(mealItem), null, FavoriteQuickLog.MEAL_KEYS[meal], now);
        if (logged == null) {
            Toast.makeText(this, R.string.carblookup_meal_not_logged, Toast.LENGTH_LONG).show();
            return;
        }
        UndoLogged.offer(logged, null, MealLogService.describe(this, mealItem.carbsForPortion, null), now);
        repository.incrementUseCount(item.id);
        Toast.makeText(this, getString(R.string.carblookup_quick_log_done_format, item.productName,
                FavoriteQuickLog.number(mealItem.carbsForPortion)), Toast.LENGTH_SHORT).show();
        if (pickMode) {
            finish(); // back to the meal being built, which is left as it was
        } else {
            CarbLookupNavigation.returnToChart(this);
        }
    }

    private void confirmDeleteFavorite(FavoriteItem item) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.carblookup_delete_favorite_title)
                .setMessage(getString(R.string.carblookup_delete_favorite_message, item.productName))
                .setPositiveButton(R.string.carblookup_context_delete, (d, w) -> {
                    repository.delete(item.id);
                    reloadFavorites();
                    Toast.makeText(this, R.string.carblookup_favorite_deleted, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.carblookup_cancel, null)
                .show();
    }

    private void reloadFavorites() {
        items.clear();
        items.addAll(repository.getAll());
        adapter.notifyDataSetChanged();
    }

    private void returnFavorite(FavoriteItem item) {
        Intent result = new Intent();
        result.putExtra(EXTRA_FAVORITE_ID, item.id);
        result.putExtra(EXTRA_PRODUCT_NAME, item.productName);
        result.putExtra(EXTRA_BRAND, item.brand);
        result.putExtra(EXTRA_BARCODE, item.barcode);
        result.putExtra(EXTRA_CARBS_PER_100G, item.carbsPer100g);
        result.putExtra(EXTRA_PORTION_GRAMS, item.defaultPortionGrams);
        setResult(RESULT_OK, result);
        finish();
    }

    private void launchAsProductDetail(FavoriteItem item) {
        startActivity(ProductDetailContract.forFavorite(this, item));
    }

    @Override
    protected void onResume() {
        super.onResume();
        reloadFavorites();
    }

    private String formatDecimal(double value) {
        if (value == Math.rint(value)) {
            return String.format(java.util.Locale.US, "%.0f", value);
        }
        return String.format(java.util.Locale.US, "%.1f", value);
    }
}

package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.carblookup.utils.DecimalInput;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase;
import com.eveningoutpost.dexdrip.carblookup.db.ProductCacheRepository;
import com.eveningoutpost.dexdrip.carblookup.db.RecipeRepository;
import com.eveningoutpost.dexdrip.carblookup.model.Recipe;
import com.eveningoutpost.dexdrip.carblookup.model.RecipeItem;
import com.eveningoutpost.dexdrip.carblookup.utils.GiLookupTable;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserError;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class RecipeEditActivity extends AppCompatActivity {

    public static final String EXTRA_RECIPE_ID = "RECIPE_ID";
    private static final String EXTRA_SEED_ITEMS = "SEED_ITEMS";
    private static final String STATE_ITEMS = "carblookup_recipe_items";
    private static final String EXTRA_SEED_MEAL_TYPE = "SEED_MEAL_TYPE";
    private static final String STATE_MEAL_TYPE = "carblookup_recipe_meal_type";
    private static final String STATE_EDITING_INDEX = "carblookup_recipe_editing_index";
    private static final int REQUEST_PRODUCT_DETAIL = 1002;
    static final int REQUEST_ITEM_SEARCH = 1003;

    private RecipeRepository repo;
    private Recipe currentRecipe;
    private RecipeEditItemAdapter itemAdapter;
    private List<RecipeItem> items;

    private EditText nameEditText;
    private EditText portionCountEditText;
    private EditText notesEditText;
    private int mealTypeIndex; // in MealType.KEYS
    private TextView totalCarbsTextView;
    private ProductCacheRepository cacheRepo;
    private MealItemFactory mealItemFactory;
    private ImageButton editTitleButton;
    private ImageButton deleteTemplateButton;
    private final FoodScanner scanner = new FoodScanner(this, R.string.carblookup_scan_product_prompt, false);
    private int editingItemIndex = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_recipe_edit);
        JoH.fixActionBar(this);

        repo = createRecipeRepository();
        cacheRepo = createProductCacheRepository();
        mealItemFactory = createMealItemFactory();
        items   = new ArrayList<>();

        nameEditText        = findViewById(R.id.recipeNameEditText);
        portionCountEditText = findViewById(R.id.portionCountEditText);
        notesEditText       = findViewById(R.id.recipeNotesEditText);
        totalCarbsTextView  = findViewById(R.id.totalCarbsTextView);
        ListView itemListView = findViewById(R.id.recipeItemsListView);
        Button addItemButton = findViewById(R.id.addItemButton);
        Button addManualItemButton = findViewById(R.id.addManualItemButton);
        Button itemSearchButton = findViewById(R.id.itemSearchButton);
        Button commonFoodsButton = findViewById(R.id.commonFoodsButton);
        Button saveButton    = findViewById(R.id.saveRecipeButton);
        editTitleButton = findViewById(R.id.editTitleButton);
        deleteTemplateButton = findViewById(R.id.deleteTemplateButton);

        editTitleButton.setOnClickListener(v -> {
            nameEditText.requestFocus();
            nameEditText.setSelection(nameEditText.getText().length());
        });
        deleteTemplateButton.setOnClickListener(v -> confirmDeleteTemplate());

        itemAdapter = new RecipeEditItemAdapter(this, items,
                (item, position) -> {
                    editIngredient(item, position);
                },
                (item, position) -> {
                    items.remove(position);
                    itemAdapter.notifyDataSetChanged();
                    updateTotalCarbs();
                });
        itemListView.setAdapter(itemAdapter);
        itemListView.setEmptyView(findViewById(R.id.emptyItemsTextView));

        TextChange.listen(portionCountEditText, this::updateTotalCarbs);

        addItemButton.setOnClickListener(v -> launchBarcodeScanner());
        addManualItemButton.setOnClickListener(v -> launchManualEntry());
        itemSearchButton.setOnClickListener(v -> launchItemSearch());
        commonFoodsButton.setOnClickListener(v -> showCommonFoods());
        saveButton.setOnClickListener(v -> saveRecipe());

        // Load existing recipe if editing
        long recipeId = getIntent().getLongExtra(EXTRA_RECIPE_ID, 0L);
        if (recipeId != 0) {
            loadRecipe(recipeId);
        } else {
            currentRecipe = new Recipe();
            setTitle(getString(R.string.carblookup_title_new_template));
            portionCountEditText.setText(String.valueOf(1));
            loadSeedItemsFromIntent();
            updateTotalCarbs();
            String seedType = getIntent().getStringExtra(EXTRA_SEED_MEAL_TYPE);
            mealTypeIndex = seedType != null ? MealType.index(seedType) : MealType.indexForTime(getCurrentTimeMillis());
        }
        if (savedInstanceState != null) {
            mealTypeIndex = savedInstanceState.getInt(STATE_MEAL_TYPE, mealTypeIndex);
        }
        MealType.bindButtons(findViewById(R.id.mealTypeButtons), mealTypeIndex, index -> mealTypeIndex = index);
        restoreItems(savedInstanceState);
    }

    /** Keeps the ingredients through rotation, and when Android closes the app behind the scanner. */
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_ITEMS, new Gson().toJson(items.toArray(new RecipeItem[0])));
        outState.putInt(STATE_EDITING_INDEX, editingItemIndex);
        outState.putInt(STATE_MEAL_TYPE, mealTypeIndex);
    }

    private void restoreItems(Bundle state) {
        String json = state != null ? state.getString(STATE_ITEMS) : null;
        if (json == null) {
            return;
        }
        try {
            List<RecipeItem> saved = Arrays.asList(new Gson().fromJson(json, RecipeItem[].class));
            items.clear();
            items.addAll(saved);
            int index = state.getInt(STATE_EDITING_INDEX, -1);
            editingItemIndex = index < items.size() ? index : -1;
        } catch (JsonParseException e) {
            UserError.Log.e("RecipeEditActivity", "Could not restore the ingredients: " + e);
        }
        itemAdapter.notifyDataSetChanged();
        updateTotalCarbs();
    }

    protected long getCurrentTimeMillis() {
        return System.currentTimeMillis();
    }

    static Intent newRecipeWithItems(Context context, List<RecipeItem> seedItems, String mealType) {
        Intent intent = new Intent(context, RecipeEditActivity.class);
        intent.putExtra(EXTRA_SEED_MEAL_TYPE, mealType);
        intent.putExtra(EXTRA_SEED_ITEMS, new Gson().toJson(seedItems.toArray(new RecipeItem[0])));
        return intent;
    }

    static List<RecipeItem> seedItemsFromIntent(Intent intent) {
        List<RecipeItem> seedItems = new ArrayList<>();
        String json = intent.getStringExtra(EXTRA_SEED_ITEMS);
        if (json == null) {
            return seedItems;
        }
        for (RecipeItem item : new Gson().fromJson(json, RecipeItem[].class)) {
            if (item.productName != null && !item.productName.trim().isEmpty() && item.itemWeightGrams > 0.0) {
                seedItems.add(item);
            }
        }
        return seedItems;
    }

    private void loadSeedItemsFromIntent() {
        List<RecipeItem> seedItems = seedItemsFromIntent(getIntent());
        if (seedItems.isEmpty()) {
            return;
        }
        items.clear();
        items.addAll(seedItems);
        itemAdapter.notifyDataSetChanged();
    }

    protected RecipeRepository createRecipeRepository() {
        return new RecipeRepository(CarbLookupDatabase.getInstance(this));
    }

    protected ProductCacheRepository createProductCacheRepository() {
        return new ProductCacheRepository(CarbLookupDatabase.getInstance(this));
    }

    protected MealItemFactory createMealItemFactory() {
        return new MealItemFactory();
    }

    private void loadRecipe(long id) {
        currentRecipe = repo.getRecipeById(id);
        if (currentRecipe == null) {
            Toast.makeText(this, R.string.carblookup_recipe_not_found, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        setTitle(getString(R.string.carblookup_title_edit_template));
        editTitleButton.setVisibility(View.VISIBLE);
        deleteTemplateButton.setVisibility(View.VISIBLE);
        nameEditText.setText(currentRecipe.name);
        portionCountEditText.setText(currentRecipe.portionCount == Math.rint(currentRecipe.portionCount)
                ? String.valueOf((int) currentRecipe.portionCount)
                : String.format(Locale.getDefault(), "%.1f", currentRecipe.portionCount));
        notesEditText.setText(currentRecipe.notes != null ? currentRecipe.notes : "");

        mealTypeIndex = MealType.index(currentRecipe.mealTime);

        items.clear();
        items.addAll(currentRecipe.items);
        itemAdapter.notifyDataSetChanged();
        updateTotalCarbs();
    }

    private void launchBarcodeScanner() {
        editingItemIndex = -1;
        scanner.scan();
    }

    private void launchManualEntry() {
        editingItemIndex = -1;
        startActivityForResult(ProductDetailContract.manualEntry(this), REQUEST_PRODUCT_DETAIL);
    }

    private void launchItemSearch() {
        editingItemIndex = -1;
        startActivityForResult(new Intent(this, FoodSearchActivity.class), REQUEST_ITEM_SEARCH);
    }

    private void showCommonFoods() {
        editingItemIndex = -1;
        startActivityForResult(new Intent(this, CommonFoodsActivity.class), REQUEST_PRODUCT_DETAIL);
    }

    private void editIngredient(RecipeItem item, int position) {
        editingItemIndex = position;
        startActivityForResult(ProductDetailContract.forRecipeItem(this, item), REQUEST_PRODUCT_DETAIL);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (scanner.onActivityResult(requestCode, resultCode, data, barcode -> {
            editingItemIndex = -1;
            startActivityForResult(ProductDetailContract.forBarcode(this, barcode), REQUEST_PRODUCT_DETAIL);
        })) {
            return;
        }

        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQUEST_PRODUCT_DETAIL && resultCode == RESULT_OK && data != null) {
            RecipeItem item = mealItemFactory.toRecipeItem(mealItemFactory.fromProductResult(data));
            if (editingItemIndex >= 0 && editingItemIndex < items.size()) {
                RecipeItem original = items.get(editingItemIndex);
                int cachedGi = cacheRepo.getGiOverride(item.barcode);
                item.giEstimate = cachedGi > 0 ? cachedGi : original.giEstimate;
                items.set(editingItemIndex, item);
                editingItemIndex = -1;
            } else {
                int cachedGi = cacheRepo.getGiOverride(item.barcode);
                item.giEstimate = cachedGi > 0 ? cachedGi : GiLookupTable.lookupGi(item.productName);
                items.add(item);
            }
            itemAdapter.notifyDataSetChanged();
            updateTotalCarbs();
        } else if (requestCode == REQUEST_ITEM_SEARCH && resultCode == RESULT_OK && data != null) {
            String barcode = data.getStringExtra(FoodSearchActivity.EXTRA_BARCODE);
            if (barcode != null && !barcode.trim().isEmpty()) {
                editingItemIndex = -1;
                startActivityForResult(ProductDetailContract.forBarcode(this, barcode), REQUEST_PRODUCT_DETAIL);
            }
        } else if (requestCode == REQUEST_PRODUCT_DETAIL) {
            editingItemIndex = -1;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
            @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        scanner.onPermissionResult(requestCode, grantResults);
    }

    private void updateTotalCarbs() {
        double total = 0;
        double portions;
        try {
            portions = DecimalInput.parse(portionCountEditText.getText());
            if (portions <= 0) portions = 1;
        } catch (NumberFormatException e) {
            portions = 1;
        }
        for (RecipeItem item : items) {
            total += item.itemCarbsGrams;
        }
        double perPortion = Math.round((total / portions) * 10.0) / 10.0;
        totalCarbsTextView.setText(String.format(Locale.getDefault(),
                getString(R.string.carblookup_total_per_portion_format), total, perPortion));
    }

    private void saveRecipe() {
        String name = nameEditText.getText().toString().trim();
        if (name.isEmpty()) {
            nameEditText.setError(getString(R.string.carblookup_recipe_name_required));
            return;
        }
        double portions;
        try {
            portions = DecimalInput.parse(portionCountEditText.getText());
            if (portions <= 0) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            portionCountEditText.setError(getString(R.string.carblookup_invalid_portions));
            return;
        }
        if (items.isEmpty()) {
            Toast.makeText(this, R.string.carblookup_add_ingredient, Toast.LENGTH_SHORT).show();
            return;
        }

        currentRecipe.name         = name;
        currentRecipe.portionCount = portions;
        currentRecipe.mealTime     = MealType.KEYS[mealTypeIndex];
        currentRecipe.notes        = notesEditText.getText().toString().trim();
        currentRecipe.items        = new ArrayList<>(items);

        try {
            if (currentRecipe.id == 0) {
                repo.saveRecipe(currentRecipe);
                Toast.makeText(this, R.string.carblookup_recipe_saved, Toast.LENGTH_SHORT).show();
            } else {
                repo.updateRecipe(currentRecipe);
                Toast.makeText(this, R.string.carblookup_recipe_updated, Toast.LENGTH_SHORT).show();
            }
        } catch (IllegalArgumentException e) {
            // the repository refuses ingredients with no weight or over 100 g of carbs per 100 g
            Toast.makeText(this, getString(R.string.carblookup_recipe_ingredient_invalid, firstBadIngredientName()),
                    Toast.LENGTH_LONG).show();
            return;
        }
        finish();
    }

    private String firstBadIngredientName() {
        for (RecipeItem item : items) {
            if (item.itemWeightGrams <= 0 || item.carbsPer100g < 0 || item.carbsPer100g > 100) {
                return item.productName;
            }
        }
        return "";
    }

    private void confirmDeleteTemplate() {
        if (currentRecipe == null || currentRecipe.id == 0) return;
        RecipeDetailActivity.askToDelete(this, repo, currentRecipe.id, currentRecipe.name, this::finish);
    }
}

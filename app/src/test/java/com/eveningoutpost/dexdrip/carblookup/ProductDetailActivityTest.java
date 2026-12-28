package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.api.FoodDbSource;
import com.eveningoutpost.dexdrip.carblookup.api.OpenFoodFactsClient;
import com.eveningoutpost.dexdrip.carblookup.api.ProductData;
import com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase;
import com.eveningoutpost.dexdrip.carblookup.db.FavoriteItemRepository;
import com.eveningoutpost.dexdrip.carblookup.db.ProductCacheRepository;
import com.eveningoutpost.dexdrip.carblookup.model.FavoriteItem;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbItem;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbRepository;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowToast;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

public class ProductDetailActivityTest extends RobolectricTestWithConfig {

    private final List<CarbLookupDatabase> testDatabases = new ArrayList<>();

    @Before
    public void resetOverrides() {
        TestProductDetailActivity.clientOverride = null;
        TestProductDetailActivity.cacheRepositoryOverride = null;
        TestProductDetailActivity.favoriteItemRepositoryOverride = null;
        TestProductDetailActivity.throwOnCacheRepositoryCreation = false;
        TestProductDetailActivity.sourceOverride = FoodDbSource.WORLD;
    }

    @After
    public void closeTestDatabases() {
        TestProductDetailActivity.clientOverride = null;
        TestProductDetailActivity.cacheRepositoryOverride = null;
        TestProductDetailActivity.favoriteItemRepositoryOverride = null;
        TestProductDetailActivity.throwOnCacheRepositoryCreation = false;
        TestProductDetailActivity.sourceOverride = FoodDbSource.WORLD;
        for (CarbLookupDatabase database : testDatabases) {
            database.close();
        }
        testDatabases.clear();
    }

    @Test
    public void zeroPortion_isRefusedWithoutCrashing() {
        Intent intent = new Intent();
        intent.putExtra(ProductDetailActivity.EXTRA_MANUAL_ENTRY, true);
        TestProductDetailActivity activity = Robolectric.buildActivity(TestProductDetailActivity.class, intent)
                .create()
                .start()
                .resume()
                .get();
        ((EditText) activity.findViewById(R.id.manualProductNameEditText)).setText("Soup");
        ((EditText) activity.findViewById(R.id.manualCarbsPer100gEditText)).setText("8.5");
        ((EditText) activity.findViewById(R.id.portionGramsEditText)).setText("0");

        activity.findViewById(R.id.addToMealButton).performClick();

        assertFalse(activity.isFinishing());
        assertEquals("Please enter a portion size", ShadowToast.getTextOfLatestToast());
    }

    @Test
    public void lookedUpProduct_withoutCarbsAsksForThem() {
        final ProductData.Product product = new ProductData.Product();
        product.productName = "Mystery Bar";
        product.brands = "Snack Co";
        product.servingSize = "1 large bar (45 g)";
        product.nutriments = new ProductData.Nutriments();
        TestProductDetailActivity.clientOverride = new OpenFoodFactsClient() {
            @Override
            public void fetchByBarcode(String barcode, ProductCallback callback) {
                callback.onSuccess(product);
            }
        };
        ProductCacheRepository cache = createIsolatedCacheRepository();
        TestProductDetailActivity.cacheRepositoryOverride = cache;
        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class, buildIntent("9999999999999"))
                .create()
                .start()
                .resume()
                .get();

        assertEquals(android.view.View.VISIBLE, activity.findViewById(R.id.manualEntryLayout).getVisibility());
        assertEquals("45", ((EditText) activity.findViewById(R.id.portionGramsEditText)).getText().toString());
        activity.findViewById(R.id.addToMealButton).performClick();
        assertFalse(activity.isFinishing());
        assertNull(cache.lookup(FoodDbSource.WORLD.key(), "9999999999999"));

        ((EditText) activity.findViewById(R.id.manualCarbsPer100gEditText)).setText("60");
        activity.findViewById(R.id.addToMealButton).performClick();
        Intent result = shadowOf(activity).getResultIntent();
        assertEquals("Mystery Bar", result.getStringExtra(ProductDetailActivity.EXTRA_PRODUCT_NAME));
        assertEquals(27.0, result.getDoubleExtra(ProductDetailActivity.EXTRA_CARBS_FOR_PORTION, 0.0), 0.01);
    }

    @Test
    public void lookupStillLoading_cannotAddItem() {
        TestProductDetailActivity.clientOverride = new OpenFoodFactsClient() {
            @Override
            public void fetchByBarcode(String barcode, ProductCallback callback) {
                // never answers
            }
        };
        TestProductDetailActivity.cacheRepositoryOverride = createIsolatedCacheRepository();
        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class, buildIntent("9999999999999"))
                .create()
                .start()
                .resume()
                .get();

        ((EditText) activity.findViewById(R.id.portionGramsEditText)).setText("50");
        activity.findViewById(R.id.addToMealButton).performClick();

        assertFalse(activity.isFinishing());
    }

    @Test
    public void parseGramAmount_onlyMatchesWholeUnits() {
        assertEquals(50.0, ProductDetailActivity.parseGramAmount("1 large egg (50 g)"), 0.01);
        assertEquals(200.0, ProductDetailActivity.parseGramAmount("1 glass (200 ml)"), 0.01);
        assertEquals(80.0, ProductDetailActivity.parseGramAmount("2 large slices (80g)"), 0.01);
        assertEquals(0.0, ProductDetailActivity.parseGramAmount("1 large egg"), 0.01);
        assertEquals(37.5, ProductDetailActivity.parseGramAmount("37,5g"), 0.01);
        assertEquals(30.0, ProductDetailActivity.parseGramAmount("30 gr"), 0.01);
        assertEquals(1500.0, ProductDetailActivity.parseGramAmount("1.5 L"), 0.01);
        assertEquals(0.5, ProductDetailActivity.parseGramAmount("500 mg"), 0.01);
        assertEquals(1980.0, ProductDetailActivity.parseGramAmount("6 x 330 ml"), 0.01);
        assertEquals(2000.0, ProductDetailActivity.parseGramAmount("2 kilograms"), 0.01);
    }

    @Test
    public void cachedZeroCarbProduct_opensWithoutALookupAndKeepsPortions() {
        ProductData.Product product = new ProductData.Product();
        product.productName = "Diet Cola";
        product.quantity = "990 ml";
        product.servingSize = "330 ml";
        product.nutriments = new ProductData.Nutriments();
        product.nutriments.carbohydrates100g = 0.0;
        ProductCacheRepository cache = createIsolatedCacheRepository();
        cache.store(FoodDbSource.WORLD.key(), "555", product);
        TestProductDetailActivity.cacheRepositoryOverride = cache;
        TestProductDetailActivity.clientOverride = new OpenFoodFactsClient() {
            @Override
            public void fetchByBarcode(String barcode, ProductCallback callback) {
                throw new AssertionError("should have come from the cache");
            }
        };
        TestProductDetailActivity activity = Robolectric.buildActivity(
                TestProductDetailActivity.class, buildIntent("555")).create().start().resume().get();

        assertEquals("Diet Cola", ((TextView) activity.findViewById(R.id.productNameTextView)).getText().toString());
        assertEquals("Serving size: 330 ml · 3 portions in the pack",
                ((TextView) activity.findViewById(R.id.servingSizeTextView)).getText().toString());
    }

    @Test
    public void manualEntry_acceptsCommaDecimalsAndRefusesOver100() {
        TestProductDetailActivity.cacheRepositoryOverride = createIsolatedCacheRepository();
        Intent intent = new Intent();
        intent.putExtra(ProductDetailActivity.EXTRA_MANUAL_ENTRY, true);
        TestProductDetailActivity activity = Robolectric.buildActivity(
                TestProductDetailActivity.class, intent).create().start().resume().get();
        ((EditText) activity.findViewById(R.id.manualProductNameEditText)).setText("Soup");
        EditText portion = activity.findViewById(R.id.portionGramsEditText);
        EditText carbs = activity.findViewById(R.id.manualCarbsPer100gEditText);
        // the test locale's keyboard filter would strip the comma
        portion.setFilters(new android.text.InputFilter[0]);
        carbs.setFilters(new android.text.InputFilter[0]);
        portion.setKeyListener(null);
        carbs.setKeyListener(null);
        portion.setText("150");

        carbs.setText("850");
        activity.findViewById(R.id.addToMealButton).performClick();
        assertFalse(activity.isFinishing());

        carbs.setText("8,5");
        activity.findViewById(R.id.addToMealButton).performClick();
        assertEquals(12.8, shadowOf(activity).getResultIntent()
                .getDoubleExtra(ProductDetailActivity.EXTRA_CARBS_FOR_PORTION, 0.0), 0.01);
    }

    @Test
    public void missingBarcode_finishesImmediately() {
        ProductDetailActivity activity = Robolectric.buildActivity(ProductDetailActivity.class)
                .create()
                .get();

        assertTrue(activity.isFinishing());
    }

    @Test
    public void manualEntryWithoutBarcode_usesEnteredNameInResult() {
        TestProductDetailActivity.cacheRepositoryOverride = createIsolatedCacheRepository();

        Intent intent = new Intent();
        intent.putExtra(ProductDetailActivity.EXTRA_MANUAL_ENTRY, true);

        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class,
                        intent)
                .create()
                .start()
                .resume()
                .get();

        EditText name = activity.findViewById(R.id.manualProductNameEditText);
        EditText brand = activity.findViewById(R.id.manualBrandEditText);
        EditText portion = activity.findViewById(R.id.portionGramsEditText);
        EditText manualCarbs = activity.findViewById(R.id.manualCarbsPer100gEditText);
        Button addToMeal = activity.findViewById(R.id.addToMealButton);

        assertFalse(activity.isFinishing());

        name.setText("Homemade Soup");
        brand.setText("Kitchen");
        portion.setText("150");
        manualCarbs.setText("8.5");
        addToMeal.performClick();

        Intent result = shadowOf(activity).getResultIntent();
        assertEquals(Activity.RESULT_OK, shadowOf(activity).getResultCode());
        assertNotNull(result);
        assertEquals("Homemade Soup", result.getStringExtra(ProductDetailActivity.EXTRA_PRODUCT_NAME));
        assertEquals("Kitchen", result.getStringExtra(ProductDetailActivity.EXTRA_BRAND));
        assertEquals(12.8, result.getDoubleExtra(ProductDetailActivity.EXTRA_CARBS_FOR_PORTION, 0.0), 0.01);
    }

    @Test
    public void manualEntryWithoutName_blocksResult() {
        Intent intent = new Intent();
        intent.putExtra(ProductDetailActivity.EXTRA_MANUAL_ENTRY, true);

        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class,
                        intent)
                .create()
                .start()
                .resume()
                .get();

        ((EditText) activity.findViewById(R.id.portionGramsEditText)).setText("150");
        ((EditText) activity.findViewById(R.id.manualCarbsPer100gEditText)).setText("8.5");
        ((Button) activity.findViewById(R.id.addToMealButton)).performClick();

        assertEquals(Activity.RESULT_CANCELED, shadowOf(activity).getResultCode());
        assertFalse(activity.isFinishing());
        assertEquals("Please enter a product name", ShadowToast.getTextOfLatestToast());
    }

    @Test
    public void manualEntryWithoutBarcode_doesNotRequireCacheRepository() {
        TestProductDetailActivity.throwOnCacheRepositoryCreation = true;

        Intent intent = new Intent();
        intent.putExtra(ProductDetailActivity.EXTRA_MANUAL_ENTRY, true);

        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class,
                        intent)
                .create()
                .start()
                .resume()
                .get();

        LinearLayout manualLayout = activity.findViewById(R.id.manualEntryLayout);
        assertFalse(activity.isFinishing());
        assertEquals(android.view.View.VISIBLE, manualLayout.getVisibility());
    }

    @Test
    public void saveToFavorites_savesManualItemWithDefaultPortion() {
        FavoriteItemRepository favoriteRepository = createIsolatedFavoriteRepository();
        TestProductDetailActivity.favoriteItemRepositoryOverride = favoriteRepository;

        Intent intent = new Intent();
        intent.putExtra(ProductDetailActivity.EXTRA_MANUAL_ENTRY, true);

        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class,
                        intent)
                .create()
                .start()
                .resume()
                .get();

        ((EditText) activity.findViewById(R.id.manualProductNameEditText)).setText("Yogurt bowl");
        ((EditText) activity.findViewById(R.id.manualBrandEditText)).setText("Kitchen");
        ((EditText) activity.findViewById(R.id.manualCarbsPer100gEditText)).setText("12.5");
        ((EditText) activity.findViewById(R.id.portionGramsEditText)).setText("160");
        ((Button) activity.findViewById(R.id.saveToFavoritesButton)).performClick();

        java.util.List<FavoriteItem> favorites = favoriteRepository.getAll();
        assertEquals(1, favorites.size());
        assertEquals("Yogurt bowl", favorites.get(0).productName);
        assertEquals("Kitchen", favorites.get(0).brand);
        assertEquals(12.5, favorites.get(0).carbsPer100g, 0.01);
        assertEquals(160.0, favorites.get(0).defaultPortionGrams, 0.01);
    }

    @Test
    public void favoriteUseCountReset_clearsRepositoryCountAndHidesBadge() {
        FavoriteItemRepository favoriteRepository = createIsolatedFavoriteRepository();
        FavoriteItem favorite = new FavoriteItem();
        favorite.productName = "Toast";
        favorite.carbsPer100g = 45.0;
        favorite.defaultPortionGrams = 40.0;
        long favoriteId = favoriteRepository.save(favorite);
        favoriteRepository.incrementUseCount(favoriteId);
        TestProductDetailActivity.favoriteItemRepositoryOverride = favoriteRepository;

        Intent intent = new Intent();
        intent.putExtra(ProductDetailActivity.EXTRA_MANUAL_ENTRY, true);
        intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_NAME, "Toast");
        intent.putExtra(ProductDetailActivity.EXTRA_CARBS_PER_100G, 45.0);
        intent.putExtra(ProductDetailActivity.EXTRA_PORTION_GRAMS, 40.0);
        intent.putExtra(ProductDetailActivity.EXTRA_FAVORITE_ID, favoriteId);
        intent.putExtra(ProductDetailActivity.EXTRA_FAVORITE_USE_COUNT, 1);

        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class,
                        intent)
                .create()
                .start()
                .resume()
                .get();

        TextView usedCount = activity.findViewById(R.id.favoriteUseCountTextView);
        assertEquals(android.view.View.VISIBLE, usedCount.getVisibility());
        activity.findViewById(R.id.resetFavoriteUseCountButton).performClick();

        assertEquals(android.view.View.GONE, usedCount.getVisibility());
        assertEquals(0, favoriteRepository.getAll().get(0).useCount);
    }

    @Test
    public void manualInvalidCarbsInput_clearsCalculatedCarbsAndBlocksResult() {
        TestProductDetailActivity.clientOverride = new OpenFoodFactsClient() {
            @Override
            public void fetchByBarcode(String barcode, ProductCallback callback) {
                callback.onNotFound(barcode);
            }
        };
        TestProductDetailActivity.cacheRepositoryOverride = createIsolatedCacheRepository();

        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class,
                        buildIntent("1234567890"))
                .create()
                .start()
                .resume()
                .get();

        LinearLayout manualLayout = activity.findViewById(R.id.manualEntryLayout);
        EditText portion = activity.findViewById(R.id.portionGramsEditText);
        EditText manualCarbs = activity.findViewById(R.id.manualCarbsPer100gEditText);
        TextView carbsResult = activity.findViewById(R.id.carbsResultTextView);
        Button addToMeal = activity.findViewById(R.id.addToMealButton);

        assertEquals(android.view.View.VISIBLE, manualLayout.getVisibility());

        portion.setText("50");
        manualCarbs.setText("10");
        assertEquals("Carbs: 5.0g", carbsResult.getText().toString());

        manualCarbs.setText("oops");
        assertEquals("Carbs: 0.0g", carbsResult.getText().toString());

        addToMeal.performClick();

        assertEquals(Activity.RESULT_CANCELED, shadowOf(activity).getResultCode());
        assertFalse(activity.isFinishing());
    }

    @Test
    public void validInput_returnsExpectedExtras() {
        final ProductData.Product product = new ProductData.Product();
        product.productName = "Weetabix";
        product.brands = "Weetabix Ltd";
        product.nutriments = new ProductData.Nutriments();
        product.nutriments.carbohydrates100g = 68.4;
        product.servingSize = "37.5g";

        TestProductDetailActivity.clientOverride = new OpenFoodFactsClient() {
            @Override
            public void fetchByBarcode(String barcode, ProductCallback callback) {
                callback.onSuccess(product);
            }
        };
        TestProductDetailActivity.cacheRepositoryOverride = createIsolatedCacheRepository();

        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class,
                        buildIntent("5000169105306"))
                .create()
                .start()
                .resume()
                .get();

        EditText portion = activity.findViewById(R.id.portionGramsEditText);
        Button addToMeal = activity.findViewById(R.id.addToMealButton);

        portion.setText("37.5");
        addToMeal.performClick();

        Intent result = shadowOf(activity).getResultIntent();
        assertEquals(Activity.RESULT_OK, shadowOf(activity).getResultCode());
        assertNotNull(result);
        assertEquals("Weetabix", result.getStringExtra(ProductDetailActivity.EXTRA_PRODUCT_NAME));
        assertEquals("Weetabix Ltd", result.getStringExtra(ProductDetailActivity.EXTRA_BRAND));
        assertEquals("5000169105306", result.getStringExtra(ProductDetailActivity.EXTRA_BARCODE));
        assertEquals(68.4, result.getDoubleExtra(ProductDetailActivity.EXTRA_CARBS_PER_100G, 0.0), 0.01);
        assertEquals(37.5, result.getDoubleExtra(ProductDetailActivity.EXTRA_PORTION_GRAMS, 0.0), 0.01);
        assertEquals(25.7, result.getDoubleExtra(ProductDetailActivity.EXTRA_CARBS_FOR_PORTION, 0.0), 0.01);
        assertTrue(activity.isFinishing());
    }

    @Test
    public void lookedUpProduct_displaysPortionsAndDefaultsPortionSize() {
        final ProductData.Product product = new ProductData.Product();
        product.productName = "Crackers";
        product.brands = "Snack Co";
        product.quantity = "450 g";
        product.servingSize = "45g";
        product.nutriments = new ProductData.Nutriments();
        product.nutriments.carbohydrates100g = 20.0;

        TestProductDetailActivity.clientOverride = new OpenFoodFactsClient() {
            @Override
            public void fetchByBarcode(String barcode, ProductCallback callback) {
                callback.onSuccess(product);
            }
        };
        TestProductDetailActivity.cacheRepositoryOverride = createIsolatedCacheRepository();

        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class,
                        buildIntent("1234567890123"))
                .create()
                .start()
                .resume()
                .get();

        EditText portion = activity.findViewById(R.id.portionGramsEditText);
        TextView servingSize = activity.findViewById(R.id.servingSizeTextView);
        TextView carbsResult = activity.findViewById(R.id.carbsResultTextView);
        TextView source = activity.findViewById(R.id.lookupSourceTextView);

        assertEquals("45", portion.getText().toString());
        assertEquals("Serving size: 45g · 10 portions in the pack", servingSize.getText().toString());
        assertEquals("Carbs: 9.0g", carbsResult.getText().toString());
        assertEquals("Source: Open Food Facts", source.getText().toString());
    }

    @Test
    public void standardCarbItem_showsRegionalPortionSuggestionsAndReturnsResult() {
        StandardCarbItem rice = StandardCarbRepository.forSource(FoodDbSource.US).get(0);

        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class,
                        ProductDetailContract.forStandardCarbItem(
                                RuntimeEnvironment.getApplication(), rice))
                .create()
                .start()
                .resume()
                .get();

        TextView productName = activity.findViewById(R.id.productNameTextView);
        TextView source = activity.findViewById(R.id.lookupSourceTextView);
        LinearLayout portionSuggestions = activity.findViewById(R.id.portionSuggestionLayout);
        EditText portion = activity.findViewById(R.id.portionGramsEditText);
        Button small = activity.findViewById(R.id.smallPortionButton);
        Button medium = activity.findViewById(R.id.mediumPortionButton);
        Button addToMeal = activity.findViewById(R.id.addToMealButton);

        assertEquals("Rice, white, cooked", productName.getText().toString());
        assertEquals("Source: USDA FoodData Central", source.getText().toString());
        assertEquals(android.view.View.VISIBLE, portionSuggestions.getVisibility());
        assertEquals("158", portion.getText().toString());
        assertEquals("Small 100g", small.getText().toString());
        assertEquals("Medium 158g", medium.getText().toString());
        assertEquals("Add to Meal", addToMeal.getText().toString());

        small.performClick();
        assertEquals("100", portion.getText().toString());
        addToMeal.performClick();

        Intent result = shadowOf(activity).getResultIntent();
        assertEquals(Activity.RESULT_OK, shadowOf(activity).getResultCode());
        assertNotNull(result);
        assertEquals("Rice, white, cooked", result.getStringExtra(ProductDetailActivity.EXTRA_PRODUCT_NAME));
        assertEquals(28.2, result.getDoubleExtra(ProductDetailActivity.EXTRA_CARBS_PER_100G, 0.0), 0.01);
        assertEquals(100.0, result.getDoubleExtra(ProductDetailActivity.EXTRA_PORTION_GRAMS, 0.0), 0.01);
        assertEquals(28.2, result.getDoubleExtra(ProductDetailActivity.EXTRA_CARBS_FOR_PORTION, 0.0), 0.01);
    }

    private TestProductDetailActivity openCrackers(String servingSize) {
        final ProductData.Product product = new ProductData.Product();
        product.productName = "Crackers";
        product.servingSize = servingSize;
        product.nutriments = new ProductData.Nutriments();
        product.nutriments.carbohydrates100g = 20.0;
        TestProductDetailActivity.clientOverride = new OpenFoodFactsClient() {
            @Override
            public void fetchByBarcode(String barcode, ProductCallback callback) {
                callback.onSuccess(product);
            }
        };
        TestProductDetailActivity.cacheRepositoryOverride = createIsolatedCacheRepository();
        return Robolectric.buildActivity(TestProductDetailActivity.class, buildIntent("1234567890123")).setup().get();
    }

    private static EditText box(Activity activity, int id) {
        return activity.findViewById(id);
    }

    private static String text(Activity activity, int id) {
        return ((TextView) activity.findViewById(id)).getText().toString();
    }

    @Test
    public void portionCount_andGramsWorkEachOtherOut() {
        TestProductDetailActivity activity = openCrackers("37.5 g");
        EditText count = box(activity, R.id.portionNumberEditText);
        EditText grams = box(activity, R.id.portionGramsEditText);
        assertEquals(View.VISIBLE, activity.findViewById(R.id.portionCountRow).getVisibility());
        assertEquals("× 37.5 g", text(activity, R.id.portionSizeTextView));
        assertEquals("1", count.getText().toString());
        assertEquals("37.5", grams.getText().toString());

        count.setText("2");
        assertEquals("75", grams.getText().toString());
        assertEquals("Carbs: 15.0g", text(activity, R.id.carbsResultTextView));
        count.setText("0.5");
        assertEquals("18.75", grams.getText().toString());
        count.setText("1,5");
        assertEquals("56.25", grams.getText().toString());
        count.setText("");
        assertEquals("", grams.getText().toString());
        count.setText("0");
        assertEquals("", grams.getText().toString());

        grams.setText("100");
        assertEquals("2.67", count.getText().toString());
        assertEquals("100", grams.getText().toString()); // the rounded count never changes the grams
        assertEquals("Carbs: 20.0g", text(activity, R.id.carbsResultTextView));
        grams.setText("");
        assertEquals("", count.getText().toString());
    }

    @Test
    public void portionCount_buttonsGoUpAndDownInHalves() {
        TestProductDetailActivity activity = openCrackers("40g");
        View minus = activity.findViewById(R.id.portionMinusButton);
        View plus = activity.findViewById(R.id.portionPlusButton);
        plus.performClick();
        plus.performClick();
        assertEquals("80", text(activity, R.id.portionGramsEditText));
        for (int i = 0; i < 9; i++) minus.performClick();
        assertEquals("0.5", text(activity, R.id.portionNumberEditText));
        assertEquals("20", text(activity, R.id.portionGramsEditText));
        box(activity, R.id.portionNumberEditText).setText("");
        plus.performClick();
        assertEquals("1", text(activity, R.id.portionNumberEditText));
    }

    @Test
    public void portionCount_isReturnedWithItsSizeAndLimited() {
        TestProductDetailActivity activity = openCrackers("40g");
        box(activity, R.id.portionNumberEditText).setText("126");
        activity.findViewById(R.id.addToMealButton).performClick();
        assertNull(shadowOf(activity).getResultIntent()); // over 5,000 g
        box(activity, R.id.portionNumberEditText).setText("2");
        activity.findViewById(R.id.addToMealButton).performClick();
        com.eveningoutpost.dexdrip.carblookup.model.MealItem item =
                ProductDetailContract.mealItemFromResult(shadowOf(activity).getResultIntent());
        assertEquals(80.0, item.portionGrams, 0.001);
        assertEquals(40.0, item.portionSizeGrams, 0.001);
        assertEquals(16.0, item.carbsForPortion, 0.001);

        Activity again = Robolectric.buildActivity(TestProductDetailActivity.class,
                ProductDetailContract.forMealItem(RuntimeEnvironment.getApplication(), item)).setup().get();
        assertEquals("2", text(again, R.id.portionNumberEditText));
        assertEquals("80", text(again, R.id.portionGramsEditText));
    }

    @Test
    public void portionCount_isHiddenWhenTheServingHasNoWeight() {
        for (String serving : new String[]{"1 cracker", null}) {
            assertEquals(View.GONE, openCrackers(serving).findViewById(R.id.portionCountRow).getVisibility());
        }
    }

    @Test
    public void portionCount_favouriteKeepsOnePortion() {
        FavoriteItemRepository favorites = createIsolatedFavoriteRepository();
        TestProductDetailActivity.favoriteItemRepositoryOverride = favorites;
        TestProductDetailActivity activity = openCrackers("40g");
        box(activity, R.id.portionNumberEditText).setText("2");
        activity.findViewById(R.id.saveToFavoritesButton).performClick();
        assertEquals(40.0, favorites.getAll().get(0).defaultPortionGrams, 0.01);
    }

    @Test
    public void portionCount_staysWhenAnotherSizeIsPickedAndThePhoneIsTurned() {
        StandardCarbItem honey = findStandardItem(FoodDbSource.US, "Honey");
        org.robolectric.android.controller.ActivityController<TestProductDetailActivity> first = Robolectric.buildActivity(
                TestProductDetailActivity.class, ProductDetailContract.forStandardCarbItem(
                        RuntimeEnvironment.getApplication(), honey)).setup();
        box(first.get(), R.id.portionNumberEditText).setText("2");
        first.get().findViewById(R.id.largePortionButton).performClick();
        assertEquals("2", text(first.get(), R.id.portionNumberEditText));
        String amount = text(first.get(), R.id.portionGramsEditText);
        assertEquals(2 * honey.displayAmountForGrams(honey.largePortionGrams), Double.parseDouble(amount), 0.01);
        assertTrue(text(first.get(), R.id.portionSizeTextView).endsWith("ml"));

        android.os.Bundle state = new android.os.Bundle();
        first.saveInstanceState(state).pause().stop().destroy();
        Activity after = Robolectric.buildActivity(TestProductDetailActivity.class, first.getIntent()).setup(state).get();
        assertEquals("2", text(after, R.id.portionNumberEditText));
        assertEquals(amount, text(after, R.id.portionGramsEditText));
        after.findViewById(R.id.addToMealButton).performClick();
        assertEquals(honey.largePortionGrams, shadowOf(after).getResultIntent()
                .getDoubleExtra(ProductDetailActivity.EXTRA_PORTION_SIZE_GRAMS, 0), 0.01);
    }

    @Test
    public void standardLiquidCarbItem_showsMlAndReturnsConvertedGrams() {
        StandardCarbItem honey = findStandardItem(FoodDbSource.US, "Honey");

        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class,
                        ProductDetailContract.forStandardCarbItem(
                                RuntimeEnvironment.getApplication(), honey))
                .create()
                .start()
                .resume()
                .get();

        TextView carbsPer100 = activity.findViewById(R.id.carbsPer100gTextView);
        EditText portion = activity.findViewById(R.id.portionGramsEditText);
        Button medium = activity.findViewById(R.id.mediumPortionButton);
        Button addToMeal = activity.findViewById(R.id.addToMealButton);

        assertEquals("Carbs per 100ml: 115.4g", carbsPer100.getText().toString());
        assertEquals("Portion size (ml)", portion.getHint().toString());
        assertEquals("15", portion.getText().toString());
        assertEquals("Medium 15ml", medium.getText().toString());

        addToMeal.performClick();

        Intent result = shadowOf(activity).getResultIntent();
        assertEquals(Activity.RESULT_OK, shadowOf(activity).getResultCode());
        assertNotNull(result);
        assertEquals("Honey", result.getStringExtra(ProductDetailActivity.EXTRA_PRODUCT_NAME));
        assertEquals(21.0, result.getDoubleExtra(ProductDetailActivity.EXTRA_PORTION_GRAMS, 0.0), 0.01);
        assertEquals(17.3, result.getDoubleExtra(ProductDetailActivity.EXTRA_CARBS_FOR_PORTION, 0.0), 0.01);
    }

    @Test
    public void lookedUpProduct_zeroCarbsShowsWarning() {
        final ProductData.Product product = new ProductData.Product();
        product.productName = "Mystery Drink";
        product.brands = "Drink Co";
        product.nutriments = new ProductData.Nutriments();
        product.nutriments.carbohydrates100g = 0.0;

        TestProductDetailActivity.clientOverride = new OpenFoodFactsClient() {
            @Override
            public void fetchByBarcode(String barcode, ProductCallback callback) {
                callback.onSuccess(product);
            }
        };
        TestProductDetailActivity.cacheRepositoryOverride = createIsolatedCacheRepository();

        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class,
                        buildIntent("9999999999999"))
                .create()
                .start()
                .resume()
                .get();

        TextView warning = activity.findViewById(R.id.nutritionWarningTextView);
        assertEquals(android.view.View.VISIBLE, warning.getVisibility());
        assertEquals("Nutrition data says 0g carbs per 100g. Check before logging.", warning.getText().toString());
    }

    @Test
    public void existingManualItem_prefillsAndReturnsUpdatedValues() {
        Intent intent = new Intent();
        intent.putExtra(ProductDetailActivity.EXTRA_MANUAL_ENTRY, true);
        intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_NAME, "Rice bowl");
        intent.putExtra(ProductDetailActivity.EXTRA_BRAND, "Kitchen");
        intent.putExtra(ProductDetailActivity.EXTRA_CARBS_PER_100G, 25.0);
        intent.putExtra(ProductDetailActivity.EXTRA_PORTION_GRAMS, 120.0);

        TestProductDetailActivity activity = Robolectric.buildActivity(
                        TestProductDetailActivity.class,
                        intent)
                .create()
                .start()
                .resume()
                .get();

        EditText name = activity.findViewById(R.id.manualProductNameEditText);
        EditText brand = activity.findViewById(R.id.manualBrandEditText);
        EditText portion = activity.findViewById(R.id.portionGramsEditText);
        EditText manualCarbs = activity.findViewById(R.id.manualCarbsPer100gEditText);
        TextView carbsResult = activity.findViewById(R.id.carbsResultTextView);
        Button addToMeal = activity.findViewById(R.id.addToMealButton);

        assertEquals("Rice bowl", name.getText().toString());
        assertEquals("Kitchen", brand.getText().toString());
        assertEquals("25", manualCarbs.getText().toString());
        assertEquals("120", portion.getText().toString());
        assertEquals("Update Item", addToMeal.getText().toString());
        assertEquals("Carbs: 30.0g", carbsResult.getText().toString());

        portion.setText("200");
        addToMeal.performClick();

        Intent result = shadowOf(activity).getResultIntent();
        assertEquals(Activity.RESULT_OK, shadowOf(activity).getResultCode());
        assertNotNull(result);
        assertEquals("Rice bowl", result.getStringExtra(ProductDetailActivity.EXTRA_PRODUCT_NAME));
        assertEquals("Kitchen", result.getStringExtra(ProductDetailActivity.EXTRA_BRAND));
        assertEquals(200.0, result.getDoubleExtra(ProductDetailActivity.EXTRA_PORTION_GRAMS, 0.0), 0.01);
        assertEquals(50.0, result.getDoubleExtra(ProductDetailActivity.EXTRA_CARBS_FOR_PORTION, 0.0), 0.01);
    }

    private Intent buildIntent(String barcode) {
        Intent intent = new Intent();
        intent.putExtra(ProductDetailActivity.EXTRA_BARCODE, barcode);
        return intent;
    }

    private ProductCacheRepository createIsolatedCacheRepository() {
        CarbLookupDatabase database = CarbLookupDatabase.createInMemoryInstance(
            RuntimeEnvironment.getApplication());
        testDatabases.add(database);
        return new ProductCacheRepository(database);
    }

    private FavoriteItemRepository createIsolatedFavoriteRepository() {
        CarbLookupDatabase database = CarbLookupDatabase.createInMemoryInstance(
            RuntimeEnvironment.getApplication());
        testDatabases.add(database);
        return new FavoriteItemRepository(database);
    }

    private StandardCarbItem findStandardItem(FoodDbSource source, String name) {
        for (StandardCarbItem item : StandardCarbRepository.forSource(source)) {
            if (name.equals(item.name)) {
                return item;
            }
        }
        throw new AssertionError("Missing standard carb item: " + name);
    }

    public static class TestProductDetailActivity extends ProductDetailActivity {
        static OpenFoodFactsClient clientOverride;
        static ProductCacheRepository cacheRepositoryOverride;
        static FavoriteItemRepository favoriteItemRepositoryOverride;
        static FoodDbSource sourceOverride;
        static boolean throwOnCacheRepositoryCreation;

        @Override
        protected OpenFoodFactsClient createOpenFoodFactsClient() {
            return clientOverride != null ? clientOverride : super.createOpenFoodFactsClient();
        }

        @Override
        protected FoodDbSource createFoodDbSource() {
            return sourceOverride != null ? sourceOverride : super.createFoodDbSource();
        }

        @Override
        protected ProductCacheRepository createProductCacheRepository() {
            if (throwOnCacheRepositoryCreation) {
                throw new IllegalStateException("cache unavailable");
            }
            return cacheRepositoryOverride != null ? cacheRepositoryOverride : super.createProductCacheRepository();
        }

        @Override
        protected FavoriteItemRepository createFavoriteItemRepository() {
            return favoriteItemRepositoryOverride != null
                    ? favoriteItemRepositoryOverride : super.createFavoriteItemRepository();
        }
    }

    /** Lined up by their text, one that wraps would slide down and be cut off. */
    @Test
    public void portionButtons_stayInLineAndOnOneLine() {
        final android.view.View page = android.view.LayoutInflater.from(new android.view.ContextThemeWrapper(
                org.robolectric.RuntimeEnvironment.getApplication(), R.style.LookPage)).inflate(R.layout.activity_product_detail, null);
        final android.widget.LinearLayout row = page.findViewById(R.id.portionSuggestionLayout);
        assertEquals(false, row.isBaselineAligned());
        for (int i = 0; i < row.getChildCount(); i++) {
            assertEquals(1, ((android.widget.Button) row.getChildAt(i)).getMaxLines());
        }
    }
}

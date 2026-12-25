package com.eveningoutpost.dexdrip.carblookup.db;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.api.FoodDbSource;
import com.eveningoutpost.dexdrip.carblookup.api.ProductData;

import org.junit.After;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class ProductCacheRepositoryTest extends RobolectricTestWithConfig {
    private final List<CarbLookupDatabase> testDatabases = new ArrayList<>();

    @After
    public void closeTestDatabases() {
        for (CarbLookupDatabase database : testDatabases) {
            database.close();
        }
        testDatabases.clear();
    }

    @Test
    public void lookup_separatesProductsBySource() {
        ProductCacheRepository repository = createRepository();
        ProductData.Product worldProduct = product("World Rice", 28.0);
        ProductData.Product usProduct = product("US Rice", 28.2);

        repository.store(FoodDbSource.WORLD.key(), "123", worldProduct);
        repository.store(FoodDbSource.US.key(), "123", usProduct);

        ProductCacheRepository.CachedProduct worldCached = repository.lookup(FoodDbSource.WORLD.key(), "123");
        ProductCacheRepository.CachedProduct usCached = repository.lookup(FoodDbSource.US.key(), "123");

        assertNotNull(worldCached);
        assertNotNull(usCached);
        assertEquals("World Rice", worldCached.productName);
        assertEquals("US Rice", usCached.productName);
        assertEquals(28.0, worldCached.carbsPer100g, 0.01);
        assertEquals(28.2, usCached.carbsPer100g, 0.01);
    }

    @Test
    public void giOverride_isScopedBySource() {
        ProductCacheRepository repository = createRepository();
        repository.store(FoodDbSource.WORLD.key(), "123", product("World Rice", 28.0));
        repository.store(FoodDbSource.US.key(), "123", product("US Rice", 28.2));

        repository.updateGiOverride(FoodDbSource.US.key(), "123", 73);

        assertEquals(0, repository.getGiOverride(FoodDbSource.WORLD.key(), "123"));
        assertEquals(73, repository.getGiOverride(FoodDbSource.US.key(), "123"));
    }

    @Test
    public void store_keepsZeroCarbsAndPackSize() {
        ProductCacheRepository repository = createRepository();
        ProductData.Product water = product("Water", 0.0);
        water.quantity = "500 ml";
        repository.store(FoodDbSource.WORLD.key(), "1", water);

        ProductCacheRepository.CachedProduct cached = repository.lookup(FoodDbSource.WORLD.key(), "1");
        assertNotNull(cached);
        assertEquals(0.0, cached.carbsPer100g, 0.001);
        assertEquals("500 ml", cached.quantity);
    }

    @Test
    public void upgradeFrom10_dropsUntrustedZerosAndKeepsTheRest() {
        try (android.database.sqlite.SQLiteDatabase old = android.database.sqlite.SQLiteDatabase.create(null)) {
            old.execSQL("CREATE TABLE scanned_products (source TEXT NOT NULL DEFAULT 'off_world', barcode TEXT NOT NULL, "
                    + "product_name TEXT, brands TEXT, carbs_per_100g REAL NOT NULL DEFAULT 0, serving_size TEXT, "
                    + "gi_override INTEGER NOT NULL DEFAULT 0, fetched_at INTEGER NOT NULL, PRIMARY KEY (source, barcode))");
            old.execSQL("INSERT INTO scanned_products (barcode, carbs_per_100g, gi_override, fetched_at) VALUES ('zero', 0, 0, 1)");
            old.execSQL("INSERT INTO scanned_products (barcode, carbs_per_100g, gi_override, fetched_at) VALUES ('rice', 28, 73, 1)");
            CarbLookupDatabase helper = CarbLookupDatabase.createInMemoryInstance(RuntimeEnvironment.getApplication());
            testDatabases.add(helper);

            helper.onUpgrade(old, 10, 11);

            try (android.database.Cursor c = old.rawQuery("SELECT barcode, gi_override, quantity FROM scanned_products", null)) {
                assertEquals(1, c.getCount());
                c.moveToFirst();
                assertEquals("rice", c.getString(0));
                assertEquals(73, c.getInt(1));
                assertEquals(true, c.isNull(2));
            }
        }
    }

    private ProductCacheRepository createRepository() {
        CarbLookupDatabase database = CarbLookupDatabase.createInMemoryInstance(
                RuntimeEnvironment.getApplication());
        testDatabases.add(database);
        return new ProductCacheRepository(database);
    }

    private ProductData.Product product(String name, double carbsPer100g) {
        ProductData.Product product = new ProductData.Product();
        product.productName = name;
        product.brands = "Test";
        product.servingSize = "100g";
        product.nutriments = new ProductData.Nutriments();
        product.nutriments.carbohydrates100g = carbsPer100g;
        return product;
    }
}
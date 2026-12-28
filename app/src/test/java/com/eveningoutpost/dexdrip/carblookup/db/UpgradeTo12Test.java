package com.eveningoutpost.dexdrip.carblookup.db;

import static com.google.common.truth.Truth.assertThat;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.carblookup.MealSummary;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.util.Calendar;
import java.util.TimeZone;

public class UpgradeTo12Test extends RobolectricTestWithConfig {

    private final TimeZone zone = TimeZone.getDefault();

    @Before
    public void inLondon() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"));
    }

    @After
    public void backHome() {
        TimeZone.setDefault(zone);
    }

    private static long at(final int month, final int day, final int hour, final int minute) {
        final Calendar calendar = Calendar.getInstance();
        calendar.set(2026, month, day, hour, minute, 0);
        return calendar.getTimeInMillis();
    }

    private static void recipe(final SQLiteDatabase db, final int id, final String type, final long created) {
        db.execSQL("INSERT INTO recipes VALUES (?, ?, ?, 5, 6)", new Object[]{id, type, created});
    }

    private static String types(final SQLiteDatabase db) {
        final StringBuilder types = new StringBuilder();
        try (Cursor c = db.rawQuery("SELECT meal_time FROM recipes WHERE updated_at = 5 AND last_used_at = 6 ORDER BY id", null)) {
            while (c.moveToNext()) types.append(c.getString(0)).append(' ');
        }
        return types.toString().trim();
    }

    @Test
    public void untypedRecipesGetTheirTypeOnceAndMealsAreKept() {
        try (SQLiteDatabase old = SQLiteDatabase.create(null);
             CarbLookupDatabase helper = CarbLookupDatabase.createInMemoryInstance(RuntimeEnvironment.getApplication())) {
            old.execSQL("CREATE TABLE saved_meal_items (id INTEGER PRIMARY KEY, product_name TEXT, portion_grams REAL)");
            old.execSQL("INSERT INTO saved_meal_items VALUES (1, 'Toast', 75)");
            old.execSQL("CREATE TABLE recipes (id INTEGER PRIMARY KEY, meal_time TEXT, created_at INTEGER, updated_at INTEGER, last_used_at INTEGER)");
            recipe(old, 1, "any", at(Calendar.JULY, 1, 5, 0)); // 4:00 without summer time
            recipe(old, 2, "any", at(Calendar.DECEMBER, 1, 4, 59));
            recipe(old, 3, "any", at(Calendar.OCTOBER, 25, 11, 0)); // the day the clocks go back
            recipe(old, 4, "any", at(Calendar.DECEMBER, 1, 17, 0));
            recipe(old, 5, "lunch", at(Calendar.DECEMBER, 1, 8, 0));
            recipe(old, 6, "any", 0);

            helper.onUpgrade(old, 11, 12);
            assertThat(types(old)).isEqualTo("breakfast snack lunch dinner lunch any");
            try (Cursor c = old.rawQuery("SELECT product_name, portion_grams, portion_size_grams FROM saved_meal_items", null)) {
                assertThat(c.moveToFirst()).isTrue();
                assertThat(c.getString(0)).isEqualTo("Toast");
                assertThat(c.getDouble(1)).isEqualTo(75.0);
                assertThat(c.getDouble(2)).isEqualTo(0.0);
            }

            old.execSQL("UPDATE recipes SET meal_time = 'any' WHERE id = 1");
            helper.onUpgrade(old, 12, 12);
            assertThat(types(old)).startsWith("any ");
        }
    }

    @Test
    public void newInstallKeepsThePortionSizeOfAMeal() {
        try (CarbLookupDatabase database = CarbLookupDatabase.createInMemoryInstance(RuntimeEnvironment.getApplication())) {
            final MealSummary meal = new MealSummary("Lunch", 15);
            final MealItem item = new MealItem();
            item.productName = "Crackers";
            item.portionGrams = 75;
            item.portionSizeGrams = 37.5;
            meal.items.add(item);
            final MealRepository repository = new MealRepository(database);
            repository.saveMeal(meal);
            final MealItem saved = repository.getMealById(repository.getAllMeals().get(0).id).items.get(0);
            assertThat(saved.portionSizeGrams).isEqualTo(37.5);
            assertThat(saved.portionGrams).isEqualTo(75.0);
        }
    }
}

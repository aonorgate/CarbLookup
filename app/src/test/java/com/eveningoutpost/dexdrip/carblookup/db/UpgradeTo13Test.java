package com.eveningoutpost.dexdrip.carblookup.db;

import static com.google.common.truth.Truth.assertThat;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;

import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

/** Meals logged before carbs could be marked as estimated are kept, and are not. */
public class UpgradeTo13Test extends RobolectricTestWithConfig {

    @Test
    public void mealsAreKept_asNotEstimated() {
        try (SQLiteDatabase old = SQLiteDatabase.create(null);
             CarbLookupDatabase helper = CarbLookupDatabase.createInMemoryInstance(RuntimeEnvironment.getApplication())) {
            old.execSQL("CREATE TABLE saved_meals (id INTEGER PRIMARY KEY, name TEXT, total_carbs_g REAL)");
            old.execSQL("INSERT INTO saved_meals VALUES (1, 'Lunch', 60)");
            helper.onUpgrade(old, 12, 13);
            try (Cursor c = old.rawQuery("SELECT name, total_carbs_g, estimated FROM saved_meals", null)) {
                assertThat(c.moveToFirst()).isTrue();
                assertThat(c.getString(0)).isEqualTo("Lunch");
                assertThat(c.getDouble(1)).isEqualTo(60.0);
                assertThat(c.getInt(2)).isEqualTo(0);
            }
        }
    }
}

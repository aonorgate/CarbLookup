package com.eveningoutpost.dexdrip.cloud.backup;

import static com.google.common.truth.Truth.assertThat;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.MealSummary;
import com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.io.File;
import java.nio.file.Files;

public class BackupCarbLookupTest extends RobolectricTestWithConfig {

    private Context previousContext;

    // Tests share one process. The database instance and xdrip's context can still belong to an
    // earlier test, whose folder is gone, so use this test's own and put the context back after.
    @Before
    public void useThisTestsFolder() {
        previousContext = xdrip.getAppContext();
        xdrip.setContextAlways(RuntimeEnvironment.getApplication());
        CarbLookupDatabase.resetInstanceForTesting();
    }

    @After
    public void restoreContext() {
        CarbLookupDatabase.resetInstanceForTesting();
        xdrip.setContextAlways(previousContext);
    }

    @Test
    public void savedMeals_areInTheBackedUpFileAndCanBeRestored() throws Exception {
        final Context context = RuntimeEnvironment.getApplication();
        final MealSummary meal = new MealSummary("Porridge", 30);
        meal.savedAt = 1000L;
        new MealRepository(context).saveMeal(meal);

        final File live = new File(CarbLookupDatabase.prepareForBackup(context));
        assertThat(live.getName()).isEqualTo(CarbLookupDatabase.DATABASE_NAME);
        final File copy = new File(context.getCacheDir(), CarbLookupDatabase.DATABASE_NAME);
        Files.copy(live.toPath(), copy.toPath());
        assertThat(countMeals(copy)).isEqualTo(1);

        CarbLookupDatabase.getInstance(context).close();
        assertThat(live.delete()).isTrue();
        Backup.moveFileToFinalDestination(copy.getPath());

        assertThat(countMeals(live)).isEqualTo(1);
    }

    private static long countMeals(final File file) {
        try (SQLiteDatabase db = SQLiteDatabase.openDatabase(file.getPath(), null, SQLiteDatabase.OPEN_READONLY)) {
            return android.database.DatabaseUtils.queryNumEntries(db, "saved_meals");
        }
    }
}

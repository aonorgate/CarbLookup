package com.eveningoutpost.dexdrip.carblookup;

import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.DAY;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.item;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.meal;
import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.List;

public class EarlierSnackTest extends RobolectricTestWithConfig {

    private static final long NOW = 1_800_000_000_000L;
    private CarbLookupDatabase database;
    private MealRepository repository;

    @Before
    public void setUpHistory() {
        database = CarbLookupDatabase.createInMemoryInstance(RuntimeEnvironment.getApplication());
        repository = new MealRepository(database);
    }

    @After
    public void closeDatabase() {
        database.close();
    }

    private List<String> found() {
        final List<String> names = new ArrayList<>();
        for (final EarlierSnack snack : EarlierSnack.find(repository, NOW)) {
            final StringBuilder name = new StringBuilder(snack.often ? "often " : "");
            for (final MealItem item : snack.last.items) name.append(item.productName.trim()).append(' ');
            names.add(name.append(Math.round(snack.last.totalCarbs)).toString());
        }
        return names;
    }

    private void log(final double daysAgo, final String food, final double carbs) {
        repository.saveMeal(meal("snack", NOW - Math.round(daysAgo * DAY), item(food, carbs)));
    }

    @Test
    public void oftenAtThisTimeFirst_thenTheRestNewestFirst_withTheLastPortion() {
        log(9, "Toast", 20);
        log(8, "Toast", 22);
        log(6, "Crisps", 13);
        log(5, "crisps ", 14);
        log(4, "Toast", 24);
        log(3, "Banana", 23); // once at this time isn't often
        log(2.4, "Fig rolls", 40); // more than two hours away from now
        log(1.4, "Fig rolls", 30);
        assertThat(found()).containsExactly("often Toast 24", "often crisps 14", "Fig rolls 30", "Banana 23").inOrder();
    }

    @Test
    public void aRepeatedSetIsOneSnack() {
        repository.saveMeal(meal("snack", NOW - 3 * DAY, item("Tea", 5), item("Biscuit", 20)));
        repository.saveMeal(meal("snack", NOW - 2 * DAY, item("Biscuit", 25), item("Tea", 5)));
        repository.saveMeal(meal("snack", NOW - DAY, item("Tea", 5)));
        assertThat(found()).containsExactly("often Biscuit Tea 30", "Tea 5").inOrder();
    }

    @Test
    public void onlySnacksOfTheLastSixMonths_andNotEndless() {
        for (int i = 0; i < 60; i++) log(10 + i, "Snack " + i, 10);
        log(181, "Old", 10);
        repository.saveMeal(meal("lunch", NOW - DAY, item("Soup", 15)));
        assertThat(found()).hasSize(EarlierSnack.MAX_SHOWN);
        assertThat(found().get(0)).isEqualTo("Snack 0 10");
    }

    @Test
    public void atMostAFewAreListedAsOften() {
        for (int i = 0; i < 5; i++) {
            log(10 + i, "Snack " + i, 10);
            log(20 + i, "Snack " + i, 10);
        }
        final List<String> found = found();
        assertThat(found).hasSize(5);
        assertThat(found.get(EarlierSnack.MAX_OFTEN - 1)).startsWith("often ");
        assertThat(found.get(EarlierSnack.MAX_OFTEN)).startsWith("Snack ");
    }

    @Test
    public void carbsLoggedWithoutAFoodAreNotListed() {
        final MealSummary carbs = new MealSummary("Snack", 10);
        carbs.mealTime = "snack";
        repository.saveMeal(carbs);
        assertThat(found()).isEmpty();
    }
}

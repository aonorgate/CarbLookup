package com.eveningoutpost.dexdrip.carblookup;

import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.DAY;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.item;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.meal;
import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class UsualFoodTest extends RobolectricTestWithConfig {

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

    private List<String> usual(final String mealTime) {
        final List<String> names = new ArrayList<>();
        for (final UsualFood food : UsualFood.find(repository, mealTime, NOW)) {
            names.add(food.describe(xdrip.getAppContext()).replace("\n", ", "));
        }
        return names;
    }

    private void log(final String mealTime, final int daysAgo, final String food, final double carbs) {
        repository.saveMeal(meal(mealTime, NOW - daysAgo * DAY, item(food, carbs)));
    }

    @Test
    public void mostUsedFirstThenMostRecentWithTheLastPortion() {
        log("breakfast", 9, "Toast", 20);
        log("breakfast", 8, "Toast", 22);
        log("breakfast", 7, "Eggs", 1);
        log("breakfast", 6, "Porridge", 30);
        log("breakfast", 5, "Eggs", 2);
        log("breakfast", 4, "porridge ", 35);
        log("breakfast", 3, "Toast", 24);
        log("breakfast", 2, "Croissant", 28);
        assertThat(usual("breakfast")).containsExactly(
                "Toast, 24 g carbs", "porridge, 35 g carbs", "Eggs, 2 g carbs").inOrder();
        assertThat(usual("lunch")).isEmpty();
    }

    @Test
    public void aRepeatedSetIsOneMeal() {
        repository.saveMeal(meal("lunch", NOW - 3 * DAY, item("Soup", 15), item("Bread", 20)));
        repository.saveMeal(meal("lunch", NOW - 2 * DAY, item("Bread", 25), item("Soup", 15)));
        repository.saveMeal(meal("lunch", NOW - DAY, item("Soup", 15)));
        assertThat(usual("lunch")).containsExactly("Bread + Soup, 40 g carbs");
    }

    @Test
    public void atMostFourFromTheLastSixtyDays() {
        for (int i = 0; i < 6; i++) {
            log("snack", 10 + i, "Snack " + i, 10);
            log("snack", 20 + i, "Snack " + i, 10);
            log("snack", 61 + i, "Old", 10);
        }
        assertThat(usual("snack")).hasSize(4);
        assertThat(usual("snack").get(0)).startsWith("Snack 0");
    }

    @Test
    public void mealsLoggedWithoutATypeGoByTheClock() {
        final Calendar morning = Calendar.getInstance();
        morning.setTimeInMillis(NOW - DAY);
        morning.set(Calendar.HOUR_OF_DAY, 8);
        repository.saveMeal(meal("any", morning.getTimeInMillis(), item("Pancakes", 40)));
        log("breakfast", 5, "Pancakes", 45);
        log("dinner", 5, "Pasta", 60);
        log("dinner", 6, "Pasta", 60);
        assertThat(usual("breakfast")).containsExactly("Pancakes, 40 g carbs");
        assertThat(usual("any")).containsExactly("Pancakes, 40 g carbs", "Pasta, 60 g carbs");
    }

    @Test
    public void longNamesAreShortened() {
        final String name = "Slow cooked beef casserole with dumplings and mash";
        log("dinner", 1, name, 60);
        log("dinner", 2, name, 60);
        assertThat(usual("dinner")).containsExactly("Slow cooked beef casserole with dumplin…, 60 g carbs");
    }

    @Test
    public void carbsLoggedWithoutAFoodAreNotAUsualFood() {
        repository.saveMeal(new MealSummary("Snack", 10));
        repository.saveMeal(new MealSummary("Snack", 10));
        assertThat(usual("any")).isEmpty();
    }
}

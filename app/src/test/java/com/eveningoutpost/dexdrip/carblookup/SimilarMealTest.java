package com.eveningoutpost.dexdrip.carblookup;

import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.DAY;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.HOUR;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.LONG_ACTING;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.MINUTE;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.RAPID;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.dose;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.item;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.meal;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.reading;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.readingsAfter;
import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SimilarMealTest extends RobolectricTestWithConfig {

    private final long now = JoH.tsl();
    private final long lastTime = now - 2 * DAY;
    private CarbLookupDatabase database;
    private MealRepository repository;

    @Before
    public void setUpHistory() {
        MealHistoryFixture.reset();
        database = CarbLookupDatabase.createInMemoryInstance(RuntimeEnvironment.getApplication());
        repository = new MealRepository(database);
    }

    @After
    public void closeDatabase() {
        MealHistoryFixture.restore();
        database.close();
    }

    private static List<MealItem> eating(final String food, final double carbs) {
        return Collections.singletonList(item(food, carbs));
    }

    private SimilarMeal find(final String food, final double carbs, final String mealTime) {
        return SimilarMeal.find(repository, eating(food, carbs), carbs, mealTime, now);
    }

    private String describe(final SimilarMeal similar) {
        return similar.describe(xdrip.getAppContext(), now);
    }

    /** A breakfast of porridge with 5 units and good readings. */
    private MealSummary porridge(final long at) {
        final MealSummary meal = meal("breakfast", at, item("Porridge", 30));
        repository.saveMeal(meal);
        dose(at + 1000, 5, RAPID);
        readingsAfter(at);
        return meal;
    }

    @Test
    public void describesDoseAndGlucose() {
        porridge(lastTime);
        final String day = new SimpleDateFormat("EEE", Locale.getDefault()).format(new Date(lastTime));
        assertThat(describe(find("Porridge", 30, "breakfast"))).isEqualTo(
                "Last similar breakfast (" + day + "): 30 g, 5 U\n6.9 → peak 15.1 → 6.2 after 4 h");
    }

    @Test
    public void namesExerciseThatCouldHaveChangedIt() {
        porridge(lastTime);
        HealthEvent.exercise(HealthEvent.Effort.HARD, 45, lastTime - 60 * 60_000L).save();
        assertThat(describe(find("Porridge", 30, "breakfast"))).endsWith(". Exercise around then");
    }

    @Test
    public void usesTheChosenGlucoseUnits() {
        Pref.setString("units", "mgdl");
        porridge(lastTime);
        assertThat(describe(find("Porridge", 30, "breakfast"))).contains("124 → peak 272 → 112 after 4 h");
    }

    @Test
    public void olderThanAWeek_showsTheDate() {
        final long at = now - 20 * DAY;
        porridge(at);
        assertThat(describe(find("Porridge", 30, "breakfast"))).contains(
                "(" + new SimpleDateFormat("d MMM", Locale.getDefault()).format(new Date(at)) + ")");
    }

    @Test
    public void sameFoodWinsOverANewerMealOfTheSameType() {
        porridge(lastTime);
        final long newer = now - DAY;
        repository.saveMeal(meal("breakfast", newer, item("Toast", 30)));
        dose(newer, 7, RAPID);
        readingsAfter(newer);
        assertThat(find("Porridge", 30, "breakfast").units).isEqualTo(5.0);
        assertThat(find("Eggs", 30, "breakfast").units).isEqualTo(7.0);
        assertThat(find("Eggs", 30, "lunch")).isNull();
        assertThat(find("Eggs", 30, "any")).isNull();
    }

    @Test
    public void sameFoodMatchesAtAnotherMealType() {
        porridge(lastTime);
        assertThat(find(" porridge ", 30, "snack").units).isEqualTo(5.0);
    }

    @Test
    public void barcodeDecidesWhenBothHaveOne() {
        final MealItem a = item("Oats", 30);
        final MealItem b = item("Porridge oats", 30);
        a.barcode = "501";
        b.barcode = "501";
        assertThat(SimilarMeal.sameFood(a, b)).isTrue();
        b.barcode = "502";
        b.productName = "Oats";
        assertThat(SimilarMeal.sameFood(a, b)).isFalse();
        b.barcode = null;
        assertThat(SimilarMeal.sameFood(a, b)).isTrue();
    }

    @Test
    public void carbsMustBeWithinAQuarter() {
        porridge(lastTime);
        assertThat(find("Porridge", 40, "breakfast")).isNotNull();
        assertThat(find("Porridge", 24, "breakfast")).isNotNull();
        assertThat(find("Porridge", 41, "breakfast")).isNull();
        assertThat(find("Porridge", 23, "breakfast")).isNull();
        assertThat(find("Porridge", 0, "breakfast")).isNull();
    }

    @Test
    public void tooRecentOrTooOldIsIgnored() {
        porridge(now - 3 * HOUR);
        porridge(now - 91 * DAY);
        assertThat(find("Porridge", 30, "breakfast")).isNull();
    }

    @Test
    public void needsARapidDoseNearTheMeal() {
        repository.saveMeal(meal("breakfast", lastTime, item("Porridge", 30)));
        readingsAfter(lastTime);
        dose(lastTime, 14, LONG_ACTING);
        dose(lastTime - 31 * MINUTE, 5, RAPID);
        dose(lastTime + 61 * MINUTE, 5, RAPID);
        assertThat(find("Porridge", 30, "breakfast")).isNull();
        dose(lastTime + 60 * MINUTE, 2, RAPID);
        dose(lastTime - 30 * MINUTE, 3, RAPID);
        assertThat(find("Porridge", 30, "breakfast").units).isEqualTo(5.0);
    }

    @Test
    public void skipsAPenScannedDoseAndUsesTheMealBefore() {
        porridge(lastTime);
        final long newer = now - DAY;
        repository.saveMeal(meal("breakfast", newer, item("Porridge", 30)));
        readingsAfter(newer);
        final Treatments scanned = dose(newer, 9, RAPID);
        scanned.enteredBy = "xDrip NFC scan @ 08:00";
        scanned.save();
        assertThat(find("Porridge", 30, "breakfast").units).isEqualTo(5.0);
    }

    @Test
    public void needsReadingsAtBothEnds() {
        repository.saveMeal(meal("breakfast", lastTime, item("Porridge", 30)));
        dose(lastTime, 5, RAPID);
        reading(lastTime + 14 * MINUTE, 7);
        assertThat(find("Porridge", 30, "breakfast")).isNull();
        reading(lastTime + 4 * HOUR + 16 * MINUTE, 7);
        assertThat(find("Porridge", 30, "breakfast")).isNull();
        reading(lastTime + 4 * HOUR + 14 * MINUTE, 8);
        assertThat(describe(find("Porridge", 30, "breakfast"))).contains("7.0 → peak 8.0 → 8.0 after 4 h");
    }

    @Test
    public void saysWhatElseHappened() {
        final MealSummary meal = porridge(lastTime);
        final Treatments own = Treatments.create(30, 0, null, lastTime + 1, "own-carbs");
        repository.deleteMeal(meal.id);
        meal.treatmentUuid = own.uuid;
        repository.saveMeal(meal);
        assertThat(describe(find("Porridge", 30, "breakfast"))).endsWith("after 4 h");

        reading(lastTime + 3 * HOUR, 3.8);
        dose(lastTime + 2 * HOUR, 2, RAPID);
        Treatments.create(10, 0, null, lastTime + 3 * HOUR, "later-carbs");
        final SimilarMeal similar = find("Porridge", 30, "breakfast");
        assertThat(similar.units).isEqualTo(5.0);
        assertThat(describe(similar)).endsWith("after 4 h. Extra dose later. More food later. Went low");
    }
}

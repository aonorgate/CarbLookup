package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.carblookup.model.FavoriteItem;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;

import org.junit.Test;

public class FavoriteQuickLogTest {

    @Test
    public void mealTime_followsTheTimeOfDay() {
        assertThat(MealType.KEYS[MealType.indexForHour(7)]).isEqualTo("breakfast");
        assertThat(MealType.KEYS[MealType.indexForHour(12)]).isEqualTo("lunch");
        assertThat(MealType.KEYS[MealType.indexForHour(18)]).isEqualTo("dinner");
        assertThat(MealType.KEYS[MealType.indexForHour(15)]).isEqualTo("snack");
        assertThat(MealType.KEYS[MealType.indexForHour(23)]).isEqualTo("snack");
    }

    @Test
    public void mealItem_usesThePortionGiven() {
        FavoriteItem f = new FavoriteItem();
        f.id = 3;
        f.productName = "Weetabix";
        f.carbsPer100g = 68.6;
        f.defaultPortionGrams = 37.5;
        MealItem item = FavoriteQuickLog.toMealItem(f, 50);

        assertThat(item.portionGrams).isEqualTo(50.0);
        assertThat(item.carbsForPortion).isWithin(0.01).of(34.3);
        assertThat(item.favoriteId).isEqualTo(3L);
        assertThat(item.productName).isEqualTo("Weetabix");
    }

    @Test
    public void grams_onlyAcceptsARealPortion() {
        assertThat(FavoriteQuickLog.parseGrams("40")).isEqualTo(40.0);
        assertThat(FavoriteQuickLog.parseGrams(" 37,5 ")).isEqualTo(37.5);
        assertThat(FavoriteQuickLog.parseGrams("")).isEqualTo(0.0);
        assertThat(FavoriteQuickLog.parseGrams("0")).isEqualTo(0.0);
        assertThat(FavoriteQuickLog.parseGrams("-5")).isEqualTo(0.0);
        assertThat(FavoriteQuickLog.parseGrams("abc")).isEqualTo(0.0);
    }
}

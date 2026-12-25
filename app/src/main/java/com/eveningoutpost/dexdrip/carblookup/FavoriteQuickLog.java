package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.carblookup.utils.DecimalInput;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.model.FavoriteItem;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.carblookup.utils.CarbLookupCalculator;

import java.util.Calendar;
import java.util.Locale;

/**
 * Logging a favourite straight from the favourites list, without the meal page. Builds the same
 * meal item and meal time as adding the favourite to a meal and saving it would.
 */
final class FavoriteQuickLog {

    static final String[] MEAL_KEYS = {"any", "breakfast", "lunch", "dinner", "snack"};
    static final int[] MEAL_NAMES = {R.string.carblookup_meal_name_generic, R.string.carblookup_filter_breakfast,
            R.string.carblookup_filter_lunch, R.string.carblookup_filter_dinner, R.string.carblookup_filter_snack};

    private FavoriteQuickLog() {
    }

    /** Index into {@link #MEAL_KEYS} for the time of day; the meal page picks its default the same way. */
    static int mealTimeIndexForHour(final int hour) {
        if (hour >= 5 && hour < 10) return 1;
        if (hour >= 11 && hour < 14) return 2;
        if (hour >= 17 && hour < 21) return 3;
        return 4;
    }

    /** The meal's type; one saved as "any" goes by its time of day. */
    static String mealTimeKey(final MealSummary meal) {
        if (meal.mealTime != null && !meal.mealTime.equals(MEAL_KEYS[0])) return meal.mealTime;
        final Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(meal.savedAt);
        return MEAL_KEYS[mealTimeIndexForHour(calendar.get(Calendar.HOUR_OF_DAY))];
    }

    /** The name to show for one of {@link #MEAL_KEYS}. */
    static int mealName(final String mealKey) {
        for (int i = 0; i < MEAL_KEYS.length; i++) {
            if (MEAL_KEYS[i].equals(mealKey)) return MEAL_NAMES[i];
        }
        return MEAL_NAMES[0];
    }

    static MealItem toMealItem(final FavoriteItem favorite, final double portionGrams) {
        final MealItem item = new MealItem();
        item.productName = favorite.productName;
        item.brand = favorite.brand;
        item.barcode = favorite.barcode;
        item.carbsPer100g = favorite.carbsPer100g;
        item.portionGrams = portionGrams;
        item.carbsForPortion = CarbLookupCalculator.calculateCarbs(favorite.carbsPer100g, portionGrams);
        item.favoriteId = favorite.id;
        return item;
    }

    /** Grams typed in the confirm box, or 0 if it isn't a usable portion. */
    static double parseGrams(final String text) {
        try {
            final double grams = DecimalInput.parse(text);
            return grams > 0 && grams < 10000 ? grams : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static String number(final double value) {
        return value == Math.rint(value)
                ? String.format(Locale.getDefault(), "%.0f", value)
                : String.format(Locale.getDefault(), "%.1f", value);
    }
}

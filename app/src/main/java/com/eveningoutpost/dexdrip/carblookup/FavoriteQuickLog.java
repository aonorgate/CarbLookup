package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.carblookup.utils.DecimalInput;
import com.eveningoutpost.dexdrip.carblookup.model.FavoriteItem;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.carblookup.utils.CarbLookupCalculator;

import java.util.Locale;

/**
 * Logging a favourite straight from the favourites list, without the meal page. Builds the same
 * meal item and meal time as adding the favourite to a meal and saving it would.
 */
final class FavoriteQuickLog {

    private FavoriteQuickLog() {
    }

    static MealItem toMealItem(final FavoriteItem favorite, final double portionGrams) {
        final MealItem item = new MealItem();
        item.productName = favorite.productName;
        item.brand = favorite.brand;
        item.barcode = favorite.barcode;
        item.carbsPer100g = favorite.carbsPer100g;
        item.portionGrams = portionGrams;
        item.portionSizeGrams = favorite.defaultPortionGrams;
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

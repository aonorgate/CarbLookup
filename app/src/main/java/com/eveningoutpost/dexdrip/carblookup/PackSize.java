package com.eveningoutpost.dexdrip.carblookup;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What a pack says about its size, e.g. "6 x 25 g" with a serving of "1 bag (25g)". */
final class PackSize {

    // the unit must be a whole word: "1 large egg" is not one litre, "1 glass" is not one gram
    private static final String AMOUNT = "(\\d+(?:\\.\\d+)?)\\s*(kg|gms?|grs?|g|mg|ml|l|grams?|milligrams?|kilograms?|milliliters?|millilitres?|liters?|litres?)(?![a-z])";
    private static final Pattern AMOUNT_PATTERN = Pattern.compile(AMOUNT);
    private static final Pattern MULTIPLIED_AMOUNT_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*[x×]\\s*" + AMOUNT);

    /** Both 0 when not known. */
    final double servingGrams;
    final double servings;

    PackSize(final String quantity, final String serving) {
        final double packGrams = grams(quantity);
        servingGrams = grams(serving);
        servings = packGrams > 0 && servingGrams > 0 ? Math.round(packGrams / servingGrams * 10.0) / 10.0 : 0;
    }

    /** The first amount in the text, counting 1 ml as 1 g; 0 when there is none. */
    static double grams(final String text) {
        if (text == null) return 0;
        final String normalized = text.toLowerCase(Locale.US).replace(',', '.');
        final Matcher multiplied = MULTIPLIED_AMOUNT_PATTERN.matcher(normalized);
        if (multiplied.find()) {
            return Double.parseDouble(multiplied.group(1))
                    * toGrams(Double.parseDouble(multiplied.group(2)), multiplied.group(3));
        }
        final Matcher single = AMOUNT_PATTERN.matcher(normalized);
        return single.find() ? toGrams(Double.parseDouble(single.group(1)), single.group(2)) : 0;
    }

    private static double toGrams(final double amount, final String unit) {
        if (unit.startsWith("k") || unit.startsWith("l")) return amount * 1000; // kilograms, litres
        if (unit.equals("mg") || unit.startsWith("milligram")) return amount / 1000;
        return amount;
    }
}

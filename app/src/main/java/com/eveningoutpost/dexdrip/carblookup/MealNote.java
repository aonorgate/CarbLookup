package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.carblookup.model.MealItem;

import java.util.List;
import java.util.Locale;

/**
 * Short treatment note for a logged meal, uploaded to Nightscout with the carbs, e.g.
 * "Meal: Breakfast 09:15 | Weetabix 37g 26C; Semi-skimmed milk 150g 7C | GL 12 | Estimated | with banana".
 * Items are listed largest carbs first and the note is kept under {@link #MAX_LENGTH}.
 */
final class MealNote {

    static final int MAX_LENGTH = 250;
    private static final String PREFIX = "Meal: ";

    private MealNote() {
    }

    static String build(final String mealName, final List<MealItem> items, final boolean estimated, final String userNotes) {
        final StringBuilder note = new StringBuilder(PREFIX);
        note.append(clean(mealName).isEmpty() ? "Meal" : clean(mealName));

        final String extra = clean(userNotes);
        final String gl = glText(items);
        // what must always fit after the item list
        final String tail = (gl.isEmpty() ? "" : " | " + gl) + (estimated ? " | " + Estimated.WORD : "")
                + (extra.isEmpty() ? "" : " | " + extra);

        if (items != null && !items.isEmpty()) {
            final List<MealItem> sorted = new java.util.ArrayList<>(items);
            java.util.Collections.sort(sorted, (a, b) -> Double.compare(b.carbsForPortion, a.carbsForPortion));
            note.append(" | ");
            int shown = 0;
            for (final MealItem item : sorted) {
                final String text = itemText(item);
                final int remaining = sorted.size() - shown - 1;
                final String more = remaining > 0 ? String.format(Locale.US, "; +%d more", remaining) : "";
                if (shown > 0 && note.length() + 2 + text.length() + more.length() + tail.length() > MAX_LENGTH) {
                    note.append(String.format(Locale.US, "; +%d more", sorted.size() - shown));
                    break;
                }
                if (shown > 0) note.append("; ");
                note.append(text);
                shown++;
            }
        }
        note.append(tail);
        return note.length() > MAX_LENGTH ? note.substring(0, MAX_LENGTH - 1) + "…" : note.toString();
    }

    private static String itemText(final MealItem item) {
        final String name = clean(item.productName).isEmpty() ? "Item" : clean(item.productName);
        final StringBuilder text = new StringBuilder(name);
        if (item.portionGrams > 0) {
            text.append(' ').append(Math.round(item.portionGrams)).append('g');
        }
        text.append(' ').append(number(item.carbsForPortion)).append('C');
        return text.toString();
    }

    private static String glText(final List<MealItem> items) {
        if (items == null) return "";
        double gl = 0;
        for (final MealItem item : items) {
            if (item.glEstimate > 0) gl += item.glEstimate;
        }
        return gl > 0 ? "GL " + Math.round(gl) : "";
    }

    private static String number(final double value) {
        final double tenths = Math.round(value * 10) / 10.0;
        return tenths == Math.rint(tenths)
                ? String.valueOf(Math.round(tenths))
                : String.format(Locale.US, "%.1f", tenths);
    }

    // keep the note on one line and free of the separators it uses
    private static String clean(final String text) {
        if (text == null) return "";
        return text.replaceAll("[\\r\\n|;]+", " ").replaceAll("\\s+", " ").trim();
    }
}

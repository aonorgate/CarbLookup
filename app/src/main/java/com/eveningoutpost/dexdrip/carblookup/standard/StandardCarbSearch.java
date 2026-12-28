package com.eveningoutpost.dexdrip.carblookup.standard;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Finds common foods in every group by any part of their name, or their group's. */
public final class StandardCarbSearch {

    private StandardCarbSearch() {
    }

    /** Names that start with the text come first, then other names, then foods matched by their group. */
    public static List<StandardCarbItem> find(final List<StandardCarbItem> foods, final String query) {
        final String text = simplify(query);
        final List<StandardCarbItem> starting = new ArrayList<>();
        if (text.isEmpty()) return starting;
        final String[] words = text.split(" ");
        final List<StandardCarbItem> named = new ArrayList<>();
        final List<StandardCarbItem> grouped = new ArrayList<>();
        for (final StandardCarbItem food : foods) {
            final String name = simplify(food.name);
            if (name.startsWith(text)) {
                starting.add(food);
            } else if (containsAll(name, words)) {
                named.add(food);
            } else if (containsAll(name + " " + simplify(food.category.label()), words)) {
                grouped.add(food);
            }
        }
        starting.addAll(named);
        starting.addAll(grouped);
        return starting;
    }

    private static boolean containsAll(final String text, final String[] words) {
        for (final String word : words) {
            if (!text.contains(word)) return false;
        }
        return true;
    }

    /** Lower case, without accents, and with a single space for anything that isn't a letter or number. */
    private static String simplify(final String text) {
        return Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}%]+", " ")
                .trim();
    }
}

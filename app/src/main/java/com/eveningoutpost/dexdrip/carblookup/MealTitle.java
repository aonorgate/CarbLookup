package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a meal is called: a title that was typed, or one made from its foods, such as
 * "Weetabix, milk and banana". Only typed titles are saved. Every other meal is saved under its
 * type and clock time, "Dinner 17:15", and its title is worked out whenever it is shown, so meals
 * logged before there were titles get one too.
 */
final class MealTitle {

    static final int MAX_LENGTH = 60;
    private static final int MAX_FOODS = 3;
    private static final int SHORTEST_NAME = 8;

    private static final Pattern CLOCK_NAME = Pattern.compile("^(.+) \\d{1,2}:\\d{2}$");
    // "500g", "(500 g)", "- 6 x 25g", "2 pack"
    private static final Pattern PACK_SIZE = Pattern.compile(
            "[\\s,(\\-]+(\\d+\\s*x\\s*)?\\d+([.,]\\d+)?\\s*(g|kg|mg|ml|cl|l|oz|lb|pack|pk)\\)?$",
            Pattern.CASE_INSENSITIVE);

    private MealTitle() {
    }

    /** The name a meal without a typed title is saved under, e.g. "Dinner 17:15". */
    static String clockName(final Context context, final String mealKey, final long timestamp) {
        return context.getString(R.string.carblookup_meal_name_format,
                context.getString(FavoriteQuickLog.mealName(mealKey)), ClockTime.format(timestamp));
    }

    /** The title to show for a meal. Its items must be loaded. */
    static String of(final Context context, final MealSummary meal) {
        if (typed(context, meal) != null) return meal.name;
        final String foods = fromFoods(context, meal.items);
        return foods != null ? foods : meal.name;
    }

    /** The title that was typed, or the recipe's name; null when the meal has neither. */
    static String typed(final Context context, final MealSummary meal) {
        return meal.name == null || meal.name.trim().isEmpty() || isClockName(context, meal.name) ? null : meal.name;
    }

    private static boolean isClockName(final Context context, final String name) {
        final Matcher matcher = CLOCK_NAME.matcher(name.trim());
        if (!matcher.matches()) return false;
        for (final int type : FavoriteQuickLog.MEAL_NAMES) {
            if (context.getString(type).equals(matcher.group(1))) return true;
        }
        return false;
    }

    /** Null when no item has a usable name. */
    static String fromFoods(final Context context, final List<MealItem> items) {
        final List<String> names = foodNames(context, items);
        if (names.isEmpty()) return null;
        // shorten only as much as it takes, the longest names first
        String title = join(context, names, MAX_LENGTH);
        for (int longest = MAX_LENGTH - 1; title.length() > MAX_LENGTH && longest >= SHORTEST_NAME; longest--) {
            title = join(context, names, longest);
        }
        return title;
    }

    /** Most carbs first, each food once. */
    private static List<String> foodNames(final Context context, final List<MealItem> items) {
        final List<String> names = new ArrayList<>();
        if (items == null) return names;
        final List<MealItem> sorted = new ArrayList<>(items);
        Collections.sort(sorted, (a, b) -> Double.compare(b.carbsForPortion, a.carbsForPortion));
        final String unnamed = context.getString(R.string.carblookup_manual_item_name);
        for (final MealItem item : sorted) {
            final String name = tidy(item.productName, item.brand);
            if (!name.isEmpty() && !name.equalsIgnoreCase(unnamed) && !containsIgnoringCase(names, name)) {
                names.add(name);
            }
        }
        return names;
    }

    private static boolean containsIgnoringCase(final List<String> names, final String name) {
        for (final String known : names) {
            if (known.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private static String join(final Context context, final List<String> names, final int longest) {
        final int shown = Math.min(MAX_FOODS, names.size());
        final int more = names.size() - shown;
        String title = shorten(names.get(0), longest);
        for (int i = 1; i < shown; i++) {
            final boolean last = i == shown - 1 && more == 0;
            title = context.getString(last ? R.string.carblookup_title_and_format : R.string.carblookup_title_comma_format,
                    title, midSentence(shorten(names.get(i), longest)));
        }
        return more > 0 ? context.getString(R.string.carblookup_title_more_format, title, more) : title;
    }

    /** Without extra spaces, or the brand and pack size that food databases add. */
    static String tidy(final String productName, final String brand) {
        String name = oneLine(productName);
        name = withoutPackSize(name);
        final String maker = oneLine(brand == null ? null : brand.split(",")[0]);
        if (!maker.isEmpty() && name.length() > maker.length() + 1) {
            final int rest = name.length() - maker.length();
            if (name.regionMatches(true, 0, maker + " ", 0, maker.length() + 1)) {
                name = name.substring(maker.length() + 1);
            } else if (name.regionMatches(true, rest, maker, 0, maker.length())
                    && !Character.isLetterOrDigit(name.charAt(rest - 1))) {
                name = name.substring(0, rest);
            }
            name = withoutPackSize(name.replaceAll("^[\\s,(\\-]+|[\\s,(\\-]+$", ""));
        }
        return name.isEmpty() ? name : name.substring(0, 1).toUpperCase(Locale.getDefault()) + name.substring(1);
    }

    private static String withoutPackSize(final String name) {
        return PACK_SIZE.matcher(name).replaceFirst("").trim();
    }

    /** One line, with single spaces. */
    static String oneLine(final String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").trim();
    }

    /** Cut at a word, unless the first word alone is too long. */
    private static String shorten(final String name, final int longest) {
        if (name.length() <= longest) return name;
        final int space = name.lastIndexOf(' ', longest);
        return name.substring(0, space > 0 ? space : longest).replaceAll("[\\s,(&\\-]+$", "");
    }

    /** "Milk" becomes "milk"; names with other capitals, such as "Kit Kat" or "BBQ sauce", are left alone. */
    private static String midSentence(final String name) {
        final String rest = name.substring(1);
        return rest.equals(rest.toLowerCase(Locale.getDefault()))
                ? name.substring(0, 1).toLowerCase(Locale.getDefault()) + rest : name;
    }
}

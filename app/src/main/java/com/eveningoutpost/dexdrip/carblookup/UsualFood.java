package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A food, or a set of foods, that is often logged at one meal, with its portions from last time. */
final class UsualFood {

    static final int MAX_SHOWN = 4;
    private static final int MIN_USES = 2;
    private static final int MAX_NAME_LENGTH = 40;
    private static final long HISTORY_MS = 60 * Constants.DAY_IN_MS;

    final MealSummary lastMeal;
    private int uses = 1;

    private UsualFood(final MealSummary lastMeal) {
        this.lastMeal = lastMeal;
    }

    /** Most often used first, then most recent. Any meal type counts when mealTime is "any". */
    static List<UsualFood> find(final MealRepository repository, final String mealTime, final long now) {
        final Map<String, UsualFood> byItems = new LinkedHashMap<>();
        for (final MealSummary meal : repository.getMealsWithItemsSince(now - HISTORY_MS)) { // newest first
            final String key = itemsKey(meal);
            if (key == null || !isMealTime(meal, mealTime)) continue;
            final UsualFood known = byItems.get(key);
            if (known == null) {
                byItems.put(key, new UsualFood(meal));
            } else {
                known.uses++;
            }
        }
        final List<UsualFood> usual = new ArrayList<>(byItems.values());
        usual.removeIf(food -> food.uses < MIN_USES);
        Collections.sort(usual, (a, b) -> Integer.compare(b.uses, a.uses)); // keeps the newest first in a tie
        return new ArrayList<>(usual.subList(0, Math.min(MAX_SHOWN, usual.size())));
    }

    private static boolean isMealTime(final MealSummary meal, final String mealTime) {
        return mealTime.equals(FavoriteQuickLog.MEAL_KEYS[0])
                || mealTime.equals(FavoriteQuickLog.mealTimeKey(meal));
    }

    /** The same for the same foods in any order and any portions; null without food names. */
    private static String itemsKey(final MealSummary meal) {
        if (meal.items == null || meal.items.isEmpty()) return null;
        final List<String> foods = new ArrayList<>();
        for (final MealItem item : meal.items) {
            if (item.productName == null || item.productName.trim().isEmpty()) return null;
            final boolean hasBarcode = item.barcode != null && !item.barcode.trim().isEmpty();
            foods.add(hasBarcode ? item.barcode.trim() : item.productName.trim().toLowerCase(Locale.ROOT));
        }
        Collections.sort(foods);
        return String.join("\n", foods);
    }

    /** e.g. "Porridge + Banana" and, on the next line, "45 g carbs". */
    String describe(final Context context) {
        final StringBuilder text = new StringBuilder();
        for (final MealItem item : lastMeal.items) {
            if (text.length() > 0) text.append(" + ");
            text.append(item.productName.trim());
        }
        if (text.length() > MAX_NAME_LENGTH) { // leaves room for the carbs
            text.setLength(MAX_NAME_LENGTH - 1);
            text.append('…');
        }
        return text + "\n" + context.getString(R.string.carblookup_quick_log_carbs_format,
                FavoriteQuickLog.number(lastMeal.totalCarbs));
    }
}

package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A snack logged before, of one food or a set of them, with its portions from last time. */
final class EarlierSnack {

    static final int MAX_OFTEN = 3, MAX_SHOWN = 50;
    private static final int OFTEN_USES = 2;
    private static final long HISTORY_MS = 180 * Constants.DAY_IN_MS;
    private static final int NEAR_MINUTES = 120, DAY_MINUTES = 24 * 60;

    final MealSummary last;
    /** Logged at least twice around this time of day, and one of the few most often logged then. */
    boolean often;
    private int usesNearNow;

    private EarlierSnack(final MealSummary last) {
        this.last = last;
    }

    /** Those often logged around this time of day first, then the rest, newest first. */
    static List<EarlierSnack> find(final MealRepository repository, final long now) {
        final Map<String, EarlierSnack> byItems = new LinkedHashMap<>();
        for (final MealSummary meal : repository.getMealsWithItemsSince(now - HISTORY_MS)) { // newest first
            final String key = itemsKey(meal);
            if (key == null || !MealType.SNACK.equals(MealType.of(meal))) continue;
            final EarlierSnack snack = byItems.computeIfAbsent(key, k -> new EarlierSnack(meal));
            if (isNear(meal.savedAt, now)) snack.usesNearNow++;
        }
        final List<EarlierSnack> often = new ArrayList<>();
        for (final EarlierSnack snack : byItems.values()) if (snack.usesNearNow >= OFTEN_USES) often.add(snack);
        Collections.sort(often, (a, b) -> Integer.compare(b.usesNearNow, a.usesNearNow)); // keeps the newest first in a tie
        final List<EarlierSnack> snacks = new ArrayList<>(often.subList(0, Math.min(MAX_OFTEN, often.size())));
        for (final EarlierSnack snack : snacks) snack.often = true;
        for (final EarlierSnack snack : byItems.values()) {
            if (!snack.often && snacks.size() < MAX_SHOWN) snacks.add(snack);
        }
        return snacks;
    }

    private static boolean isNear(final long time, final long now) {
        final int apart = Math.abs(minuteOfDay(time) - minuteOfDay(now));
        return Math.min(apart, DAY_MINUTES - apart) <= NEAR_MINUTES;
    }

    private static int minuteOfDay(final long time) {
        final Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(time);
        return calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE);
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
}

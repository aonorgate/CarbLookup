package com.eveningoutpost.dexdrip.carblookup;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;

/**
 * Looks for patterns in a month that are worth acting on, by fixed rules. At most three are given,
 * the most important first.
 *
 * Safety: it never gives a dose, and it never suggests more insulin where there were lows. It always
 * uses the usual limits for lows, whatever ranges were chosen for the figures. It is for the monthly
 * summary only: nothing here may feed a page where a dose is entered.
 */
final class MonthlyAdvice {

    enum Rule {
        LOWS_SAME_TIME(true), LOWS_SERIOUS(true), OVERNIGHT_FALL(true), OVERNIGHT_RISE(true), RATIO(true),
        /** Something pointed to more insulin, but there were lows. */
        LOWS_FIRST(true),
        LATE_DOSES(false), UNDOSED_MEALS(false), SAME_FOOD(false);

        /** Changes an insulin amount, so it is one to discuss and not to try. */
        final boolean forClinic;

        Rule(final boolean forClinic) {
            this.forClinic = forClinic;
        }
    }

    static final class Item {
        final Rule rule;
        /** Well past what the rule needs, or only just. */
        final boolean clear;
        /** How many days, nights, meals or times, and out of how many. */
        final int count, of;
        int meal = -1;
        /** Lows at the same time: minutes after midnight. */
        int fromMinute, toMinute;
        /** Lows at the same time: how many had rapid insulin in the 4 hours before, of those with reliable doses, and how many followed exercise or alcohol. */
        int withRapid, dosesKnown, afterEvent;
        /** Changes in mmol/L, percentages, or ratios in grams for a unit. */
        double value, compared;
        boolean comparedIsAgreed;
        String food;
        /** Only days after the long acting dose changed were used, or 0. */
        long since;

        private Item(final Rule rule, final boolean clear, final int count, final int of) {
            this.rule = rule;
            this.clear = clear;
            this.count = count;
            this.of = of;
        }
    }

    static final int MOST = 3;
    static final int DAYS_OF_READINGS = 14, COVERAGE = 70;
    static final int LOW_DAYS = 3, VERY_LOW_DAYS = 2, TIME_LOW = 4;
    /** Lows on this many days rule out more insulin. */
    static final int LOW_DAYS_FOR_NO_INCREASE = 2;
    static final int NIGHTS = 5, MEALS = 5, FOODS = 3;
    /** Of the lows, or with 8 or more of them some two hours would hold three by chance in half of all months. */
    static final double LOW_SHARE = 0.4;
    static final double NIGHT_SHARE = 0.7, FOOD_SHARE = 0.5;
    static final double BIG_NIGHT = 2, BIG_RISE = 4, RATIO_GAP = 0.2, UNDOSED_GRAMS = 20;
    static final int SAME_TIME_MINUTES = 120;

    private static final long MINUTE = 60_000L, HOUR = 60 * MINUTE;
    /** Rapid insulin and food are taken to have mostly finished after this. */
    private static final long SETTLED = 4 * HOUR;
    /** A dose logged a few minutes after its meal may only have been logged later, not taken later. */
    private static final long LATE = 10 * MINUTE;
    private static final long LOW_AFTER_MEAL = 5 * HOUR;
    private static final int NIGHT_ENDS = 6;

    /** Too few days with readings to say anything. */
    final boolean tooLittle;
    final List<Item> items = new ArrayList<>();

    private final ClinicReport month;
    private final ClinicReport.Data data;
    private final Calendar calendar;
    private final Set<Long> lowDays;
    private final boolean seriousLows;
    private boolean increaseHeldBack;

    /**
     * @param month  the month's report, made with the usual limits
     * @param ratios projected over more days than the month, or null
     * @param agreed grams for a unit at each mealtime, or 0
     */
    MonthlyAdvice(final ClinicReport month, final ClinicReport.Data data, final RatioEstimate ratios, final double[] agreed) {
        if (!month.limits.areUsual()) throw new IllegalArgumentException("Lows need the usual limits");
        this.month = month;
        this.data = data;
        calendar = Calendar.getInstance(data.zone);
        lowDays = daysOf(month.lowStarts);
        final int veryLowDays = veryLowDays();
        final double timeLow = Math.round(month.all.allLow() * 10) / 10d; // as it is printed
        seriousLows = veryLowDays >= VERY_LOW_DAYS || timeLow >= TIME_LOW;
        tooLittle = month.readingDays < DAYS_OF_READINGS;
        if (tooLittle) return;

        lowsAtTheSameTime();
        if (seriousLows) {
            final Item item = new Item(Rule.LOWS_SERIOUS, true, veryLowDays, month.readingDays);
            item.value = timeLow;
            items.add(item);
        }
        final boolean lowsShown = !items.isEmpty();
        final boolean covered = month.coveragePercent >= COVERAGE;
        if (covered) {
            overnight();
            if (ratios != null) ratio(ratios, agreed);
            if (increaseHeldBack && !lowsShown) items.add(new Item(Rule.LOWS_FIRST, true, lowDays.size(), month.readingDays));
            lateDoses();
        }
        undosedMeals();
        sameFood();
        if (items.size() > MOST) items.subList(MOST, items.size()).clear();
    }

    // ---- lows

    private int veryLowDays() {
        final List<Long> times = new ArrayList<>();
        for (int i = 0; i < month.times.length; i++) if (month.mmol[i] < month.limits.veryLow) times.add(month.times[i]);
        return daysOf(times).size();
    }

    /** The two hours of the day with lows on the most days. */
    private void lowsAtTheSameTime() {
        List<Long> most = new ArrayList<>();
        int days = 0, from = 0;
        for (final long first : month.lowStarts) {
            final int start = minuteOfDay(first);
            final List<Long> within = new ArrayList<>(), shifted = new ArrayList<>();
            for (final long low : month.lowStarts) {
                if (minutesAfter(start, minuteOfDay(low)) > SAME_TIME_MINUTES) continue;
                within.add(low);
                shifted.add(low - start * MINUTE); // so that a window over midnight is one night
            }
            final int count = daysOf(shifted).size();
            if (count > days) {
                days = count;
                most = within;
                from = start;
            }
        }
        if (days < LOW_DAYS || days < LOW_SHARE * month.lowCount) return;
        final Item item = new Item(Rule.LOWS_SAME_TIME, days >= 2 * LOW_DAYS, days, month.readingDays);
        int last = 0;
        for (final long low : most) {
            last = Math.max(last, minutesAfter(from, minuteOfDay(low)));
            if (low - SETTLED >= data.dosesFrom) {
                item.dosesKnown++;
                if (rapidBetween(low - SETTLED, low)) item.withRapid++;
            }
            for (final HealthEvent event : data.events) {
                if (event.type != HealthEvent.Type.ILLNESS && event.affects(low, low + 1)) {
                    item.afterEvent++;
                    break;
                }
            }
        }
        item.fromMinute = from / 30 * 30;
        item.toMinute = (from + last + 29) / 30 * 30 % (24 * 60);
        if (item.toMinute == item.fromMinute) item.toMinute = (item.toMinute + 30) % (24 * 60);
        items.add(item);
    }

    /** Whether more insulin at a mealtime can be raised: not with serious lows, nor with lows on 2 days after that meal or at that time. */
    private boolean increaseAllowed(final int meal) {
        if (seriousLows) return false;
        if (meal == RatioEstimate.MEALS - 1) return lowDays.size() < LOW_DAYS_FOR_NO_INCREASE; // snacks are at any time
        final Set<Long> days = new HashSet<>();
        for (final long low : month.lowStarts) {
            final int minute = minuteOfDay(low);
            for (final ClinicReport.Meal m : month.meals) {
                if (m.type == meal && (low >= m.time && low - m.time <= LOW_AFTER_MEAL
                        || minutesAfter(minuteOfDay(m.time), minute) <= LOW_AFTER_MEAL / MINUTE)) {
                    days.add(startOfDay(low));
                    break;
                }
            }
        }
        return days.size() < LOW_DAYS_FOR_NO_INCREASE;
    }

    // ---- insulin

    /** From 4 hours after the last food or rapid insulin until 6 in the morning, on nights with at least 4 hours of that. */
    private void overnight() {
        final int periods = month.basal.size();
        final long since = periods > 1 ? month.basal.get(periods - 1).firstDay : 0;
        int nights = 0, falls = 0, rises = 0;
        double fallen = 0, risen = 0;
        for (long midnight = month.firstDay; midnight <= month.lastDay; midnight = clock(midnight, 24)) {
            final long end = clock(midnight, NIGHT_ENDS);
            final long last = lastEntry(end);
            if (midnight - SETTLED < data.dosesFrom || midnight <= since && since > 0) continue;
            if (last < clock(midnight, -24)) continue; // nothing logged all day: the night may not have been clear either
            final long start = Math.max(midnight, last + SETTLED);
            if (end - start < SETTLED || end > data.now || affectedByEvent(start, end)) continue;
            final double before = average(start, start + 30 * MINUTE), after = average(end - 30 * MINUTE, end);
            if (before == 0 || after == 0) continue;
            nights++;
            if (before - after > BIG_NIGHT) {
                falls++;
                fallen += before - after;
            } else if (after - before > BIG_NIGHT && !wentLow(start, end)) { // after a low it rises by itself
                rises++;
                risen += after - before;
            }
        }
        final boolean fall = falls >= rises;
        final int count = Math.max(falls, rises);
        if (count < NIGHTS || count < NIGHT_SHARE * nights) return;
        if (!fall && (seriousLows || lowDays.size() >= LOW_DAYS_FOR_NO_INCREASE)) { // long acting insulin works all day
            increaseHeldBack = true;
            return;
        }
        final Item item = new Item(fall ? Rule.OVERNIGHT_FALL : Rule.OVERNIGHT_RISE, count >= 2 * NIGHTS, count, nights);
        item.value = (fall ? fallen : risen) / count;
        item.since = since;
        items.add(item);
    }

    /** The mealtime with the biggest difference that can be raised. */
    private void ratio(final RatioEstimate estimate, final double[] agreed) {
        Item biggest = null;
        double gap = RATIO_GAP;
        for (int m = 0; m < RatioEstimate.MEALS; m++) {
            final RatioEstimate.Ratio projected = estimate.ratios[m];
            if (projected == null) continue;
            for (final boolean isAgreed : new boolean[]{true, false}) {
                final double compared = isAgreed ? agreed[m] : month.mealtimes[m].actualRatio;
                if (compared <= 0) continue;
                final double difference = Math.abs(projected.gramsPerUnit - compared) / compared;
                if (difference <= RATIO_GAP) continue;
                if (projected.gramsPerUnit < compared && !increaseAllowed(m)) {
                    increaseHeldBack = true;
                    continue;
                }
                if (difference <= gap) continue;
                gap = difference;
                biggest = new Item(Rule.RATIO, compared < projected.low || compared > projected.high, month.mealtimes[m].dosed, month.mealtimes[m].meals);
                biggest.meal = m;
                biggest.value = projected.gramsPerUnit;
                biggest.compared = compared;
                biggest.comparedIsAgreed = isAgreed;
            }
        }
        if (biggest != null) items.add(biggest);
    }

    // ---- things to try

    private void lateDoses() {
        Item most = null;
        for (int type = 0; type < RatioEstimate.MEALS; type++) {
            int late = 0;
            double rise = 0;
            for (final ClinicReport.Meal meal : month.meals) {
                if (meal.type != type || meal.dosed < meal.time + LATE || !roseALot(meal)) continue;
                late++;
                rise += meal.rise;
            }
            // an earlier dose would make a low soon after the meal more likely
            if (late < MEALS || most != null && late <= most.count || !increaseAllowed(type)) continue;
            most = new Item(Rule.LATE_DOSES, late >= 2 * MEALS, late, month.mealtimes[type].dosed);
            most.meal = type;
            most.value = rise / late;
        }
        if (most != null) items.add(most);
    }

    private void undosedMeals() {
        int undosed = 0, all = 0;
        for (final ClinicReport.Meal meal : month.meals) {
            if (meal.grams <= UNDOSED_GRAMS || meal.startedAt > 0 && meal.startedAt < month.limits.low) continue; // treating a low
            all++;
            if (meal.units <= 0) undosed++;
        }
        if (undosed >= MEALS) items.add(new Item(Rule.UNDOSED_MEALS, undosed >= 2 * MEALS, undosed, all));
    }

    private void sameFood() {
        final TreeMap<String, List<ClinicReport.Meal>> foods = new TreeMap<>();
        for (final ClinicReport.Meal meal : month.meals) {
            if (meal.food == null || meal.food.isEmpty() || Double.isNaN(meal.rise) || affectedByEvent(meal.time, meal.time + 3 * HOUR)) continue;
            foods.computeIfAbsent(meal.food.toLowerCase(Locale.ROOT), name -> new ArrayList<>()).add(meal);
        }
        Item most = null;
        for (final List<ClinicReport.Meal> times : foods.values()) {
            int high = 0;
            double rise = 0;
            for (final ClinicReport.Meal meal : times) {
                if (meal.rise <= BIG_RISE) continue;
                high++;
                rise += meal.rise;
            }
            if (high < FOODS || high < FOOD_SHARE * times.size() || most != null && high <= most.count) continue;
            most = new Item(Rule.SAME_FOOD, high >= 2 * FOODS, high, times.size());
            most.food = times.get(0).food;
            most.value = rise / high;
        }
        if (most != null) items.add(most);
    }

    private boolean roseALot(final ClinicReport.Meal meal) {
        return meal.rise > BIG_RISE && !affectedByEvent(meal.time, meal.time + 3 * HOUR); // never for NaN
    }

    // ---- looking things up

    private boolean affectedByEvent(final long from, final long to) {
        for (final HealthEvent event : data.events) if (event.affects(from, to)) return true;
        return false;
    }

    private boolean rapidBetween(final long from, final long to) {
        for (final ClinicReport.Dose dose : data.rapid) if (dose.time >= from && dose.time < to) return true;
        return false;
    }

    /** When something was last eaten or injected before this, or 0. */
    private long lastEntry(final long before) {
        long last = 0;
        for (final ClinicReport.Carbs carbs : data.carbs) if (carbs.time < before) last = Math.max(last, carbs.time);
        for (final ClinicReport.Dose dose : data.rapid) if (dose.time < before) last = Math.max(last, dose.time);
        return last;
    }

    private boolean wentLow(final long from, final long to) {
        for (int i = ClinicReport.firstAtOrAfter(month.times, from); i < month.times.length && month.times[i] < to; i++) {
            if (month.mmol[i] < month.limits.low) return true;
        }
        return false;
    }

    /** Or 0 without readings. */
    private double average(final long from, final long to) {
        double sum = 0;
        int count = 0;
        for (int i = ClinicReport.firstAtOrAfter(month.times, from); i < month.times.length && month.times[i] < to; i++, count++) sum += month.mmol[i];
        return count == 0 ? 0 : sum / count;
    }

    private Set<Long> daysOf(final List<Long> times) {
        final Set<Long> days = new HashSet<>();
        for (final long time : times) days.add(startOfDay(time));
        return days;
    }

    private static int minutesAfter(final int from, final int minute) {
        return (minute - from + 24 * 60) % (24 * 60);
    }

    private int minuteOfDay(final long time) {
        calendar.setTimeInMillis(time);
        return calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE);
    }

    private long startOfDay(final long time) {
        return clock(time, 0);
    }

    /** This hour on the day of the time, by the clock, so also right when the clocks change. 24 is the next midnight. */
    private long clock(final long time, final int hour) {
        calendar.setTimeInMillis(time);
        calendar.add(Calendar.DAY_OF_YEAR, Math.floorDiv(hour, 24));
        calendar.set(Calendar.HOUR_OF_DAY, Math.floorMod(hour, 24));
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }
}

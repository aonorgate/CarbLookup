package com.eveningoutpost.dexdrip.stats;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * Glucose by time of day over several days: the median, and the bands that hold the middle half and
 * the middle 80% of readings. All values are mg/dL.
 */
public class DailyPattern {

    /** Points from midnight, one each half hour. */
    public static final int POINTS = 48;
    /** Fewer days than this say more about those days than about a pattern. */
    public static final int DAYS_NEEDED = 5;
    /** A point needs readings from this many days, or it is left as a gap. */
    static final int DAYS_FOR_POINT = 3;
    /** Night, morning, afternoon and evening. */
    public static final int PARTS = 4;
    private static final int HALF_HOURS_FOR_DAY = 24;

    /** NaN where there is too little to go on. */
    public final double[] q10 = gaps(), q25 = gaps(), q50 = gaps(), q75 = gaps(), q90 = gaps();
    /** Days with readings for at least half of the day. */
    public final int days;
    public final Part[] parts = new Part[PARTS];

    /** Six hours of the day. */
    public static class Part {
        public int readings;
        public double median = Double.NaN;
        public double inRangePercent;
        public double lowPercent;
        public double highPercent;
    }

    public DailyPattern(final List<BgReadingStats> readings, final double low, final double high, final TimeZone zone) {
        final List<List<Double>> values = new ArrayList<>();
        final List<Set<Integer>> valueDays = new ArrayList<>();
        for (int i = 0; i < POINTS; i++) {
            values.add(new ArrayList<>());
            valueDays.add(new HashSet<>());
        }
        final Map<Integer, Set<Integer>> halfHoursOfDay = new HashMap<>();
        final Calendar calendar = Calendar.getInstance(zone); // by the clock, so also right when the clocks change
        for (final BgReadingStats reading : readings) {
            calendar.setTimeInMillis(reading.timestamp);
            final int halfHour = calendar.get(Calendar.HOUR_OF_DAY) * 2 + calendar.get(Calendar.MINUTE) / 30;
            final int day = calendar.get(Calendar.YEAR) * 1000 + calendar.get(Calendar.DAY_OF_YEAR);
            values.get(halfHour).add(reading.calculated_value);
            valueDays.get(halfHour).add(day);
            Set<Integer> halfHours = halfHoursOfDay.get(day);
            if (halfHours == null) halfHoursOfDay.put(day, halfHours = new HashSet<>());
            halfHours.add(halfHour);
        }

        int fullEnough = 0;
        for (final Set<Integer> halfHours : halfHoursOfDay.values()) {
            if (halfHours.size() >= HALF_HOURS_FOR_DAY) fullEnough++;
        }
        days = fullEnough;

        for (int i = 0; i < POINTS; i++) {
            final int before = (i + POINTS - 1) % POINTS;
            final Set<Integer> around = new HashSet<>(valueDays.get(before));
            around.addAll(valueDays.get(i));
            if (around.size() < DAYS_FOR_POINT) continue;
            final List<Double> sorted = new ArrayList<>(values.get(before)); // the half hour each side
            sorted.addAll(values.get(i));
            Collections.sort(sorted);
            q10[i] = percentile(sorted, 0.10);
            q25[i] = percentile(sorted, 0.25);
            q50[i] = percentile(sorted, 0.50);
            q75[i] = percentile(sorted, 0.75);
            q90[i] = percentile(sorted, 0.90);
        }

        final int each = POINTS / PARTS;
        for (int p = 0; p < PARTS; p++) {
            final List<Double> sorted = new ArrayList<>();
            for (int i = p * each; i < (p + 1) * each; i++) sorted.addAll(values.get(i));
            Collections.sort(sorted);
            final Part part = parts[p] = new Part();
            part.readings = sorted.size();
            if (sorted.isEmpty()) continue;
            int lows = 0, highs = 0;
            for (final double value : sorted) {
                if (value < low) lows++;
                else if (value > high) highs++;
            }
            part.median = percentile(sorted, 0.5);
            part.lowPercent = lows * 100d / sorted.size();
            part.highPercent = highs * 100d / sorted.size();
            part.inRangePercent = 100 - part.lowPercent - part.highPercent;
        }
    }

    public boolean hasEnough() {
        return days >= DAYS_NEEDED;
    }

    /** The highest value to be drawn, or 0 if there is none. */
    public double top() {
        double top = 0;
        for (final double value : q90) {
            if (value > top) top = value;
        }
        return top;
    }

    public static double percentile(final List<Double> sorted, final double fraction) {
        final double place = (sorted.size() - 1) * fraction;
        final int below = (int) place;
        final int above = Math.min(below + 1, sorted.size() - 1);
        return sorted.get(below) + (sorted.get(above) - sorted.get(below)) * (place - below);
    }

    private static double[] gaps() {
        final double[] values = new double[POINTS];
        Arrays.fill(values, Double.NaN);
        return values;
    }
}

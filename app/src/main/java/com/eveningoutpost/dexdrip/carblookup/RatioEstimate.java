package com.eveningoutpost.dexdrip.carblookup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TimeZone;
import java.util.TreeMap;

/**
 * Estimates, for each mealtime, how many grams of carbs one unit of rapid insulin has covered. It is
 * for the clinic report only, never for a dose.
 *
 * All the data is fitted together. Over each stretch of time the change in glucose is taken to be
 * the carbs absorbed times their effect at that mealtime, less the insulin absorbed times its
 * effect, plus a background drift that depends on the time of day and the long acting dose. The
 * ratio is the insulin effect divided by the carb effect. It is only given when it holds steady
 * however the data is cut; missing entries can still make it wrong.
 */
final class RatioEstimate {

    static final int MEALS = 4; // breakfast, lunch, dinner, snack

    /** Limits a ratio has to pass. Loosening one needs the made-up patients tests to be run again. */
    static final int MEALS_NEEDED = 5;
    static final int DAYS_NEEDED = 5;
    /** Days with usable readings: with fewer, made-up patients came out wrong more than 1 time in 10. */
    static final int FITTED_DAYS_NEEDED = 21;
    static final double SPREAD_ALLOWED = 0.20;
    static final double MIN_RATIO = 2, MAX_RATIO = 40;
    static final double CORRECTION_ALLOWED = 0.30;

    private static final long MINUTE = 60_000L;
    private static final long STEP = 30 * MINUTE;
    /** Shorter stretches gave ratios about a tenth too low, which would mean too much insulin. */
    private static final long STRETCH = 240 * MINUTE;
    private static final long READING_GAP = 12 * MINUTE;
    private static final long AFTER_LOW = 120 * MINUTE;
    private static final long SENSOR_SETTLES = 24 * 60 * MINUTE;
    private static final double LOW = 3.9;
    /** A meal this big without a dose may have had one that wasn't logged, so the hours after it don't count. */
    private static final double UNDOSED_GRAMS = 25;
    private static final long UNDOSED_HOURS = 5;
    /** As long after carbs that were a guess. */
    static final long UNSURE_CARBS = UNDOSED_HOURS * 60 * MINUTE;
    static final long DOSE_BEFORE = 45 * MINUTE, DOSE_AFTER = 60 * MINUTE;
    private static final int DAY_PARTS = 6;
    private static final int RESAMPLES = 400;
    /** Minutes to the fastest part of absorption: fast, medium and slow food. */
    private static final double[] CARB_PEAKS = {25, 40, 60};
    // NovoRapid over 6 hours, whatever curve the app is set to
    private static final double INSULIN_PEAK = 75, INSULIN_MINUTES = 360;
    private static final double TAU = INSULIN_PEAK * (1 - INSULIN_PEAK / INSULIN_MINUTES)
            / (1 - 2 * INSULIN_PEAK / INSULIN_MINUTES);
    private static final double A = 2 * TAU / INSULIN_MINUTES;
    private static final double SCALE = 1 / (1 - A + (1 + A) * Math.exp(-INSULIN_MINUTES / TAU));
    private static final double CARB_MINUTES = 480;

    /** Something eaten or injected. */
    static final class Entry {
        final long time;
        final double amount;
        final int meal; // carbs only

        Entry(final long time, final double amount, final int meal) {
            this.time = time;
            this.amount = amount;
            this.meal = meal;
        }
    }

    static final class Input {
        /** Oldest first. */
        long[] readingTimes = new long[0];
        double[] mmol = new double[0];
        List<Entry> carbs;
        List<Entry> doses;
        /** Nothing before this is used. */
        long start;
        /** When sensors were started, if known. */
        long[] sensorStarts = new long[0];
        /** When the long acting dose changed. */
        long[] basalChanges = new long[0];
        /** From and to, in turn, of time that exercise, illness, alcohol or guessed carbs affected. It is not used. */
        long[] unusual = new long[0];
        /** Meals with a dose, the days they were on, and whether carbs against units ever varied. */
        int[] dosedMeals = new int[MEALS];
        int[] dosedDays = new int[MEALS];
        boolean[] varied = new boolean[MEALS];
        /** Agreed with the clinic, mmol/L per unit, or 0. */
        double agreedCorrection;
        TimeZone zone = TimeZone.getDefault();
    }

    static final class Ratio {
        final double gramsPerUnit, low, high;

        Ratio(final double gramsPerUnit, final double low, final double high) {
            this.gramsPerUnit = gramsPerUnit;
            this.low = low;
            this.high = high;
        }
    }

    /** Null where there is not enough to go on. */
    final Ratio[] ratios = new Ratio[MEALS];
    /** How far one unit lowers glucose in mmol/L, or NaN. */
    double insulinEffect = Double.NaN;
    /** The fitted insulin effect is too far from the agreed correction factor, so nothing is shown. */
    boolean disagreesWithCorrection;
    /** Why there is no ratio, for the tests. */
    final String[] why = new String[MEALS];

    static RatioEstimate of(final Input in) {
        return new RatioEstimate(in);
    }

    /** One day's share of the sums that a least squares fit needs. */
    private static final class Sums {
        final double[][] xx;
        final double[] xy;
        double yy;

        Sums(final int size) {
            xx = new double[size][size];
            xy = new double[size];
        }

        void addRow(final double[] x, final double y) {
            for (int i = 0; i < x.length; i++) {
                if (x[i] == 0) continue;
                for (int j = 0; j < x.length; j++) xx[i][j] += x[i] * x[j];
                xy[i] += x[i] * y;
            }
            yy += y * y;
        }

        void add(final Sums other, final double times) {
            for (int i = 0; i < xy.length; i++) {
                for (int j = 0; j < xy.length; j++) xx[i][j] += times * other.xx[i][j];
                xy[i] += times * other.xy[i];
            }
            yy += times * other.yy;
        }
    }

    private RatioEstimate(final Input in) {
        boolean anyMeal = false;
        for (int m = 0; m < MEALS; m++) {
            why[m] = in.dosedMeals[m] < MEALS_NEEDED ? "meals" : in.dosedDays[m] < DAYS_NEEDED ? "days"
                    : !in.varied[m] ? "same" : null;
            anyMeal |= why[m] == null;
        }
        if (!anyMeal || in.readingTimes.length == 0) return;

        final int size = MEALS + 1 + DAY_PARTS + in.basalChanges.length;
        final Sums[][] days = new Sums[CARB_PEAKS.length][];
        for (int s = 0; s < CARB_PEAKS.length; s++) days[s] = dailySums(in, CARB_PEAKS[s], size);
        final int dayCount = days[0].length;
        if (dayCount < FITTED_DAYS_NEEDED) {
            fail("days");
            return;
        }

        final double[][] fits = new double[CARB_PEAKS.length][];
        int best = -1;
        double bestError = Double.MAX_VALUE;
        for (int s = 0; s < CARB_PEAKS.length; s++) {
            final Sums all = total(days[s], null, -1, size);
            fits[s] = solve(all);
            if (fits[s] == null) {
                fail("unsolved");
                return;
            }
            double error = all.yy;
            for (int i = 0; i < size; i++) error -= fits[s][i] * all.xy[i];
            if (error < bestError) {
                bestError = error;
                best = s;
            }
        }
        insulinEffect = -fits[best][MEALS];
        if (in.agreedCorrection > 0
                && Math.abs(insulinEffect - in.agreedCorrection) > CORRECTION_ALLOWED * in.agreedCorrection) {
            disagreesWithCorrection = true;
            fail("correction");
            return;
        }

        final double[][] resampled = new double[MEALS][RESAMPLES];
        final Random random = new Random(1); // the same data always gives the same report
        final int[] times = new int[dayCount];
        for (int r = 0; r < RESAMPLES; r++) {
            Arrays.fill(times, 0);
            for (int d = 0; d < dayCount; d++) times[random.nextInt(dayCount)]++;
            final double[] fit = solve(total(days[best], times, -1, size));
            for (int m = 0; m < MEALS; m++) resampled[m][r] = ratio(fit, m);
        }
        final double[][] without = new double[dayCount][];
        for (int d = 0; d < dayCount; d++) without[d] = solve(total(days[best], null, d, size));

        for (int m = 0; m < MEALS; m++) {
            if (why[m] == null) check(m, fits, best, resampled[m], without);
        }
    }

    private void fail(final String reason) {
        for (int m = 0; m < MEALS; m++) if (why[m] == null) why[m] = reason;
    }

    private void check(final int m, final double[][] fits, final int best, final double[] resampled,
                       final double[][] without) {
        final double ratio = ratio(fits[best], m);
        if (Double.isNaN(ratio)) {
            why[m] = "sign";
            return;
        }
        Arrays.sort(resampled); // NaN sorts last, so too many of them fail the upper limit
        final double low = resampled[RESAMPLES / 10], high = resampled[RESAMPLES * 9 / 10];
        if (!near(low, ratio) || !near(high, ratio)) {
            why[m] = "range";
            return;
        }
        for (final double[] fit : fits) {
            for (final double[] other : fits) {
                if (!near(ratio(fit, m), ratio(other, m))) {
                    why[m] = "speeds";
                    return;
                }
            }
        }
        for (final double[] fit : without) {
            if (!near(ratio(fit, m), ratio)) {
                why[m] = "one day";
                return;
            }
        }
        if (ratio < MIN_RATIO || ratio > MAX_RATIO) {
            why[m] = "limits";
            return;
        }
        ratios[m] = new Ratio(ratio, low, high);
    }

    private static boolean near(final double value, final double to) {
        return Math.abs(value - to) <= SPREAD_ALLOWED * to; // false for NaN
    }

    /** NaN unless carbs raise glucose and insulin lowers it. */
    private static double ratio(final double[] fit, final int meal) {
        return fit == null || fit[meal] <= 0 || fit[MEALS] >= 0 ? Double.NaN : -fit[MEALS] / fit[meal];
    }

    private static Sums total(final Sums[] days, final int[] times, final int without, final int size) {
        final Sums sums = new Sums(size);
        for (int d = 0; d < days.length; d++) {
            final int count = d == without ? 0 : times == null ? 1 : times[d];
            if (count > 0) sums.add(days[d], count);
        }
        return sums;
    }

    private static Sums[] dailySums(final Input in, final double carbPeak, final int size) {
        final Map<Integer, Sums> days = new TreeMap<>();
        final Calendar calendar = Calendar.getInstance(in.zone);
        final long[] times = in.readingTimes;
        final long end = times[times.length - 1];
        // insulin from before the start is unknown, and may still be working
        final List<Long> undosed = undosedMeals(in);
        long first = Math.max(in.start + (long) INSULIN_MINUTES * MINUTE, times[0]);
        first += Math.floorMod(-first, STEP);
        final double[] x = new double[size];
        for (long from = first; from + STRETCH <= end; from += STEP) {
            final long to = from + STRETCH;
            if (!usable(in, from, to) || inUndosedMeal(undosed, from, to)) continue;
            Arrays.fill(x, 0);
            for (final Entry carb : in.carbs) {
                if (carb.time < to && carb.time > from - (long) CARB_MINUTES * MINUTE && carb.meal >= 0) {
                    x[carb.meal] += carb.amount * (carbsAbsorbed(minutes(carb.time, to), carbPeak)
                            - carbsAbsorbed(minutes(carb.time, from), carbPeak));
                }
            }
            for (final Entry dose : in.doses) {
                if (dose.time < to && dose.time > from - (long) INSULIN_MINUTES * MINUTE) {
                    x[MEALS] += dose.amount * (insulinAbsorbed(minutes(dose.time, to))
                            - insulinAbsorbed(minutes(dose.time, from)));
                }
            }
            for (long t = from; t < to; t += STEP) {
                calendar.setTimeInMillis(t);
                x[MEALS + 1 + calendar.get(Calendar.HOUR_OF_DAY) * DAY_PARTS / 24] += 0.5; // hours
            }
            for (int b = 0; b < in.basalChanges.length; b++) {
                final long next = b + 1 < in.basalChanges.length ? in.basalChanges[b + 1] : Long.MAX_VALUE;
                final long overlap = Math.min(to, next) - Math.max(from, in.basalChanges[b]);
                if (overlap > 0) x[MEALS + 1 + DAY_PARTS + b] = overlap / 3_600_000d;
            }
            calendar.setTimeInMillis(from);
            final int day = calendar.get(Calendar.YEAR) * 1000 + calendar.get(Calendar.DAY_OF_YEAR);
            Sums sums = days.get(day);
            if (sums == null) days.put(day, sums = new Sums(size));
            sums.addRow(x, glucoseAt(in, to) - glucoseAt(in, from));
        }
        return days.values().toArray(new Sums[0]);
    }

    private static List<Long> undosedMeals(final Input in) {
        final List<Long> meals = new ArrayList<>();
        for (final Entry carb : in.carbs) {
            if (carb.amount < UNDOSED_GRAMS) continue;
            boolean dosed = false;
            for (final Entry dose : in.doses) {
                dosed |= dose.time >= carb.time - DOSE_BEFORE && dose.time < carb.time + DOSE_AFTER;
            }
            if (!dosed) meals.add(carb.time);
        }
        return meals;
    }

    private static boolean inUndosedMeal(final List<Long> meals, final long from, final long to) {
        for (final long meal : meals) {
            if (from < meal + UNDOSED_HOURS * 60 * MINUTE && to > meal - DOSE_BEFORE) return true;
        }
        return false;
    }

    /** No gap in the readings, no low in it or shortly before it, no sensor still settling, and nothing unusual. */
    private static boolean usable(final Input in, final long from, final long to) {
        for (final long started : in.sensorStarts) {
            if (from < started + SENSOR_SETTLES && to > started) return false;
        }
        for (int u = 0; u < in.unusual.length; u += 2) {
            if (from < in.unusual[u + 1] && to > in.unusual[u]) return false;
        }
        int i = firstAtOrAfter(in.readingTimes, from - AFTER_LOW);
        for (; i < in.readingTimes.length && in.readingTimes[i] <= to; i++) {
            if (in.mmol[i] < LOW) return false;
        }
        i = firstAtOrAfter(in.readingTimes, from - READING_GAP);
        long last = from - READING_GAP;
        if (i >= in.readingTimes.length || in.readingTimes[i] > from) return false;
        for (; i < in.readingTimes.length && in.readingTimes[i] <= to; i++) {
            if (in.readingTimes[i] - last > READING_GAP) return false;
            last = in.readingTimes[i];
        }
        return i < in.readingTimes.length ? in.readingTimes[i] - last <= READING_GAP : to - last < 5 * MINUTE;
    }

    /** The average of the readings within 10 minutes, to calm sensor noise. */
    private static double glucoseAt(final Input in, final long time) {
        double sum = 0;
        int count = 0;
        for (int i = firstAtOrAfter(in.readingTimes, time - 10 * MINUTE);
             i < in.readingTimes.length && in.readingTimes[i] <= time + 10 * MINUTE; i++) {
            sum += in.mmol[i];
            count++;
        }
        return sum / count;
    }

    private static int firstAtOrAfter(final long[] times, final long time) {
        final int found = Arrays.binarySearch(times, time);
        return found >= 0 ? found : -found - 1;
    }

    private static double minutes(final long from, final long to) {
        return (to - from) / (double) MINUTE;
    }

    /** The share of a dose used up after this many minutes. */
    static double insulinAbsorbed(final double t) {
        if (t <= 0) return 0;
        if (t >= INSULIN_MINUTES) return 1;
        return SCALE * (1 - A) * ((t * t / (TAU * INSULIN_MINUTES * (1 - A)) - t / TAU - 1) * Math.exp(-t / TAU) + 1);
    }

    private static double carbsAbsorbed(final double t, final double peak) {
        return t <= 0 ? 0 : 1 - (1 + t / peak) * Math.exp(-t / peak);
    }

    /** Null when the data can't tell the parts of the fit from each other. */
    private static double[] solve(final Sums sums) {
        final int n = sums.xy.length;
        final double[][] a = new double[n][n + 1];
        final boolean[] unused = new boolean[n];
        for (int i = 0; i < n; i++) {
            System.arraycopy(sums.xx[i], 0, a[i], 0, n);
            a[i][n] = sums.xy[i];
            if (a[i][i] < 1e-9) { // e.g. no snacks, or a time of day without usable readings
                unused[i] = true;
                a[i][i] = 1;
            }
        }
        for (int c = 0; c < n; c++) { // Cholesky-style elimination: the matrix is symmetric and positive
            if (a[c][c] < 1e-6 * Math.max(sums.xx[c][c], 1e-9) && !unused[c]) return null;
            for (int r = c + 1; r < n; r++) {
                final double f = a[r][c] / a[c][c];
                if (f == 0) continue;
                for (int k = c; k <= n; k++) a[r][k] -= f * a[c][k];
            }
        }
        final double[] x = new double[n];
        for (int r = n - 1; r >= 0; r--) {
            double value = a[r][n];
            for (int k = r + 1; k < n; k++) value -= a[r][k] * x[k];
            x[r] = unused[r] ? 0 : value / a[r][r];
        }
        return x;
    }
}

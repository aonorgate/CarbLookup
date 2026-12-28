package com.eveningoutpost.dexdrip.carblookup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TimeZone;

/**
 * Someone whose real ratios are known, for testing {@link RatioEstimate}. The body here works
 * differently from the fit on purpose: food is absorbed in another shape and at a new speed each
 * time, sensitivity changes from day to day, carbs are miscounted, the sensor is late and noisy, and
 * highs, lows and corrections all happen.
 */
final class MadeUpPatient {

    static final long MINUTE = 60_000L, DAY = 24 * 60 * MINUTE;
    static final long START = 1767225600000L; // 1 January 2026, UTC
    private static final int A_DAY = 288; // steps of 5 minutes
    private static final int SNACK = 3;

    static final class Habits {
        int days = 90;
        /** The share of each that is never logged. */
        double missedDoses, missedSnacks, missedCorrections;
        boolean noDoses;
        /** The same breakfast and dose at the same time every day, and nothing else. */
        boolean oneRepeatedMeal;
    }

    /** Grams for each unit, for breakfast to snack. */
    final double[] ratios = new double[RatioEstimate.MEALS];
    /** mmol/L for each unit. */
    final double insulinEffect;
    final RatioEstimate.Input input = new RatioEstimate.Input();

    private final Random random;
    private final double[] insulinWork, foodWork;
    private final List<RatioEstimate.Entry> carbs = new ArrayList<>(), doses = new ArrayList<>();

    MadeUpPatient(final long seed, final Habits habits) {
        random = new Random(new Random(seed * 1_000_003L).nextLong()); // neighbouring seeds alone start almost alike
        insulinEffect = 1.2 + random.nextDouble() * 2;
        final double usual = 6 + random.nextDouble() * 9;
        final double[] used = new double[ratios.length]; // up to a quarter out, as an unreviewed ratio may be
        for (int m = 0; m < ratios.length; m++) {
            ratios[m] = usual * ((m == 0 ? 0.65 : 0.85) + 0.35 * random.nextDouble());
            used[m] = ratios[m] * (0.75 + 0.5 * random.nextDouble());
        }
        final int steps = habits.days * A_DAY;
        insulinWork = new double[steps + 400];
        foodWork = new double[steps + 400];
        live(habits, steps, used);
        input.carbs = carbs;
        doses.sort(Comparator.comparingLong(dose -> dose.time));
        input.doses = doses;
        input.start = START;
        input.zone = TimeZone.getTimeZone("UTC");
        input.sensorStarts = new long[habits.days / 14 + 1];
        for (int i = 0; i < input.sensorStarts.length; i++) input.sensorStarts[i] = START + i * 14 * DAY;
        countMeals();
    }

    /** Step, grams and meal, in order. */
    private List<double[]> plan(final Habits habits) {
        final double[] hours = {8, 13, 18}, grams = {45, 55, 75};
        final List<double[]> plan = new ArrayList<>();
        for (int d = 0; d < habits.days; d++) {
            if (habits.oneRepeatedMeal) {
                plan.add(new double[]{d * A_DAY + 8 * 12, 50, 0});
                continue;
            }
            for (int m = 0; m < hours.length; m++) {
                if (random.nextDouble() < 0.08) continue; // skipped
                plan.add(new double[]{d * A_DAY + (int) ((hours[m] + random.nextGaussian() * 0.6) * 12),
                        Math.max(10, grams[m] * (1 + 0.35 * random.nextGaussian())), m});
            }
            for (final double hour : new double[]{10.5, 15.5, 21.5}) {
                if (random.nextDouble() < 0.55) {
                    plan.add(new double[]{d * A_DAY + (int) ((hour + random.nextGaussian() * 0.5) * 12), 8 + random.nextDouble() * 25, SNACK});
                }
            }
        }
        plan.sort(Comparator.comparingDouble(meal -> meal[0]));
        return plan;
    }

    private void live(final Habits habits, final int steps, final double[] used) {
        final List<double[]> plan = plan(habits);
        final double drift = (random.nextDouble() - 0.5) * 0.5, dawn = random.nextDouble() * 0.6;
        final List<Long> times = new ArrayList<>();
        final List<Double> readings = new ArrayList<>();
        double glucose = 8, underSkin = 8, noise = 0, sensitivity = 1;
        int next = 0, lastCorrection = -1000, lastHypo = -1000, gapUntil = -1;
        for (int i = 0; i < steps; i++) {
            if (i % A_DAY == 0) sensitivity = Math.exp(random.nextGaussian() * 0.10);
            for (; next < plan.size() && plan.get(next)[0] <= i; next++) {
                final double grams = plan.get(next)[1];
                final int meal = (int) plan.get(next)[2];
                final double counted = habits.oneRepeatedMeal ? grams : Math.max(3, Math.round(grams * Math.exp(random.nextGaussian() * 0.15)));
                eat(i, grams * insulinEffect / ratios[meal] * sensitivity, habits.oneRepeatedMeal ? 45 : 30 + random.nextDouble() * 45);
                if (meal != SNACK || random.nextDouble() >= habits.missedSnacks) carbs.add(new RatioEstimate.Entry(time(i), counted, meal));
                if (habits.noDoses || meal == SNACK && random.nextDouble() >= 0.4) continue;
                double units = counted / used[meal];
                int when = i;
                if (!habits.oneRepeatedMeal) {
                    if (glucose > 10) {
                        units += (glucose - 8) / insulinEffect * 0.8;
                        lastCorrection = i;
                    } else if (glucose < 5) {
                        units *= 0.7;
                    }
                    when = Math.max(i, i + (int) Math.round(random.nextGaussian() * 2 - 1));
                }
                inject(when, Math.max(1, Math.round(units)), sensitivity, habits.missedDoses);
            }
            final double hour = i % A_DAY / 12d;
            if (!habits.noDoses && !habits.oneRepeatedMeal && glucose > 12.5 && i - lastCorrection > 40 && hour > 7 && hour < 23
                    && random.nextDouble() < 0.08) {
                inject(i, Math.max(1, Math.round((glucose - 8) / insulinEffect * 0.7)), sensitivity, habits.missedCorrections);
                lastCorrection = i;
            }
            if (glucose < 3.8 && i - lastHypo > 5) {
                final double grams = 12 + random.nextDouble() * 8;
                eat(i, grams * insulinEffect / ratios[SNACK], 15);
                lastHypo = i;
                if (random.nextDouble() < 0.5) carbs.add(new RatioEstimate.Entry(time(i), Math.round(grams), SNACK));
            }
            double anHour = drift + dawn * Math.exp(-Math.pow((hour - 5.5) / 2, 2)) - 0.03 * (glucose - 8);
            if (glucose > 12) anHour -= 0.12 * (glucose - 12);
            if (glucose < 4) anHour += 0.6 * (4 - glucose);
            if (habits.noDoses) anHour -= 0.25 * (glucose - 8);
            glucose = Math.max(1.5, glucose + foodWork[i] - insulinWork[i] + anHour / 12 + random.nextGaussian() * 0.035);
            underSkin += (glucose - underSkin) * 0.42; // about 10 minutes late
            noise = 0.85 * noise + random.nextGaussian() * 0.12;
            if (random.nextDouble() < 0.0012) gapUntil = i + 6 + random.nextInt(30);
            if (i > gapUntil) {
                times.add(time(i) + random.nextInt(20_000));
                readings.add(Math.max(2.2, underSkin + noise));
            }
        }
        input.readingTimes = times.stream().mapToLong(t -> t).toArray();
        input.mmol = readings.stream().mapToDouble(r -> r).toArray();
    }

    private static long time(final int step) {
        return START + step * 5 * MINUTE;
    }

    /** Rises straight to a peak and falls straight back over a longer time. */
    private void eat(final int step, final double rise, final double peak) {
        final double length = peak * 4.2;
        final double[] share = new double[(int) (length / 5) + 1];
        double sum = 0;
        for (int k = 0; k < share.length; k++) {
            final double t = k * 5 + 2.5;
            share[k] = t < 10 ? 0 : t < peak ? (t - 10) / (peak - 9.99) : Math.max(0, (length - t) / (length - peak));
            sum += share[k];
        }
        for (int k = 0; k < share.length && step + k < foodWork.length; k++) foodWork[step + k] += rise * share[k] / sum;
    }

    /** Faster or slower each time. */
    private void inject(final int step, final double units, final double sensitivity, final double missed) {
        final double slower = Math.exp(random.nextGaussian() * 0.12);
        double before = 0;
        for (int k = 0; k < 100 && step + k < insulinWork.length; k++) {
            final double used = RatioEstimate.insulinAbsorbed((k + 1) * 5 / slower);
            insulinWork[step + k] += units * insulinEffect * sensitivity * (used - before);
            before = used;
        }
        if (random.nextDouble() >= missed) doses.add(new RatioEstimate.Entry(time(step), units, -1));
    }

    /** As the report does for real meals. */
    private void countMeals() {
        final double[] least = new double[ratios.length], most = new double[ratios.length];
        Arrays.fill(least, Double.MAX_VALUE);
        final List<Set<Long>> days = new ArrayList<>();
        for (int m = 0; m < ratios.length; m++) days.add(new HashSet<>());
        final Set<RatioEstimate.Entry> used = new HashSet<>();
        for (final RatioEstimate.Entry meal : carbs) {
            double units = 0;
            for (final RatioEstimate.Entry dose : doses) {
                if (dose.time >= meal.time - RatioEstimate.DOSE_BEFORE && dose.time < meal.time + RatioEstimate.DOSE_AFTER && used.add(dose)) units += dose.amount;
            }
            if (units == 0) continue;
            input.dosedMeals[meal.meal]++;
            days.get(meal.meal).add(meal.time / DAY);
            least[meal.meal] = Math.min(least[meal.meal], meal.amount / units);
            most[meal.meal] = Math.max(most[meal.meal], meal.amount / units);
        }
        for (int m = 0; m < ratios.length; m++) {
            input.dosedDays[m] = days.get(m).size();
            input.varied[m] = most[m] > 1.1 * least[m];
        }
    }
}

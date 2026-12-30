package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.stats.BgReadingStats;
import com.eveningoutpost.dexdrip.stats.DailyPattern;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeMap;

/**
 * The figures in the clinic report. Glucose is in mmol/L throughout. Lows, highs and meals are
 * worked out in the same way as the nightly Nightscout report.
 */
final class ClinicReport {

    static final int DAYS = 90;
    /** Under this share of 90 days the figures are called early. */
    static final int EARLY_PERCENT = 70;
    static final int DAYS_FOR_THREE_BLOCKS = 30;
    static final int DOSED_MEALS_TO_TRUST = 5;
    /** Night to 06:00, morning to 11:00, midday to 17:00, evening. */
    static final int[] PART_STARTS = {0, 6, 11, 17, 24};
    static final int PARTS = 4;

    private static final long MINUTE = 60_000L;
    private static final long READING_EVERY = 5 * MINUTE;
    private static final long SAME_MEAL = 30 * MINUTE;
    private static final double SMALLEST_MEAL = 5;
    private static final long EPISODE = 14 * MINUTE; // 15 minutes, with a little give in reading times
    private static final long EPISODE_GAP = 30 * MINUTE;
    private static final int SAME_TIME_MINUTES = 120;
    private static final long RISE_WITHIN = 180 * MINUTE;

    /** What the phone has recorded. Lists are oldest first. */
    static final class Data {
        long now;
        /** How many days, counting the one that now is in. */
        int days = DAYS;
        /** Projecting ratios is the slow part, so it can be left out. */
        boolean withRatios = true;
        TimeZone zone = TimeZone.getDefault();
        List<BgReadingStats> readings = new ArrayList<>(); // mg/dL
        double mgdlPerMmol = 18.01559;
        List<Carbs> carbs = new ArrayList<>();
        List<Dose> rapid = new ArrayList<>();
        List<Dose> basal = new ArrayList<>();
        long[] sensorStarts = new long[0];
        List<HealthEvent> events = new ArrayList<>();
        /** Meals and doses before this are left out, or 0. */
        long dosesFrom;
        double agreedCorrection; // mmol/L per unit, or 0
        GlucoseLimits limits = GlucoseLimits.USUAL;

        /** The same records, for a report on other days. */
        Data over(final int days, final long until, final boolean withRatios, final GlucoseLimits limits) {
            final Data data = new Data();
            data.now = until;
            data.days = days;
            data.withRatios = withRatios;
            data.limits = limits;
            data.zone = zone;
            data.readings = readings;
            data.mgdlPerMmol = mgdlPerMmol;
            data.carbs = carbs;
            data.rapid = rapid;
            data.basal = basal;
            data.sensorStarts = sensorStarts;
            data.events = events;
            data.dosesFrom = dosesFrom;
            data.agreedCorrection = agreedCorrection;
            return data;
        }
    }

    static final class Carbs {
        final long time;
        final double grams;
        /** Breakfast 0 to snack 3, or -1 if it was not saved with one. */
        final int meal;
        /** The food that is most of it, or null. */
        final String food;
        boolean estimated;

        Carbs(final long time, final double grams, final int meal) {
            this(time, grams, meal, null);
        }

        Carbs(final long time, final double grams, final int meal, final String food) {
            this.time = time;
            this.grams = grams;
            this.meal = meal;
            this.food = food;
        }
    }

    static final class Dose {
        final long time;
        final double units;
        final String name; // may be null

        Dose(final long time, final double units, final String name) {
            this.time = time;
            this.units = units;
            this.name = name;
        }
    }

    /** Glucose over some days. Shares are percentages of the readings. */
    static final class Stretch {
        long firstDay, lastDay;
        int days, readings;
        double average, variability, veryLow, low, inRange, high, veryHigh;

        double allLow() {
            return veryLow + low;
        }

        double allHigh() {
            return high + veryHigh;
        }
    }

    /** How a line of the report is marked. */
    enum Rag {GREEN, AMBER, RED}

    /** Average glucose, time in range, time high and time low. Smaller changes than these are called little change. */
    static final double[] REAL_CHANGE = {0.5, 5, 5, 1};

    /** Only a real change counts as better or worse, even at the usual goal. Uses the figures as they are printed. */
    static Rag progress(final int line, final double first, final double last) {
        final boolean moreIsBetter = line == 1;
        final double from = Math.round(first * 10) / 10d, to = Math.round(last * 10) / 10d;
        final double gain = Math.round((moreIsBetter ? to - from : from - to) * 10) / 10d;
        if (gain >= REAL_CHANGE[line]) return Rag.GREEN;
        return gain <= -REAL_CHANGE[line] ? Rag.RED : Rag.AMBER;
    }

    /** The usual goals: under these for very high, all high, all low and very low, and at least this in range. */
    static final int VERY_HIGH_GOAL = 5, HIGH_GOAL = 25, IN_RANGE_GOAL = 70, LOW_GOAL = 4, VERY_LOW_GOAL = 1;

    /** Whether a share, as it is printed, is under its goal, or misses it by less than some points. */
    static Rag under(final int goal, final double share, final int near) {
        final double over = Math.round(share * 10) / 10d - goal;
        return over < 0 ? Rag.GREEN : over < near ? Rag.AMBER : Rag.RED;
    }

    static Rag atLeast(final int goal, final double share, final int near) {
        final double missing = goal - Math.round(share * 10) / 10d;
        return missing <= 0 ? Rag.GREEN : missing < near ? Rag.AMBER : Rag.RED;
    }

    static final class Mealtime {
        int meals, dosed;
        double averageCarbs, averageDose;
        /** Grams of carbs for each unit taken, or 0. */
        double actualRatio;
        /** Dosed meals whose carbs were not a guess: the ones the ratios come from. */
        int rated;
        boolean mayMislead;
    }

    /** Everything eaten within half an hour, with the doses that go with it. */
    static final class Meal {
        long time;
        double grams, units;
        int type;
        boolean estimated;
        /** The first dose, or 0. */
        long dosed;
        /** Glucose as it began, or 0, and how far it then rose, or NaN without enough readings. */
        double startedAt, rise = Double.NaN;
        /** What most of the carbs came from, or null. */
        String food;
        private double largest;
    }

    static final class BasalPeriod {
        String name;
        long firstDay, lastDay;
        double[] units;
        int[] minuteOfDay;
        /** Days inside the period on which something else, or nothing, was logged. */
        int otherDays;
    }

    static final class Episodes {
        int count;
        long longest;
        double extreme;
    }

    final GlucoseLimits limits;
    long firstDay, lastDay;
    int days;
    int coveragePercent;
    Stretch all;
    /** Two halves, three blocks, or empty when there is too little to compare. */
    List<Stretch> blocks = new ArrayList<>();
    DailyPattern pattern;
    Episodes[] lows, highs;
    int lowCount;
    final List<Long> lowStarts = new ArrayList<>();
    /** The readings that were used. */
    final long[] times;
    final double[] mmol;
    int readingDays;

    /** The first day meals and doses count from, and whether earlier ones were left out. */
    long mealsFrom;
    boolean earlierLeftOut;
    final List<Meal> meals = new ArrayList<>();
    final Mealtime[] mealtimes = new Mealtime[RatioEstimate.MEALS];
    int placedByTime, estimatedMeals;
    /** Null if it was not asked for. */
    RatioEstimate estimate;
    List<BasalPeriod> basal = new ArrayList<>();
    /** Averages over the full days on which any were logged. */
    double rapidPerDay, carbsPerDay;
    int rapidDays, carbDays;
    /** Exercise, illness and alcohol logged since the meals began to count. */
    int eventCount;
    String rapidName;

    private final Calendar calendar;

    /** Null when there are no readings at all. */
    static ClinicReport from(final Data data) {
        return data.readings.isEmpty() ? null : new ClinicReport(data);
    }

    private ClinicReport(final Data data) {
        calendar = Calendar.getInstance(data.zone);
        limits = data.limits;
        final long earliest = addDays(startOfDay(data.now), 1 - data.days);
        final List<BgReadingStats> readings = new ArrayList<>();
        for (final BgReadingStats reading : data.readings) {
            final BgReadingStats last = readings.isEmpty() ? null : readings.get(readings.size() - 1);
            if (reading.timestamp >= earliest && reading.timestamp <= data.now
                    && (last == null || reading.timestamp - last.timestamp >= READING_EVERY / 2)) readings.add(reading);
        }
        final int n = readings.size();
        times = new long[n];
        mmol = new double[n];
        final Set<Long> slots = new HashSet<>(), onDays = new HashSet<>();
        for (int i = 0; i < n; i++) {
            times[i] = readings.get(i).timestamp;
            mmol[i] = readings.get(i).calculated_value / data.mgdlPerMmol;
            slots.add(times[i] / READING_EVERY);
            onDays.add(startOfDay(times[i]));
        }
        readingDays = onDays.size();
        firstDay = n == 0 ? startOfDay(data.now) : startOfDay(times[0]);
        lastDay = startOfDay(data.now);
        days = daysBetween(firstDay, lastDay) + 1;
        coveragePercent = (int) Math.min(100, Math.round(slots.size() * 100d * READING_EVERY / (data.now - earliest)));
        all = stretch(times, mmol, firstDay, days);
        final int blockCount = days >= DAYS_FOR_THREE_BLOCKS ? 3 : days >= 4 ? 2 : 0;
        for (int b = 0; b < blockCount; b++) {
            final int from = days * b / blockCount;
            blocks.add(stretch(times, mmol, addDays(firstDay, from), days * (b + 1) / blockCount - from));
        }
        for (final Stretch block : blocks) {
            if (block.readings == 0) {
                blocks.clear();
                break;
            }
        }
        pattern = new DailyPattern(readings, limits.low * data.mgdlPerMmol, limits.high * data.mgdlPerMmol, data.zone);
        lows = episodes(times, mmol, false);
        highs = episodes(times, mmol, true);
        for (final Episodes part : lows) lowCount += part.count;

        basal = basalPeriods(data.basal, earliest, data.now);
        meals(data, earliest, times, mmol);
    }

    private Stretch stretch(final long[] times, final double[] mmol, final long from, final int length) {
        final Stretch s = new Stretch();
        s.firstDay = from;
        s.days = length;
        s.lastDay = addDays(from, length - 1);
        final long end = addDays(from, length);
        double sum = 0, squares = 0;
        for (int i = 0; i < times.length; i++) {
            if (times[i] < from || times[i] >= end) continue;
            final double v = mmol[i];
            s.readings++;
            sum += v;
            squares += v * v;
            if (v < limits.veryLow) s.veryLow++;
            else if (v < limits.low) s.low++;
            else if (v <= limits.high) s.inRange++;
            else if (v <= limits.veryHigh) s.high++;
            else s.veryHigh++;
        }
        if (s.readings == 0) return s;
        s.average = sum / s.readings;
        s.variability = 100 * Math.sqrt(Math.max(0, squares / s.readings - s.average * s.average)) / s.average;
        final double percent = 100d / s.readings;
        s.veryLow *= percent;
        s.low *= percent;
        s.inRange *= percent;
        s.high *= percent;
        s.veryHigh *= percent;
        return s;
    }

    /**
     * By the time of day they started. One needs 15 minutes past the limit, and ends after 15
     * minutes back or at a gap in the readings.
     */
    private Episodes[] episodes(final long[] times, final double[] mmol, final boolean high) {
        final Episodes[] parts = new Episodes[PARTS];
        for (int p = 0; p < PARTS; p++) parts[p] = new Episodes();
        long start = 0, end = 0, back = 0;
        double extreme = 0;
        for (int i = 0; i < times.length; i++) {
            if (start != 0 && times[i] - times[i - 1] > EPISODE_GAP) {
                addEpisode(parts, start, end, extreme, high);
                start = 0;
            }
            if (high ? mmol[i] > limits.veryHigh : mmol[i] < limits.low) {
                if (start == 0) {
                    start = times[i];
                    extreme = mmol[i];
                }
                end = times[i];
                extreme = high ? Math.max(extreme, mmol[i]) : Math.min(extreme, mmol[i]);
                back = 0;
            } else if (start != 0) {
                if (back == 0) back = times[i];
                if (times[i] - back >= EPISODE) {
                    addEpisode(parts, start, end, extreme, high);
                    start = 0;
                    back = 0;
                }
            }
        }
        if (start != 0) addEpisode(parts, start, end, extreme, high);
        return parts;
    }

    private void addEpisode(final Episodes[] parts, final long start, final long end, final double extreme, final boolean high) {
        if (end - start < EPISODE) return;
        if (!high) lowStarts.add(start);
        calendar.setTimeInMillis(start);
        int p = PARTS - 1;
        while (calendar.get(Calendar.HOUR_OF_DAY) < PART_STARTS[p]) p--;
        final Episodes part = parts[p];
        part.extreme = part.count == 0 ? extreme : high ? Math.max(part.extreme, extreme) : Math.min(part.extreme, extreme);
        part.longest = Math.max(part.longest, end - start);
        part.count++;
    }

    private void meals(final Data data, final long earliest, final long[] times, final double[] mmol) {
        long from = Math.max(earliest, data.dosesFrom);
        final List<Dose> rapid = new ArrayList<>();
        for (final Dose dose : data.rapid) {
            if (dose.time < from && dose.time >= earliest) earlierLeftOut = true;
            if (dose.time >= from && dose.time <= data.now) rapid.add(dose);
        }
        final List<Meal> eaten = new ArrayList<>();
        final List<RatioEstimate.Entry> carbEntries = new ArrayList<>();
        final TreeMap<Long, Double> carbDay = new TreeMap<>(), rapidDay = new TreeMap<>();
        Meal meal = null;
        double biggest = 0;
        final long today = startOfDay(data.now);
        final List<Carbs> counted = new ArrayList<>();
        for (final Carbs carbs : data.carbs) {
            if (carbs.time < from && carbs.time >= earliest) earlierLeftOut = true;
            if (carbs.time < from || carbs.time > data.now || carbs.grams <= 0) continue;
            counted.add(carbs);
            if (startOfDay(carbs.time) < today) carbDay.merge(startOfDay(carbs.time), carbs.grams, Double::sum);
            if (meal == null || carbs.time - meal.time > SAME_MEAL) {
                eaten.add(meal = new Meal());
                meal.time = carbs.time;
                meal.type = -1;
                biggest = 0;
            }
            meal.grams += carbs.grams;
            meal.estimated |= carbs.estimated;
            if (carbs.grams > biggest) {
                biggest = carbs.grams;
                meal.food = carbs.food;
            }
            if (carbs.meal >= 0 && carbs.grams > meal.largest) { // the biggest part says what it was
                meal.largest = carbs.grams;
                meal.type = carbs.meal;
            }
        }
        for (final Meal m : eaten) {
            if (m.grams < SMALLEST_MEAL) continue;
            if (m.type < 0) {
                placedByTime++;
                calendar.setTimeInMillis(m.time);
                m.type = MealType.indexForHour(calendar.get(Calendar.HOUR_OF_DAY)) - 1;
            }
            meals.add(m);
            if (m.estimated) estimatedMeals++;
        }
        for (final Carbs carbs : counted) {
            int type = carbs.meal;
            for (final Meal m : eaten) {
                if (carbs.time >= m.time && carbs.time - m.time <= SAME_MEAL && m.type >= 0) type = m.type;
            }
            carbEntries.add(new RatioEstimate.Entry(carbs.time, carbs.grams, type < 0 ? RatioEstimate.MEALS - 1 : type));
        }

        final List<RatioEstimate.Entry> doseEntries = new ArrayList<>();
        final TreeMap<String, Double> names = new TreeMap<>();
        for (final Dose dose : rapid) {
            doseEntries.add(new RatioEstimate.Entry(dose.time, dose.units, -1));
            if (startOfDay(dose.time) < today) rapidDay.merge(startOfDay(dose.time), dose.units, Double::sum);
            if (dose.name != null) names.merge(dose.name, dose.units, Double::sum);
            Meal nearest = null; // a dose counts for one meal only
            for (final Meal m : meals) {
                if (dose.time < m.time - RatioEstimate.DOSE_BEFORE || dose.time >= m.time + RatioEstimate.DOSE_AFTER) continue;
                if (nearest == null || Math.abs(dose.time - m.time) < Math.abs(dose.time - nearest.time)) nearest = m;
            }
            if (nearest == null) continue;
            nearest.units += dose.units;
            if (nearest.dosed == 0) nearest.dosed = dose.time;
        }
        for (final String name : names.keySet()) {
            if (rapidName == null || names.get(name) > names.get(rapidName)) rapidName = name;
        }

        for (int i = 0; i < meals.size(); i++) {
            final Meal m = meals.get(i);
            m.startedAt = startOf(m.time, times, mmol);
            m.rise = rise(m, i + 1 < meals.size() ? meals.get(i + 1).time : Long.MAX_VALUE);
        }

        final RatioEstimate.Input in = new RatioEstimate.Input();
        for (int type = 0; type < RatioEstimate.MEALS; type++) {
            final Mealtime row = mealtimes[type] = new Mealtime();
            double grams = 0, units = 0, ratedGrams = 0, ratedUnits = 0, least = Double.MAX_VALUE, most = 0;
            boolean startedHigh = false;
            final Set<Long> dosedDays = new HashSet<>();
            for (final Meal m : meals) {
                if (m.type != type) continue;
                row.meals++;
                grams += m.grams;
                if (m.units <= 0) continue;
                row.dosed++;
                units += m.units;
                if (m.estimated) continue;
                row.rated++;
                ratedGrams += m.grams;
                ratedUnits += m.units;
                least = Math.min(least, m.grams / m.units);
                most = Math.max(most, m.grams / m.units);
                dosedDays.add(startOfDay(m.time));
                startedHigh |= m.startedAt > limits.high;
            }
            if (row.meals > 0) row.averageCarbs = grams / row.meals;
            if (row.dosed > 0) {
                row.averageDose = units / row.dosed;
            }
            if (row.rated > 0) {
                row.actualRatio = ratedGrams / ratedUnits;
                row.mayMislead = startedHigh || row.rated < DOSED_MEALS_TO_TRUST;
            }
            in.dosedMeals[type] = row.rated;
            in.dosedDays[type] = dosedDays.size();
            in.varied[type] = most > 1.1 * least; // the same meal and dose every time shows nothing
        }

        mealsFrom = startOfDay(from);
        if (!earlierLeftOut) { // nothing earlier exists, so say when the entries begin
            final long firstCarb = counted.isEmpty() ? Long.MAX_VALUE : counted.get(0).time;
            final long firstDose = rapid.isEmpty() ? Long.MAX_VALUE : rapid.get(0).time;
            final long first = Math.min(firstCarb, firstDose);
            if (first != Long.MAX_VALUE) mealsFrom = startOfDay(first);
        }
        carbDays = carbDay.size();
        rapidDays = rapidDay.size();
        for (final double grams : carbDay.values()) carbsPerDay += grams / carbDays;
        for (final double units : rapidDay.values()) rapidPerDay += units / rapidDays;

        in.readingTimes = times;
        in.mmol = mmol;
        in.carbs = carbEntries;
        in.doses = doseEntries;
        in.start = mealsFrom;
        in.sensorStarts = data.sensorStarts;
        final List<Long> unusual = new ArrayList<>();
        for (final HealthEvent event : data.events) {
            unusual.add(event.start);
            unusual.add(event.affectsUntil());
            if (event.affectsUntil() > mealsFrom && event.start <= data.now) eventCount++;
        }
        for (final Carbs carbs : counted) {
            if (!carbs.estimated) continue;
            unusual.add(carbs.time);
            unusual.add(carbs.time + RatioEstimate.UNSURE_CARBS);
        }
        in.unusual = unusual.stream().mapToLong(Long::longValue).toArray();
        in.agreedCorrection = data.agreedCorrection;
        in.zone = data.zone;
        in.basalChanges = new long[Math.max(0, basal.size() - 1)];
        for (int i = 0; i < in.basalChanges.length; i++) in.basalChanges[i] = basal.get(i + 1).firstDay;
        if (data.withRatios) estimate = RatioEstimate.of(in);
    }

    /** To the highest reading in the three hours after it, or before the next meal if that comes first. */
    private double rise(final Meal meal, final long next) {
        final long until = Math.min(meal.time + RISE_WITHIN, next);
        if (meal.startedAt == 0 || until - meal.time < RISE_WITHIN / 2) return Double.NaN;
        double highest = 0;
        int count = 0;
        for (int i = firstAtOrAfter(times, meal.time); i < times.length && times[i] < until; i++, count++) highest = Math.max(highest, mmol[i]);
        return count * READING_EVERY < 0.7 * (until - meal.time) ? Double.NaN : highest - meal.startedAt;
    }

    /** The average from 15 minutes before to 5 after, or 0 without readings. */
    private static double startOf(final long meal, final long[] times, final double[] mmol) {
        double sum = 0;
        int count = 0;
        for (int i = firstAtOrAfter(times, meal - 15 * MINUTE); i < times.length && times[i] < meal + 5 * MINUTE; i++) {
            sum += mmol[i];
            count++;
        }
        return count == 0 ? 0 : sum / count;
    }

    static int firstAtOrAfter(final long[] times, final long time) {
        final int found = Arrays.binarySearch(times, time);
        return found >= 0 ? found : -found - 1;
    }

    /** Joins days with the same doses at about the same times. */
    private List<BasalPeriod> basalPeriods(final List<Dose> doses, final long earliest, final long now) {
        final TreeMap<Long, List<Dose>> byDay = new TreeMap<>();
        for (final Dose dose : doses) {
            if (dose.time >= earliest && dose.time <= now) {
                byDay.computeIfAbsent(startOfDay(dose.time), day -> new ArrayList<>()).add(dose);
            }
        }
        final List<BasalPeriod> periods = new ArrayList<>();
        final List<List<List<Dose>>> members = new ArrayList<>();
        for (final long day : byDay.keySet()) {
            final List<Dose> today = byDay.get(day);
            final int last = periods.size() - 1;
            if (last >= 0 && same(members.get(last).get(0), today)) {
                periods.get(last).lastDay = day;
                members.get(last).add(today);
            } else if (last >= 0 && day == startOfDay(now) && startOf(members.get(last).get(0), today)) {
                periods.get(last).lastDay = day; // today's other dose is still to come
            } else {
                final BasalPeriod period = new BasalPeriod();
                period.firstDay = period.lastDay = day;
                periods.add(period);
                members.add(new ArrayList<>(Collections.singletonList(today)));
            }
        }
        // an odd day or two, such as a missed dose, doesn't end a period that then carries on
        for (int i = 1; i + 1 < periods.size(); i++) {
            if (members.get(i).size() <= 2 && members.get(i - 1).size() > members.get(i).size()
                    && same(members.get(i - 1).get(0), members.get(i + 1).get(0))) {
                periods.get(i - 1).lastDay = periods.get(i + 1).lastDay;
                members.get(i - 1).addAll(members.get(i + 1));
                periods.subList(i, i + 2).clear();
                members.subList(i, i + 2).clear();
                i--;
            }
        }
        for (int i = 0; i < periods.size(); i++) {
            final BasalPeriod period = periods.get(i);
            final List<List<Dose>> of = members.get(i);
            final int count = of.get(0).size();
            period.name = of.get(0).get(0).name;
            period.units = new double[count];
            period.minuteOfDay = new int[count];
            for (int d = 0; d < count; d++) {
                period.units[d] = of.get(0).get(d).units;
                final List<Integer> minutes = new ArrayList<>();
                for (final List<Dose> day : of) minutes.add(minuteOfDay(day.get(d).time));
                Collections.sort(minutes);
                period.minuteOfDay[d] = Math.round(minutes.get(minutes.size() / 2) / 15f) * 15 % (24 * 60);
            }
            int length = daysBetween(period.firstDay, period.lastDay) + 1;
            if (period.lastDay == startOfDay(now)) length--; // today may not be complete
            int complete = of.size();
            if (startOfDay(of.get(of.size() - 1).get(0).time) == startOfDay(now)) complete--;
            period.otherDays = Math.max(0, length - complete);
        }
        return periods;
    }

    private boolean same(final List<Dose> a, final List<Dose> b) {
        return a.size() == b.size() && startOf(a, b);
    }

    /** Whether a day's doses so far are the first of a usual day's. */
    private boolean startOf(final List<Dose> usual, final List<Dose> day) {
        if (day.size() > usual.size()) return false;
        for (int i = 0; i < day.size(); i++) {
            if (Math.abs(usual.get(i).units - day.get(i).units) > 0.01
                    || Math.abs(minuteOfDay(usual.get(i).time) - minuteOfDay(day.get(i).time)) > SAME_TIME_MINUTES) return false;
        }
        return true;
    }

    private int minuteOfDay(final long time) {
        calendar.setTimeInMillis(time);
        return calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE);
    }

    private long startOfDay(final long time) {
        calendar.setTimeInMillis(time);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    /** By the calendar, so also right when the clocks change. */
    private long addDays(final long day, final int count) {
        calendar.setTimeInMillis(day);
        calendar.add(Calendar.DAY_OF_YEAR, count);
        return calendar.getTimeInMillis();
    }

    private static int daysBetween(final long from, final long to) {
        return (int) Math.round((to - from) / 86_400_000d);
    }
}

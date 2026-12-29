package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.models.ProjectionRecord;
import com.eveningoutpost.dexdrip.stats.DailyPattern;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How the projected glucose line compared with what happened. Glucose is in mmol/L. It describes the past only:
 * nothing here may change a setting or feed a page where a dose is entered.
 */
final class ProjectionReport {

    static final int[] MINUTES_AHEAD = {30, 60, 90};
    private static final int USUAL_AHEAD = 60;
    static final int EXAMPLES = 3;
    /** Fewer days than this are called early. */
    static final int EARLY_DAYS = 7;
    /** For settings to be compared, each needs this many projections. */
    static final int FOR_SETTINGS = 20;

    private static final long MINUTE = 60_000L, HOUR = 60 * MINUTE, DAY = 24 * HOUR;
    private static final long AFTER_ENTRY = 3 * HOUR, WITHOUT_FOOD = 4 * HOUR;
    private static final int NIGHT_ENDS = 6;
    /** A longer gap between readings says nothing about the time in it. */
    private static final long READINGS_GAP = 11 * MINUTE;
    /** A warning can come and go for this long and still be the same one. */
    private static final long SAME_WARNING = 30 * MINUTE;
    /** A low this long after it was expected still counts as the one that was predicted. */
    private static final long LATE = 30 * MINUTE;
    private static final long BETWEEN_EXAMPLES = 3 * HOUR;
    /** Sensors don't read beyond these, so a line past them is as good as there. */
    private static final double LEAST = 2.2, MOST = 22.2;

    /** How far out projections were. */
    static final class Misses {
        int count;
        /** Half were closer than the first, and nine in ten closer than the second. */
        double typical, nineInTen;
        /** The middle one, above 0 if the line usually ran too high. */
        double tooHigh;
        /** The typical miss of a guess that glucose would stay as it was. */
        double ifLevel;
    }

    /** How one way of predicting lows did. */
    static final class Warnings {
        /** False if it was switched off for all of the time. */
        boolean known;
        int predicted, missed;
        /** Warnings without a low, and those of them where something was eaten in time. */
        int neverCame, eaten;
        /** The middle one, or NaN. */
        double minutesBefore = Double.NaN;
    }

    static final class Settings {
        final double sensitivity, carbRatio;
        final boolean longCurve;
        long from;
        Misses misses;
        private final List<ProjectionRecord> records = new ArrayList<>();

        private Settings(final ProjectionRecord first, final double mgdlPerMmol) {
            sensitivity = first.sensitivity / mgdlPerMmol;
            carbRatio = first.carbRatio;
            longCurve = first.longCurve;
            from = first.timestamp;
        }
    }

    /** From when the first projection was kept, or as many days back as were asked for. */
    final long from;
    final long until;
    final int days;
    /** Projections made, and how many of them were left out an hour ahead because of a later entry. */
    int kept, leftOut;
    /** In the order of {@link #MINUTES_AHEAD}. */
    final Misses[] ahead = new Misses[MINUTES_AHEAD.length];
    /** An hour ahead. One projection can be in more than one of them. */
    final Misses afterFood, afterCorrection, overnight;
    int lows;
    final Warnings projection, trend;
    /** The biggest misses an hour ahead. */
    final List<ProjectionRecord> examples = new ArrayList<>();
    /** Oldest first, and empty unless there are at least two to compare. */
    final List<Settings> settings = new ArrayList<>();

    private final List<ProjectionRecord> records;
    private final ClinicReport readings;
    private final ClinicReport.Data data;
    private final double mgdlPerMmol;

    /**
     * @param records  oldest first
     * @param readings made from the data, with the low mark that the projections used
     * @return null without projections
     */
    static ProjectionReport from(final List<ProjectionRecord> records, final ClinicReport readings, final ClinicReport.Data data) {
        return records.isEmpty() || readings == null ? null : new ProjectionReport(records, readings, data);
    }

    private ProjectionReport(final List<ProjectionRecord> records, final ClinicReport readings, final ClinicReport.Data data) {
        this.records = records;
        this.readings = readings;
        this.data = data;
        mgdlPerMmol = data.mgdlPerMmol;
        from = records.get(0).timestamp;
        until = data.now;
        days = (int) Math.max(1, Math.round((double) (until - from) / DAY));

        // the extra ones would count the moments that things changed more than the rest
        final List<ProjectionRecord> regular = new ArrayList<>(), food = new ArrayList<>(), correction = new ArrayList<>(), night = new ArrayList<>();
        final Calendar calendar = Calendar.getInstance(data.zone);
        for (final ProjectionRecord record : records) {
            if (record.extra) continue;
            regular.add(record);
            if (!Double.isNaN(record.projected(USUAL_AHEAD)) && changedLater(record.timestamp, USUAL_AHEAD)) leftOut++;
            final long at = record.timestamp;
            if (ate(at - AFTER_ENTRY, at)) food.add(record);
            if (injected(at - AFTER_ENTRY, at) && !ate(at - WITHOUT_FOOD, at)) correction.add(record);
            calendar.setTimeInMillis(at);
            if (calendar.get(Calendar.HOUR_OF_DAY) < NIGHT_ENDS) night.add(record);
        }
        kept = regular.size();
        for (int i = 0; i < ahead.length; i++) ahead[i] = misses(regular, MINUTES_AHEAD[i]);
        afterFood = misses(food, USUAL_AHEAD);
        afterCorrection = misses(correction, USUAL_AHEAD);
        overnight = misses(night, USUAL_AHEAD);

        final List<Long> known = lowsWithProjections();
        lows = known.size();
        projection = warnings(known, false);
        trend = warnings(known, true);
        examples(regular);
        settings(regular);
    }

    // ---- how close

    /** Above 0 if it was projected too high. NaN if the line had ended, there were no readings, or something was logged in between. */
    private double miss(final ProjectionRecord record, final int minutes) {
        if (changedLater(record.timestamp, minutes)) return Double.NaN;
        return projected(record, minutes) - actual(record.timestamp + minutes * MINUTE);
    }

    double projected(final ProjectionRecord record, final int minutes) {
        return limit((minutes == 0 ? record.glucose : record.projected(minutes)) / mgdlPerMmol);
    }

    private static double limit(final double mmol) {
        return Math.max(LEAST, Math.min(MOST, mmol)); // NaN stays NaN
    }

    /** Between the readings before and after, or NaN if they are too far apart. */
    double actual(final long time) {
        final int next = ClinicReport.firstAtOrAfter(readings.times, time);
        if (next >= readings.times.length) return Double.NaN;
        if (readings.times[next] == time) return limit(readings.mmol[next]);
        if (next == 0 || readings.times[next] - readings.times[next - 1] > READINGS_GAP) return Double.NaN;
        final double part = (double) (time - readings.times[next - 1]) / (readings.times[next] - readings.times[next - 1]);
        return limit(readings.mmol[next - 1] + part * (readings.mmol[next] - readings.mmol[next - 1]));
    }

    private Misses misses(final List<ProjectionRecord> of, final int minutes) {
        final List<Double> sizes = new ArrayList<>(), signed = new ArrayList<>(), level = new ArrayList<>();
        for (final ProjectionRecord record : of) {
            final double miss = miss(record, minutes);
            if (Double.isNaN(miss)) continue;
            signed.add(miss);
            sizes.add(Math.abs(miss));
            level.add(Math.abs(projected(record, 0) - actual(record.timestamp + minutes * MINUTE)));
        }
        final Misses misses = new Misses();
        misses.count = sizes.size();
        if (misses.count == 0) return misses;
        misses.typical = share(sizes, 0.5);
        misses.nineInTen = share(sizes, 0.9);
        misses.tooHigh = share(signed, 0.5);
        misses.ifLevel = share(level, 0.5);
        return misses;
    }

    private static double share(final List<Double> values, final double fraction) {
        Collections.sort(values);
        return DailyPattern.percentile(values, fraction);
    }

    // ---- what was logged

    private boolean changedLater(final long from, final int minutes) {
        final long to = from + minutes * MINUTE;
        return ate(from + 1, to + 1) || injected(from + 1, to + 1);
    }

    private boolean ate(final long from, final long to) {
        for (final ClinicReport.Carbs carbs : data.carbs) if (carbs.time >= from && carbs.time < to) return true;
        return false;
    }

    private boolean injected(final long from, final long to) {
        for (final ClinicReport.Dose dose : data.rapid) if (dose.time >= from && dose.time < to) return true;
        return false;
    }

    // ---- lows

    /** Those that began while projections were being kept. */
    private List<Long> lowsWithProjections() {
        final List<Long> known = new ArrayList<>();
        for (final long low : readings.lowStarts) {
            for (final ProjectionRecord record : records) {
                if (record.timestamp < low && low - record.timestamp <= SAME_WARNING) {
                    known.add(low);
                    break;
                }
            }
        }
        return known;
    }

    private Warnings warnings(final List<Long> lows, final boolean fromTrend) {
        final Warnings result = new Warnings();
        final List<long[]> warnings = new ArrayList<>(); // when it was first given, last given, and the latest it could come true
        for (final ProjectionRecord record : records) {
            final long expected = fromTrend ? record.trendLow : record.projectedLow;
            if (expected != ProjectionRecord.NOT_KNOWN) result.known = true;
            if (expected <= 0 || record.glucose < record.lowMark) continue; // low already
            long[] warning = warnings.isEmpty() ? null : warnings.get(warnings.size() - 1);
            if (warning == null || record.timestamp - warning[1] > SAME_WARNING || lowBetween(lows, warning[0], record.timestamp)) {
                warnings.add(warning = new long[]{record.timestamp, 0, 0});
            }
            warning[1] = record.timestamp;
            warning[2] = Math.max(warning[2], expected + LATE);
        }
        final List<Double> early = new ArrayList<>();
        for (final long low : lows) {
            long given = 0;
            for (final long[] warning : warnings) if (warning[0] < low && low <= warning[2]) given = warning[0];
            if (given == 0) {
                result.missed++;
            } else {
                result.predicted++;
                early.add((double) (low - given) / MINUTE);
            }
        }
        if (!early.isEmpty()) result.minutesBefore = share(early, 0.5);
        for (final long[] warning : warnings) {
            if (warning[2] > until || Double.isNaN(actual(warning[2] - LATE)) || lowBetween(lows, warning[0], warning[2])) continue;
            if (ate(warning[0], warning[2])) result.eaten++;
            else result.neverCame++;
        }
        return result;
    }

    private static boolean lowBetween(final List<Long> lows, final long from, final long to) {
        for (final long low : lows) if (low > from && low <= to) return true;
        return false;
    }

    // ---- examples and settings

    private void examples(final List<ProjectionRecord> regular) {
        final List<ProjectionRecord> worst = new ArrayList<>();
        for (final ProjectionRecord record : regular) if (!Double.isNaN(miss(record, USUAL_AHEAD))) worst.add(record);
        worst.sort((a, b) -> Double.compare(Math.abs(miss(b, USUAL_AHEAD)), Math.abs(miss(a, USUAL_AHEAD))));
        for (final ProjectionRecord record : worst) {
            boolean separate = true;
            for (final ProjectionRecord other : examples) separate &= Math.abs(record.timestamp - other.timestamp) >= BETWEEN_EXAMPLES;
            if (separate) examples.add(record);
            if (examples.size() == EXAMPLES) break;
        }
        examples.sort((a, b) -> Long.compare(a.timestamp, b.timestamp));
    }

    private void settings(final List<ProjectionRecord> regular) {
        final Map<String, Settings> all = new LinkedHashMap<>();
        for (final ProjectionRecord record : regular) {
            all.computeIfAbsent(Math.round(record.sensitivity) + "/" + record.carbRatio + "/" + record.longCurve,
                    key -> new Settings(record, mgdlPerMmol)).records.add(record);
        }
        for (final Settings one : all.values()) {
            one.misses = misses(one.records, USUAL_AHEAD);
            if (one.misses.count >= FOR_SETTINGS) settings.add(one);
        }
        if (settings.size() < 2) settings.clear();
    }
}

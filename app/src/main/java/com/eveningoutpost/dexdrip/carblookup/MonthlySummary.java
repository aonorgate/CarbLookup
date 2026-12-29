package com.eveningoutpost.dexdrip.carblookup;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** The figures in the monthly summary. The month is compared with the one before. Glucose is in mmol/L. */
final class MonthlySummary {

    /** One month's average and time in range, for the charts. */
    static final class MonthFigures {
        /** Its first moment. */
        final long start;
        final double average, inRange;

        MonthFigures(final long start, final double average, final double inRange) {
            this.start = start;
            this.average = average;
            this.inRange = inRange;
        }
    }

    /** Glucose while one kind of event could have affected it, or the rest of the time. */
    static final class Affected {
        /** Null for the rest of the month. */
        final HealthEvent.Type type;
        int logged, lows, readings;
        double average, timeLow;

        private Affected(final HealthEvent.Type type) {
            this.type = type;
        }
    }

    /** Fewer months than this don't make a chart. */
    static final int MONTHS_FOR_CHART = 3;

    final ClinicReport month;
    /** Null without readings in the month before. */
    final ClinicReport before;
    /** Over the days up to the end of the month that a clinic report would use, for the projected ratios. */
    final ClinicReport ratios;
    final MonthlyAdvice advice;
    final List<MonthFigures> months;
    /** Each kind that was logged, then the rest of the month. Empty when none were. */
    final List<Affected> events = new ArrayList<>();
    /** Average rise after eating at each mealtime, or NaN. */
    final double[] rises = new double[RatioEstimate.MEALS];

    /**
     * @param data  what a clinic report at the end of the month would use
     * @param start the month's first moment
     * @return null without readings in the month
     */
    static MonthlySummary from(final ClinicReport.Data data, final long start, final double[] agreedRatios, final List<MonthFigures> months) {
        final Calendar calendar = Calendar.getInstance(data.zone);
        calendar.setTimeInMillis(data.now);
        final int days = calendar.get(Calendar.DAY_OF_MONTH);
        final ClinicReport month = ClinicReport.from(data.over(days, data.now, false, data.limits));
        return month == null || month.all.readings == 0 ? null : new MonthlySummary(data, start, days, month, agreedRatios, months);
    }

    private MonthlySummary(final ClinicReport.Data data, final long start, final int days, final ClinicReport month,
                           final double[] agreedRatios, final List<MonthFigures> months) {
        this.month = month;
        final long endBefore = start - 1;
        final Calendar calendar = Calendar.getInstance(data.zone);
        calendar.setTimeInMillis(endBefore);
        final ClinicReport last = ClinicReport.from(data.over(calendar.get(Calendar.DAY_OF_MONTH), endBefore, false, data.limits));
        before = last == null || last.all.readings == 0 ? null : last;
        ratios = ClinicReport.from(data);
        final ClinicReport.Data usual = data.over(days, data.now, false, GlucoseLimits.USUAL);
        advice = new MonthlyAdvice(data.limits.areUsual() ? month : ClinicReport.from(usual), usual, ratios.estimate, agreedRatios);
        this.months = months;
        for (int type = 0; type < rises.length; type++) {
            double sum = 0;
            int count = 0;
            for (final ClinicReport.Meal meal : month.meals) {
                if (meal.type != type || Double.isNaN(meal.rise)) continue;
                sum += meal.rise;
                count++;
            }
            rises[type] = count == 0 ? Double.NaN : sum / count;
        }
        events(data.events, start, data.now);
    }

    private void events(final List<HealthEvent> all, final long start, final long end) {
        for (final HealthEvent.Type type : HealthEvent.Type.values()) {
            final List<HealthEvent> of = new ArrayList<>();
            final Affected row = new Affected(type);
            for (final HealthEvent event : all) {
                if (event.type == type && event.affects(start, end)) of.add(event);
            }
            row.logged = of.size();
            if (row.logged > 0) events.add(fill(row, of, true));
        }
        if (!events.isEmpty()) events.add(fill(new Affected(null), all, false));
    }

    /** From the time that one of these affected, or that none of them did. */
    private Affected fill(final Affected row, final List<HealthEvent> of, final boolean affected) {
        for (int i = 0; i < month.times.length; i++) {
            if (isAffected(of, month.times[i]) != affected) continue;
            row.readings++;
            row.average += month.mmol[i];
            if (month.mmol[i] < month.limits.low) row.timeLow++;
        }
        for (final long low : month.lowStarts) if (isAffected(of, low) == affected) row.lows++;
        if (row.readings > 0) {
            row.average /= row.readings;
            row.timeLow *= 100d / row.readings;
        }
        return row;
    }

    private static boolean isAffected(final List<HealthEvent> events, final long time) {
        for (final HealthEvent event : events) if (event.affects(time, time + 1)) return true;
        return false;
    }
}

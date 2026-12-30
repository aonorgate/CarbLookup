package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.SpannableStringBuilder;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.HeaderStats;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Draws the monthly summary as two A4 pages. It is for the person themselves, so it carries no name or number. */
final class MonthlySummaryPdf extends ReportSheet {

    private final MonthlySummary summary;
    private final ClinicReport month;
    private final double[] agreedRatios;
    private final String name;

    /** @param name the month and year */
    MonthlySummaryPdf(final Context context, final MonthlySummary summary, final ClinicDetails details, final String name,
                      final boolean soFar, final boolean mgdl, final TimeZone zone) {
        super(context, summary.month.limits, mgdl, zone);
        this.summary = summary;
        month = summary.month;
        agreedRatios = details.agreedRatios;
        this.name = soFar ? text(R.string.monthly_summary_so_far, name) : name;
    }

    // ---- page 1

    @Override
    void firstPage() {
        title(text(R.string.monthly_pdf_title, name), 20);
        final SpannableStringBuilder period = new SpannableStringBuilder();
        bold(period, text(R.string.clinic_pdf_to, date(month.firstDay, false), date(month.lastDay, true)) + ".");
        period.append(' ').append(text(R.string.monthly_pdf_period, month.coveragePercent));
        note(period);

        heading(text(R.string.monthly_pdf_against));
        comparison();

        heading(text(R.string.clinic_pdf_time_in_range));
        if (summary.before != null) monthBar(summary.before);
        monthBar(month);

        heading(text(R.string.clinic_pdf_typical_day));
        typicalDay(month.pattern, 200);

        if (summary.months.size() >= MonthlySummary.MONTHS_FOR_CHART) {
            heading(text(R.string.monthly_pdf_by_month));
            final float middle = (LEFT + RIGHT) / 2;
            byMonth(LEFT, middle - 11, false);
            byMonth(middle + 11, RIGHT, true);
        }
        footer(1);
    }

    private void comparison() {
        final ClinicReport before = summary.before;
        final float[] at = {LEFT + 15, RIGHT - 180, RIGHT - 92, RIGHT - 4};
        final Paint.Align r = Paint.Align.RIGHT;
        final Paint.Align[] align = {Paint.Align.LEFT, r, r, r};
        header(at, align, "", before == null ? "" : date(before.lastDay, "LLLL"), date(month.lastDay, "LLLL"), before == null ? "" : text(R.string.clinic_pdf_change));
        figure(at, align, 0, text(R.string.clinic_pdf_average_glucose), report -> report.all.average, value -> glucose(value) + " " + unit(), true);
        figure(at, align, -1, text(R.string.monthly_pdf_hba1c), report -> HeaderStats.a1cPercent(report.all.average * Constants.MMOLL_TO_MGDL), value -> one(value) + "%", false);
        figure(at, align, 1, text(R.string.clinic_pdf_time_in_range), report -> report.all.inRange, value -> one(value) + "%", false);
        figure(at, align, 2, text(R.string.clinic_pdf_time_high, glucose(limits.high)), report -> report.all.allHigh(), value -> one(value) + "%", false);
        figure(at, align, 3, text(R.string.clinic_pdf_time_low, glucose(limits.low)), report -> report.all.allLow(), value -> one(value) + "%", false);
        figure(at, align, -1, text(R.string.monthly_pdf_variability), report -> report.all.variability, value -> one(value) + "%", false);
        row(at, align, true, text(R.string.monthly_pdf_lows), before == null ? "" : String.valueOf(before.lowCount), String.valueOf(month.lowCount),
                before == null ? "" : before.lowCount == month.lowCount ? text(R.string.clinic_pdf_same)
                        : text(month.lowCount > before.lowCount ? R.string.clinic_pdf_up : R.string.clinic_pdf_down, String.valueOf(Math.abs(month.lowCount - before.lowCount))));
        y += 4;
        if (before == null) {
            paragraph(text(R.string.monthly_pdf_no_before), SMALL, MUTED);
            return;
        }
        ragKey(R.string.clinic_pdf_progress_good, R.string.clinic_pdf_progress_same, R.string.clinic_pdf_progress_worse);
        if (before.coveragePercent < MonthlyAdvice.COVERAGE) paragraph(text(R.string.monthly_pdf_before_few, before.coveragePercent), SMALL, MUTED);
    }

    private interface Figure {
        double of(ClinicReport report);
    }

    private interface Written {
        String as(double value);
    }

    /** @param progress the line of {@link ClinicReport#progress}, or -1 for a figure that isn't marked */
    private void figure(final float[] at, final Paint.Align[] align, final int progress, final String label, final Figure figure,
                        final Written written, final boolean isGlucose) {
        final double now = figure.of(month);
        if (summary.before == null) {
            row(at, align, false, label, "", written.as(now), "");
            return;
        }
        final double then = figure.of(summary.before);
        if (progress >= 0) ragIcon(ClinicReport.progress(progress, then, now), LEFT + 5, y + 7.8f);
        row(at, align, true, label, written.as(then), written.as(now), change(then, now, isGlucose));
    }

    private void monthBar(final ClinicReport report) {
        put(date(report.lastDay, "LLLL"), LEFT, y + 10, TEXT, INK, true, Paint.Align.LEFT);
        bar(report.all, LEFT + 95, RIGHT, 14, true);
        y += 6;
    }

    /** A line with a dot for each month, and the figure over each dot. A month without readings leaves a gap. */
    private void byMonth(final float left, final float right, final boolean inRange) {
        put(inRange ? text(R.string.monthly_pdf_in_range_by_month) : text(R.string.monthly_pdf_average_by_month, unit()), left, y + 8, SMALL, MUTED, false, Paint.Align.LEFT);
        final float top = y + 28, base = FOOT - 36;
        double least = Double.MAX_VALUE, most = 0;
        for (final MonthlySummary.MonthFigures figures : summary.months) {
            final double value = inRange ? figures.inRange : figures.average;
            least = Math.min(least, value);
            most = Math.max(most, value);
        }
        final double room = Math.max(inRange ? 5 : 0.5, (most - least) * 0.15); // so a small change doesn't look like a big one
        least -= room;
        most += room;
        final int first = monthNumber(summary.months.get(0).start), last = monthNumber(summary.months.get(summary.months.size() - 1).start);
        final float step = (right - left - 24) / Math.max(1, last - first);
        final Path path = new Path();
        int previous = Integer.MIN_VALUE;
        final List<float[]> dots = new ArrayList<>();
        for (final MonthlySummary.MonthFigures figures : summary.months) {
            final double value = inRange ? figures.inRange : figures.average;
            final int number = monthNumber(figures.start);
            final float x = left + 12 + (number - first) * step, at = (float) (base - (value - least) * (base - top) / (most - least));
            if (number == previous + 1) path.lineTo(x, at);
            else path.moveTo(x, at);
            previous = number;
            dots.add(new float[]{x, at});
            put(inRange ? whole(value) : glucose(value), x, at - 6, 8, INK, false, Paint.Align.CENTER);
            put(date(figures.start, "LLL"), x, base + 14, 8, MUTED, false, Paint.Align.CENTER);
        }
        fill.setColor(RULE);
        canvas.drawRect(left, base, right, base + 0.7f, fill);
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.8f);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(BLUE);
        canvas.drawPath(path, stroke);
        fill.setColor(BLUE);
        for (final float[] dot : dots) canvas.drawCircle(dot[0], dot[1], 2.8f, fill);
    }

    private int monthNumber(final long time) {
        return Integer.parseInt(date(time, Locale.US, "yyyy")) * 12 + Integer.parseInt(date(time, Locale.US, "M"));
    }

    // ---- page 2

    @Override
    void secondPage() {
        title(text(R.string.monthly_pdf_title_2), 16);
        y -= 4;
        heading(text(R.string.monthly_pdf_advice));
        advice();

        heading(text(R.string.monthly_pdf_meals));
        meals();

        if (!summary.events.isEmpty()) {
            heading(text(R.string.monthly_pdf_events));
            events();
        }

        heading(text(R.string.monthly_pdf_about));
        bullet(text(R.string.clinic_pdf_about_sensor));
        bullet(text(R.string.monthly_pdf_about_rules, glucose(GlucoseLimits.USUAL.low), unit()));
        if (month.earlierLeftOut) bullet(text(R.string.monthly_pdf_about_from, date(month.mealsFrom, true)));
        bottom = y;
        footer(2);
    }

    private void advice() {
        final MonthlyAdvice advice = summary.advice;
        if (advice.tooLittle) {
            paragraph(text(R.string.monthly_pdf_too_little, MonthlyAdvice.DAYS_OF_READINGS), TEXT, INK);
            return;
        }
        if (advice.items.isEmpty()) paragraph(text(R.string.monthly_pdf_nothing), TEXT, INK);
        int number = 1;
        for (final MonthlyAdvice.Item item : advice.items) {
            put(String.valueOf(number++), LEFT + 2, y + 11, 13, BLUE, true, Paint.Align.LEFT);
            final SpannableStringBuilder what = new SpannableStringBuilder();
            bold(what, what(item) + ".");
            y += paragraphAt(what, LEFT + 20, y, RIGHT - LEFT - 20, 10.5f, INK);
            y += paragraphAt(why(item), LEFT + 20, y + 1, RIGHT - LEFT - 20, TEXT, INK) + 1;
            y += paragraphAt(text(item.rule.forClinic ? R.string.monthly_pdf_discuss : R.string.monthly_pdf_try) + "  ·  "
                    + text(item.clear ? R.string.monthly_pdf_clear : R.string.monthly_pdf_possible), LEFT + 20, y + 1, RIGHT - LEFT - 20, SMALL, MUTED) + 8;
        }
        if (month.coveragePercent < MonthlyAdvice.COVERAGE) {
            y += 2;
            paragraph(text(R.string.monthly_pdf_not_covered, MonthlyAdvice.COVERAGE), SMALL, MUTED);
        }
        y += 4;
        note(text(R.string.monthly_pdf_warning));
    }

    private String what(final MonthlyAdvice.Item item) {
        switch (item.rule) {
            case LOWS_SAME_TIME:
                return text(R.string.monthly_advice_lows_time, clock(item.fromMinute), clock(item.toMinute));
            case LOWS_SERIOUS:
                return text(R.string.monthly_advice_serious);
            case OVERNIGHT_FALL:
                return text(R.string.monthly_advice_fall);
            case OVERNIGHT_RISE:
                return text(R.string.monthly_advice_rise);
            case RATIO:
                return text(item.value < item.compared ? R.string.monthly_advice_ratio_more : R.string.monthly_advice_ratio_less, mealtime(item.meal));
            case LOWS_FIRST:
                return text(R.string.monthly_advice_lows_first);
            case LATE_DOSES:
                return text(R.string.monthly_advice_late, mealtime(item.meal));
            case UNDOSED_MEALS:
                return text(R.string.monthly_advice_undosed);
            default:
                return text(R.string.monthly_advice_food, item.food);
        }
    }

    /** The evidence. */
    private String why(final MonthlyAdvice.Item item) {
        final String change = glucose(item.value) + " " + unit();
        switch (item.rule) {
            case LOWS_SAME_TIME:
                String why = text(R.string.monthly_advice_lows_time_why, item.count);
                if (item.withRapid > 0) why += " " + text(R.string.monthly_advice_lows_rapid, item.withRapid, item.dosesKnown);
                else if (item.dosesKnown > 0) why += " " + text(R.string.monthly_advice_lows_no_rapid, item.dosesKnown);
                return item.afterEvent == 0 ? why : why + " " + text(R.string.monthly_advice_lows_event, item.afterEvent);
            case LOWS_SERIOUS:
                return text(R.string.monthly_advice_serious_why, glucose(GlucoseLimits.USUAL.veryLow) + " " + unit(), item.count, one(item.value));
            case OVERNIGHT_FALL:
            case OVERNIGHT_RISE:
                final String nights = text(item.rule == MonthlyAdvice.Rule.OVERNIGHT_FALL ? R.string.monthly_advice_fall_why : R.string.monthly_advice_rise_why, item.count, item.of, change);
                return item.since == 0 ? nights : nights + " " + text(R.string.monthly_advice_since, date(item.since, false));
            case RATIO:
                return text(item.comparedIsAgreed ? R.string.monthly_advice_ratio_agreed : R.string.monthly_advice_ratio_actual, whole(item.value),
                        item.comparedIsAgreed ? number(item.compared) : one(item.compared));
            case LOWS_FIRST:
                return text(R.string.monthly_advice_lows_first_why, item.count);
            case LATE_DOSES:
                return text(R.string.monthly_advice_late_why, item.count, item.of, change);
            case UNDOSED_MEALS:
                return text(R.string.monthly_advice_undosed_why, item.count, item.of, (int) MonthlyAdvice.UNDOSED_GRAMS);
            default:
                return text(R.string.monthly_advice_food_why, item.count, item.of, change);
        }
    }

    private String mealtime(final int meal) {
        return text(MEAL_NAMES[meal]).toLowerCase(Locale.getDefault());
    }

    private void meals() {
        if (month.meals.isEmpty()) {
            paragraph(text(R.string.clinic_pdf_no_meals), TEXT, INK);
            return;
        }
        final float[] at = {LEFT, LEFT + 88, LEFT + 160, LEFT + 238, LEFT + 312, LEFT + 384, RIGHT - 4};
        final Paint.Align r = Paint.Align.RIGHT;
        final Paint.Align[] align = {Paint.Align.LEFT, r, r, r, r, r, r};
        header(at, align, text(R.string.clinic_pdf_mealtime), text(R.string.clinic_pdf_meal_count), text(R.string.clinic_pdf_average_carbs),
                text(R.string.monthly_pdf_rise), text(R.string.monthly_pdf_agreed), text(R.string.clinic_pdf_actual), text(R.string.clinic_pdf_projected));
        final RatioEstimate estimate = summary.ratios.estimate;
        for (int m = 0; m < month.mealtimes.length; m++) {
            final ClinicReport.Mealtime meal = month.mealtimes[m];
            final RatioEstimate.Ratio ratio = estimate.ratios[m];
            row(at, align, false, text(MEAL_NAMES[m]), String.valueOf(meal.meals), meal.meals == 0 ? "–" : text(R.string.clinic_pdf_grams, whole(meal.averageCarbs)),
                    Double.isNaN(summary.rises[m]) ? "–" : glucose(summary.rises[m]) + " " + unit(),
                    agreedRatios[m] <= 0 ? "–" : text(R.string.clinic_pdf_ratio, number(agreedRatios[m])),
                    meal.rated == 0 ? "–" : text(R.string.clinic_pdf_ratio, one(meal.actualRatio)),
                    ratio != null ? text(R.string.clinic_pdf_ratio, Math.round(ratio.gramsPerUnit))
                            : text(estimate.disagreesWithCorrection ? R.string.clinic_pdf_not_shown : R.string.clinic_pdf_not_enough));
        }
        y += 4;
        paragraph(text(R.string.monthly_pdf_ratio_dates, date(Math.max(summary.ratios.firstDay, summary.ratios.mealsFrom), true), date(summary.ratios.lastDay, true)), SMALL, MUTED);
        if (month.estimatedMeals > 0) paragraph(text(R.string.clinic_pdf_estimated_note, month.estimatedMeals), SMALL, MUTED);
        if (estimate.disagreesWithCorrection) paragraph(text(R.string.clinic_pdf_correction_note), SMALL, MUTED);
    }

    private void events() {
        final float[] at = {LEFT, LEFT + 170, LEFT + 250, LEFT + 350, LEFT + 430, RIGHT - 4};
        final Paint.Align r = Paint.Align.RIGHT;
        final Paint.Align[] align = {Paint.Align.LEFT, r, r, r, r, r};
        header(at, align, text(R.string.monthly_pdf_event), text(R.string.monthly_pdf_event_logged), text(R.string.monthly_pdf_event_time),
                text(R.string.clinic_pdf_average_glucose), text(R.string.monthly_pdf_event_low), text(R.string.monthly_pdf_event_lows));
        for (final MonthlySummary.Affected row : summary.events) {
            row(at, align, false, text(row.type == null ? R.string.monthly_pdf_event_rest : row.type.name), row.type == null ? "" : String.valueOf(row.logged),
                    text(R.string.monthly_pdf_event_hours, Math.round(row.readings / 12f)), row.readings == 0 ? "–" : glucose(row.average) + " " + unit(),
                    row.readings == 0 ? "–" : one(row.timeLow) + "%", String.valueOf(row.lows));
        }
        y += 4;
        paragraph(text(R.string.monthly_pdf_event_note), SMALL, MUTED);
    }
}

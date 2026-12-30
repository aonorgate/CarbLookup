package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.graphics.Paint;
import android.text.SpannableStringBuilder;

import androidx.annotation.StringRes;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.HeaderStats;

import java.util.List;
import java.util.TimeZone;

/** Draws the clinic report as two A4 pages. All the text stays text, so it can be searched and copied. */
final class ClinicReportPdf extends ReportSheet {

    /** Points by which a goal is just missed: for all high and in range, and for the others. */
    private static final int NEAR_WIDE = 5, NEAR = 1;
    private static final int MOST_BASAL_ROWS = 6;
    private static final int[] PARTS = {R.string.clinic_pdf_night, R.string.clinic_pdf_morning,
            R.string.clinic_pdf_midday, R.string.clinic_pdf_evening};

    private final ClinicReport report;
    private final ClinicDetails details;
    private final long now;

    ClinicReportPdf(final Context context, final ClinicReport report, final ClinicDetails details, final boolean mgdl,
                    final long now, final TimeZone zone) {
        super(context, report.limits, mgdl, zone);
        this.report = report;
        this.details = details;
        this.now = now;
    }

    // ---- page 1

    @Override
    void firstPage() {
        title(text(R.string.clinic_pdf_title), 20);
        final float born = LEFT + 165, second = LEFT + 285, third = LEFT + 400;
        label(LEFT, text(R.string.clinic_report_name), orNotGiven(details.name), details.name.isEmpty(), born - LEFT - 10);
        label(born, text(R.string.clinic_report_birth), orNotGiven(ClinicDetails.showBirth(details.birth)), details.birth.isEmpty(), second - born - 10);
        label(second, text(R.string.clinic_report_patient_number), orNotGiven(details.patientNumber),
                details.patientNumber.isEmpty(), third - second - 10);
        label(third, text(R.string.clinic_pdf_produced), date(now, true), false, RIGHT - third);
        y += 34;

        final SpannableStringBuilder period = new SpannableStringBuilder();
        bold(period, text(R.string.clinic_pdf_to, date(report.firstDay, !sameYear(report.firstDay, report.lastDay)), date(report.lastDay, true)) + ".");
        period.append(" ").append(text(report.coveragePercent < ClinicReport.EARLY_PERCENT ? R.string.clinic_pdf_period_early
                : R.string.clinic_pdf_period, report.coveragePercent));
        note(period);

        y += 10;
        final ClinicReport.Stretch all = report.all;
        final double average = all.average * Constants.MMOLL_TO_MGDL;
        final String[][] figures = {
                {glucose(all.average), text(R.string.clinic_pdf_average, unit())},
                {one(HeaderStats.a1cPercent(average)) + "%", text(R.string.clinic_pdf_hba1c, Math.round(HeaderStats.a1cMmolMol(average)))},
                {Math.round(all.inRange) + "%", text(R.string.clinic_pdf_in_range)},
                {one(all.variability) + "%", text(R.string.clinic_pdf_variability)},
                {String.valueOf(report.lowCount), text(R.string.clinic_pdf_lows)}};
        final float each = (RIGHT - LEFT) / figures.length;
        for (int i = 0; i < figures.length; i++) {
            put(figures[i][0], LEFT + i * each, y + 18, 19, INK, true, Paint.Align.LEFT);
            paragraphAt(figures[i][1], LEFT + i * each, y + 23, each - 10, SMALL, MUTED);
        }
        y += 50;

        heading(text(R.string.clinic_pdf_time_in_range));
        bar(all, LEFT, RIGHT, 16, false);
        y += 4;
        final float[] at = {LEFT, LEFT + 105, LEFT + 290, LEFT + 327}; // the last after its icon
        final Paint.Align[] align = {Paint.Align.LEFT, Paint.Align.LEFT, Paint.Align.RIGHT, Paint.Align.LEFT};
        header(at, align, text(R.string.clinic_pdf_range), unit(), text(R.string.clinic_pdf_share), text(R.string.clinic_pdf_goal));
        rangeRow(at, align, VERY_HIGH, R.string.clinic_pdf_very_high, text(R.string.clinic_pdf_above, glucose(limits.veryHigh)), all.veryHigh,
                ClinicReport.under(ClinicReport.VERY_HIGH_GOAL, all.veryHigh, NEAR), text(R.string.clinic_pdf_under, percent(ClinicReport.VERY_HIGH_GOAL)));
        rangeRow(at, align, HIGH, R.string.clinic_pdf_high, text(R.string.clinic_pdf_to, glucose(limits.high), glucose(limits.veryHigh)), all.high,
                ClinicReport.under(ClinicReport.HIGH_GOAL, all.allHigh(), NEAR_WIDE), text(R.string.clinic_pdf_under_high, percent(ClinicReport.HIGH_GOAL), one(all.allHigh())));
        rangeRow(at, align, IN, R.string.clinic_pdf_in, text(R.string.clinic_pdf_to, glucose(limits.low), glucose(limits.high)), all.inRange,
                ClinicReport.atLeast(ClinicReport.IN_RANGE_GOAL, all.inRange, NEAR_WIDE), text(R.string.clinic_pdf_or_more, percent(ClinicReport.IN_RANGE_GOAL)));
        rangeRow(at, align, LOW, R.string.clinic_pdf_low, text(R.string.clinic_pdf_to, glucose(limits.veryLow), mgdl ? whole(limits.low * Constants.MMOLL_TO_MGDL - 1) : one(limits.low - 0.1)), all.low,
                ClinicReport.under(ClinicReport.LOW_GOAL, all.allLow(), NEAR), text(R.string.clinic_pdf_under_low, percent(ClinicReport.LOW_GOAL), one(all.allLow())));
        rangeRow(at, align, VERY_LOW, R.string.clinic_pdf_very_low, text(R.string.clinic_pdf_below, glucose(limits.veryLow)), all.veryLow,
                ClinicReport.under(ClinicReport.VERY_LOW_GOAL, all.veryLow, NEAR), text(R.string.clinic_pdf_under, percent(ClinicReport.VERY_LOW_GOAL)));
        y += 4;
        ragKey(R.string.clinic_pdf_goal_met, R.string.clinic_pdf_goal_near, R.string.clinic_pdf_goal_missed);
        paragraph(text(R.string.clinic_pdf_goal_rule, NEAR_WIDE, NEAR), SMALL, MUTED);
        if (!limits.areUsual()) {
            final GlucoseLimits usual = GlucoseLimits.USUAL;
            paragraph(text(R.string.clinic_pdf_other_limits, glucose(usual.veryLow), glucose(usual.low), glucose(usual.high), glucose(usual.veryHigh), unit()), SMALL, MUTED);
        }

        heading(text(R.string.clinic_pdf_improving));
        improving();

        heading(text(R.string.clinic_pdf_typical_day));
        typicalDay(report.pattern, 250);
        footer(1);
    }

    private void rangeRow(final float[] at, final Paint.Align[] align, final int colour, @StringRes final int name,
                          final String range, final double share, final ClinicReport.Rag rag, final String goal) {
        fill.setColor(colour);
        canvas.drawRoundRect(at[0], y + 3.5f, at[0] + 8.5f, y + 12, 1.5f, 1.5f, fill);
        put(text(name), at[0] + 14, y + 11, TEXT, INK, false, Paint.Align.LEFT);
        ragIcon(rag, at[3] - 10, y + 7.8f);
        row(at, align, false, "", range, one(share) + "%", goal);
    }

    private void improving() {
        final List<ClinicReport.Stretch> blocks = report.blocks;
        if (blocks.isEmpty()) {
            paragraph(text(R.string.clinic_pdf_too_short), TEXT, INK);
            return;
        }
        final int[] names = blocks.size() == 2 ? new int[]{R.string.clinic_pdf_first_half, R.string.clinic_pdf_second_half}
                : new int[]{R.string.clinic_pdf_first, R.string.clinic_pdf_middle, R.string.clinic_pdf_last};
        for (int b = 0; b < names.length; b++) {
            put(text(names[b]), LEFT, y + 7, TEXT, INK, true, Paint.Align.LEFT);
            put(text(R.string.clinic_pdf_to, date(blocks.get(b).firstDay, "d MMM"), date(blocks.get(b).lastDay, "d MMM")), LEFT, y + 17, SMALL, MUTED, false, Paint.Align.LEFT);
            bar(blocks.get(b), LEFT + 95, RIGHT, 14, true);
            y += 9;
        }
        final int columns = names.length + 2;
        final float[] at = new float[columns];
        final Paint.Align[] align = new Paint.Align[columns];
        final String[] heads = new String[columns];
        for (int c = 0; c < columns; c++) {
            at[c] = c == 0 ? LEFT : RIGHT - (columns - 1 - c) * 88 - 4;
            align[c] = c == 0 ? Paint.Align.LEFT : Paint.Align.RIGHT;
            heads[c] = c == 0 ? "" : c <= names.length ? text(names[c - 1]) : text(R.string.clinic_pdf_change);
        }
        header(at, align, heads);
        at[0] = LEFT + 15; // after the icon
        for (int line = 0; line < 4; line++) {
            ragIcon(ClinicReport.progress(line, figure(blocks.get(0), line), figure(blocks.get(names.length - 1), line)), LEFT + 5, y + 7.8f);
            final String[] cells = new String[columns];
            cells[0] = line == 0 ? text(R.string.clinic_pdf_average_glucose) : line == 1 ? text(R.string.clinic_pdf_time_in_range)
                    : line == 2 ? text(R.string.clinic_pdf_time_high, glucose(limits.high)) : text(R.string.clinic_pdf_time_low, glucose(limits.low));
            for (int b = 0; b < names.length; b++) {
                cells[b + 1] = line == 0 ? glucose(figure(blocks.get(b), line)) + " " + unit() : one(figure(blocks.get(b), line)) + "%";
            }
            cells[columns - 1] = change(figure(blocks.get(0), line), figure(blocks.get(names.length - 1), line), line == 0);
            row(at, align, true, cells);
        }
        y += 4;
        ragKey(R.string.clinic_pdf_progress_good, R.string.clinic_pdf_progress_same, R.string.clinic_pdf_progress_worse);
        final double[] least = ClinicReport.REAL_CHANGE;
        paragraph(text(R.string.clinic_pdf_progress_rule, glucose(least[0]), unit(), whole(least[1]), whole(least[3])), SMALL, MUTED);
        paragraph(text(blocks.size() == 2 ? R.string.clinic_pdf_halves_note : R.string.clinic_pdf_thirds_note,
                Math.round(report.days / (float) blocks.size())), SMALL, MUTED);
    }

    private static String percent(final int goal) {
        return goal + "%";
    }

    private static double figure(final ClinicReport.Stretch block, final int line) {
        return line == 0 ? block.average : line == 1 ? block.inRange : line == 2 ? block.allHigh() : block.allLow();
    }

    // ---- page 2

    @Override
    void secondPage() {
        title(text(R.string.clinic_pdf_title_2), 16);
        y -= 4;
        heading(text(R.string.clinic_pdf_meals));
        meals();

        heading(text(R.string.clinic_pdf_agreed));
        agreed();

        heading(text(R.string.clinic_pdf_overall));
        overall();

        final float middle = (LEFT + RIGHT) / 2, top = y;
        episodes(report.lows, LEFT, middle - 11, text(R.string.clinic_pdf_lows_heading, glucose(limits.low), unit()), R.string.clinic_pdf_lowest);
        y = top;
        episodes(report.highs, middle + 11, RIGHT, text(R.string.clinic_pdf_highs_heading, glucose(limits.veryHigh), unit()), R.string.clinic_pdf_highest);

        heading(text(R.string.clinic_pdf_about));
        bullet(text(R.string.clinic_pdf_about_sensor));
        bullet(text(R.string.clinic_pdf_about_episodes, date(now, "HH:mm, d MMMM")));
        bullet(text(R.string.clinic_pdf_about_logged));
        if (report.eventCount > 0) bullet(text(R.string.clinic_pdf_about_events, report.eventCount));
        bottom = y;
        footer(2);
    }

    private void meals() {
        int total = 0;
        boolean dosed = false, mayMislead = false;
        for (final ClinicReport.Mealtime meal : report.mealtimes) {
            total += meal.meals;
            dosed |= meal.dosed > 0;
            mayMislead |= meal.mayMislead;
        }
        if (total == 0) {
            paragraph(text(R.string.clinic_pdf_no_meals), TEXT, INK);
            return;
        }
        paragraph(text(report.earlierLeftOut ? R.string.clinic_pdf_meals_left_out : R.string.clinic_pdf_meals_from, date(report.mealsFrom, true)), SMALL, MUTED);
        final float[] at = {LEFT, LEFT + 88, LEFT + 160, LEFT + 226, LEFT + 296, LEFT + 366, LEFT + 384};
        final Paint.Align r = Paint.Align.RIGHT, l = Paint.Align.LEFT;
        final Paint.Align[] align = {l, r, r, r, r, r, l};
        header(at, align, text(R.string.clinic_pdf_mealtime), text(R.string.clinic_pdf_meal_count), text(R.string.clinic_pdf_average_carbs),
                text(R.string.clinic_pdf_with_dose), text(R.string.clinic_pdf_average_dose), text(R.string.clinic_pdf_actual), text(R.string.clinic_pdf_projected));
        for (int m = 0; m < report.mealtimes.length; m++) {
            final ClinicReport.Mealtime meal = report.mealtimes[m];
            put(text(MEAL_NAMES[m]), at[0], y + 11, TEXT, INK, true, l);
            final String actual = meal.rated == 0 ? "–" : text(R.string.clinic_pdf_ratio, one(meal.actualRatio));
            put(actual, at[5], y + 11, TEXT, INK, true, r);
            if (meal.mayMislead) put("‡", at[5] + 1, y + 11, TEXT, INK, false, l);
            final RatioEstimate.Ratio ratio = report.estimate.ratios[m];
            final String shown = text(report.estimate.disagreesWithCorrection ? R.string.clinic_pdf_not_shown : R.string.clinic_pdf_not_enough);
            if (ratio != null) {
                put(text(R.string.clinic_pdf_ratio, Math.round(ratio.gramsPerUnit)), at[6], y + 11, TEXT, INK, true, l);
                put(text(R.string.clinic_pdf_ratio_range, String.valueOf(Math.round(ratio.low)), String.valueOf(Math.round(ratio.high)), meal.rated),
                        at[6] + 47, y + 11, 7.2f, MUTED, false, l);
            }
            row(at, align, false, "", String.valueOf(meal.meals), meal.meals == 0 ? "–" : text(R.string.clinic_pdf_grams, whole(meal.averageCarbs)),
                    text(R.string.clinic_pdf_of, meal.dosed, meal.meals), meal.dosed == 0 ? "–" : text(R.string.clinic_pdf_units, one(meal.averageDose)),
                    "", ratio == null ? shown : "");
        }
        y += 4;
        final StringBuilder notes = new StringBuilder(text(R.string.clinic_pdf_dose_note, rapidName()));
        if (mayMislead) notes.append(' ').append(text(R.string.clinic_pdf_mislead_note, glucose(limits.high)));
        if (report.estimate.disagreesWithCorrection) notes.append(' ').append(text(R.string.clinic_pdf_correction_note));
        if (report.estimatedMeals > 0) notes.append(' ').append(text(R.string.clinic_pdf_estimated_note, report.estimatedMeals));
        if (report.placedByTime > 0) notes.append(' ').append(text(R.string.clinic_pdf_placed_note, report.placedByTime));
        paragraph(notes, SMALL, MUTED);
        y += 5;
        final SpannableStringBuilder means = new SpannableStringBuilder();
        bold(means, text(R.string.clinic_pdf_actual_bold));
        means.append(' ').append(text(R.string.clinic_pdf_actual_means)).append(' ');
        bold(means, text(R.string.clinic_pdf_projected_bold));
        means.append(' ').append(text(R.string.clinic_pdf_projected_means));
        note(means);
    }

    private void agreed() {
        final StringBuilder agreed = new StringBuilder();
        for (int m = 0; m < details.agreedRatios.length; m++) {
            if (details.agreedRatios[m] <= 0) continue;
            if (agreed.length() > 0) agreed.append("     ");
            agreed.append(text(MEAL_NAMES[m])).append("  ").append(text(R.string.clinic_pdf_ratio, number(details.agreedRatios[m])));
        }
        if (details.agreedCorrection > 0) {
            if (agreed.length() > 0) agreed.append('\n');
            agreed.append(text(R.string.clinic_pdf_agreed_correction, mgdl ? whole(details.agreedCorrection * Constants.MMOLL_TO_MGDL)
                    : number(details.agreedCorrection), unit()));
        }
        paragraph(agreed.length() == 0 ? text(R.string.clinic_pdf_agreed_none) : agreed, TEXT, INK);
    }

    private void overall() {
        final float[] at = {LEFT, LEFT + 205};
        final Paint.Align[] align = {Paint.Align.LEFT, Paint.Align.LEFT};
        final int count = report.basal.size(), hidden = count > MOST_BASAL_ROWS ? count - MOST_BASAL_ROWS + 1 : 0;
        if (hidden > 0) row(at, align, false, text(R.string.clinic_pdf_older_doses), text(R.string.clinic_pdf_older_doses_count, hidden));
        for (int i = hidden; i < count; i++) {
            final ClinicReport.BasalPeriod period = report.basal.get(i);
            final String when = period.firstDay == period.lastDay && i < count - 1 ? text(R.string.clinic_pdf_on, period.name, date(period.firstDay, false))
                    : i == count - 1 ? text(R.string.clinic_pdf_since, period.name, date(period.firstDay, false))
                    : text(R.string.clinic_pdf_span, period.name, date(period.firstDay, false), date(period.lastDay, false));
            row(at, align, false, when, doses(period));
        }
        row(at, align, false, rapidName(), report.rapidDays == 0 ? text(R.string.clinic_pdf_none_logged)
                : text(R.string.clinic_pdf_units_a_day, whole(report.rapidPerDay), report.rapidDays));
        row(at, align, false, text(R.string.clinic_pdf_carbs_logged), report.carbDays == 0 ? text(R.string.clinic_pdf_none_logged)
                : text(R.string.clinic_pdf_grams_a_day, whole(report.carbsPerDay), report.carbDays));
    }

    private String doses(final ClinicReport.BasalPeriod period) {
        final double[] units = period.units;
        String dose;
        if (units.length == 1) {
            dose = text(R.string.clinic_pdf_once, number(units[0]), clock(period.minuteOfDay[0]));
        } else if (units.length == 2 && units[0] == units[1]) {
            dose = text(R.string.clinic_pdf_twice, number(units[0]), clock(period.minuteOfDay[0]), clock(period.minuteOfDay[1]));
        } else {
            dose = text(R.string.clinic_pdf_at, number(units[0]), clock(period.minuteOfDay[0]));
            for (int i = 1; i < units.length; i++) {
                dose = text(R.string.clinic_pdf_and, dose, text(R.string.clinic_pdf_at, number(units[i]), clock(period.minuteOfDay[i])));
            }
        }
        if (period.otherDays == 0) return dose;
        return dose + " " + (period.otherDays == 1 ? text(R.string.clinic_pdf_other_day) : text(R.string.clinic_pdf_other_days, period.otherDays));
    }

    private void episodes(final ClinicReport.Episodes[] parts, final float left, final float right, final String heading, @StringRes final int extreme) {
        final float[] at = {left, right - 100, right - 42, right};
        final Paint.Align[] align = {Paint.Align.LEFT, Paint.Align.RIGHT, Paint.Align.RIGHT, Paint.Align.RIGHT};
        heading(heading, left);
        rowLeft = left;
        rowRight = right;
        header(at, align, text(R.string.clinic_pdf_time_of_day), text(R.string.clinic_pdf_number), text(R.string.clinic_pdf_longest), text(extreme));
        for (int p = 0; p < parts.length; p++) {
            final ClinicReport.Episodes part = parts[p];
            final int minutes = Math.round(part.longest / 60_000f);
            row(at, align, false, text(PARTS[p]), String.valueOf(part.count), part.count == 0 ? "–"
                            : minutes < 60 ? text(R.string.clinic_pdf_minutes, minutes) : text(R.string.clinic_pdf_hours, minutes / 60, minutes % 60),
                    part.count == 0 ? "–" : glucose(part.extreme));
        }
        rowLeft = LEFT;
        rowRight = RIGHT;
    }

    // ---- words and numbers

    private String orNotGiven(final String value) {
        return value.isEmpty() ? text(R.string.clinic_pdf_not_given) : value;
    }

    private String rapidName() {
        return report.rapidName == null ? text(R.string.clinic_pdf_rapid) : report.rapidName;
    }

    private boolean sameYear(final long a, final long b) {
        return date(a, "yyyy").equals(date(b, "yyyy"));
    }

}

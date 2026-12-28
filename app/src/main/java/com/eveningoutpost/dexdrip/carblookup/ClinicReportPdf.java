package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.StyleSpan;

import androidx.annotation.StringRes;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.stats.DailyPattern;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;

import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Draws the clinic report as two A4 pages. All the text stays text, so it can be searched and copied. */
final class ClinicReportPdf {

    // points: 72 to the inch
    private static final int WIDTH = 595, HEIGHT = 842;
    private static final float LEFT = 40, RIGHT = WIDTH - 40, FOOT = HEIGHT - 28;
    private static final int INK = 0xff16202c, MUTED = 0xff4d5a68, FAINT = 0xff7b8794, RULE = 0xffd9dfe6,
            BLUE = 0xff123a73, NOTE = 0xfffff5dc;
    private static final int VERY_LOW = 0xffa11f1f, LOW = 0xffe0605a, IN = 0xff2f8f46, HIGH = 0xfff0b03a, VERY_HIGH = 0xffd9772b, WORSE = 0xffc62828;
    private static final float TEXT = 9.2f, SMALL = 8.4f;
    private static final float ROW = 15.5f;
    private static final int MOST_BASAL_ROWS = 6;
    private static final int[] MEAL_NAMES = {R.string.carblookup_filter_breakfast, R.string.carblookup_filter_lunch,
            R.string.carblookup_filter_dinner, R.string.carblookup_filter_snack};
    private static final int[] PARTS = {R.string.clinic_pdf_night, R.string.clinic_pdf_morning,
            R.string.clinic_pdf_midday, R.string.clinic_pdf_evening};

    private final Context context;
    private final ClinicReport report;
    private final ClinicDetails details;
    private final boolean mgdl;
    private final long now;
    private final TimeZone zone;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Canvas canvas;
    private float y;
    /** Where the second page's text ended, to check that it fits. */
    float bottom;

    ClinicReportPdf(final Context context, final ClinicReport report, final ClinicDetails details, final boolean mgdl,
                    final long now, final TimeZone zone) {
        this.context = context;
        this.report = report;
        this.details = details;
        this.mgdl = mgdl;
        this.now = now;
        this.zone = zone;
    }

    boolean fits() {
        return bottom <= FOOT - 12;
    }

    void write(final OutputStream out) throws IOException {
        final PdfDocument document = new PdfDocument();
        try {
            PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, 1).create());
            canvas = page.getCanvas();
            firstPage();
            document.finishPage(page);
            page = document.startPage(new PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, 2).create());
            canvas = page.getCanvas();
            secondPage();
            document.finishPage(page);
            document.writeTo(out);
        } finally {
            document.close();
        }
    }

    // ---- page 1

    private void firstPage() {
        title(text(R.string.clinic_pdf_title), 20);
        final float born = LEFT + 165, second = LEFT + 285, third = LEFT + 400;
        label(LEFT, text(R.string.clinic_report_name), orNotGiven(details.name), details.name.isEmpty(), born - LEFT - 10);
        label(born, text(R.string.clinic_report_birth), orNotGiven(ClinicDetails.showBirth(details.birth)), details.birth.isEmpty(), second - born - 10);
        label(second, text(R.string.clinic_report_nhs_number), orNotGiven(ClinicDetails.showNhsNumber(details.nhsNumber)),
                details.nhsNumber.isEmpty(), third - second - 10);
        label(third, text(R.string.clinic_pdf_produced), date(now, true), false, RIGHT - third);
        y += 34;

        final SpannableStringBuilder period = new SpannableStringBuilder();
        bold(period, text(R.string.clinic_pdf_to, date(report.firstDay, !sameYear(report.firstDay, report.lastDay)), date(report.lastDay, true)) + ".");
        period.append(" ").append(text(report.coveragePercent < ClinicReport.EARLY_PERCENT ? R.string.clinic_pdf_period_early
                : R.string.clinic_pdf_period, report.coveragePercent));
        note(period);

        y += 10;
        final ClinicReport.Stretch all = report.all;
        final double a1c = (all.average * Constants.MMOLL_TO_MGDL + 46.7) / 28.7; // as in the app's statistics
        final String[][] figures = {
                {glucose(all.average), text(R.string.clinic_pdf_average, unit())},
                {one(a1c) + "%", text(R.string.clinic_pdf_hba1c, Math.round((a1c - 2.15) * 10.929))},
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
        final float[] at = {LEFT, LEFT + 105, LEFT + 290, LEFT + 312};
        final Paint.Align[] align = {Paint.Align.LEFT, Paint.Align.LEFT, Paint.Align.RIGHT, Paint.Align.LEFT};
        header(at, align, text(R.string.clinic_pdf_range), unit(), text(R.string.clinic_pdf_share), text(R.string.clinic_pdf_goal));
        rangeRow(at, align, VERY_HIGH, R.string.clinic_pdf_very_high, text(R.string.clinic_pdf_above, limit(ClinicReport.VERY_HIGH)), all.veryHigh, text(R.string.clinic_pdf_under, "5%"));
        rangeRow(at, align, HIGH, R.string.clinic_pdf_high, text(R.string.clinic_pdf_to, limit(ClinicReport.HIGH), limit(ClinicReport.VERY_HIGH)), all.high, "");
        rangeRow(at, align, IN, R.string.clinic_pdf_in, text(R.string.clinic_pdf_to, limit(ClinicReport.LOW), limit(ClinicReport.HIGH)), all.inRange, text(R.string.clinic_pdf_or_more, "70%"));
        rangeRow(at, align, LOW, R.string.clinic_pdf_low, text(R.string.clinic_pdf_to, limit(ClinicReport.VERY_LOW), mgdl ? "69" : one(3.8)), all.low, "");
        rangeRow(at, align, VERY_LOW, R.string.clinic_pdf_very_low, text(R.string.clinic_pdf_below, limit(ClinicReport.VERY_LOW)), all.veryLow, text(R.string.clinic_pdf_under, "1%"));

        heading(text(R.string.clinic_pdf_improving));
        improving();

        heading(text(R.string.clinic_pdf_typical_day));
        typicalDay();
        footer(1);
    }

    private void rangeRow(final float[] at, final Paint.Align[] align, final int colour, @StringRes final int name,
                          final String range, final double share, final String goal) {
        fill.setColor(colour);
        canvas.drawRoundRect(at[0], y + 3.5f, at[0] + 8.5f, y + 12, 1.5f, 1.5f, fill);
        put(text(name), at[0] + 14, y + 11, TEXT, INK, false, Paint.Align.LEFT);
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
            progressIcon(ClinicReport.progress(line, figure(blocks.get(0), line), figure(blocks.get(names.length - 1), line)), LEFT + 5, y + 7.8f);
            final String[] cells = new String[columns];
            cells[0] = line == 0 ? text(R.string.clinic_pdf_average_glucose) : line == 1 ? text(R.string.clinic_pdf_time_in_range)
                    : line == 2 ? text(R.string.clinic_pdf_time_high, limit(ClinicReport.HIGH)) : text(R.string.clinic_pdf_time_low, limit(ClinicReport.LOW));
            for (int b = 0; b < names.length; b++) {
                cells[b + 1] = line == 0 ? glucose(figure(blocks.get(b), line)) + " " + unit() : one(figure(blocks.get(b), line)) + "%";
            }
            cells[columns - 1] = change(figure(blocks.get(0), line), figure(blocks.get(names.length - 1), line), line == 0);
            row(at, align, true, cells);
        }
        y += 4;
        progressKey();
        paragraph(text(blocks.size() == 2 ? R.string.clinic_pdf_halves_note : R.string.clinic_pdf_thirds_note,
                Math.round(report.days / (float) blocks.size())), SMALL, MUTED);
    }

    /** Each has its own shape as well as colour, for black and white printing and colour blindness. */
    private void progressIcon(final ClinicReport.Progress progress, final float x, final float middle) {
        final float r = 4.8f;
        final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
        mark.setStyle(Paint.Style.STROKE);
        mark.setStrokeWidth(1.4f);
        mark.setStrokeCap(Paint.Cap.ROUND);
        mark.setStrokeJoin(Paint.Join.ROUND);
        mark.setColor(progress == ClinicReport.Progress.SAME ? INK : Color.WHITE);
        final Path path = new Path();
        switch (progress) {
            case GOOD:
                fill.setColor(IN);
                canvas.drawCircle(x, middle, r, fill);
                path.moveTo(x - 2.2f, middle + 0.2f);
                path.lineTo(x - 0.6f, middle + 1.9f);
                path.lineTo(x + 2.3f, middle - 1.7f);
                break;
            case SAME:
                fill.setColor(HIGH);
                canvas.drawRoundRect(x - r, middle - r, x + r, middle + r, 1.2f, 1.2f, fill);
                path.moveTo(x - 2.3f, middle);
                path.lineTo(x + 2.3f, middle);
                break;
            default:
                fill.setColor(WORSE);
                final Path triangle = new Path();
                triangle.moveTo(x, middle - r - 0.6f);
                triangle.lineTo(x + r + 0.8f, middle + r - 0.2f);
                triangle.lineTo(x - r - 0.8f, middle + r - 0.2f);
                triangle.close();
                canvas.drawPath(triangle, fill);
                path.moveTo(x, middle - 1.7f);
                path.lineTo(x, middle + 1);
                path.moveTo(x, middle + 3);
                path.lineTo(x, middle + 3.05f);
        }
        canvas.drawPath(path, mark);
    }

    /** What the icons mean. */
    private void progressKey() {
        final ClinicReport.Progress[] all = ClinicReport.Progress.values();
        final int[] words = {R.string.clinic_pdf_progress_good, R.string.clinic_pdf_progress_same, R.string.clinic_pdf_progress_worse};
        float x = LEFT;
        for (int i = 0; i < all.length; i++) {
            progressIcon(all[i], x + 5, y + 6);
            put(text(words[i]), x + 14, y + 9, SMALL, INK, false, Paint.Align.LEFT);
            x += 14 + paint(SMALL, INK, false).measureText(text(words[i])) + 16;
        }
        y += 14;
        final double[] least = ClinicReport.REAL_CHANGE, goals = ClinicReport.GOALS;
        paragraph(text(R.string.clinic_pdf_progress_rule, glucose(least[0]), unit(), whole(least[1]), whole(least[3]),
                glucose(goals[0]), whole(goals[1]), whole(goals[2]), whole(goals[3])), SMALL, MUTED);
    }

    private static double figure(final ClinicReport.Stretch block, final int line) {
        return line == 0 ? block.average : line == 1 ? block.inRange : line == 2 ? block.allHigh() : block.allLow();
    }

    /** From the figures as they are printed, so that the sum always looks right. */
    private String change(final double from, final double to, final boolean isGlucose) {
        final double scale = isGlucose && mgdl ? 1 : 10;
        final double unit = isGlucose && mgdl ? Constants.MMOLL_TO_MGDL : 1;
        final double difference = (Math.round(to * unit * scale) - Math.round(from * unit * scale)) / scale;
        if (difference == 0) return text(R.string.clinic_pdf_same);
        final String size = scale == 1 ? String.valueOf(Math.round(Math.abs(difference))) : one(Math.abs(difference));
        return text(difference > 0 ? R.string.clinic_pdf_up : R.string.clinic_pdf_down,
                isGlucose ? size : text(R.string.clinic_pdf_points, size));
    }

    private void bar(final ClinicReport.Stretch s, final float left, final float right, final float height, final boolean labels) {
        final double[] shares = {s.veryLow, s.low, s.inRange, s.high, s.veryHigh};
        final int[] colours = {VERY_LOW, LOW, IN, HIGH, VERY_HIGH};
        canvas.save();
        final Path rounded = new Path();
        rounded.addRoundRect(left, y, right, y + height, 3, 3, Path.Direction.CW);
        canvas.clipPath(rounded);
        double x = left;
        for (int i = 0; i < shares.length; i++) {
            final double width = shares[i] * (right - left) / 100;
            fill.setColor(colours[i]);
            canvas.drawRect((float) x, y, (float) (x + width), y + height, fill);
            if (labels && shares[i] >= 7) {
                put(Math.round(shares[i]) + "%", (float) (x + width / 2), y + height / 2 + 3, 8, i == 2 || i == 0 ? Color.WHITE : INK, true, Paint.Align.CENTER);
            }
            x += width;
        }
        canvas.restore();
        y += height;
    }

    private void typicalDay() {
        final DailyPattern p = report.pattern;
        final double mmol = Constants.MGDL_TO_MMOLL;
        if (p.top() == 0) {
            paragraph(text(R.string.clinic_pdf_typical_none), TEXT, INK);
            return;
        }
        paragraph(text(R.string.clinic_pdf_typical_help, limit(ClinicReport.LOW), limit(ClinicReport.HIGH), unit()), SMALL, MUTED);
        y += 2;
        final float left = LEFT + 22, top = y + 4, base = Math.min(FOOT - 34, top + 250);
        final double bottomValue = 2, topValue = Math.max(12, Math.ceil(p.top() * mmol / 2) * 2);
        final Scale scale = value -> (float) (base - (value - bottomValue) * (base - top) / (topValue - bottomValue));
        fill.setColor(0xffe6f3e8);
        canvas.drawRect(left, scale.y(ClinicReport.HIGH), RIGHT, scale.y(ClinicReport.LOW), fill);
        band(p.q10, p.q90, 0xffc9d9ee, left, scale);
        band(p.q25, p.q75, 0xff8fb2df, left, scale);
        line(scale.y(ClinicReport.LOW), left, IN);
        line(scale.y(ClinicReport.HIGH), left, IN);
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.8f);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(BLUE);
        final Path median = new Path();
        boolean drawing = false;
        for (int i = 0; i <= DailyPattern.POINTS; i++) {
            final double value = p.q50[i % DailyPattern.POINTS];
            if (Double.isNaN(value)) {
                drawing = false;
                continue;
            }
            if (drawing) median.lineTo(x(i, left), scale.y(value * mmol));
            else median.moveTo(x(i, left), scale.y(value * mmol));
            drawing = true;
        }
        canvas.drawPath(median, stroke);
        put(limit(ClinicReport.LOW), left - 4, scale.y(ClinicReport.LOW) + 3, 8, INK, false, Paint.Align.RIGHT);
        for (int value = 6; value <= topValue; value += topValue > 20 ? 4 : 2) {
            put(mgdl ? String.valueOf(value * 18) : String.valueOf(value), left - 4, scale.y(value) + 3, 8, INK, false, Paint.Align.RIGHT);
        }
        for (int hour = 0; hour <= 24; hour += 3) {
            put(String.format(Locale.getDefault(), "%02d:00", hour % 24), x(hour * 2, left), base + 14, 8, INK, false,
                    hour == 0 ? Paint.Align.LEFT : hour == 24 ? Paint.Align.RIGHT : Paint.Align.CENTER);
        }
    }

    private interface Scale {
        float y(double mmol);
    }

    private static float x(final int point, final float left) {
        return left + point * (RIGHT - left) / DailyPattern.POINTS;
    }

    private void band(final double[] lower, final double[] upper, final int colour, final float left, final Scale scale) {
        fill.setColor(colour);
        for (int start = 0; start < DailyPattern.POINTS; start++) {
            if (Double.isNaN(lower[start])) continue;
            int end = start;
            while (end < DailyPattern.POINTS && !Double.isNaN(lower[(end + 1) % DailyPattern.POINTS])) end++;
            final Path area = new Path();
            for (int i = start; i <= end; i++) {
                final float at = scale.y(upper[i % DailyPattern.POINTS] * Constants.MGDL_TO_MMOLL);
                if (i == start) area.moveTo(x(i, left), at);
                else area.lineTo(x(i, left), at);
            }
            for (int i = end; i >= start; i--) area.lineTo(x(i, left), scale.y(lower[i % DailyPattern.POINTS] * Constants.MGDL_TO_MMOLL));
            area.close();
            canvas.drawPath(area, fill);
            start = end;
        }
    }

    // ---- page 2

    private void secondPage() {
        title(text(R.string.clinic_pdf_title_2), 16);
        y -= 4;
        heading(text(R.string.clinic_pdf_meals));
        meals();

        heading(text(R.string.clinic_pdf_agreed));
        agreed();

        heading(text(R.string.clinic_pdf_overall));
        overall();

        final float middle = (LEFT + RIGHT) / 2, top = y;
        episodes(report.lows, LEFT, middle - 11, text(R.string.clinic_pdf_lows_heading, limit(ClinicReport.LOW), unit()), R.string.clinic_pdf_lowest);
        y = top;
        episodes(report.highs, middle + 11, RIGHT, text(R.string.clinic_pdf_highs_heading, limit(ClinicReport.VERY_HIGH), unit()), R.string.clinic_pdf_highest);

        heading(text(R.string.clinic_pdf_about));
        bullet(text(R.string.clinic_pdf_about_sensor));
        bullet(text(R.string.clinic_pdf_about_episodes, date(now, "HH:mm, d MMMM")));
        bullet(text(R.string.clinic_pdf_about_logged));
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
            final String actual = meal.dosed == 0 ? "–" : text(R.string.clinic_pdf_ratio, one(meal.actualRatio));
            put(actual, at[5], y + 11, TEXT, INK, true, r);
            if (meal.mayMislead) put("‡", at[5] + 1, y + 11, TEXT, INK, false, l);
            final RatioEstimate.Ratio ratio = report.estimate.ratios[m];
            final String shown = text(report.estimate.disagreesWithCorrection ? R.string.clinic_pdf_not_shown : R.string.clinic_pdf_not_enough);
            if (ratio != null) {
                put(text(R.string.clinic_pdf_ratio, Math.round(ratio.gramsPerUnit)), at[6], y + 11, TEXT, INK, true, l);
                put(text(R.string.clinic_pdf_ratio_range, String.valueOf(Math.round(ratio.low)), String.valueOf(Math.round(ratio.high)), meal.dosed),
                        at[6] + 47, y + 11, 7.2f, MUTED, false, l);
            }
            row(at, align, false, "", String.valueOf(meal.meals), meal.meals == 0 ? "–" : text(R.string.clinic_pdf_grams, whole(meal.averageCarbs)),
                    text(R.string.clinic_pdf_of, meal.dosed, meal.meals), meal.dosed == 0 ? "–" : text(R.string.clinic_pdf_units, one(meal.averageDose)),
                    "", ratio == null ? shown : "");
        }
        y += 4;
        final StringBuilder notes = new StringBuilder(text(R.string.clinic_pdf_dose_note, rapidName()));
        if (mayMislead) notes.append(' ').append(text(R.string.clinic_pdf_mislead_note, limit(ClinicReport.HIGH)));
        if (report.estimate.disagreesWithCorrection) notes.append(' ').append(text(R.string.clinic_pdf_correction_note));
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

    // ---- drawing

    /** The table being drawn. */
    private float rowLeft = LEFT, rowRight = RIGHT;

    private void title(final String title, final float size) {
        y = 37;
        put(title, LEFT, y + size * 0.75f, size, INK, true, Paint.Align.LEFT);
        y += size + 7;
        fill.setColor(BLUE);
        canvas.drawRect(LEFT, y, RIGHT, y + 2.25f, fill);
        y += 9;
    }

    private void heading(final String heading) {
        heading(heading, LEFT);
    }

    private void heading(final String heading, final float left) {
        y += 12;
        put(heading, left, y + 9.5f, 12, INK, true, Paint.Align.LEFT);
        y += 16;
    }

    private void label(final float x, final String label, final String value, final boolean missing, final float width) {
        put(label, x, y + 8, SMALL, MUTED, false, Paint.Align.LEFT);
        final TextPaint paint = paint(10.5f, missing ? FAINT : INK, !missing);
        final float wide = paint.measureText(value);
        if (wide > width) paint.setTextSize(paint.getTextSize() * width / wide); // a long name
        canvas.drawText(value, x, y + 21, paint);
    }

    private void header(final float[] at, final Paint.Align[] align, final String... cells) {
        for (int i = 0; i < cells.length; i++) put(cells[i], at[i], y + 11, SMALL, MUTED, false, align[i]);
        endRow();
    }

    private void row(final float[] at, final Paint.Align[] align, final boolean boldLast, final String... cells) {
        for (int i = 0; i < cells.length; i++) put(cells[i], at[i], y + 11, TEXT, INK, boldLast && i == cells.length - 1, align[i]);
        endRow();
    }

    private void endRow() {
        y += ROW;
        fill.setColor(RULE);
        canvas.drawRect(rowLeft, y - 0.7f, rowRight, y, fill);
    }

    private void line(final float at, final float left, final int colour) {
        fill.setColor(colour);
        canvas.drawRect(left, at - 0.45f, RIGHT, at + 0.45f, fill);
    }

    private void note(final CharSequence words) {
        final StaticLayout layout = layout(words, RIGHT - LEFT - 16, TEXT, INK);
        fill.setColor(NOTE);
        canvas.drawRoundRect(LEFT, y, RIGHT, y + layout.getHeight() + 10, 4, 4, fill);
        draw(layout, LEFT + 8, y + 5);
        y += layout.getHeight() + 10;
    }

    private void bullet(final String words) {
        put("•", LEFT + 2, y + 9, TEXT, INK, false, Paint.Align.LEFT);
        final StaticLayout layout = layout(words, RIGHT - LEFT - 12, TEXT, INK);
        draw(layout, LEFT + 12, y);
        y += layout.getHeight() + 1;
    }

    private void paragraph(final CharSequence words, final float size, final int colour) {
        y += paragraphAt(words, LEFT, y, RIGHT - LEFT, size, colour);
    }

    private float paragraphAt(final CharSequence words, final float x, final float top, final float width, final float size, final int colour) {
        final StaticLayout layout = layout(words, width, size, colour);
        draw(layout, x, top);
        return layout.getHeight();
    }

    private void draw(final StaticLayout layout, final float x, final float top) {
        canvas.save();
        canvas.translate(x, top);
        layout.draw(canvas);
        canvas.restore();
    }

    private static StaticLayout layout(final CharSequence words, final float width, final float size, final int colour) {
        return new StaticLayout(words, paint(size, colour, false), (int) width, Layout.Alignment.ALIGN_NORMAL, 1.05f, 0, false);
    }

    private void put(final String words, final float x, final float baseline, final float size, final int colour, final boolean bold, final Paint.Align align) {
        final TextPaint paint = paint(size, colour, bold);
        paint.setTextAlign(align);
        canvas.drawText(words, x, baseline, paint);
    }

    private static TextPaint paint(final float size, final int colour, final boolean bold) {
        final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, bold ? Typeface.BOLD : Typeface.NORMAL));
        paint.setTextSize(size);
        paint.setColor(colour);
        return paint;
    }

    private void footer(final int page) {
        put(text(R.string.clinic_pdf_source), LEFT, FOOT, 8, MUTED, false, Paint.Align.LEFT);
        put(text(R.string.clinic_pdf_page, page), RIGHT, FOOT, 8, MUTED, false, Paint.Align.RIGHT);
    }

    private static void bold(final SpannableStringBuilder to, final String words) {
        final int from = to.length();
        to.append(words);
        to.setSpan(new StyleSpan(Typeface.BOLD), from, to.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    // ---- words and numbers

    private String text(@StringRes final int id, final Object... values) {
        return values.length == 0 ? context.getString(id) : context.getString(id, values);
    }

    private String orNotGiven(final String value) {
        return value.isEmpty() ? text(R.string.clinic_pdf_not_given) : value;
    }

    private String rapidName() {
        return report.rapidName == null ? text(R.string.clinic_pdf_rapid) : report.rapidName;
    }

    private String unit() {
        return mgdl ? "mg/dL" : "mmol/L";
    }

    private String glucose(final double mmol) {
        return mgdl ? whole(mmol * Constants.MMOLL_TO_MGDL) : one(mmol);
    }

    /** The usual round figures in either unit. */
    private String limit(final double mmol) {
        if (!mgdl) return one(mmol);
        return mmol == ClinicReport.VERY_LOW ? "54" : mmol == ClinicReport.LOW ? "70" : mmol == ClinicReport.HIGH ? "180" : "250";
    }

    private static String one(final double value) {
        return String.format(Locale.getDefault(), "%.1f", value);
    }

    private static String whole(final double value) {
        return String.valueOf(Math.round(value));
    }

    private static String number(final double value) {
        return RapidDoses.formatUnits(value);
    }

    private static String clock(final int minuteOfDay) {
        return String.format(Locale.getDefault(), "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60);
    }

    private boolean sameYear(final long a, final long b) {
        return date(a, "yyyy").equals(date(b, "yyyy"));
    }

    private String date(final long time, final boolean year) {
        return date(time, year ? "d MMMM yyyy" : "d MMMM");
    }

    private String date(final long time, final String pattern) {
        final SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.getDefault());
        format.setTimeZone(zone);
        return format.format(new Date(time));
    }
}

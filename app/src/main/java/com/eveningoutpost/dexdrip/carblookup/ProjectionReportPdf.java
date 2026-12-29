package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.SpannableStringBuilder;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.ProjectionRecord;

import java.util.List;
import java.util.TimeZone;

/** Draws the projection report as one A4 page. It is for the person themselves, so it carries no name or number. */
final class ProjectionReportPdf extends ReportSheet {

    private static final int PROJECTED = 0xffb0480f;
    private static final float CHART_HEIGHT = 72;
    /** The newest settings, as there is no room for more. */
    private static final int MOST_SETTINGS = 3;
    private static final int BEFORE = 30, AFTER = 90;
    private static final long MINUTE = 60_000L;

    private final ProjectionReport report;

    ProjectionReportPdf(final Context context, final ProjectionReport report, final GlucoseLimits limits, final boolean mgdl, final TimeZone zone) {
        super(context, limits, mgdl, zone);
        this.report = report;
    }

    @Override
    int pages() {
        return 1;
    }

    @Override
    void firstPage() {
        title(text(R.string.projection_pdf_title), 20);
        final SpannableStringBuilder period = new SpannableStringBuilder();
        bold(period, text(R.string.clinic_pdf_to, date(report.from, false), date(report.until, true)) + ".");
        period.append(' ').append(text(R.string.projection_pdf_period, report.kept));
        if (report.days < ProjectionReport.EARLY_DAYS) period.append(' ').append(text(R.string.projection_pdf_early));
        note(period);

        heading(text(R.string.projection_pdf_close));
        final String[] times = new String[report.ahead.length];
        for (int i = 0; i < times.length; i++) times[i] = text(R.string.projection_pdf_minutes, ProjectionReport.MINUTES_AHEAD[i]);
        misses(text(R.string.projection_pdf_ahead), times, report.ahead);
        y += 4;
        paragraph(text(R.string.projection_pdf_close_help), SMALL, MUTED);

        heading(text(R.string.projection_pdf_where));
        misses(text(R.string.projection_pdf_when), new String[]{text(R.string.projection_pdf_food), text(R.string.projection_pdf_correction),
                text(R.string.projection_pdf_night)}, report.afterFood, report.afterCorrection, report.overnight);
        y += 4;
        paragraph(text(R.string.projection_pdf_where_help), SMALL, MUTED);

        if (!report.settings.isEmpty()) {
            heading(text(R.string.projection_pdf_settings));
            settings();
        }

        heading(text(R.string.projection_pdf_lows));
        lows();

        if (!report.examples.isEmpty()) {
            heading(text(R.string.projection_pdf_examples));
            examples();
        }

        heading(text(R.string.monthly_pdf_about));
        bullet(text(R.string.projection_pdf_about_entries, report.leftOut));
        bullet(text(R.string.projection_pdf_about_late));
        bullet(text(R.string.projection_pdf_about_line));
        bottom = y;
        footer(1);
    }

    private void misses(final String heading, final String[] names, final ProjectionReport.Misses... all) {
        final float[] at = {LEFT, LEFT + 190, LEFT + 270, LEFT + 390, RIGHT - 4};
        final Paint.Align r = Paint.Align.RIGHT;
        final Paint.Align[] align = {Paint.Align.LEFT, r, r, r, r};
        header(at, align, heading, text(R.string.projection_pdf_typical), text(R.string.projection_pdf_nine), text(R.string.projection_pdf_direction),
                text(R.string.projection_pdf_level));
        for (int i = 0; i < all.length; i++) {
            final ProjectionReport.Misses misses = all[i];
            if (misses.count == 0) {
                row(at, align, false, names[i], "–", "–", "–", "–");
            } else {
                row(at, align, false, names[i] + "  (" + misses.count + ")", glucose(misses.typical) + " " + unit(), glucose(misses.nineInTen), direction(misses.tooHigh),
                        glucose(misses.ifLevel));
            }
        }
    }

    private String direction(final double tooHigh) {
        final String size = glucose(Math.abs(tooHigh));
        if (size.equals(glucose(0))) return text(R.string.projection_pdf_neither);
        return text(tooHigh > 0 ? R.string.projection_pdf_too_high : R.string.projection_pdf_too_low, size);
    }

    private void settings() {
        final float[] at = {LEFT, LEFT + 80, LEFT + 230, LEFT + 300, LEFT + 390, RIGHT - 4};
        final Paint.Align l = Paint.Align.LEFT, r = Paint.Align.RIGHT;
        final Paint.Align[] align = {l, l, r, r, r, r};
        header(at, align, text(R.string.projection_pdf_from), text(R.string.projection_pdf_sensitivity), text(R.string.projection_pdf_ratio),
                text(R.string.projection_pdf_curve), text(R.string.projection_pdf_typical), text(R.string.projection_pdf_direction));
        final List<ProjectionReport.Settings> all = report.settings;
        for (final ProjectionReport.Settings one : all.subList(Math.max(0, all.size() - MOST_SETTINGS), all.size())) {
            row(at, align, false, date(one.from, "d MMM"), text(R.string.projection_pdf_per_unit, glucose(one.sensitivity), unit()),
                    text(R.string.clinic_pdf_ratio, number(one.carbRatio)), text(one.longCurve ? R.string.projection_pdf_long : R.string.projection_pdf_standard),
                    glucose(one.misses.typical), direction(one.misses.tooHigh));
        }
        y += 4;
        paragraph(text(R.string.projection_pdf_settings_help), SMALL, MUTED);
    }

    private void lows() {
        if (report.lows == 0) paragraph(text(R.string.projection_pdf_no_lows), TEXT, INK);
        final float[] at = {LEFT, RIGHT - 130, RIGHT - 4};
        final Paint.Align r = Paint.Align.RIGHT;
        final Paint.Align[] align = {Paint.Align.LEFT, r, r};
        final ProjectionReport.Warnings a = report.projection, b = report.trend;
        header(at, align, "", text(R.string.projection_pdf_on_board), text(R.string.projection_pdf_trend));
        if (report.lows > 0) {
            row(at, align, false, text(R.string.projection_pdf_predicted), predicted(a), predicted(b));
            row(at, align, false, text(R.string.projection_pdf_warned), before(a), before(b));
        }
        row(at, align, false, text(R.string.projection_pdf_never), count(a, a.neverCame), count(b, b.neverCame));
        row(at, align, false, text(R.string.projection_pdf_eaten), count(a, a.eaten), count(b, b.eaten));
        y += 4;
        paragraph(text(R.string.projection_pdf_lows_help, glucose(limits.low), unit()), SMALL, MUTED);
    }

    private String predicted(final ProjectionReport.Warnings warnings) {
        return warnings.known ? text(R.string.projection_pdf_of, warnings.predicted, report.lows) : "–";
    }

    private String before(final ProjectionReport.Warnings warnings) {
        return Double.isNaN(warnings.minutesBefore) ? "–" : text(R.string.projection_pdf_minutes, Math.round(warnings.minutesBefore));
    }

    private static String count(final ProjectionReport.Warnings warnings, final int count) {
        return warnings.known ? String.valueOf(count) : "–";
    }

    /** Side by side, on one scale: what was projected, and what then happened. */
    private void examples() {
        final float gap = 18, width = (RIGHT - LEFT - gap * (ProjectionReport.EXAMPLES - 1)) / ProjectionReport.EXAMPLES;
        double least = limits.low, most = limits.high;
        for (final ProjectionRecord record : report.examples) {
            for (int minute = -BEFORE; minute <= AFTER; minute += 5) {
                final double value = report.actual(record.timestamp + minute * MINUTE);
                least = Double.isNaN(value) ? least : Math.min(least, value);
                most = Double.isNaN(value) ? most : Math.max(most, value);
            }
            for (int minute = 0; minute <= AFTER; minute += ProjectionRecord.STEP_MINUTES) {
                final double value = report.projected(record, minute);
                least = Double.isNaN(value) ? least : Math.min(least, value);
                most = Double.isNaN(value) ? most : Math.max(most, value);
            }
        }
        final float top = y + 14, base = top + CHART_HEIGHT;
        final double lowest = least - 0.5, highest = most + 0.5;
        final Scale scale = value -> (float) (base - (value - lowest) * (base - top) / (highest - lowest));
        for (int i = 0; i < report.examples.size(); i++) {
            example(report.examples.get(i), LEFT + 16 + i * (width + gap), LEFT + width + i * (width + gap), top, base, scale);
        }
        y = base + 16;
        final float middle = y + 6;
        line(LEFT, middle, false);
        put(text(R.string.projection_pdf_key_actual), LEFT + 24, y + 9, SMALL, INK, false, Paint.Align.LEFT);
        line(LEFT + 120, middle, true);
        put(text(R.string.projection_pdf_key_projected), LEFT + 144, y + 9, SMALL, INK, false, Paint.Align.LEFT);
        y += 16;
    }

    private void line(final float left, final float at, final boolean projected) {
        canvas.drawLine(left, at, left + 18, at, stroke(projected));
    }

    private void example(final ProjectionRecord record, final float left, final float right, final float top, final float base, final Scale scale) {
        put(date(record.timestamp, "EEE d MMM, HH:mm"), left, top - 5, SMALL, INK, true, Paint.Align.LEFT);
        fill.setColor(0xffe6f3e8);
        canvas.drawRect(left, scale.y(limits.high), right, scale.y(limits.low), fill);
        final float now = left + (right - left) * BEFORE / (BEFORE + AFTER);
        fill.setColor(RULE);
        canvas.drawRect(left, base, right, base + 0.7f, fill);
        canvas.drawRect(now, top, now + 0.7f, base, fill);
        put(glucose(limits.low), left - 3, scale.y(limits.low) + 3, 7.5f, MUTED, false, Paint.Align.RIGHT);
        put(glucose(limits.high), left - 3, scale.y(limits.high) + 3, 7.5f, MUTED, false, Paint.Align.RIGHT);
        put("0", now, base + 10, 7.5f, MUTED, false, Paint.Align.CENTER);
        put(text(R.string.projection_pdf_minutes, AFTER), right, base + 10, 7.5f, MUTED, false, Paint.Align.RIGHT);

        final Path actual = new Path(), projected = new Path();
        boolean drawing = false;
        for (int minute = -BEFORE; minute <= AFTER; minute += 5) {
            drawing = add(actual, drawing, now + (right - now) * minute / AFTER, report.actual(record.timestamp + minute * MINUTE), scale);
        }
        drawing = false;
        for (int minute = 0; minute <= AFTER; minute += ProjectionRecord.STEP_MINUTES) {
            drawing = add(projected, drawing, now + (right - now) * minute / AFTER, report.projected(record, minute), scale);
        }
        canvas.drawPath(actual, stroke(false));
        canvas.drawPath(projected, stroke(true));
    }

    /** @return whether the line can go on from here */
    private static boolean add(final Path path, final boolean drawing, final float x, final double value, final Scale scale) {
        if (Double.isNaN(value)) return false;
        if (drawing) path.lineTo(x, scale.y(value));
        else path.moveTo(x, scale.y(value));
        return true;
    }

    private static Paint stroke(final boolean projected) {
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.7f);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(projected ? PROJECTED : BLUE);
        if (projected) stroke.setPathEffect(new DashPathEffect(new float[]{4, 2.5f}, 0));
        return stroke;
    }
}

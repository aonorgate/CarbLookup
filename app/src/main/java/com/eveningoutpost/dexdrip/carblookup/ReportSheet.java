package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.pdf.PdfDocument;

import androidx.annotation.StringRes;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.insulin.reminder.ReminderDoseLogger;
import com.eveningoutpost.dexdrip.stats.DailyPattern;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;

import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** What the clinic report, the monthly summary and the projection report share: their pages, the glucose charts, and how figures are written. */
abstract class ReportSheet extends PdfSheet {

    // points: 72 to the inch
    static final int VERY_LOW = 0xffa11f1f, LOW = 0xffe0605a, IN = 0xff2f8f46, HIGH = 0xfff0b03a, VERY_HIGH = 0xffd9772b, RED = 0xffc62828;
    static final int[] MEAL_NAMES = {R.string.carblookup_filter_breakfast, R.string.carblookup_filter_lunch,
            R.string.carblookup_filter_dinner, R.string.carblookup_filter_snack};

    final Context context;
    final GlucoseLimits limits;
    final boolean mgdl;
    final TimeZone zone;
    /** Where the last page's text ended, to check that it fits. */
    float bottom;

    ReportSheet(final Context context, final GlucoseLimits limits, final boolean mgdl, final TimeZone zone) {
        this.context = context;
        this.limits = limits;
        this.mgdl = mgdl;
        this.zone = zone;
    }

    abstract void firstPage();

    /** Only for those that have one. */
    void secondPage() {
    }

    int pages() {
        return 2;
    }

    boolean fits() {
        return bottom <= FOOT - 12;
    }

    void write(final OutputStream out) throws IOException {
        final PdfDocument document = new PdfDocument();
        try {
            page(document, 1, this::firstPage);
            if (pages() > 1) page(document, 2, this::secondPage);
            document.writeTo(out);
        } finally {
            document.close();
        }
    }

    private void page(final PdfDocument document, final int number, final Runnable draw) {
        final PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create());
        try {
            canvas = page.getCanvas();
            draw.run();
        } finally {
            document.finishPage(page); // or closing the document would hide what went wrong
        }
    }

    /** Each has its own shape as well as colour, for black and white printing and colour blindness. */
    void ragIcon(final ClinicReport.Rag rag, final float x, final float middle) {
        final float r = 4.8f;
        final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
        mark.setStyle(Paint.Style.STROKE);
        mark.setStrokeWidth(1.4f);
        mark.setStrokeCap(Paint.Cap.ROUND);
        mark.setStrokeJoin(Paint.Join.ROUND);
        mark.setColor(rag == ClinicReport.Rag.AMBER ? INK : Color.WHITE);
        final Path path = new Path();
        switch (rag) {
            case GREEN:
                fill.setColor(IN);
                canvas.drawCircle(x, middle, r, fill);
                path.moveTo(x - 2.2f, middle + 0.2f);
                path.lineTo(x - 0.6f, middle + 1.9f);
                path.lineTo(x + 2.3f, middle - 1.7f);
                break;
            case AMBER:
                fill.setColor(HIGH);
                canvas.drawRoundRect(x - r, middle - r, x + r, middle + r, 1.2f, 1.2f, fill);
                path.moveTo(x - 2.3f, middle);
                path.lineTo(x + 2.3f, middle);
                break;
            default:
                fill.setColor(RED);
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

    /** What the green, amber and red icons mean, in that order. */
    void ragKey(@StringRes final int... words) {
        final ClinicReport.Rag[] all = ClinicReport.Rag.values();
        float x = LEFT;
        for (int i = 0; i < all.length; i++) {
            ragIcon(all[i], x + 5, y + 6);
            put(text(words[i]), x + 14, y + 9, SMALL, INK, false, Paint.Align.LEFT);
            x += 14 + paint(SMALL, INK, false).measureText(text(words[i])) + 16;
        }
        y += 14;
    }

    /** From the figures as they are printed, so that the sum always looks right. */
    String change(final double from, final double to, final boolean isGlucose) {
        final double scale = isGlucose && mgdl ? 1 : 10;
        final double unit = isGlucose && mgdl ? Constants.MMOLL_TO_MGDL : 1;
        final double difference = (Math.round(to * unit * scale) - Math.round(from * unit * scale)) / scale;
        if (difference == 0) return text(R.string.clinic_pdf_same);
        final String size = scale == 1 ? String.valueOf(Math.round(Math.abs(difference))) : one(Math.abs(difference));
        return text(difference > 0 ? R.string.clinic_pdf_up : R.string.clinic_pdf_down,
                isGlucose ? size : text(R.string.clinic_pdf_points, size));
    }

    void bar(final ClinicReport.Stretch s, final float left, final float right, final float height, final boolean labels) {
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

    /** Up to this many points high, or as much as the page has left. */
    void typicalDay(final DailyPattern p, final float height) {
        final double mmol = Constants.MGDL_TO_MMOLL;
        if (p.top() == 0) {
            paragraph(text(R.string.clinic_pdf_typical_none), TEXT, INK);
            return;
        }
        paragraph(text(R.string.clinic_pdf_typical_help, glucose(limits.low), glucose(limits.high), unit()), SMALL, MUTED);
        y += 2;
        final float left = LEFT + 22, top = y + 4, base = Math.min(FOOT - 34, top + height);
        final double bottomValue = 2, topValue = Math.max(12, Math.ceil(Math.max(p.top() * mmol, limits.high) / 2) * 2);
        final Scale scale = value -> (float) (base - (value - bottomValue) * (base - top) / (topValue - bottomValue));
        fill.setColor(0xffe6f3e8);
        canvas.drawRect(left, scale.y(limits.high), RIGHT, scale.y(limits.low), fill);
        band(p.q10, p.q90, 0xffc9d9ee, left, scale);
        band(p.q25, p.q75, 0xff8fb2df, left, scale);
        line(scale.y(limits.low), left, IN);
        line(scale.y(limits.high), left, IN);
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
        put(glucose(limits.low), left - 4, scale.y(limits.low) + 3, 8, INK, false, Paint.Align.RIGHT);
        put(glucose(limits.high), left - 4, scale.y(limits.high) + 3, 8, INK, false, Paint.Align.RIGHT);
        for (int value = 6; value <= topValue; value += topValue > 20 ? 4 : 2) {
            if (Math.abs(value - limits.low) < 1 || Math.abs(value - limits.high) < 1) continue; // already labelled
            put(mgdl ? String.valueOf(value * 18) : String.valueOf(value), left - 4, scale.y(value) + 3, 8, INK, false, Paint.Align.RIGHT);
        }
        for (int hour = 0; hour <= 24; hour += 3) {
            put(String.format(Locale.getDefault(), "%02d:00", hour % 24), x(hour * 2, left), base + 14, 8, INK, false,
                    hour == 0 ? Paint.Align.LEFT : hour == 24 ? Paint.Align.RIGHT : Paint.Align.CENTER);
        }
        y = base + 18;
    }

    interface Scale {
        float y(double mmol);
    }

    static float x(final int point, final float left) {
        return left + point * (RIGHT - left) / DailyPattern.POINTS;
    }

    void band(final double[] lower, final double[] upper, final int colour, final float left, final Scale scale) {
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

    void footer(final int page) {
        put(text(R.string.clinic_pdf_source), LEFT, FOOT, 8, MUTED, false, Paint.Align.LEFT);
        if (pages() > 1) put(text(R.string.clinic_pdf_page, page), RIGHT, FOOT, 8, MUTED, false, Paint.Align.RIGHT);
    }

    String text(@StringRes final int id, final Object... values) {
        return values.length == 0 ? context.getString(id) : context.getString(id, values);
    }

    String unit() {
        return mgdl ? "mg/dL" : "mmol/L";
    }

    String glucose(final double mmol) {
        return mgdl ? whole(mmol * Constants.MMOLL_TO_MGDL) : one(mmol);
    }

    static String one(final double value) {
        return String.format(Locale.getDefault(), "%.1f", value);
    }

    static String whole(final double value) {
        return String.valueOf(Math.round(value));
    }

    static String number(final double value) {
        return ReminderDoseLogger.formatUnits(value);
    }

    static String clock(final int minuteOfDay) {
        return String.format(Locale.getDefault(), "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60);
    }

    String date(final long time, final boolean year) {
        return date(time, year ? "d MMMM yyyy" : "d MMMM");
    }

    String date(final long time, final String pattern) {
        return date(time, Locale.getDefault(), pattern);
    }

    String date(final long time, final Locale locale, final String pattern) {
        final SimpleDateFormat format = new SimpleDateFormat(pattern, locale);
        format.setTimeZone(zone);
        return format.format(new Date(time));
    }
}

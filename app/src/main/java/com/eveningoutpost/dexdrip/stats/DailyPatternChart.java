package com.eveningoutpost.dexdrip.stats;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;

import com.eveningoutpost.dexdrip.utilitymodels.Constants;

import java.util.Locale;

/** Draws a {@link DailyPattern} on any canvas. */
public class DailyPatternChart {

    private static final double LEAST_TOP_MMOL = 14;
    private static final int[] HOURS = {0, 3, 6, 9, 12, 15, 18, 21, 24};

    private final float dp;
    private final boolean mgdl;
    private final double low, high; // mg/dL
    private final int text, outer, inner, median, range;

    private float left, right, top, bottom;
    private double topValue;

    public DailyPatternChart(final float dp, final boolean mgdl, final double low, final double high, final boolean onWhite) {
        this.dp = dp;
        this.mgdl = mgdl;
        this.low = low;
        this.high = high;
        text = onWhite ? Color.BLACK : 0xFFC9C9C9;
        outer = onWhite ? 0xFFC9DCF5 : 0xFF1F3F66;
        inner = onWhite ? 0xFF7FAEE8 : 0xFF3A74BD;
        median = onWhite ? 0xFF0B2E5C : Color.WHITE;
        range = onWhite ? 0x3034A853 : 0x2834A853;
    }

    public void draw(final Canvas canvas, final float width, final float height, final DailyPattern pattern) {
        left = 34 * dp;
        right = width - 14 * dp;
        top = 28 * dp;
        bottom = height - 24 * dp;
        topValue = Math.max(LEAST_TOP_MMOL * Constants.MMOLL_TO_MGDL, Math.max(pattern.top(), high) * 1.05);

        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(range);
        canvas.drawRect(left, y(high), right, y(low), paint);

        band(canvas, paint, outer, smooth(pattern.q10), smooth(pattern.q90));
        band(canvas, paint, inner, smooth(pattern.q25), smooth(pattern.q75));
        grid(canvas, paint);
        line(canvas, paint, smooth(pattern.q50));
        legend(canvas, paint);
    }

    /** Each point shares a little with its neighbours, as single half hours are uneven with few days. */
    static double[] smooth(final double[] values) {
        final int n = values.length;
        final double[] result = new double[n];
        for (int i = 0; i < n; i++) {
            final double value = values[i];
            final double before = values[(i + n - 1) % n], after = values[(i + 1) % n];
            result[i] = value / 2 + (Double.isNaN(before) ? value : before) / 4 + (Double.isNaN(after) ? value : after) / 4;
        }
        return result;
    }

    private void band(final Canvas canvas, final Paint paint, final int color, final double[] lower, final double[] upper) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        // one shape for each stretch without a gap; the last point is midnight again
        for (int from = 0; from <= DailyPattern.POINTS; from++) {
            if (missing(lower, from)) continue;
            int to = from;
            while (to < DailyPattern.POINTS && !missing(lower, to + 1)) to++;
            final Path path = new Path();
            path.moveTo(x(from), y(at(upper, from)));
            for (int i = from + 1; i <= to; i++) path.lineTo(x(i), y(at(upper, i)));
            for (int i = to; i >= from; i--) path.lineTo(x(i), y(at(lower, i)));
            path.close();
            canvas.drawPath(path, paint);
            from = to;
        }
    }

    private void line(final Canvas canvas, final Paint paint, final double[] values) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.5f * dp);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(median);
        final Path path = new Path();
        boolean drawing = false;
        for (int i = 0; i <= DailyPattern.POINTS; i++) {
            if (missing(values, i)) {
                drawing = false;
            } else if (drawing) {
                path.lineTo(x(i), y(at(values, i)));
            } else {
                path.moveTo(x(i), y(at(values, i)));
                drawing = true;
            }
        }
        canvas.drawPath(path, paint);
    }

    private void grid(final Canvas canvas, final Paint paint) {
        final Paint label = label();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp);
        paint.setColor(text);
        paint.setAlpha(50);
        label.setTextAlign(Paint.Align.CENTER);
        for (final int hour : HOURS) {
            final float x = x(hour * 2);
            canvas.drawLine(x, top, x, bottom, paint);
            canvas.drawText(String.format(Locale.US, "%02d", hour % 24), x, bottom + 16 * dp, label);
        }
        label.setTextAlign(Paint.Align.RIGHT);
        final int step = mgdl ? 50 : 3;
        for (int value = 0; toMgdl(value) <= topValue; value += step) {
            final float y = y(toMgdl(value));
            canvas.drawLine(left, y, right, y, paint);
            canvas.drawText(String.valueOf(value), left - 6 * dp, y + 4 * dp, label);
        }
        // the low and high limits from the settings
        paint.setAlpha(255);
        paint.setPathEffect(new DashPathEffect(new float[]{5 * dp, 4 * dp}, 0));
        paint.setColor(0xFFE0524A);
        canvas.drawLine(left, y(low), right, y(low), paint);
        paint.setColor(0xFFD99A1C);
        canvas.drawLine(left, y(high), right, y(high), paint);
        paint.setPathEffect(null);
    }

    private void legend(final Canvas canvas, final Paint paint) {
        final Paint label = label();
        float x = left;
        final int[] colors = {median, inner, outer};
        final String[] names = {"Median", "Middle 50%", "Middle 80%"};
        for (int i = 0; i < names.length; i++) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(colors[i]);
            final float half = (i == 0 ? 1.25f : 5) * dp;
            canvas.drawRect(x, 12 * dp - half, x + 14 * dp, 12 * dp + half, paint);
            canvas.drawText(names[i], x + 19 * dp, 16 * dp, label);
            x += 19 * dp + label.measureText(names[i]) + 14 * dp;
        }
    }

    private Paint label() {
        final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
        label.setColor(text);
        label.setTextSize(12 * dp);
        return label;
    }

    private static double at(final double[] values, final int i) {
        return values[i % DailyPattern.POINTS];
    }

    private static boolean missing(final double[] values, final int i) {
        return Double.isNaN(at(values, i));
    }

    private double toMgdl(final double value) {
        return mgdl ? value : value * Constants.MMOLL_TO_MGDL;
    }

    private float x(final int point) {
        return left + (right - left) * point / DailyPattern.POINTS;
    }

    private float y(final double value) {
        return (float) (bottom - (bottom - top) * value / topValue);
    }
}

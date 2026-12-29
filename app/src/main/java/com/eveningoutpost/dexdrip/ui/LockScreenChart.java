package com.eveningoutpost.dexdrip.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.CornerPathEffect;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;

import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.utilitymodels.ColorCache;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.GlucoseLine;
import com.eveningoutpost.dexdrip.utilitymodels.Notifications;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utilitymodels.TreatmentMarkers;
import com.eveningoutpost.dexdrip.xdrip;
import com.eveningoutpost.dexdrip.utilitymodels.Unitized;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static com.eveningoutpost.dexdrip.ui.helpers.BitmapUtil.getScreenDensity;
import static com.eveningoutpost.dexdrip.utilitymodels.ColorCache.getCol;

/**
 * Draws a chart of the last few hours (the same span as the notification chart) of glucose readings on to the number wall
 * lock screen wallpaper, below the number.
 * <p>
 * Only used when the number wall is a single number (not tiled), so the chart has
 * somewhere to sit. All glucose values here are mg/dL; only the labels are converted.
 */
public class LockScreenChart {

    private static final String TAG = "LockScreenChart";

    public static final String PREF_ENABLED = "number_wall_chart";
    public static final String PREF_POSITION = "numberwall_chart_y_param";

    public static final int HOURS = Notifications.NOTIFICATION_CHART_HOURS; // same span as the notification chart
    public static final int DEFAULT_POSITION = 62; // percent of the free vertical space above the chart

    static final double FLOOR_MGDL = 40;   // 2.2 mmol/L
    static final double CEILING_MGDL = 250; // 13.9 mmol/L, raised when readings go higher
    static final double MARGIN_MGDL = 10;

    private static final float CHART_WIDTH_RATIO = 0.90f;
    private static final float CHART_HEIGHT_RATIO = 0.20f;

    /** One glucose reading: when it was taken and its value in mg/dL. */
    public static class Point {
        public final long timestamp;
        public final double mgdl;

        public Point(final long timestamp, final double mgdl) {
            this.timestamp = timestamp;
            this.mgdl = mgdl;
        }
    }

    public static boolean isEnabled() {
        return Pref.getBooleanDefaultFalse(PREF_ENABLED);
    }

    /** Vertical position of the chart: 0 is the top of the screen, 100 the bottom. */
    public static int getPosition() {
        final int value = (int) JoH.tolerantParseDouble(Pref.getString(PREF_POSITION, ""), DEFAULT_POSITION);
        return Math.max(0, Math.min(100, value));
    }

    /**
     * Adds the chart to a finished wallpaper bitmap when the feature is on.
     * Returns the bitmap to use, which may be a mutable copy of the one passed in.
     */
    public static Bitmap addToWallpaper(final Bitmap wallpaper, final boolean tiled) {
        if (wallpaper == null || tiled || !isEnabled()) return wallpaper;
        try {
            final long end = JoH.tsl();
            final long start = end - HOURS * Constants.HOUR_IN_MS;
            final List<Point> points = loadPoints(start, end);
            if (points.isEmpty()) return wallpaper;

            Bitmap target = wallpaper;
            if (!target.isMutable()) {
                target = wallpaper.copy(Bitmap.Config.ARGB_8888, true);
                wallpaper.recycle();
            }
            final Canvas canvas = new Canvas(target);
            final float density = getScreenDensity();
            final RectF area = chartArea(target.getWidth(), target.getHeight(), getPosition(), stampSpace(density));
            draw(canvas, area, points, TreatmentMarkers.load(start, end), start, end, lowMgdl(), highMgdl(), density,
                    getCol(ColorCache.X.color_number_wall), getCol(ColorCache.X.color_number_wall_shadow),
                    // as on the main chart, rather than the colours of the glucose figure
                    getCol(ColorCache.X.color_inrange_values), getCol(ColorCache.X.color_high_values),
                    getCol(ColorCache.X.color_low_values));
            return target;
        } catch (Exception e) {
            UserError.Log.e(TAG, "Could not draw lock screen chart: " + e);
            return wallpaper;
        }
    }

    /** Readings between start and end, oldest first. */
    public static List<Point> loadPoints(final long start, final long end) {
        final List<Point> points = new ArrayList<>();
        final List<BgReading> readings = BgReading.latestForGraph(HOURS * 60, start, end);
        if (readings != null) {
            for (final BgReading reading : readings) {
                points.add(new Point(reading.timestamp, reading.calculated_value));
            }
        }
        Collections.sort(points, (a, b) -> Long.compare(a.timestamp, b.timestamp));
        return points;
    }

    static final float STAMP_TEXT_DP = 15;

    /** Height kept free below the chart for the last reading time. */
    static float stampSpace(final float density) {
        return STAMP_TEXT_DP * density * 2f;
    }

    /** Where the chart sits on a screen of the given size. */
    static RectF chartArea(final int screenWidth, final int screenHeight, final int positionPercent) {
        return chartArea(screenWidth, screenHeight, positionPercent, 0);
    }

    /** Where the chart sits, leaving {@code reserveBelow} pixels under it so the time stamp stays on screen. */
    static RectF chartArea(final int screenWidth, final int screenHeight, final int positionPercent, final float reserveBelow) {
        final float width = screenWidth * CHART_WIDTH_RATIO;
        final float height = screenHeight * CHART_HEIGHT_RATIO;
        final float left = (screenWidth - width) / 2f;
        final float top = Math.max(0, screenHeight - height - reserveBelow) * Math.max(0, Math.min(100, positionPercent)) / 100f;
        return new RectF(left, top, left + width, top + height);
    }

    /** The mg/dL range to show: always includes the floor, the ceiling, both thresholds and every reading. */
    static double[] valueRange(final List<Point> points, final double lowMgdl, final double highMgdl) {
        double min = Math.min(FLOOR_MGDL, lowMgdl - MARGIN_MGDL);
        double max = Math.max(CEILING_MGDL, highMgdl + MARGIN_MGDL);
        for (final Point p : points) {
            min = Math.min(min, p.mgdl - MARGIN_MGDL);
            max = Math.max(max, p.mgdl + MARGIN_MGDL);
        }
        return new double[]{Math.max(0, min), max};
    }

    static float xFor(final long timestamp, final long start, final long end, final float left, final float right) {
        if (end <= start) return right;
        final double fraction = (double) (timestamp - start) / (end - start);
        return (float) (left + (right - left) * Math.max(0, Math.min(1, fraction)));
    }

    static float yFor(final double mgdl, final double min, final double max, final float top, final float bottom) {
        if (max <= min) return bottom;
        final double fraction = (mgdl - min) / (max - min);
        return (float) (bottom - (bottom - top) * Math.max(0, Math.min(1, fraction)));
    }

    /** Whole hours (local time) strictly after start and up to end. */
    static List<Long> hourMarks(final long start, final long end) {
        final List<Long> marks = new ArrayList<>();
        final Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(start);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        calendar.add(Calendar.HOUR_OF_DAY, 1);
        while (calendar.getTimeInMillis() <= end) {
            marks.add(calendar.getTimeInMillis());
            calendar.add(Calendar.HOUR_OF_DAY, 1);
        }
        return marks;
    }

    static int colorFor(final double mgdl, final double lowMgdl, final double highMgdl,
                        final int inRange, final int high, final int low) {
        if (mgdl >= highMgdl) return high;
        if (mgdl <= lowMgdl) return low;
        return inRange;
    }

    static void draw(final Canvas canvas, final RectF area, final List<Point> points,
                     final List<TreatmentMarkers.Marker> markers, final long start, final long end,
                     final double lowMgdl, final double highMgdl, final float density,
                     final int textColor, final int shadowColor, final int inRangeColor, final int highColor, final int lowColor) {

        final float pad = 10 * density;
        final float textSize = 13 * density;

        final Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
        background.setColor(Color.argb(110, 0, 0, 0));
        canvas.drawRoundRect(area, 16 * density, 16 * density, background);

        final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(textColor);
        text.setTextSize(textSize);
        text.setShadowLayer(3 * density, 0, 0, shadowColor);

        final float plotLeft = area.left + pad;
        final float plotRight = area.right - pad;
        final float plotTop = area.top + pad;
        final float plotBottom = area.bottom - pad - textSize - pad / 2;

        final double[] range = valueRange(points, lowMgdl, highMgdl);
        final float yHigh = yFor(highMgdl, range[0], range[1], plotTop, plotBottom);
        final float yLow = yFor(lowMgdl, range[0], range[1], plotTop, plotBottom);

        // target range band
        final Paint band = new Paint();
        band.setColor(withAlpha(inRangeColor, 40));
        canvas.drawRect(plotLeft, yHigh, plotRight, yLow, band);

        // hour grid and time labels
        final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        grid.setColor(Color.argb(70, 255, 255, 255));
        grid.setStrokeWidth(density);
        final SimpleDateFormat timeFormat = new SimpleDateFormat(
                android.text.format.DateFormat.is24HourFormat(xdrip.getAppContext()) ? "HH:mm" : "h a", Locale.getDefault());
        text.setTextAlign(Paint.Align.CENTER);
        for (final long mark : hourMarks(start, end)) {
            final float x = xFor(mark, start, end, plotLeft, plotRight);
            canvas.drawLine(x, plotTop, x, plotBottom, grid);
            canvas.drawText(timeFormat.format(mark), x, area.bottom - pad, text);
        }

        // high and low lines
        final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStrokeWidth(1.5f * density);
        line.setStyle(Paint.Style.STROKE);
        line.setPathEffect(new DashPathEffect(new float[]{6 * density, 4 * density}, 0));
        line.setColor(withAlpha(highColor, 200));
        canvas.drawLine(plotLeft, yHigh, plotRight, yHigh, line);
        line.setColor(withAlpha(lowColor, 200));
        canvas.drawLine(plotLeft, yLow, plotRight, yLow, line);

        // time of the latest reading, centred directly under the chart
        if (!points.isEmpty()) {
            final Paint stamp = new Paint(Paint.ANTI_ALIAS_FLAG);
            stamp.setColor(textColor);
            stamp.setTextSize(STAMP_TEXT_DP * density);
            stamp.setTextAlign(Paint.Align.CENTER);
            stamp.setShadowLayer(3 * density, 0, 0, shadowColor);
            canvas.drawText(stampText(points.get(points.size() - 1).timestamp), area.centerX(),
                    area.bottom + STAMP_TEXT_DP * density * 1.4f, stamp);
        }

        // when insulin and carbs were logged
        final List<PointF> readings = new ArrayList<>();
        for (final Point p : points) {
            readings.add(new PointF(xFor(p.timestamp, start, end, plotLeft, plotRight),
                    yFor(p.mgdl, range[0], range[1], plotTop, plotBottom)));
        }
        TreatmentMarkers.draw(canvas, new RectF(plotLeft, plotTop, plotRight, plotBottom), start, end, markers, readings, density);

        // readings
        final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setShadowLayer(2 * density, 0, 0, shadowColor);
        final float radius = 3.5f * density;
        if (GlucoseLine.isEnabled()) {
            final float width = GlucoseLine.width() * density;
            final Paint bgLine = new Paint(Paint.ANTI_ALIAS_FLAG);
            bgLine.setStyle(Paint.Style.STROKE);
            bgLine.setStrokeWidth(width);
            bgLine.setStrokeCap(Paint.Cap.ROUND);
            bgLine.setStrokeJoin(Paint.Join.ROUND);
            bgLine.setShadowLayer(2 * density, 0, 0, shadowColor);
            // corners rounded off so the line reads as a curve, one path per colour run
            bgLine.setPathEffect(new CornerPathEffect(12 * density));
            final boolean[] joined = joinedToNext(points);
            final double[] marks = {lowMgdl, highMgdl};
            final int[] colors = {lowColor, inRangeColor, highColor};
            Path path = null;
            int pathBand = 1;
            Point previous = null;
            for (int i = 0; i < points.size(); i++) {
                final Point p = points.get(i);
                final float x = xFor(p.timestamp, start, end, plotLeft, plotRight);
                final float y = yFor(p.mgdl, range[0], range[1], plotTop, plotBottom);
                final int readingBand = band(p.mgdl, lowMgdl, highMgdl);
                if (path != null) {
                    // change colour exactly where the line crosses the high or low line
                    final int step = readingBand > pathBand ? 1 : -1;
                    while (pathBand != readingBand) {
                        final double mark = marks[step > 0 ? pathBand : pathBand - 1];
                        final double fraction = (mark - previous.mgdl) / (p.mgdl - previous.mgdl);
                        if (!(fraction >= 0 && fraction <= 1)) break;
                        final long t = previous.timestamp + Math.round(fraction * (p.timestamp - previous.timestamp));
                        final float cx = xFor(t, start, end, plotLeft, plotRight);
                        final float cy = yFor(mark, range[0], range[1], plotTop, plotBottom);
                        path.lineTo(cx, cy);
                        bgLine.setColor(colors[pathBand]);
                        canvas.drawPath(path, bgLine);
                        path = new Path();
                        path.moveTo(cx, cy);
                        pathBand += step;
                    }
                    path.lineTo(x, y);
                    if (!joined[i]) {
                        bgLine.setColor(colors[pathBand]);
                        canvas.drawPath(path, bgLine);
                        path = null;
                    }
                }
                if (joined[i]) {
                    if (path == null) {
                        path = new Path();
                        path.moveTo(x, y);
                    }
                    pathBand = readingBand;
                } else if (i == 0 || !joined[i - 1]) {
                    dot.setColor(colors[readingBand]); // a lone reading between gaps
                    canvas.drawCircle(x, y, Math.max(radius, width / 2), dot);
                }
                previous = p;
            }
            return;
        }
        for (final Point p : points) {
            dot.setColor(colorFor(p.mgdl, lowMgdl, highMgdl, inRangeColor, highColor, lowColor));
            canvas.drawCircle(xFor(p.timestamp, start, end, plotLeft, plotRight),
                    yFor(p.mgdl, range[0], range[1], plotTop, plotBottom), radius, dot);
        }
    }

    /** 0 low, 1 in range, 2 high; the same split as {@link #colorFor}. */
    static int band(final double mgdl, final double lowMgdl, final double highMgdl) {
        if (mgdl >= highMgdl) return 2;
        if (mgdl <= lowMgdl) return 0;
        return 1;
    }

    /** For each reading, whether the line carries on to the next one (no gap in the data). */
    static boolean[] joinedToNext(final List<Point> points) {
        final boolean[] joined = new boolean[points.size()];
        for (int i = 0; i + 1 < points.size(); i++) {
            joined[i] = points.get(i + 1).timestamp - points.get(i).timestamp <= GlucoseLine.GAP_MS;
        }
        return joined;
    }

    /** "Last reading 17:05", in the phone's 12 or 24 hour style. */
    static String stampText(final long timestamp) {
        final boolean twentyFour = android.text.format.DateFormat.is24HourFormat(xdrip.getAppContext());
        final String time = new SimpleDateFormat(twentyFour ? "HH:mm" : "h:mm a", Locale.getDefault()).format(timestamp);
        return xdrip.getAppContext().getString(com.eveningoutpost.dexdrip.R.string.number_wall_last_reading, time);
    }

    private static int withAlpha(final int color, final int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    /** Low threshold in mg/dL (the preference is stored in the user's units). */
    static double lowMgdl() {
        return toMgdl(JoH.tolerantParseDouble(Pref.getString("lowValue", Unitized.usingMgDl() ? "70" : "3.9"), Unitized.usingMgDl() ? 70 : 3.9));
    }

    /** High threshold in mg/dL (the preference is stored in the user's units). */
    static double highMgdl() {
        return toMgdl(JoH.tolerantParseDouble(Pref.getString("highValue", Unitized.usingMgDl() ? "170" : "9.4"), Unitized.usingMgDl() ? 170 : 9.4));
    }

    private static double toMgdl(final double value) {
        return Unitized.usingMgDl() ? value : value * Constants.MMOLL_TO_MGDL;
    }
}

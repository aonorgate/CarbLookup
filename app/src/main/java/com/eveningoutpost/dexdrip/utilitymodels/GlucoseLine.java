package com.eveningoutpost.dexdrip.utilitymodels;

import android.graphics.Color;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import lecho.lib.hellocharts.model.Line;
import lecho.lib.hellocharts.model.PointValue;

/**
 * Draws glucose readings as a joined line instead of dots.
 * The line keeps the dot colours: each run of low, in-range or high readings
 * is its own segment, and segments touch so the line has no breaks except
 * where readings are missing.
 */
public final class GlucoseLine {

    public static final String PREF_ENABLED = "bg_chart_line";
    public static final String PREF_WIDTH = "bg_chart_line_width";
    public static final String TAG = "bgline";
    public static final String SHADE_TAG = "bgshade";
    public static final int DEFAULT_WIDTH = 3;
    static final int SHADE_ALPHA = 128; // 50%
    private static final float SHADE_DARKEN = 0.6f; // brightness of the shading against the line
    private static final double CURVE = 0.16; // the chart library's own curve smoothness
    private static final int CURVE_STEPS = 5;
    public static final long GAP_MS = 16 * 60 * 1000L; // break the line after a missing reading or two

    private GlucoseLine() {
    }

    public static boolean isEnabled() {
        return Pref.getBooleanDefaultFalse(PREF_ENABLED);
    }

    public static int width() {
        int width = Pref.getStringToInt(PREF_WIDTH, DEFAULT_WIDTH);
        return Math.max(1, Math.min(12, width));
    }

    private static final int LOW = 0, IN_RANGE = 1, HIGH = 2;

    private static final class Coloured {
        final PointValue point;
        final int band;

        Coloured(PointValue point, int band) {
            this.point = point;
            this.band = band;
        }
    }

    /**
     * @param lowMark  low line, in the chart's y units
     * @param highMark high line, in the chart's y units
     * @param gap      largest x distance that is still joined, in the chart's x units
     */
    public static List<Line> build(final List<? extends PointValue> low, final int lowColor,
                                   final List<? extends PointValue> inRange, final int inRangeColor,
                                   final List<? extends PointValue> high, final int highColor,
                                   final double lowMark, final double highMark,
                                   final double gap, final int strokeWidth) {
        final int[] colors = {lowColor, inRangeColor, highColor};
        final double[] marks = {lowMark, highMark}; // marks[k] separates band k from band k + 1
        final List<Coloured> all = new ArrayList<>();
        add(all, low, LOW);
        add(all, inRange, IN_RANGE);
        add(all, high, HIGH);
        Collections.sort(all, (a, b) -> Double.compare(a.point.getX(), b.point.getX()));

        final List<Line> lines = new ArrayList<>();
        List<PointValue> current = new ArrayList<>();
        int currentBand = IN_RANGE;
        Coloured previous = null;
        for (final Coloured c : all) {
            if (previous != null && (c.point.getX() - previous.point.getX()) > gap) {
                finish(lines, current, colors[currentBand], strokeWidth);
                current = new ArrayList<>();
            } else if (previous != null && c.band != currentBand) {
                // change colour where the line crosses the high or low line, not at the next reading
                final int step = c.band > currentBand ? 1 : -1;
                for (int band = currentBand; band != c.band; band += step) {
                    final double mark = marks[step > 0 ? band : band - 1];
                    final PointValue cross = crossing(previous.point, c.point, mark);
                    if (cross == null) {
                        break; // readings don't straddle the line (clamped values); switch at the reading
                    }
                    current.add(cross);
                    finish(lines, current, colors[band], strokeWidth);
                    current = new ArrayList<>();
                    current.add(cross);
                    currentBand = band + step;
                }
                if (currentBand != c.band) {
                    current.add(c.point);
                    finish(lines, current, colors[currentBand], strokeWidth);
                    current = new ArrayList<>();
                }
            }
            current.add(c.point);
            currentBand = c.band;
            previous = c;
        }
        finish(lines, current, colors[currentBand], strokeWidth);
        return lines;
    }

    /**
     * Shaded areas to draw beneath the segments from {@link #build}, in a darker, half transparent
     * version of each segment's colour. Every area ends at the low line: high and in range segments
     * are shaded down to it, and low segments up to it.
     */
    public static List<Line> shading(final List<Line> segments, final double lowMark) {
        final List<Line> areas = new ArrayList<>();
        for (final Line segment : segments) {
            final List<PointValue> points = segment.getValues();
            if (points.size() < 2) continue; // a lone reading has no area
            final Line area = new Line(closeAlong(points, (float) lowMark));
            area.setTag(SHADE_TAG);
            area.setColor(darker(segment.getColor()));
            area.setAreaTransparency(SHADE_ALPHA);
            area.setFilled(true);
            area.setCubic(false); // the outline is already curved
            area.setHasLines(true); // the chart only fills lines that it draws
            area.setStrokeWidth(0); // hairline, hidden under the glucose line
            area.setHasPoints(false);
            area.setPointRadius(0);
            areas.add(area);
        }
        return areas;
    }

    private static boolean isLow(final List<PointValue> points, final float lowMark) {
        for (final PointValue p : points) {
            if (p.getY() > lowMark) return false;
        }
        return true;
    }

    /**
     * Outline of a segment's area: along its curve, then back along the low line. The chart finishes
     * a fill by dropping to its base from the last and first x; those are the same x here, so that
     * adds no area.
     */
    static List<PointValue> closeAlong(final List<PointValue> points, final float mark) {
        final List<PointValue> outline = new ArrayList<>();
        final boolean low = isLow(points, mark);
        final int last = points.size() - 1;
        outline.add(points.get(0));
        for (int i = 1; i <= last; i++) {
            // same control points as the chart library uses for a cubic line
            final PointValue a = points.get(i - 1), b = points.get(i);
            final PointValue before = points.get(Math.max(0, i - 2)), after = points.get(Math.min(last, i + 1));
            final double x1 = a.getX() + CURVE * (b.getX() - before.getX());
            final double y1 = a.getY() + CURVE * (b.getY() - before.getY());
            final double x2 = b.getX() - CURVE * (after.getX() - a.getX());
            final double y2 = b.getY() - CURVE * (after.getY() - a.getY());
            for (int step = 1; step < CURVE_STEPS; step++) {
                final double t = (double) step / CURVE_STEPS;
                final double y = bezier(a.getY(), y1, y2, b.getY(), t);
                outline.add(new HPointValue(bezier(a.getX(), x1, x2, b.getX(), t),
                        (float) (low ? Math.min(mark, y) : Math.max(mark, y)))); // stay on this side of the low line
            }
            outline.add(b);
        }
        outline.add(new HPointValue(points.get(last).getX(), mark));
        outline.add(new HPointValue(points.get(0).getX(), mark));
        return outline;
    }

    private static double bezier(final double p0, final double p1, final double p2, final double p3, final double t) {
        final double u = 1 - t;
        return u * u * u * p0 + 3 * u * u * t * p1 + 3 * u * t * t * p2 + t * t * t * p3;
    }

    static int darker(final int color) {
        return Color.rgb(Math.round(Color.red(color) * SHADE_DARKEN),
                Math.round(Color.green(color) * SHADE_DARKEN),
                Math.round(Color.blue(color) * SHADE_DARKEN));
    }

    /** Where the straight line from a to b passes through y = mark, or null if it doesn't. */
    static PointValue crossing(final PointValue a, final PointValue b, final double mark) {
        final double ay = a.getY(), by = b.getY();
        if (ay == by || mark < Math.min(ay, by) || mark > Math.max(ay, by)) return null;
        final double fraction = (mark - ay) / (by - ay);
        final double x = a.getX() + fraction * (b.getX() - a.getX());
        return new HPointValue(x, (float) mark);
    }

    private static void add(final List<Coloured> into, final List<? extends PointValue> points, final int band) {
        if (points == null) return;
        for (final PointValue p : points) {
            into.add(new Coloured(p, band));
        }
    }

    private static void finish(final List<Line> lines, final List<PointValue> points, final int color, final int strokeWidth) {
        if (points.isEmpty()) return;
        final Line line = new Line(points);
        line.setTag(TAG);
        line.setColor(color);
        line.setStrokeWidth(strokeWidth);
        line.setHasLines(true);
        line.setCubic(true); // curve through the readings rather than sharp corners
        // a lone reading between gaps still needs a mark
        line.setHasPoints(points.size() == 1);
        line.setPointRadius(points.size() == 1 ? Math.max(2, strokeWidth) : 0);
        lines.add(line);
    }
}

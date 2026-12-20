package com.eveningoutpost.dexdrip.utilitymodels;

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
    public static final int DEFAULT_WIDTH = 3;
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

    private static final class Coloured {
        final PointValue point;
        final int color;

        Coloured(PointValue point, int color) {
            this.point = point;
            this.color = color;
        }
    }

    /**
     * @param gap largest x distance that is still joined, in the chart's x units
     */
    public static List<Line> build(final List<? extends PointValue> low, final int lowColor,
                                   final List<? extends PointValue> inRange, final int inRangeColor,
                                   final List<? extends PointValue> high, final int highColor,
                                   final double gap, final int strokeWidth) {
        final List<Coloured> all = new ArrayList<>();
        add(all, low, lowColor);
        add(all, inRange, inRangeColor);
        add(all, high, highColor);
        Collections.sort(all, (a, b) -> Double.compare(a.point.getX(), b.point.getX()));

        final List<Line> lines = new ArrayList<>();
        List<PointValue> current = new ArrayList<>();
        int currentColor = 0;
        Coloured previous = null;
        for (final Coloured c : all) {
            if (previous != null && (c.point.getX() - previous.point.getX()) > gap) {
                finish(lines, current, currentColor, strokeWidth);
                current = new ArrayList<>();
            } else if (previous != null && c.color != currentColor) {
                current.add(c.point); // join into the next colour
                finish(lines, current, currentColor, strokeWidth);
                current = new ArrayList<>();
            }
            if (current.isEmpty() || current.get(current.size() - 1) != c.point) {
                current.add(c.point);
            }
            currentColor = c.color;
            previous = c;
        }
        finish(lines, current, currentColor, strokeWidth);
        return lines;
    }

    private static void add(final List<Coloured> into, final List<? extends PointValue> points, final int color) {
        if (points == null) return;
        for (final PointValue p : points) {
            into.add(new Coloured(p, color));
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

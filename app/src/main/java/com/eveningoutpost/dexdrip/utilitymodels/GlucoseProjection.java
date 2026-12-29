package com.eveningoutpost.dexdrip.utilitymodels;

import java.util.ArrayList;
import java.util.List;

/**
 * The projected glucose line, from insulin and carbs still active, as the source of predicted lows and highs.
 * Without it xDrip predicts lows from the recent glucose trend alone. Values are in the chart's own units.
 */
public final class GlucoseProjection {

    /** Off unless chosen, so xDrip's own behaviour is the default. */
    public static final String PREF_ENABLED = "predict_lows_from_projection";

    /** How far ahead a low or high is looked for: the same as xDrip's own low prediction. */
    static final long LOOK_AHEAD = 99 * Constants.MINUTE_IN_MS;
    static final double NONE = -1;

    private final long now;
    private final List<Long> times = new ArrayList<>();
    private final List<Double> values = new ArrayList<>();

    /** @param current the latest reading, where the line starts */
    GlucoseProjection(final long now, final double current) {
        this.now = now;
        times.add(now);
        values.add(current);
    }

    public static boolean isEnabled() {
        return Pref.getBooleanDefaultFalse(PREF_ENABLED);
    }

    long startsAt() {
        return now;
    }

    /** NaN beyond the end of the line. */
    double valueAt(final long time) {
        if (time == now) return values.get(0);
        for (int i = 1; i < times.size(); i++) {
            if (time > times.get(i)) continue;
            final double part = (double) (time - times.get(i - 1)) / (times.get(i) - times.get(i - 1));
            return values.get(i - 1) + part * (values.get(i) - values.get(i - 1));
        }
        return Double.NaN;
    }

    /** The next point of the line. Those already past, or out of order, are left out. */
    void add(final long timestamp, final double value) {
        if (timestamp > lastTime()) {
            times.add(timestamp);
            values.add(value);
        }
    }

    /**
     * When glucose is next expected to fall to the mark, or {@link #NONE}.
     *
     * @param trendLow the low that the trend alone predicts, or {@link #NONE}. Only used beyond the end of the
     *                 line, which stops once no insulin or carbs are active and may not have started at all.
     */
    double lowAt(final double mark, final double trendLow) {
        final double projected = crossing(mark, -1);
        if (projected != NONE) return projected;
        return trendLow > lastTime() ? trendLow : NONE;
    }

    /** When glucose is next expected to rise to the mark, or {@link #NONE}. */
    double highAt(final double mark) {
        return crossing(mark, 1);
    }

    // glucose already past the mark has to come back before it can cross again
    private double crossing(final double mark, final int direction) {
        for (int i = 1; i < times.size(); i++) {
            final double before = (values.get(i - 1) - mark) * direction, after = (values.get(i) - mark) * direction;
            if (before < 0 && after >= 0) {
                final double at = times.get(i - 1) + (times.get(i) - times.get(i - 1)) * (before / (before - after));
                return at <= now + LOOK_AHEAD ? at : NONE;
            }
        }
        return NONE;
    }

    private long lastTime() {
        return times.get(times.size() - 1);
    }
}

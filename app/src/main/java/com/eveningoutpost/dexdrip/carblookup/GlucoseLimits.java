package com.eveningoutpost.dexdrip.carblookup;

import java.util.Arrays;

/** The limits, in mmol/L, that split the clinic report's glucose into very low, low, in range, high and very high. */
final class GlucoseLimits {

    static final GlucoseLimits USUAL = new GlucoseLimits(new double[]{3.0, 3.9, 10.0, 13.9});
    static final int COUNT = 4;
    /** The lowest and highest that can be chosen. */
    static final double LEAST = 2.5, MOST = 22.3;
    private static final double SAME = 0.05; // 70 mg/dL is 3.886 mmol/L, and means 3.9

    final double veryLow, low, high, veryHigh;

    private GlucoseLimits(final double[] limits) {
        veryLow = limits[0];
        low = limits[1];
        high = limits[2];
        veryHigh = limits[3];
    }

    /** With the usual limit for each 0. Null unless each is higher than the one before. */
    static GlucoseLimits of(final double[] chosen) {
        final double[] usual = USUAL.all(), limits = new double[COUNT];
        for (int i = 0; i < COUNT; i++) {
            limits[i] = chosen[i] == 0 || Math.abs(chosen[i] - usual[i]) < SAME ? usual[i] : chosen[i];
            if (i > 0 && limits[i] - limits[i - 1] < 2 * SAME) return null;
        }
        return new GlucoseLimits(limits);
    }

    double[] all() {
        return new double[]{veryLow, low, high, veryHigh};
    }

    boolean areUsual() {
        return Arrays.equals(all(), USUAL.all());
    }
}

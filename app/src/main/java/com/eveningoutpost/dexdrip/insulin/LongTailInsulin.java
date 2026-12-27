package com.eveningoutpost.dexdrip.insulin;

import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.google.gson.JsonObject;

import java.util.ArrayList;

/**
 * An insulin with a second, longer curve that is only used while the setting is on. With it off
 * every figure comes from xDrip's own curve, unchanged.
 *
 * The longer curve is the exponential one used by OpenAPS, AndroidAPS and Loop: a peak and then a
 * tail that fades to nothing at the end of the duration.
 */
public class LongTailInsulin extends LinearTrapezoidInsulin {

    public static final String PREF_LONG_CURVE = "novorapid_long_curve";

    private final double duration; // minutes
    private final double tau;
    private final double a;
    private final double scale;

    LongTailInsulin(final String name, final String displayName, final ArrayList<String> ppn, final String concentration,
                    final JsonObject curveData, final JsonObject longCurve) {
        super(name, displayName, ppn, concentration, curveData);
        final double peak = longCurve.get("peak").getAsDouble();
        duration = longCurve.get("duration").getAsDouble();
        if (peak <= 0 || peak * 2 >= duration) throw new IllegalArgumentException("Peak must be before half of the duration");
        tau = peak * (1 - peak / duration) / (1 - 2 * peak / duration);
        a = 2 * tau / duration;
        scale = 1 / (1 - a + (1 + a) * Math.exp(-duration / tau));
    }

    public static boolean isOn() {
        return Pref.getBooleanDefaultFalse(PREF_LONG_CURVE);
    }

    @Override
    public long getMaxEffect() {
        return isOn() ? (long) duration : super.getMaxEffect();
    }

    @Override
    public double calculateIOB(final long t) {
        if (!isOn()) return super.calculateIOB(t);
        if (t < 0 || t >= duration) return 0; // as xDrip's own curve: nothing before the dose
        final double left = 1 - scale * (1 - a)
                * ((t * t / (tau * duration * (1 - a)) - t / tau - 1) * Math.exp(-t / tau) + 1);
        return Math.max(0, Math.min(1, left));
    }

    @Override
    public double calculateActivity(final long t) {
        if (!isOn()) return super.calculateActivity(t);
        if (t < 0 || t >= duration) return 0;
        return concentration * scale / (tau * tau) * t * (1 - t / duration) * Math.exp(-t / tau);
    }
}

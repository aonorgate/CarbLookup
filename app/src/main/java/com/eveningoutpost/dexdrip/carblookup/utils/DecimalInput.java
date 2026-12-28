package com.eveningoutpost.dexdrip.carblookup.utils;

import java.util.Locale;

/** Reads a number typed by the user, with either a point or a comma as the decimal mark. */
public final class DecimalInput {

    private DecimalInput() {
    }

    /** @throws NumberFormatException if the text is not an ordinary number. */
    public static double parse(final CharSequence text) {
        if (text == null) throw new NumberFormatException("no number");
        final double value = Double.parseDouble(text.toString().trim().replace(',', '.'));
        if (Double.isNaN(value) || Double.isInfinite(value)) throw new NumberFormatException("not a finite number");
        return value;
    }

    /** At most one decimal, always with a point, e.g. "37.5" or "2". */
    public static String format(final double value) {
        return String.format(Locale.US, Math.abs(value - Math.rint(value)) < 0.000001 ? "%.0f" : "%.1f", value);
    }
}

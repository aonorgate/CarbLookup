package com.eveningoutpost.dexdrip.carblookup;

import android.widget.Button;

import com.eveningoutpost.dexdrip.R;

import java.util.regex.Pattern;

/**
 * Carbs that were a guess. They count in full for carbs on board and the projected line, but are
 * left out when ratios are worked out. Marked with "~" on screen, and with a fixed word in the
 * meal's note, which is what reaches Nightscout.
 */
public final class Estimated {

    /** Never translated or changed, or saved meals would no longer be found. */
    static final String WORD = "Estimated";
    private static final Pattern IN_NOTE = Pattern.compile("^Meal: .*\\| " + WORD + "(?: \\||$)");

    private Estimated() {
    }

    /** Whether a treatment's note says that its carbs were. */
    public static boolean in(final String note) {
        return note != null && IN_NOTE.matcher(note).find();
    }

    /** What to put before the grams. */
    public static String mark(final boolean estimated) {
        return estimated ? "~" : "";
    }

    static void show(final Button button, final boolean estimated) {
        button.setText(estimated ? R.string.carblookup_estimated_on : R.string.carblookup_estimated);
        Look.outline(button, estimated, R.color.look_carbs);
    }
}

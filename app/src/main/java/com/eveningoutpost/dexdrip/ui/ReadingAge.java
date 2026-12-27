package com.eveningoutpost.dexdrip.ui;

import android.content.res.Resources;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;

/** How long ago a reading was taken, short enough for the header of the chart screen. */
public final class ReadingAge {

    private ReadingAge() {
    }

    public static String text(final Resources resources, final long age) {
        final int minutes = (int) (Math.max(0, age) / Constants.MINUTE_IN_MS);
        if (minutes < 60) return resources.getString(R.string.home_age_minutes, minutes);
        if (minutes < 24 * 60) return resources.getString(R.string.home_age_hours, minutes / 60, minutes % 60);
        return resources.getString(R.string.home_age_days, minutes / (24 * 60), minutes / 60 % 24);
    }

    /** The change without its unit, which the header has no room for. */
    public static String change(final String delta) {
        final String text = delta == null ? "" : delta.trim();
        final int space = text.indexOf(' ');
        return space < 0 ? text : text.substring(0, space);
    }
}

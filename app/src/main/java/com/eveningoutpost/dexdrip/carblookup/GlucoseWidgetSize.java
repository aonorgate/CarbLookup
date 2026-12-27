package com.eveningoutpost.dexdrip.carblookup;

import android.appwidget.AppWidgetManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Bundle;

/** What fits in the widget at the size it has on the home screen, in dp. */
final class GlucoseWidgetSize {

    static final int DEFAULT_WIDTH = 300;
    static final int DEFAULT_HEIGHT = 220;

    private static final int PADDING = 16;
    private static final int HEADER = 48;
    private static final int REMINDER = 20;
    private static final int AVERAGES = 22;
    private static final int BUTTONS = 54;
    private static final int LEAST_CHART = 56;
    private static final int ROOM_FOR_AVERAGES = 300;
    private static final int ROOM_FOR_LARGE_TEXT = 280;

    final int width;
    final int height;

    GlucoseWidgetSize(final int width, final int height) {
        this.width = width > 0 ? width : DEFAULT_WIDTH;
        this.height = height > 0 ? height : DEFAULT_HEIGHT;
    }

    /** Launchers give the narrow and tall size for portrait, and the wide and short one for landscape. */
    static GlucoseWidgetSize of(final Bundle options, final Resources resources) {
        final boolean landscape = resources.getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        return new GlucoseWidgetSize(
                options.getInt(landscape ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
                options.getInt(landscape ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT));
    }

    boolean largeText() {
        return width >= ROOM_FOR_LARGE_TEXT;
    }

    boolean hasReminder() {
        return height >= PADDING + HEADER + REMINDER + BUTTONS;
    }

    boolean hasAverages() {
        return height >= ROOM_FOR_AVERAGES;
    }

    /** @return 0 when there is no room for a chart worth reading */
    int chartHeight(final boolean reminderShown) {
        final int left = height - PADDING - HEADER - BUTTONS
                - (reminderShown ? REMINDER : 0) - (hasAverages() ? AVERAGES : 0);
        return left >= LEAST_CHART ? left : 0;
    }

    int chartWidth() {
        return width - PADDING;
    }
}

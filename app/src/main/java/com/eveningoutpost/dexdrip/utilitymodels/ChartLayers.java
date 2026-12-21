package com.eveningoutpost.dexdrip.utilitymodels;

import com.eveningoutpost.dexdrip.R;

import lecho.lib.hellocharts.model.Viewport;

/**
 * Home chart fit and the show/hide toggles for chart elements other than the glucose readings.
 */
public final class ChartLayers {

    public static final String PREF_FIT_HEIGHT = "chart_fit_height";
    public static final String PREF_PREVIEW_HEIGHT = "chart_preview_height";
    public static final int DEFAULT_PREVIEW_PERCENT = 20;

    private ChartLayers() {
    }

    /** A chart element that can be switched on and off from the home screen. */
    public enum Layer {
        SHADING("chart_show_shading", true, R.string.chart_layer_shading),
        TREATMENTS("chart_show_treatments", true, R.string.chart_layer_treatments),
        INSULIN("chart_show_iob", true, R.string.chart_layer_insulin),
        PREDICTIONS("chart_show_predictions", true, R.string.chart_layer_predictions),
        BASAL("show_basal_line", false, R.string.chart_layer_basal),
        AVERAGE("show_recent_average_line", true, R.string.chart_layer_average),
        TARGET("show_target_line", false, R.string.chart_layer_target),
        FILTERED("show_filtered_curve", true, R.string.chart_layer_filtered);

        public final String key;
        public final boolean defaultOn;
        public final int label;

        Layer(final String key, final boolean defaultOn, final int label) {
            this.key = key;
            this.defaultOn = defaultOn;
            this.label = label;
        }

        public boolean isShown() {
            return Pref.getBoolean(key, defaultOn);
        }

        public void setShown(final boolean shown) {
            Pref.setBoolean(key, shown);
        }

        /** Shading needs the glucose line, which in turn replaces the filtered plot. */
        public boolean isOffered() {
            if (this == SHADING) return GlucoseLine.isEnabled();
            return this != FILTERED || !GlucoseLine.isEnabled();
        }
    }

    public static boolean fitHeight() {
        return Pref.getBooleanDefaultFalse(PREF_FIT_HEIGHT);
    }

    /** Stretch the target's vertical range to the whole chart so nothing is clipped or draggable. */
    public static void fitVertical(final Viewport target, final Viewport max) {
        if (target == null || max == null || max.top <= max.bottom) return;
        target.top = max.top;
        target.bottom = max.bottom;
    }

    /** Share of the screen given to the overview chart under the main chart, 0.05 to 0.20. */
    public static float previewWeight() {
        final int percent = Pref.getStringToInt(PREF_PREVIEW_HEIGHT, DEFAULT_PREVIEW_PERCENT);
        return Math.max(5, Math.min(DEFAULT_PREVIEW_PERCENT, percent)) / 100f;
    }
}

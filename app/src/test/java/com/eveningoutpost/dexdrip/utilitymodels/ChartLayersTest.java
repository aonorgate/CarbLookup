package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;

import org.junit.After;
import org.junit.Test;

import lecho.lib.hellocharts.model.Viewport;

/**
 * Home chart fit-to-height, overview height and the chart element toggles.
 */
public class ChartLayersTest extends RobolectricTestWithConfig {

    @After
    public void tearDown() {
        Pref.setBoolean(ChartLayers.PREF_FIT_HEIGHT, false);
        Pref.setString(ChartLayers.PREF_PREVIEW_HEIGHT, "20");
        Pref.setBoolean(GlucoseLine.PREF_ENABLED, false);
        for (final ChartLayers.Layer layer : ChartLayers.Layer.values()) {
            layer.setShown(layer.defaultOn);
        }
    }

    @Test
    public void fitVertical_takesTheWholeHeight_keepsTheTimeWindow() {
        final Viewport hold = new Viewport(100, 13.9f, 200, 2.2f);
        final Viewport max = new Viewport(0, 15.5f, 300, 0f);

        ChartLayers.fitVertical(hold, max);

        assertThat((double) hold.top).isWithin(0.001).of(15.5);
        assertThat((double) hold.bottom).isWithin(0.001).of(0);
        assertThat((double) hold.left).isWithin(0.001).of(100);
        assertThat((double) hold.right).isWithin(0.001).of(200);
    }

    @Test
    public void fitVertical_ignoresAnEmptyChart() {
        final Viewport hold = new Viewport(100, 13.9f, 200, 2.2f);
        ChartLayers.fitVertical(hold, new Viewport());
        assertThat((double) hold.top).isWithin(0.001).of(13.9);
        ChartLayers.fitVertical(null, new Viewport(0, 1, 1, 0)); // no crash
    }

    @Test
    public void fitHeight_offByDefault() {
        assertThat(ChartLayers.fitHeight()).isFalse();
        Pref.setBoolean(ChartLayers.PREF_FIT_HEIGHT, true);
        assertThat(ChartLayers.fitHeight()).isTrue();
    }

    @Test
    public void previewWeight_followsSettingWithinLimits() {
        assertThat(ChartLayers.previewWeight()).isEqualTo(0.20f);
        Pref.setString(ChartLayers.PREF_PREVIEW_HEIGHT, "10");
        assertThat(ChartLayers.previewWeight()).isEqualTo(0.10f);
        Pref.setString(ChartLayers.PREF_PREVIEW_HEIGHT, "90");
        assertThat(ChartLayers.previewWeight()).isEqualTo(0.20f);
        Pref.setString(ChartLayers.PREF_PREVIEW_HEIGHT, "1");
        assertThat(ChartLayers.previewWeight()).isEqualTo(0.05f);
    }

    @Test
    public void layers_toggleAndKeepTheirExistingSettings() {
        assertThat(ChartLayers.Layer.TREATMENTS.isShown()).isTrue();
        ChartLayers.Layer.TREATMENTS.setShown(false);
        assertThat(ChartLayers.Layer.TREATMENTS.isShown()).isFalse();

        // basal uses xDrip's own basal setting
        assertThat(ChartLayers.Layer.BASAL.key).isEqualTo("show_basal_line");
        ChartLayers.Layer.BASAL.setShown(true);
        assertThat(Pref.getBoolean("show_basal_line", false)).isTrue();
    }

    @Test
    public void filteredToggle_notOfferedWhenGlucoseLineIsOn() {
        assertThat(ChartLayers.Layer.FILTERED.isOffered()).isTrue();
        assertThat(ChartLayers.Layer.SHADING.isOffered()).isFalse();
        Pref.setBoolean(GlucoseLine.PREF_ENABLED, true);
        assertThat(ChartLayers.Layer.FILTERED.isOffered()).isFalse();
        assertThat(ChartLayers.Layer.SHADING.isOffered()).isTrue();
        assertThat(ChartLayers.Layer.INSULIN.isOffered()).isTrue();
    }
}

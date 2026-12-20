package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;

import org.junit.After;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import lecho.lib.hellocharts.model.Line;
import lecho.lib.hellocharts.model.PointValue;

/**
 * Glucose drawn as a line: segments keep the dot colours, join at colour changes
 * and break only where readings are missing.
 */
public class GlucoseLineTest extends RobolectricTestWithConfig {

    private static final int LOW = 1, IN = 2, HIGH = 3;

    @After
    public void tearDown() {
        Pref.setBoolean(GlucoseLine.PREF_ENABLED, false);
        Pref.setString(GlucoseLine.PREF_WIDTH, "3");
    }

    private static PointValue p(float x, float y) {
        return new PointValue(x, y);
    }

    @Test
    public void singleColourRun_isOneLine() {
        final List<PointValue> in = Arrays.asList(p(0, 100), p(10, 110), p(20, 120));
        final List<Line> lines = GlucoseLine.build(null, LOW, in, IN, null, HIGH, 15, 3);

        assertThat(lines).hasSize(1);
        assertThat(lines.get(0).getValues()).hasSize(3);
        assertThat(lines.get(0).getColor()).isEqualTo(IN);
        assertThat(lines.get(0).getStrokeWidth()).isEqualTo(3);
        assertThat(lines.get(0).hasLines()).isTrue();
        assertThat(lines.get(0).hasPoints()).isFalse();
        assertThat(lines.get(0).isCubic()).isTrue();
        assertThat(lines.get(0).getTag()).isEqualTo(GlucoseLine.TAG);
    }

    @Test
    public void colourChange_segmentsShareTheBoundaryPoint() {
        final PointValue a = p(0, 150), b = p(10, 170), c = p(20, 190), d = p(30, 200);
        final List<Line> lines = GlucoseLine.build(null, LOW, Arrays.asList(a, b), IN,
                Arrays.asList(c, d), HIGH, 15, 3);

        assertThat(lines).hasSize(2);
        assertThat(lines.get(0).getColor()).isEqualTo(IN);
        assertThat(lines.get(0).getValues()).containsExactly(a, b, c).inOrder();
        assertThat(lines.get(1).getColor()).isEqualTo(HIGH);
        assertThat(lines.get(1).getValues()).containsExactly(c, d).inOrder();
    }

    @Test
    public void gap_breaksTheLine_andLoneReadingKeepsADot() {
        final List<PointValue> in = Arrays.asList(p(0, 100), p(10, 100), p(100, 100));
        final List<Line> lines = GlucoseLine.build(null, LOW, in, IN, null, HIGH, 15, 4);

        assertThat(lines).hasSize(2);
        assertThat(lines.get(0).getValues()).hasSize(2);
        assertThat(lines.get(1).getValues()).hasSize(1);
        assertThat(lines.get(1).hasPoints()).isTrue();
        assertThat(lines.get(1).getPointRadius()).isEqualTo(4);
    }

    @Test
    public void unsortedInputs_areOrderedByTime() {
        final List<Line> lines = GlucoseLine.build(Arrays.asList(p(10, 60)), LOW,
                Arrays.asList(p(0, 100)), IN, Collections.emptyList(), HIGH, 15, 3);

        assertThat(lines).hasSize(2);
        assertThat(lines.get(0).getValues().get(0).getX()).isEqualTo(0.0);
        assertThat(lines.get(0).getValues().get(1).getX()).isEqualTo(10.0);
        assertThat(lines.get(1).getColor()).isEqualTo(LOW);
    }

    @Test
    public void noReadings_noLines() {
        assertThat(GlucoseLine.build(null, LOW, null, IN, null, HIGH, 15, 3)).isEmpty();
    }

    @Test
    public void prefs_defaultOffAndWidthClamped() {
        assertThat(GlucoseLine.isEnabled()).isFalse();
        Pref.setString(GlucoseLine.PREF_WIDTH, "4");
        assertThat(GlucoseLine.width()).isEqualTo(4);
        Pref.setString(GlucoseLine.PREF_WIDTH, "99");
        assertThat(GlucoseLine.width()).isEqualTo(12);
        Pref.setString(GlucoseLine.PREF_WIDTH, "junk");
        assertThat(GlucoseLine.width()).isEqualTo(GlucoseLine.DEFAULT_WIDTH);
    }
}

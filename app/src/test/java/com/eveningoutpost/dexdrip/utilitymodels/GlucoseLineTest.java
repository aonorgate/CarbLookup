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
        final List<Line> lines = GlucoseLine.build(null, LOW, in, IN, null, HIGH, 70, 180, 15, 3);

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
    public void colourChange_happensWhereTheLineCrossesHigh() {
        final PointValue a = p(0, 150), b = p(10, 170), c = p(20, 190), d = p(30, 200);
        final List<Line> lines = GlucoseLine.build(null, LOW, Arrays.asList(a, b), IN,
                Arrays.asList(c, d), HIGH, 70, 180, 15, 3);

        assertThat(lines).hasSize(2);
        final List<PointValue> first = lines.get(0).getValues();
        final List<PointValue> second = lines.get(1).getValues();
        assertThat(lines.get(0).getColor()).isEqualTo(IN);
        assertThat(first).hasSize(3);
        assertThat(first.get(0)).isSameInstanceAs(a);
        assertThat(first.get(1)).isSameInstanceAs(b);
        // crossing 180 halfway between 170 at x=10 and 190 at x=20
        assertThat((double) first.get(2).getX()).isWithin(0.001).of(15);
        assertThat((double) first.get(2).getY()).isWithin(0.001).of(180);
        assertThat(lines.get(1).getColor()).isEqualTo(HIGH);
        assertThat(second.get(0)).isSameInstanceAs(first.get(2));
        assertThat(second.subList(1, 3)).containsExactly(c, d).inOrder();
    }

    @Test
    public void jumpFromLowToHigh_crossesBothLines() {
        final List<Line> lines = GlucoseLine.build(Arrays.asList(p(0, 60)), LOW, null, IN,
                Arrays.asList(p(10, 200)), HIGH, 70, 180, 15, 3);

        assertThat(lines).hasSize(3);
        assertThat(lines.get(0).getColor()).isEqualTo(LOW);
        assertThat(lines.get(1).getColor()).isEqualTo(IN);
        assertThat(lines.get(2).getColor()).isEqualTo(HIGH);
        assertThat((double) lines.get(1).getValues().get(0).getY()).isWithin(0.001).of(70);
        assertThat((double) lines.get(1).getValues().get(1).getY()).isWithin(0.001).of(180);
    }

    @Test
    public void fallingThroughLow_turnsLowAtTheLine() {
        final List<Line> lines = GlucoseLine.build(Arrays.asList(p(10, 60)), LOW,
                Arrays.asList(p(0, 80)), IN, null, HIGH, 70, 180, 15, 3);

        assertThat(lines).hasSize(2);
        assertThat(lines.get(0).getColor()).isEqualTo(IN);
        assertThat((double) lines.get(0).getValues().get(1).getX()).isWithin(0.001).of(5);
        assertThat(lines.get(1).getColor()).isEqualTo(LOW);
    }

    @Test
    public void clampedReadings_notStraddlingTheLine_switchAtTheReading() {
        // a high reading drawn below the high line (e.g. clamped) has no crossing to split at
        final List<Line> lines = GlucoseLine.build(null, LOW, Arrays.asList(p(0, 150)), IN,
                Arrays.asList(p(10, 160)), HIGH, 70, 180, 15, 3);

        assertThat(lines).hasSize(2);
        assertThat(lines.get(0).getValues()).hasSize(2);
        assertThat(lines.get(1).getColor()).isEqualTo(HIGH);
    }

    @Test
    public void gap_breaksTheLine_andLoneReadingKeepsADot() {
        final List<PointValue> in = Arrays.asList(p(0, 100), p(10, 100), p(100, 100));
        final List<Line> lines = GlucoseLine.build(null, LOW, in, IN, null, HIGH, 70, 180, 15, 4);

        assertThat(lines).hasSize(2);
        assertThat(lines.get(0).getValues()).hasSize(2);
        assertThat(lines.get(1).getValues()).hasSize(1);
        assertThat(lines.get(1).hasPoints()).isTrue();
        assertThat(lines.get(1).getPointRadius()).isEqualTo(4);
    }

    @Test
    public void unsortedInputs_areOrderedByTime() {
        final List<Line> lines = GlucoseLine.build(Arrays.asList(p(10, 60)), LOW,
                Arrays.asList(p(0, 100)), IN, Collections.emptyList(), HIGH, 70, 180, 15, 3);

        assertThat(lines).hasSize(2);
        assertThat(lines.get(0).getValues().get(0).getX()).isEqualTo(0.0);
        assertThat(lines.get(1).getValues().get(1).getX()).isEqualTo(10.0);
        assertThat(lines.get(1).getColor()).isEqualTo(LOW);
    }

    @Test
    public void noReadings_noLines() {
        assertThat(GlucoseLine.build(null, LOW, null, IN, null, HIGH, 70, 180, 15, 3)).isEmpty();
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

    @Test
    public void shading_matchesSegments_darkerAndHalfTransparent() {
        final int green = 0xFF64C832;
        final List<Line> lines = GlucoseLine.build(null, LOW, Arrays.asList(p(0, 100), p(10, 170)), green,
                Arrays.asList(p(20, 190), p(30, 200)), HIGH, 70, 180, 15, 3);
        final List<Line> areas = GlucoseLine.shading(lines, 70);

        assertThat(areas).hasSize(2);
        assertThat(areas.get(0).getColor()).isEqualTo(0xFF3C781E); // 60% brightness
        for (int i = 0; i < 2; i++) {
            assertThat(areas.get(i).isFilled()).isTrue();
            assertThat(areas.get(i).getAreaTransparency()).isEqualTo(128);
            assertThat(areas.get(i).getValues()).containsAtLeastElementsIn(lines.get(i).getValues());
            for (final PointValue v : areas.get(i).getValues()) {
                assertThat((double) v.getY()).isAtLeast(70.0); // never into the low region
            }
            assertThat((double) areas.get(i).getValues().get(areas.get(i).getValues().size() - 1).getY()).isEqualTo(70.0);
            assertThat(areas.get(i).getTag()).isEqualTo(GlucoseLine.SHADE_TAG);
            assertThat(lines.get(i).isFilled()).isFalse();
        }
    }

    @Test
    public void shading_whenLow_staysBetweenLineAndLowMark() {
        final List<Line> lines = GlucoseLine.build(Arrays.asList(p(10, 60), p(20, 50), p(30, 65)), LOW,
                Arrays.asList(p(0, 80), p(40, 90)), IN, null, HIGH, 70, 180, 15, 3);
        assertThat(lines).hasSize(3);
        final List<PointValue> outline = GlucoseLine.shading(lines, 70).get(1).getValues();

        for (final PointValue v : outline) {
            assertThat((double) v.getY()).isAtMost(70.0);
            assertThat((double) v.getY()).isAtLeast(49.0);
        }
        // comes back along the low mark to where it started
        final PointValue first = outline.get(0), end = outline.get(outline.size() - 1);
        assertThat(end.getX()).isWithin(0.0001).of(first.getX());
        assertThat((double) end.getY()).isWithin(0.0001).of(70);
        assertThat((double) outline.get(outline.size() - 2).getY()).isWithin(0.0001).of(70);
        assertThat(outline).containsAtLeastElementsIn(lines.get(1).getValues());
    }

    @Test
    public void shading_skipsLoneReadings() {
        final List<Line> lines = GlucoseLine.build(null, LOW, Collections.singletonList(p(0, 100)), IN, null, HIGH, 70, 180, 15, 3);
        assertThat(GlucoseLine.shading(lines, 70)).isEmpty();
    }
}

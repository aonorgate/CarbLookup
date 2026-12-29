package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertThat;

import android.graphics.PointF;
import android.graphics.RectF;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.TreatmentMarkers.Kind;
import com.eveningoutpost.dexdrip.utilitymodels.TreatmentMarkers.Marker;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import lecho.lib.hellocharts.model.PointValue;

/** Which entries are marked on the small charts, and where the markers go. */
public class TreatmentMarkersTest extends RobolectricTestWithConfig {

    private static final float RADIUS = 10;
    private static final RectF PLOT = new RectF(0, 0, 1000, 400);

    private final long now = JoH.tsl();
    private final long start = now - 3 * Constants.HOUR_IN_MS;

    @Before
    @After
    public void clear() {
        Treatments.create(1, 0, now); // makes sure the table is complete
        new Delete().from(Treatments.class).execute();
        new Delete().from(BgReading.class).execute();
        ChartLayers.Layer.TREATMENTS.setShown(true);
    }

    // ===== what is marked ========================================================================

    @Test
    public void dosesAndCarbs_eachGetAMarker() {
        Treatments.create(45, 5, minutesAgo(60));
        Treatments.create(0, 2, minutesAgo(30));
        assertThat(kinds()).containsExactly(Kind.CARBS, Kind.INSULIN, Kind.INSULIN).inOrder();
    }

    @Test
    public void notesAndOlderEntries_areNotMarked() {
        Treatments.create_note("A note", minutesAgo(60));
        Treatments.create(45, 5, minutesAgo(200));
        assertThat(kinds()).isEmpty();
    }

    @Test
    public void treatmentsHiddenOnTheMainChart_areHiddenHereToo() {
        Treatments.create(45, 5, minutesAgo(60));
        ChartLayers.Layer.TREATMENTS.setShown(false);
        assertThat(kinds()).isEmpty();
    }

    // ===== where it goes =========================================================================

    @Test
    public void dosesAndCarbs_areLevelWithTheirPointsOnTheMainChart() {
        for (int i = 0; i < 30; i++) reading(minutesAgo(5 * i + 1));
        Treatments.create(45, 0, minutesAgo(100));
        Treatments.create(30, 5, minutesAgo(40));
        final BgGraphBuilder mainChart = new BgGraphBuilder(xdrip.getAppContext(), now - Constants.DAY_IN_MS, now);
        final List<Double> heights = new ArrayList<>();
        mainChart.defaultLines(false);
        for (final PointValue point : mainChart.allTreatmentsLine().getValues()) heights.add((double) point.getY());
        final List<Double> marked = new ArrayList<>();
        for (final Marker marker : TreatmentMarkers.load(start, now)) marked.add(mainChart.unitized(marker.mgdl));
        assertThat(marked).hasSize(3);
        Collections.sort(heights);
        Collections.sort(marked);
        for (int i = 0; i < 3; i++) assertThat(marked.get(i)).isWithin(0.05).of(heights.get(i));
    }

    @Test
    public void withoutReadings_markersAreStillShown() {
        Treatments.create(45, 5, minutesAgo(60));
        assertThat(kinds()).hasSize(2);
    }

    @Test
    public void aMarker_isAtItsTime_andLevelWithItsValue() {
        final PointF place = place(90, 100);
        assertThat(place.x).isWithin(1).of(500);
        assertThat(place.y).isWithin(1).of(300);
    }

    @Test
    public void oneLoggedJustNow_isNotCutOffAtTheEdge() {
        assertThat(place(0, 100).x).isEqualTo(PLOT.right - RADIUS);
        assertThat(place(180, 100).x).isEqualTo(PLOT.left + RADIUS);
    }

    @Test
    public void beyondWhatTheChartShows_itStaysAtTheEdge() {
        assertThat(place(90, -50).y).isEqualTo(PLOT.bottom - RADIUS);
        assertThat(place(90, 900).y).isEqualTo(PLOT.top + RADIUS);
    }

    private long minutesAgo(final int minutes) {
        return now - minutes * Constants.MINUTE_IN_MS;
    }

    /** On a chart from 0 at the bottom to 400 at the top. */
    private PointF place(final int minutesAgo, final double mgdl) {
        return TreatmentMarkers.place(PLOT, start, now, new Marker(minutesAgo(minutesAgo), Kind.INSULIN, mgdl), value -> (float) (400 - value), RADIUS);
    }

    private static void reading(final long when) {
        final BgReading reading = new BgReading();
        reading.timestamp = when;
        reading.calculated_value = reading.raw_data = 126;
        reading.uuid = "marker-" + when;
        reading.save();
    }

    private List<Kind> kinds() {
        final List<Kind> kinds = new ArrayList<>();
        for (final Marker marker : TreatmentMarkers.load(start, now)) kinds.add(marker.kind);
        return kinds;
    }
}

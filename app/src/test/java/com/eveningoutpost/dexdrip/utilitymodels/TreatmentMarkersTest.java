package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertThat;

import android.graphics.PointF;
import android.graphics.RectF;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.TreatmentMarkers.Kind;
import com.eveningoutpost.dexdrip.utilitymodels.TreatmentMarkers.Marker;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Which entries are marked on the small charts, and where the markers go. */
public class TreatmentMarkersTest extends RobolectricTestWithConfig {

    private static final float RADIUS = 10;
    private static final RectF PLOT = new RectF(0, 0, 1000, 400);
    private static final List<PointF> HIGH_UP = Arrays.asList(new PointF(0, 50), new PointF(1000, 50));

    private final long now = JoH.tsl();
    private final long start = now - 3 * Constants.HOUR_IN_MS;

    @Before
    @After
    public void clear() {
        Treatments.create(1, 0, now); // makes sure the table is complete
        new Delete().from(Treatments.class).execute();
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
    public void aMarker_sitsAtTheBottom_atItsTime() {
        final PointF place = place(HIGH_UP, marker(90)).get(0);
        assertThat(place.x).isWithin(1).of(500);
        assertThat(place.y).isWithin(RADIUS).of(PLOT.bottom - RADIUS);
    }

    @Test
    public void oneLoggedJustNow_isNotCutOffAtTheEdge() {
        assertThat(place(HIGH_UP, marker(0)).get(0).x).isEqualTo(PLOT.right - RADIUS);
        assertThat(place(HIGH_UP, marker(180)).get(0).x).isEqualTo(PLOT.left + RADIUS);
    }

    @Test
    public void markersAtTheSameTime_areStacked() {
        final List<PointF> places = place(HIGH_UP, marker(90), marker(90), marker(89));
        for (int i = 0; i < places.size(); i++) {
            for (int j = 0; j < i; j++) {
                final PointF a = places.get(i), b = places.get(j);
                assertThat(Math.hypot(a.x - b.x, a.y - b.y)).isAtLeast(2.0 * RADIUS);
            }
        }
        assertThat(places.get(1).x).isEqualTo(places.get(0).x);
    }

    @Test
    public void lowGlucose_isNotCovered() {
        final List<PointF> low = Arrays.asList(new PointF(0, 385), new PointF(1000, 385));
        assertThat(place(low, marker(90)).get(0).y).isAtMost(385 - RADIUS);
    }

    @Test
    public void withNoFreeSpace_aMarkerStaysAtTheBottom() {
        final List<PointF> falling = Arrays.asList(new PointF(500, 0), new PointF(500, 400));
        final PointF place = place(falling, marker(90)).get(0);
        assertThat(place.y).isWithin(RADIUS).of(PLOT.bottom - RADIUS);
        assertThat(place(falling, marker(60)).get(0).y).isWithin(RADIUS).of(PLOT.bottom - RADIUS);
    }

    @Test
    public void noReadings_stillShowsMarkers() {
        assertThat(place(Collections.emptyList(), marker(90))).hasSize(1);
    }

    private long minutesAgo(final int minutes) {
        return now - minutes * Constants.MINUTE_IN_MS;
    }

    private Marker marker(final int minutesAgo) {
        return new Marker(minutesAgo(minutesAgo), Kind.INSULIN);
    }

    private List<PointF> place(final List<PointF> glucose, final Marker... markers) {
        return TreatmentMarkers.place(PLOT, start, now, Arrays.asList(markers), glucose, RADIUS);
    }

    private List<Kind> kinds() {
        final List<Kind> kinds = new ArrayList<>();
        for (final Marker marker : TreatmentMarkers.load(start, now)) kinds.add(marker.kind);
        return kinds;
    }
}

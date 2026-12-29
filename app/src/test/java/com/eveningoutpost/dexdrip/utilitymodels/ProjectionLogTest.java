package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertThat;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.ProjectionRecord;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.List;

/** Which projections are kept for the report, and what is kept of them. */
public class ProjectionLogTest extends RobolectricTestWithConfig {

    private static final double NONE = GlucoseProjection.NONE;
    private static final long MINUTE = Constants.MINUTE_IN_MS, QUARTER = 15 * MINUTE;

    private final long start = JoH.tsl() / QUARTER * QUARTER - 10 * QUARTER;

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(xdrip.getAppContext());
        clear();
    }

    @After
    public void clear() {
        new Delete().from(ProjectionRecord.class).execute();
        new Delete().from(BgReading.class).execute();
        new Delete().from(Treatments.class).execute();
        ProjectionLog.reset();
    }

    @Test
    public void oneIsKept_everyQuarterOfAnHour() {
        for (int minute = 0; minute < 60; minute += 5) note(minute, NONE, 6, 6, 6);
        assertThat(kept()).hasSize(4);
        assertThat(kept().get(1).timestamp).isEqualTo(start + QUARTER);
        assertThat(kept().get(1).extra).isFalse();
    }

    @Test
    public void afterARestart_theSameQuarterIsNotKeptAgain() {
        note(0, NONE, 6, 6, 6);
        ProjectionLog.reset();
        note(5, NONE, 6, 6, 6);
        assertThat(kept()).hasSize(1);
    }

    @Test
    public void aLowThatIsNewlyPredicted_isKeptStraightAway_butOnlyOnce() {
        note(0, NONE, 6, 6, 6);
        note(5, NONE, 6, 5, 3);
        note(10, NONE, 6, 5, 3);
        assertThat(kept()).hasSize(2);
        final ProjectionRecord low = kept().get(1);
        assertThat(low.extra).isTrue();
        assertThat(low.projectedLow).isEqualTo(start + 5 * MINUTE + 45 * MINUTE);
        assertThat(low.trendLow).isEqualTo(ProjectionRecord.NO_LOW);
    }

    @Test
    public void aLowFromTheTrend_isKeptBesideTheProjection() {
        note(0, NONE, 6, 6, 6);
        note(5, start + 40 * MINUTE, 6, 6, 6);
        assertThat(kept()).hasSize(2);
        assertThat(kept().get(1).trendLow).isEqualTo(start + 40 * MINUTE);
        assertThat(kept().get(1).projectedLow).isEqualTo(ProjectionRecord.NO_LOW);
    }

    @Test
    public void whileTheTrendIsSwitchedOff_itsLowsAreNotKnown() {
        note(0, Double.NaN, 6, 6, 6);
        assertThat(kept().get(0).trendLow).isEqualTo(ProjectionRecord.NOT_KNOWN);
        assertThat(kept().get(0).projectedLow).isEqualTo(ProjectionRecord.NO_LOW);
    }

    @Test
    public void afterSomethingIsLogged_theNextOneIsKept() {
        note(0, NONE, 6, 6, 6);
        ProjectionLog.entryChanged();
        note(5, NONE, 6, 7, 8);
        note(10, NONE, 6, 7, 8);
        assertThat(kept()).hasSize(2);
        assertThat(kept().get(1).extra).isTrue();
    }

    @Test
    public void anOldReading_isNotAStartingPoint() {
        final GlucoseProjection line = new GlucoseProjection(start, 6);
        ProjectionLog.note(line, start - 9 * MINUTE, 4, NONE, 18);
        assertThat(kept()).isEmpty();
    }

    @Test
    public void theLineIsKeptInMgdl_untilItEnds() {
        note(0, NONE, 6, 7, 8); // a point every 30 minutes
        final ProjectionRecord record = kept().get(0);
        assertThat(record.glucose).isWithin(0.1).of(108);
        assertThat(record.lowMark).isWithin(0.1).of(72);
        assertThat(record.projected(15)).isWithin(0.1).of(117);
        assertThat(record.projected(60)).isWithin(0.1).of(144);
        assertThat(record.projected(75)).isNaN();
        assertThat(record.projected(0)).isNaN();
        assertThat(record.projected(105)).isNaN();
    }

    @Test
    public void aNewReading_keepsOne_withNoChartOpen() {
        Sensor.create(JoH.tsl() - Constants.DAY_IN_MS);
        final long now = JoH.tsl();
        for (int i = 0; i < 13; i++) {
            final BgReading reading = new BgReading();
            reading.timestamp = now - i * 5 * MINUTE - 1000;
            reading.calculated_value = reading.raw_data = 126;
            reading.uuid = "log-" + i;
            reading.sensor = Sensor.currentSensor();
            reading.save();
        }
        Treatments.create(0, 3, now - 20 * MINUTE);
        BgGraphBuilder.forgetLowOccursAt();
        ProjectionLog.update();
        assertThat(kept()).hasSize(1);
        final ProjectionRecord record = kept().get(0);
        assertThat(record.glucose).isWithin(1).of(126);
        assertThat(record.projected(60)).isLessThan(126);
        assertThat(record.carbRatio).isGreaterThan(0);
        assertThat(record.sensitivity).isGreaterThan(0);
    }

    @Test
    public void oldOnesAreCleared() {
        note(0, NONE, 6, 6, 6);
        final ProjectionRecord old = new ProjectionRecord();
        old.timestamp = JoH.tsl() - (ProjectionLog.KEPT_DAYS + 1) * Constants.DAY_IN_MS;
        old.save();
        ProjectionRecord.cleanup(ProjectionLog.KEPT_DAYS);
        assertThat(kept()).hasSize(1);
        assertThat(kept().get(0).timestamp).isEqualTo(start);
    }

    /** At this many minutes after the start, with a point every 30 minutes, in mmol/L. */
    private void note(final int minute, final double trendLow, final double... values) {
        final long now = start + minute * MINUTE;
        final GlucoseProjection line = new GlucoseProjection(now, values[0]);
        for (int i = 1; i < values.length; i++) line.add(now + i * 30 * MINUTE, values[i]);
        ProjectionLog.note(line, now - MINUTE, 4, trendLow, 18);
    }

    private static List<ProjectionRecord> kept() {
        return ProjectionRecord.since(0);
    }
}

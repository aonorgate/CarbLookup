package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertThat;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.List;

import lecho.lib.hellocharts.model.Line;
import lecho.lib.hellocharts.model.PointValue;

/** How tall the insulin and carb plots can be on the chart. */
public class PlotHeightTest extends RobolectricTestWithConfig {

    private static final int INSULIN = 2, CARBS = 6; // places in treatmentValuesLine()
    private static final float BOTTOM = (float) (40 * Constants.MGDL_TO_MMOLL);
    private static final float USUAL_TOP = (float) (250 * Constants.MGDL_TO_MMOLL);

    private final long now = JoH.tsl();

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(xdrip.getAppContext());
        clear();
        Pref.setString("units", "mmol");
        Pref.setString("highValue", "9.4");
        Pref.setString("lowValue", "3.9");
        Pref.setBoolean("predict_lows", true);
        Pref.setBoolean("simulations_enabled", true);
        Pref.setBoolean("auto_y_pan", true);
        Pref.setBoolean(ChartLayers.PREF_FIT_HEIGHT, true);
        Sensor.create(now - Constants.DAY_IN_MS);
    }

    @After
    public void clear() {
        new Delete().from(BgReading.class).execute();
        new Delete().from(Treatments.class).execute();
        Pref.removeItem(ChartLayers.PREF_FIT_HEIGHT);
        Pref.removeItem("units");
    }

    @Test
    public void bigMeal_reachesTheTopOfTheChart() {
        readings(7);
        Treatments.create(120, 0, now - 40 * Constants.MINUTE_IN_MS);

        assertThat(highest(plot(CARBS))).isWithin(0.05f).of(USUAL_TOP);
    }

    @Test
    public void highGlucose_givesTheBigMealMoreRoom() {
        readings(19);
        Treatments.create(120, 0, now - 40 * Constants.MINUTE_IN_MS);

        assertThat(highest(plot(CARBS))).isWithin(0.05f).of(19f);
    }

    @Test
    public void ordinaryDose_keepsItsScale_whateverTheGlucose() {
        Treatments.create(0, 5, now - 40 * Constants.MINUTE_IN_MS);
        readings(7);
        final float usual = highest(plot(INSULIN));
        assertThat(usual).isWithin(0.05f).of(BOTTOM + 5);

        readings(19);
        assertThat(highest(plot(INSULIN))).isWithin(0.01f).of(usual); // not lifted off the bottom
    }

    @Test
    public void pannedChart_stopsAtTheTopOfWhatIsShown() {
        Pref.setBoolean(ChartLayers.PREF_FIT_HEIGHT, false);
        readings(19);
        Treatments.create(120, 0, now - 40 * Constants.MINUTE_IN_MS);

        assertThat(highest(plot(CARBS))).isWithin(0.05f).of(19f);
    }

    private void readings(final double mmol) {
        new Delete().from(BgReading.class).execute();
        for (int i = 1; i < 13; i++) {
            final BgReading reading = new BgReading();
            reading.timestamp = now - i * 5 * Constants.MINUTE_IN_MS;
            reading.calculated_value = mmol * Constants.MMOLL_TO_MGDL;
            reading.raw_data = reading.calculated_value;
            reading.uuid = "plot-height-" + mmol + "-" + i;
            reading.sensor = Sensor.currentSensor();
            reading.save();
        }
    }

    private static List<PointValue> plot(final int which) {
        final BgGraphBuilder graph = new BgGraphBuilder(xdrip.getAppContext());
        graph.defaultLines(false);
        final Line line = graph.treatmentValuesLine()[which];
        return line.getValues();
    }

    private static float highest(final List<PointValue> points) {
        assertThat(points).isNotEmpty();
        float highest = 0;
        for (final PointValue point : points) highest = Math.max(highest, (float) point.getY());
        return highest;
    }
}

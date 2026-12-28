package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertThat;

import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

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

    private static final int MEALS = 1, INSULIN = 2, CARBS = 6, DOSES = 10; // places in treatmentValuesLine()
    private static final float BOTTOM = (float) (40 * Constants.MGDL_TO_MMOLL);
    private static final float USUAL_TOP = (float) (250 * Constants.MGDL_TO_MMOLL);

    private final long now = JoH.tsl();

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(xdrip.getAppContext());
        clear();
        set("units", "mmol");
        set("highValue", "9.4");
        set("lowValue", "3.9");
        set("predict_lows", true);
        set("simulations_enabled", true);
        set("auto_y_pan", true);
        set(ChartLayers.PREF_FIT_HEIGHT, true);
        Sensor.create(now - Constants.DAY_IN_MS);
    }

    @After
    public void clear() {
        new Delete().from(BgReading.class).execute();
        new Delete().from(Treatments.class).execute();
        set(ChartLayers.PREF_FIT_HEIGHT, null);
        set("units", null);
        set("highValue", null);
        set("lowValue", null);
        set("predict_lows", null);
        set("simulations_enabled", null);
        set("auto_y_pan", null);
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
        set(ChartLayers.PREF_FIT_HEIGHT, false);
        readings(19);
        Treatments.create(120, 0, now - 40 * Constants.MINUTE_IN_MS);

        assertThat(highest(plot(CARBS))).isWithin(0.05f).of(19f);
    }

    @Test
    public void doseAndCarbsTogether_getTheirOwnPoints() {
        readings(7);
        final long when = now - 40 * Constants.MINUTE_IN_MS;
        Treatments.create(45, 5, when);

        final Line[] lines = lines();
        final List<PointValue> carbs = lines[MEALS].getValues(), doses = lines[DOSES].getValues();
        assertThat(carbs).hasSize(1);
        assertThat(doses).hasSize(1);
        assertThat(String.valueOf(carbs.get(0).getLabelAsChars())).isEqualTo("45g");
        assertThat(String.valueOf(doses.get(0).getLabelAsChars())).isEqualTo("5u");

        // the dose is at the top of the insulin line, and the carbs are clear of it
        assertThat((float) doses.get(0).getY()).isWithin(0.01f).of(highest(lines[INSULIN].getValues()));
        assertThat(((PointValueExtended) doses.get(0)).real_timestamp).isEqualTo(when);
        assertThat(Math.abs(carbs.get(0).getY() - doses.get(0).getY())).isAtLeast(1.9);
    }

    @Test
    public void smallDose_sitsOnTheInsulinLine_notTheLowLine() {
        readings(7);
        Treatments.create(0, 1, now - 40 * Constants.MINUTE_IN_MS);

        final Line[] lines = lines();
        assertThat(lines[MEALS].getValues()).isEmpty();
        assertThat((float) lines[DOSES].getValues().get(0).getY()).isWithin(0.1f).of(BOTTOM + 1);
    }

    @Test
    public void dosesCloseTogether_shareALabel_apartFromCarbs() {
        readings(7);
        Treatments.create(0, 3, now - 40 * Constants.MINUTE_IN_MS);
        Treatments.create(20, 0, now - 38 * Constants.MINUTE_IN_MS);
        Treatments.create(0, 2, now - 36 * Constants.MINUTE_IN_MS);

        final Line[] lines = lines();
        assertThat(labels(lines[DOSES])).containsExactly("3u+2u", "");
        assertThat(labels(lines[MEALS])).containsExactly("20g");
    }

    @Test
    public void withoutTheInsulinLine_aDoseIsStillShown() {
        set("simulations_enabled", false);
        readings(7);
        Treatments.create(0, 5, now - 40 * Constants.MINUTE_IN_MS);

        final Line[] lines = lines();
        assertThat(lines[INSULIN].getValues()).isEmpty();
        assertThat((float) lines[DOSES].getValues().get(0).getY()).isWithin(0.05f).of(BOTTOM + 5);
    }

    // The chart reads some settings through Pref, which keeps the store of whichever test came first, and some directly
    private static void set(final String key, final Object value) {
        final SharedPreferences current = PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext());
        for (final SharedPreferences store : new SharedPreferences[]{current, Pref.getInstance()}) {
            final SharedPreferences.Editor editor = store.edit();
            if (value == null) editor.remove(key);
            else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else editor.putString(key, (String) value);
            editor.commit();
        }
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
        return lines()[which].getValues();
    }

    private static Line[] lines() {
        final BgGraphBuilder graph = new BgGraphBuilder(xdrip.getAppContext());
        graph.defaultLines(false);
        return graph.treatmentValuesLine();
    }

    private static List<String> labels(final Line line) {
        final List<String> labels = new java.util.ArrayList<>();
        for (final PointValue point : line.getValues()) labels.add(String.valueOf(point.getLabelAsChars()));
        return labels;
    }

    private static float highest(final List<PointValue> points) {
        assertThat(points).isNotEmpty();
        float highest = 0;
        for (final PointValue point : points) highest = Math.max(highest, (float) point.getY());
        return highest;
    }
}

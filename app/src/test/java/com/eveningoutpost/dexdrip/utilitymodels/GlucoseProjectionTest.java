package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertThat;

import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Profile;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Predicted lows and highs from insulin and carbs on board, and that the stock prediction is the default. */
public class GlucoseProjectionTest extends RobolectricTestWithConfig {

    private static final double NONE = GlucoseProjection.NONE;
    private static final long MINUTE = Constants.MINUTE_IN_MS;
    private static final String[] SETTINGS = {GlucoseProjection.PREF_ENABLED, "units", "highValue", "lowValue", "predict_lows",
            "simulations_enabled", "predict_use_momentum", "profile_insulin_sensitivity_default", "profile_carb_ratio_default"};

    private final long now = JoH.tsl();

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(xdrip.getAppContext());
        clear();
        set("units", "mmol");
        set("highValue", "10");
        set("lowValue", "4");
        set("predict_lows", true);
        set("simulations_enabled", true);
        set("predict_use_momentum", true);
        set("profile_insulin_sensitivity_default", "2");
        set("profile_carb_ratio_default", "10");
        Profile.reloadPreferences();
        Sensor.create(now - Constants.DAY_IN_MS);
    }

    @After
    public void clear() {
        new Delete().from(BgReading.class).execute();
        new Delete().from(Treatments.class).execute();
        for (final String key : SETTINGS) set(key, null);
        BgGraphBuilder.low_occurs_at = BgGraphBuilder.high_occurs_at = -1;
    }

    // ===== the line ==============================================================================

    @Test
    public void aFallingLine_isLowWhereItCrossesTheMark() {
        final GlucoseProjection line = line(6, 5, 3); // a point every 10 minutes
        assertThat(line.lowAt(4, NONE)).isWithin(1000).of(now + 15 * MINUTE);
        assertThat(line.highAt(10)).isEqualTo(NONE);
    }

    @Test
    public void aRisingLine_isHighWhereItCrossesTheMark() {
        assertThat(line(8, 9, 11).highAt(10)).isWithin(1000).of(now + 15 * MINUTE);
    }

    @Test
    public void lowAlready_isNotPredicted_untilItHasComeBackUp() {
        assertThat(line(3.5, 3.4, 3.2).lowAt(4, NONE)).isEqualTo(NONE);
        assertThat(line(3.5, 4.5, 3.5).lowAt(4, NONE)).isWithin(1000).of(now + 15 * MINUTE);
    }

    @Test
    public void tooFarAhead_isNotPredicted() {
        final GlucoseProjection line = line(6);
        line.add(now + 100 * MINUTE, 5);
        line.add(now + 105 * MINUTE, 3);
        assertThat(line.lowAt(4, NONE)).isEqualTo(NONE);
    }

    @Test
    public void theTrend_onlyCountsBeyondTheEndOfTheLine() {
        final double soon = now + 5 * MINUTE, later = now + 60 * MINUTE;
        assertThat(line(6, 6.5, 7).lowAt(4, soon)).isEqualTo(NONE);
        assertThat(line(6, 6.5, 7).lowAt(4, later)).isEqualTo(later);
        assertThat(line(6).lowAt(4, soon)).isEqualTo(soon); // nothing active, so no line at all
    }

    // ===== on the chart ==========================================================================

    @Test
    public void byDefault_insulinOnBoardIsIgnored() {
        readings(6, 0);
        Treatments.create(0, 6, now - 20 * MINUTE);
        predict();
        assertThat(BgGraphBuilder.low_occurs_at).isEqualTo(NONE);
        assertThat(BgGraphBuilder.high_occurs_at).isEqualTo(NONE);
    }

    @Test
    public void insulinOnBoard_predictsALow_whileGlucoseIsSteady() {
        set(GlucoseProjection.PREF_ENABLED, true);
        readings(6, 0);
        Treatments.create(0, 6, now - 20 * MINUTE);
        predict();
        assertThat(BgGraphBuilder.low_occurs_at).isGreaterThan((double) now);
        assertThat(BgGraphBuilder.low_occurs_at).isLessThan((double) now + 99 * MINUTE);
    }

    @Test
    public void carbsOnBoard_predictAHigh() {
        set(GlucoseProjection.PREF_ENABLED, true);
        readings(8, 0);
        Treatments.create(60, 0, now - 20 * MINUTE);
        predict();
        assertThat(BgGraphBuilder.high_occurs_at).isGreaterThan((double) now);
        assertThat(BgGraphBuilder.low_occurs_at).isEqualTo(NONE);
    }

    @Test
    public void carbsOnBoard_outweighAFallingTrend_onlyWhenChosen() {
        readings(5.5, -0.12);
        Treatments.create(60, 0, now - 20 * MINUTE);
        predict();
        assertThat(BgGraphBuilder.low_occurs_at).isGreaterThan((double) now);

        set(GlucoseProjection.PREF_ENABLED, true);
        predict();
        assertThat(BgGraphBuilder.low_occurs_at).isEqualTo(NONE);
    }

    @Test
    public void withNothingOnBoard_theTrendIsStillUsed() {
        readings(6, -0.2);
        predict();
        final double stock = BgGraphBuilder.low_occurs_at;
        assertThat(stock).isGreaterThan((double) now);

        set(GlucoseProjection.PREF_ENABLED, true);
        predict();
        assertThat(BgGraphBuilder.low_occurs_at).isWithin(5 * MINUTE).of(stock);
    }

    @Test
    public void aDoseSinceTheLastReading_isTakenIntoAccount() {
        set(GlucoseProjection.PREF_ENABLED, true);
        readings(6, 0);
        BgGraphBuilder.forgetLowOccursAt();
        assertThat(BgGraphBuilder.getCurrentLowOccursAt()).isEqualTo(NONE);
        Treatments.create(0, 6, now - MINUTE);
        BgGraphBuilder.forgetLowOccursAt();
        assertThat(BgGraphBuilder.getCurrentLowOccursAt()).isGreaterThan((double) now);
    }

    private GlucoseProjection line(final double... values) {
        final GlucoseProjection line = new GlucoseProjection(now, values[0]);
        for (int i = 1; i < values.length; i++) line.add(now + i * 10 * MINUTE, values[i]);
        return line;
    }

    private void predict() {
        new BgGraphBuilder(xdrip.getAppContext()).defaultLines(false);
    }

    /** @param change mmol/L between one reading and the next */
    private void readings(final double latest, final double change) {
        for (int i = 0; i < 13; i++) {
            final BgReading reading = new BgReading();
            reading.timestamp = now - i * 5 * MINUTE - 1000;
            reading.calculated_value = (latest - i * change) * Constants.MMOLL_TO_MGDL;
            reading.raw_data = reading.calculated_value;
            reading.uuid = "projection-" + i;
            reading.sensor = Sensor.currentSensor();
            reading.save();
        }
    }

    // some settings are read through Pref, which keeps the store of whichever test came first, and some directly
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
}

package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.JoH;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Locale;

/**
 * 90 day time in range and estimated A1c shown in the home screen header.
 */
public class HeaderStatsTest extends RobolectricTestWithConfig {

    private Locale savedLocale;

    @Before
    public void setUp() {
        savedLocale = Locale.getDefault();
        Locale.setDefault(Locale.UK);
        BgReading.deleteALL();
        HeaderStats.clearCache();
        Pref.setString("units", "mgdl");
        Pref.setString("lowValue", "70");
        Pref.setString("highValue", "180");
        Pref.setString(HeaderStats.PREF_A1C_UNIT, "auto");
    }

    @After
    public void tearDown() {
        Locale.setDefault(savedLocale);
        BgReading.deleteALL();
        HeaderStats.clearCache();
    }

    @Test
    public void a1c_matchesTheAdagFormula() {
        // average 154 mg/dL (8.6 mmol/L) is 7.0 % or 53 mmol/mol
        assertThat(HeaderStats.a1cPercent(154)).isWithin(0.01).of(7.0);
        assertThat((double) Math.round(HeaderStats.a1cMmolMol(154))).isEqualTo(53.0);
    }

    @Test
    public void text_formatsBothUnits() {
        final HeaderStats.Summary s = new HeaderStats.Summary(83, 154, 100, 12);
        assertThat(HeaderStats.inRangeText(s)).isEqualTo("83%");
        assertThat(HeaderStats.a1cText(s, true)).isEqualTo("53");
        assertThat(HeaderStats.a1cText(s, false)).isEqualTo("7.0%");
        assertThat(HeaderStats.label(s, "TIR")).isEqualTo("12d TIR");
        assertThat(HeaderStats.label(null, "TIR")).isEqualTo("TIR");
        assertThat(HeaderStats.inRangeText(null)).isEqualTo("–");
        assertThat(HeaderStats.a1cText(null, true)).isEqualTo("–");
    }

    @Test
    public void unit_percentUnlessMmolMolChosen() {
        assertThat(HeaderStats.useMmolMol()).isFalse();
        Pref.setString("units", "mmol");
        assertThat(HeaderStats.useMmolMol()).isFalse();
        Pref.setString(HeaderStats.PREF_A1C_UNIT, "mmolmol");
        assertThat(HeaderStats.useMmolMol()).isTrue();
    }

    @Test
    public void calculate_countsInRangeBetweenThresholds_over90Days() {
        final long now = JoH.tsl();
        seed(now - 10 * Constants.MINUTE_IN_MS, 100);   // in
        seed(now - 20 * Constants.MINUTE_IN_MS, 180);   // in (inclusive)
        seed(now - 30 * Constants.MINUTE_IN_MS, 250);   // high
        seed(now - 40 * Constants.MINUTE_IN_MS, 60);    // low
        seed(now - 91 * Constants.DAY_IN_MS, 300);      // outside 90 days

        final HeaderStats.Summary s = HeaderStats.calculate(now);

        assertThat(s).isNotNull();
        assertThat(s.readings).isEqualTo(4);
        assertThat(s.days).isEqualTo(1); // the 91 day old reading doesn't count
        assertThat(s.inRangePercent).isEqualTo(50);
        assertThat(s.averageMgdl).isWithin(0.01).of((100 + 180 + 250 + 60) / 4.0);
        assertThat(HeaderStats.fresh()).isSameInstanceAs(s);
    }

    @Test
    public void days_followTheHistoryHeld() {
        final long now = JoH.tsl();
        seed(now - 5 * Constants.MINUTE_IN_MS, 100);
        seed(now - 28 * Constants.HOUR_IN_MS, 100);
        assertThat(HeaderStats.calculate(now).days).isEqualTo(1);

        // one old reading after a long gap doesn't make it 60 days
        seed(now - 60 * Constants.DAY_IN_MS, 100);
        assertThat(HeaderStats.calculate(now).days).isEqualTo(3);

        for (int day = 0; day < 90; day++) {
            seed(now - day * Constants.DAY_IN_MS - 23 * Constants.HOUR_IN_MS, 100);
        }
        assertThat(HeaderStats.calculate(now).days).isEqualTo(90);
    }

    @Test
    public void calculate_noReadings_isNull() {
        assertThat(HeaderStats.calculate(JoH.tsl())).isNull();
    }

    private static void seed(final long timestamp, final double mgdl) {
        final BgReading bg = new BgReading();
        bg.timestamp = timestamp;
        bg.calculated_value = mgdl;
        bg.raw_data = mgdl;
        bg.save();
    }
}

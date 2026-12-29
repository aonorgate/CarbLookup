package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import android.content.Context;
import android.view.View;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.ProjectionRecord;
import com.eveningoutpost.dexdrip.stats.BgReadingStats;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

/** The sums in the projection report. Times are minutes after noon on a made-up day. */
@Config(shadows = MonthlySummaryMakerTest.NoPdf.class)
public class ProjectionReportTest extends RobolectricTestWithConfig {

    private static final long MINUTE = 60_000L, NOON = 1_800_014_400_000L; // 15 January 2027, UTC
    private static final double PER_MMOL = 18;

    private final List<ProjectionRecord> records = new ArrayList<>();
    private final ClinicReport.Data data = new ClinicReport.Data();

    @Before
    public void start() {
        MealHistoryFixture.reset();
        data.zone = TimeZone.getTimeZone("UTC");
        data.mgdlPerMmol = PER_MMOL;
        data.limits = ProjectionReportActivity.limits(4);
        clear();
    }

    @After
    public void clear() {
        new Delete().from(ProjectionRecord.class).execute();
        MealHistoryFixture.restore();
    }

    // ===== how close =============================================================================

    @Test
    public void aLineThatRanTooLow_isShownAsThat() {
        glucose(0, 400, 8);
        for (int at = 0; at < 300; at += 15) kept(at, 8, 7, 6, 5);
        final ProjectionReport report = report(400);
        assertThat(report.ahead[0].typical).isWithin(0.01).of(1);
        assertThat(report.ahead[1].typical).isWithin(0.01).of(2);
        assertThat(report.ahead[1].tooHigh).isWithin(0.01).of(-2);
        assertThat(report.ahead[2].nineInTen).isWithin(0.01).of(3);
        assertThat(report.ahead[1].ifLevel).isWithin(0.01).of(0);
        assertThat(report.ahead[1].count).isEqualTo(20);
    }

    @Test
    public void whereSomethingWasLoggedLater_itIsLeftOut() {
        glucose(0, 400, 8);
        kept(0, 8, 8, 8, 8);
        kept(60, 8, 8, 8, 8);
        data.carbs.add(new ClinicReport.Carbs(at(45), 30, -1));
        final ProjectionReport report = report(400);
        assertThat(report.ahead[0].count).isEqualTo(2); // 30 minutes ahead was before the food
        assertThat(report.ahead[1].count).isEqualTo(1);
        assertThat(report.leftOut).isEqualTo(1);
    }

    @Test
    public void theEntryThatALineBeganWith_isNotALaterOne() {
        glucose(0, 400, 8);
        kept(30, 8, 8, 8, 8);
        data.rapid.add(new ClinicReport.Dose(at(30), 4, null));
        assertThat(report(400).ahead[1].count).isEqualTo(1);
    }

    @Test
    public void gapsInReadings_andLinesThatEnded_areNotGuessed() {
        glucose(0, 50, 8);
        glucose(80, 200, 8);
        kept(0, 8, 8, 8, 8); // 60 falls in the gap
        kept(90, 8, 8, Double.NaN, Double.NaN);
        final ProjectionReport report = report(400);
        assertThat(report.ahead[0].count).isEqualTo(2);
        assertThat(report.ahead[1].count).isEqualTo(0);
        assertThat(report.ahead[2].count).isEqualTo(1);
    }

    @Test
    public void extraOnes_onlyCountForLows() {
        glucose(0, 400, 8);
        kept(0, 8, 8, 8, 8);
        kept(5, 8, 8, 8, 8).extra = true;
        final ProjectionReport report = report(400);
        assertThat(report.kept).isEqualTo(1);
        assertThat(report.ahead[1].count).isEqualTo(1);
    }

    @Test
    public void foodCorrectionsAndNights_areLookedAtApart() {
        glucose(0, 1500, 8);
        data.carbs.add(new ClinicReport.Carbs(at(0), 40, -1));
        data.rapid.add(new ClinicReport.Dose(at(0), 4, null));
        data.rapid.add(new ClinicReport.Dose(at(400), 2, null));
        kept(30, 8, 9, 10, 9); // food, with its dose
        kept(420, 8, 7, 5, 4); // a correction
        kept(780, 8, 8, 8.5, 8); // 01:00
        final ProjectionReport report = report(1500);
        assertThat(report.afterFood.count).isEqualTo(1);
        assertThat(report.afterFood.tooHigh).isWithin(0.01).of(2);
        assertThat(report.afterCorrection.count).isEqualTo(1);
        assertThat(report.afterCorrection.tooHigh).isWithin(0.01).of(-3);
        assertThat(report.overnight.count).isEqualTo(1);
        assertThat(report.overnight.tooHigh).isWithin(0.01).of(0.5);
    }

    @Test
    public void aLineBelowWhatSensorsRead_countsAsTheLowestTheyDo() {
        glucose(0, 400, 5);
        kept(0, 5, 2.5, -4, -9);
        assertThat(report(400).ahead[1].typical).isWithin(0.01).of(2.8);
    }

    // ===== lows ==================================================================================

    @Test
    public void aLowThatWasPredicted_countsFromTheFirstWarning() {
        glucose(0, 90, 6);
        glucose(95, 130, 3.5);
        glucose(135, 400, 6);
        for (int at = 0; at <= 90; at += 15) kept(at, 6, 6, 6, 6).projectedLow = at < 45 ? 0 : at(100);
        final ProjectionReport report = report(400);
        assertThat(report.lows).isEqualTo(1);
        assertThat(report.projection.predicted).isEqualTo(1);
        assertThat(report.projection.minutesBefore).isWithin(0.01).of(50);
        assertThat(report.projection.neverCame).isEqualTo(0);
        assertThat(report.trend.known).isTrue();
        assertThat(report.trend.predicted).isEqualTo(0);
        assertThat(report.trend.missed).isEqualTo(1);
    }

    @Test
    public void aWarningWithoutALow_neverCame_unlessFoodWasLogged() {
        glucose(0, 800, 6);
        kept(0, 6, 5, 4, 3).trendLow = at(60);
        kept(15, 6, 5, 4, 3).trendLow = at(70); // still the same warning
        kept(300, 6, 5, 4, 3).trendLow = at(360);
        data.carbs.add(new ClinicReport.Carbs(at(320), 15, -1));
        final ProjectionReport report = report(800);
        assertThat(report.trend.neverCame).isEqualTo(1);
        assertThat(report.trend.eaten).isEqualTo(1);
        assertThat(report.lows).isEqualTo(0);
        assertThat(report.projection.neverCame).isEqualTo(0);
    }

    @Test
    public void aWarningThatCouldStillComeTrue_isNotCountedYet() {
        glucose(0, 100, 6);
        kept(75, 6, 5, 4, 3).projectedLow = at(130);
        assertThat(report(100).projection.neverCame).isEqualTo(0);
    }

    @Test
    public void lowAlready_isNotAWarning() {
        glucose(0, 30, 3.5);
        glucose(35, 400, 6);
        kept(15, 3.5, 3, 3, 3).trendLow = at(16);
        final ProjectionReport report = report(400);
        assertThat(report.trend.neverCame).isEqualTo(0);
        assertThat(report.trend.predicted).isEqualTo(0);
    }

    @Test
    public void lowsWithNothingKeptBeforeThem_areNotHeldAgainstEither() {
        glucose(0, 90, 6);
        glucose(95, 130, 3.5);
        glucose(135, 400, 6);
        kept(200, 6, 6, 6, 6);
        assertThat(report(400).lows).isEqualTo(0);
    }

    @Test
    public void aTrendThatWasSwitchedOff_isNotCompared() {
        glucose(0, 400, 6);
        kept(0, 6, 6, 6, 6).trendLow = ProjectionRecord.NOT_KNOWN;
        final ProjectionReport report = report(400);
        assertThat(report.trend.known).isFalse();
        assertThat(report.projection.known).isTrue();
    }

    // ===== examples and settings =================================================================

    @Test
    public void examplesAreTheBiggestMisses_wellApart() {
        glucose(0, 1300, 8);
        kept(0, 8, 8, 5, 5);
        kept(15, 8, 8, 4.5, 5);
        kept(300, 8, 8, 6, 6);
        kept(600, 8, 8, 7, 7);
        kept(900, 8, 8, 8, 8);
        final List<ProjectionRecord> examples = report(1300).examples;
        assertThat(examples).containsExactly(records.get(1), records.get(2), records.get(3)).inOrder();
    }

    @Test
    public void settingsAreCompared_onlyWhenTheyChanged() {
        glucose(0, 1300, 8);
        for (int i = 0; i < 25; i++) kept(i * 15, 8, 7, 6, 5).sensitivity = 3 * PER_MMOL;
        assertThat(report(1300).settings).isEmpty();
        for (int i = 25; i < 50; i++) kept(i * 15, 8, 7.5, 7, 6).sensitivity = 2 * PER_MMOL;
        final List<ProjectionReport.Settings> settings = report(1300).settings;
        assertThat(settings).hasSize(2);
        assertThat(settings.get(0).sensitivity).isWithin(0.01).of(3);
        assertThat(settings.get(0).misses.typical).isWithin(0.01).of(2);
        assertThat(settings.get(1).sensitivity).isWithin(0.01).of(2);
        assertThat(settings.get(1).misses.typical).isWithin(0.01).of(1);
        assertThat(settings.get(1).from).isEqualTo(at(25 * 15));
    }

    // ===== the page ==============================================================================

    @Test
    public void withNothingKept_thePageSaysSo() throws IOException {
        final Context context = RuntimeEnvironment.getApplication();
        assertThat(ProjectionReportActivity.make(context, 7, at(0))).isNull();
        final ProjectionReportActivity page = Robolectric.buildActivity(ProjectionReportActivity.class).setup().get();
        assertThat(page.findViewById(R.id.projectionActions).getVisibility()).isEqualTo(View.GONE);
    }

    @Test
    public void theReportIsMade_andOnlyTheNewestIsKept() throws IOException {
        for (int minute = -1440; minute <= 1300; minute += 5) {
            final BgReading reading = new BgReading();
            reading.timestamp = at(minute);
            reading.calculated_value = minute % 700 < 100 && minute > 0 ? 60 : 126;
            reading.save();
        }
        for (int i = 0; i < 80; i++) {
            final ProjectionRecord record = kept(i * 15, 7, 6, 5, 4);
            record.sensitivity = i < 40 ? 54 : 36;
            record.trendLow = i % 9 == 0 ? record.timestamp + 40 * MINUTE : 0;
            record.save();
        }
        final Context context = RuntimeEnvironment.getApplication();
        final File file = ProjectionReportActivity.make(context, 7, at(1300));
        assertThat(file.getName()).startsWith("Projection report 2027-01-1");
        final File again = ProjectionReportActivity.make(context, 7, at(1300 + 1440));
        assertThat(file.exists()).isFalse(); // only the newest is kept
        assertThat(again.exists()).isTrue();
        assertThat(again.delete()).isTrue();
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // measures text as a phone does
    public void theFullestPage_fits() throws IOException {
        glucose(0, 90, 6);
        glucose(95, 130, 3.5);
        glucose(135, 2600, 8);
        for (int i = 0; i < 160; i++) kept(i * 15, 8, 7, 5, 4).sensitivity = (2 + i / 40) * PER_MMOL; // four different ones
        final ProjectionReport report = report(2600);
        assertThat(report.settings).hasSize(4);
        assertThat(report.lows).isEqualTo(1);
        assertThat(report.examples).hasSize(ProjectionReport.EXAMPLES);
        final ProjectionReportPdf page = new ProjectionReportPdf(RuntimeEnvironment.getApplication(), report, data.limits, false, data.zone);
        page.write(new ByteArrayOutputStream());
        assertWithMessage("ends at " + page.bottom).that(page.fits()).isTrue();
    }

    // ===== making it up ==========================================================================

    private static long at(final int minute) {
        return NOON + minute * MINUTE;
    }

    private void glucose(final int from, final int to, final double mmol) {
        for (int minute = from; minute <= to; minute += 5) {
            final BgReadingStats reading = new BgReadingStats();
            reading.timestamp = at(minute);
            reading.calculated_value = mmol * PER_MMOL;
            data.readings.add(reading);
        }
    }

    /** With the values 30, 60 and 90 minutes ahead, in mmol/L, and no low predicted. */
    private ProjectionRecord kept(final int minute, final double now, final double half, final double hour, final double hourAndHalf) {
        final ProjectionRecord record = new ProjectionRecord();
        record.timestamp = at(minute);
        record.glucose = now * PER_MMOL;
        final double[] points = {now, half, half, hour, hour, hourAndHalf};
        for (int i = 0; i < points.length; i++) points[i] *= PER_MMOL;
        record.setLine(points);
        record.lowMark = 4 * PER_MMOL;
        record.sensitivity = 2 * PER_MMOL;
        record.carbRatio = 10;
        records.add(record);
        return record;
    }

    private ProjectionReport report(final int until) {
        data.now = at(until);
        return ProjectionReport.from(records, ClinicReport.from(data.over(3, data.now, false, data.limits)), data);
    }
}

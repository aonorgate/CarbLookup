package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.pdf.PdfDocument;
import android.view.View;
import android.view.ViewGroup;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.PersistentStore;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowAlarmManager;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;
import java.io.OutputStream;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Config(shadows = MonthlySummaryMakerTest.NoPdf.class)
public class MonthlySummaryMakerTest extends RobolectricTestWithConfig {

    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11), DECEMBER = YearMonth.of(2026, 12);

    private Context context;

    /** Android's PDF writer is missing here: the pages are looked at on an emulator. */
    @Implements(PdfDocument.class)
    public static class NoPdf {
        /** Kept, as the document lets go of them itself. */
        private static final List<Canvas> PAGES = new ArrayList<>();

        @Implementation
        protected static long nativeCreateDocument() {
            return 1;
        }

        @Implementation
        protected static long nativeStartPage(final long document, final int width, final int height, final int left, final int top, final int right, final int bottom) {
            PAGES.add(new Canvas(Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)));
            return ReflectionHelpers.<Long>callInstanceMethod(PAGES.get(PAGES.size() - 1), "getNativeCanvasWrapper");
        }

        @Implementation
        protected static void nativeFinishPage(final long document) {
        }

        @Implementation
        protected static void nativeWriteTo(final long document, final OutputStream out, final byte[] chunk) {
        }

        @Implementation
        protected static void nativeClose(final long document) {
        }
    }

    @Before
    public void clear() {
        MealHistoryFixture.reset();
        context = RuntimeEnvironment.getApplication();
        ClinicDetails.clear(context);
        for (final File file : MonthlySummaryMaker.all(context)) file.delete();
        Pref.setBoolean(MonthlySummaryMaker.PREF_ENABLED, true);
        PersistentStore.setString(MonthlySummaryMaker.STORE_LAST, NOVEMBER.toString());
        notifications().cancelAll();
        shadowOf(alarms()).getScheduledAlarms().clear();
    }

    @After
    public void restoreSettings() {
        MealHistoryFixture.restore();
    }

    private NotificationManager notifications() {
        return (NotificationManager) xdrip.getAppContext().getSystemService(Context.NOTIFICATION_SERVICE);
    }

    private AlarmManager alarms() {
        return (AlarmManager) xdrip.getAppContext().getSystemService(Context.ALARM_SERVICE);
    }

    private Notification shown() {
        return shadowOf(notifications()).getNotification(Constants.MONTHLY_SUMMARY_NOTIFICATION_ID);
    }

    private long nextCheck() {
        for (final ShadowAlarmManager.ScheduledAlarm alarm : shadowOf(alarms()).getScheduledAlarms()) {
            if (MonthlySummaryReceiver.ACTION_CHECK.equals(shadowOf(alarm.operation).getSavedIntent().getAction())) return alarm.triggerAtTime;
        }
        return 0;
    }

    private static long at(final int year, final int month, final int day, final int hour) {
        return LocalDateTime.of(year, month, day, hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private static void reading(final long time, final double mgdl) {
        final BgReading reading = new BgReading();
        reading.timestamp = time;
        reading.calculated_value = mgdl;
        reading.save();
    }

    private static void readings() {
        for (int day = 1; day <= 20; day++) for (int hour = 0; hour < 24; hour++) reading(at(2026, 12, day, hour), 126);
    }

    @Test
    public void madeOnTheFirst_andAnnouncedOnce() {
        readings();
        MonthlySummaryMaker.check(context, at(2027, 1, 1, 8));
        assertThat(shown()).isNull(); // not yet nine
        assertThat(nextCheck()).isEqualTo(at(2027, 1, 1, 9));

        MonthlySummaryMaker.check(context, at(2027, 1, 1, 9));
        assertThat(MonthlySummaryMaker.all(context).get(0).getName()).isEqualTo("Monthly summary 2026-12.pdf");
        assertThat(shown().extras.getString(Notification.EXTRA_TITLE)).isEqualTo("Your December summary is ready");
        assertThat(shown().actions).hasLength(2);
        for (final String text : new String[]{Notification.EXTRA_TITLE, Notification.EXTRA_TEXT}) {
            assertThat(shown().extras.getString(text)).doesNotContainMatch("[0-9]"); // no figures on the lock screen
        }

        notifications().cancelAll();
        shadowOf(alarms()).getScheduledAlarms().clear();
        MonthlySummaryMaker.check(context, at(2027, 1, 1, 10));
        assertThat(shown()).isNull();
        assertThat(nextCheck()).isEqualTo(at(2027, 2, 1, 9));
    }

    @Test
    public void phoneOffOnTheFirst_isMadeLater() {
        readings();
        MonthlySummaryMaker.check(context, at(2027, 1, 9, 15));
        assertThat(shown()).isNotNull();
    }

    @Test
    public void newInstall_doesNotAnnounceAnOldMonth() {
        readings();
        PersistentStore.setString(MonthlySummaryMaker.STORE_LAST, "");
        MonthlySummaryMaker.check(context, at(2027, 1, 9, 15));
        assertThat(shown()).isNull();
        assertThat(PersistentStore.getString(MonthlySummaryMaker.STORE_LAST)).isEqualTo(DECEMBER.toString());
    }

    @Test
    public void clockThatWasWrong_doesNotStopLaterMonths() {
        readings();
        PersistentStore.setString(MonthlySummaryMaker.STORE_LAST, "2031-05");
        MonthlySummaryMaker.check(context, at(2026, 12, 20, 12));
        assertThat(shown()).isNull();
        MonthlySummaryMaker.check(context, at(2027, 1, 1, 9));
        assertThat(shown()).isNotNull();
    }

    @Test
    public void switchedOff_makesNothing() {
        readings();
        MonthlySummaryMaker.resume();
        assertThat(nextCheck()).isGreaterThan(0L);
        MonthlySummaryMaker.setEnabled(false);
        assertThat(nextCheck()).isEqualTo(0);
        MonthlySummaryMaker.check(context, at(2027, 1, 1, 9));
        assertThat(shown()).isNull();
        assertThat(MonthlySummaryMaker.all(context)).isEmpty();
    }

    @Test
    public void monthWithoutReadings_isPassedOver() {
        MonthlySummaryMaker.check(context, at(2027, 1, 1, 9));
        assertThat(shown()).isNull();
        assertThat(nextCheck()).isEqualTo(at(2027, 2, 1, 9));
    }

    @Test
    public void wholeMonth_replacesTheOneSoFar() throws Exception {
        readings();
        final File soFar = MonthlySummaryMaker.make(context, DECEMBER, at(2026, 12, 15, 12));
        assertThat(MonthlySummaryMaker.title(context, soFar)).isEqualTo("December 2026 so far");
        final File whole = MonthlySummaryMaker.make(context, DECEMBER, at(2027, 1, 2, 12));
        assertThat(MonthlySummaryMaker.all(context)).containsExactly(whole);
        assertThat(MonthlySummaryMaker.title(context, whole)).isEqualTo("December 2026");
    }

    @Test
    public void autumnMonthWithTheExtraHour_isTheRightLength() {
        final long start = ClinicReportLoader.start(YearMonth.of(2026, 10)), end = ClinicReportLoader.start(NOVEMBER) - 1;
        reading(start + 1000, 126);
        reading(end - 1000, 126);
        final MonthlySummary summary = summary(YearMonth.of(2026, 10), end);
        assertThat(summary.month.all.readings).isEqualTo(2);
        assertThat(summary.month.days).isEqualTo(31);
        assertThat(summary.before).isNull();
    }

    private MonthlySummary summary(final YearMonth month, final long end) {
        final ClinicDetails details = new ClinicDetails();
        return MonthlySummary.from(ClinicReportLoader.load(context, details, end), ClinicReportLoader.start(month), details.agreedRatios,
                ClinicReportLoader.months(details.limits(), month, 12, end));
    }

    @Test
    public void monthBefore_andMonthlyFigures_areKeptApart() {
        readings();
        for (int hour = 0; hour < 24; hour++) reading(at(2026, 11, 30, hour), 216);
        reading(at(2026, 9, 5, 12), 180);
        final MonthlySummary summary = summary(DECEMBER, at(2027, 1, 1, 0) - 1);
        assertThat(summary.month.all.average).isWithin(0.01).of(126 / Constants.MMOLL_TO_MGDL);
        assertThat(summary.before.all.average).isWithin(0.01).of(216 / Constants.MMOLL_TO_MGDL);
        assertThat(summary.months).hasSize(3); // none in October
        assertThat(summary.months.get(0).inRange).isWithin(0.01).of(100);
        assertThat(summary.months.get(1).inRange).isWithin(0.01).of(0);
    }

    @Test
    public void events_splitTheMonth() {
        readings();
        HealthEvent.exercise(HealthEvent.Effort.HARD, 60, at(2026, 12, 10, 12)).save();
        final MonthlySummary summary = summary(DECEMBER, at(2027, 1, 1, 0) - 1);
        assertThat(summary.events).hasSize(2);
        assertThat(summary.events.get(0).readings).isEqualTo(25);
        assertThat(summary.events.get(1).type).isNull();
        assertThat(summary.events.get(1).readings).isEqualTo(20 * 24 - 25);
    }

    @Test
    public void page_listsThem_andDeletesOne() throws Exception {
        readings();
        MonthlySummaryMaker.make(context, DECEMBER, at(2027, 1, 2, 12));
        final MonthlySummariesActivity page = Robolectric.buildActivity(MonthlySummariesActivity.class).setup().get();
        final ViewGroup list = page.findViewById(R.id.monthlyList);
        assertThat(list.getChildCount()).isEqualTo(1);
        assertThat(page.findViewById(R.id.monthlyNone).getVisibility()).isEqualTo(View.GONE);
        list.findViewById(R.id.monthlyDelete).performClick();
        assertThat(MonthlySummaryMaker.all(context)).hasSize(1); // it asks first
    }

    @Test
    public void onlyOurOwnFiles_canBeNamed() {
        assertThat(MonthlySummaryMaker.find(context, "../shared_prefs/clinic_report_details.xml")).isNull();
        assertThat(MonthlySummaryMaker.find(context, null)).isNull();
    }
}

package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Spanned;
import android.text.format.DateFormat;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextClock;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.WidgetUpdateService;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Reminder;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.utilitymodels.ColorCache;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.GlucoseAverages;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.xdrip;

import com.activeandroid.query.Delete;

import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.shadows.ShadowApplication;

import java.util.ArrayList;
import java.util.List;

public class GlucoseWidgetTest extends RobolectricTestWithConfig {

    private static final long MINUTE = Constants.MINUTE_IN_MS;
    private static final GlucoseWidgetSize DEFAULT = new GlucoseWidgetSize(0, 0);

    private final Context context = xdrip.getAppContext();
    private final long now = JoH.tsl();

    @Before
    public void clear() {
        Reminder.create("x", Constants.HOUR_IN_MS); // makes sure the table is complete
        new Delete().from(Reminder.class).execute();
        new Delete().from(BgReading.class).execute();
        Pref.setString("units", "mgdl");
        Pref.setInt(GlucoseWidget.PREF_TRANSPARENCY, 0);
        Pref.setBoolean(Reminder.REMINDERS_ALL_DISABLED, false);
        if (Sensor.currentSensor() == null) Sensor.create(now - Constants.DAY_IN_MS);
    }

    // ===== refreshing ============================================================================

    @Test
    public void refreshService_isStartedAgainAfterItStopped() {
        final ShadowApplication application = Shadows.shadowOf(RuntimeEnvironment.getApplication());
        final ServiceController<WidgetUpdateService> service = Robolectric.buildService(WidgetUpdateService.class);
        service.create().destroy(); // not running
        while (application.getNextStartedService() != null) ;
        WidgetUpdateService.keepRunning();
        assertThat(application.getNextStartedService()).isNull(); // no widget, nothing to refresh

        Shadows.shadowOf(AppWidgetManager.getInstance(context)).createWidget(GlucoseWidget.class, R.layout.glucose_widget);
        while (application.getNextStartedService() != null) ;
        WidgetUpdateService.keepRunning();
        assertThat(application.getNextStartedService().getComponent().getClassName()).isEqualTo(WidgetUpdateService.class.getName());

        final ServiceController<WidgetUpdateService> second = Robolectric.buildService(WidgetUpdateService.class).create();
        WidgetUpdateService.keepRunning();
        assertThat(application.getNextStartedService()).isNull(); // running already
        second.destroy();
    }

    // ===== readings ==============================================================================

    @Test
    public void currentReading_isShownWithItsAge() {
        reading(now - 7 * MINUTE, 110);
        reading(now - 2 * MINUTE, 120);
        final View widget = widget(DEFAULT);
        assertThat(text(widget, R.id.glucoseWidgetValue)).isEqualTo("120");
        assertThat(text(widget, R.id.glucoseWidgetAge)).isEqualTo("2 min ago");
        assertThat(struckThrough(widget)).isFalse();
    }

    @Test
    public void lowReading_isBoldAndInTheLowColour() {
        reading(now - 7 * MINUTE, 70);
        reading(now - 2 * MINUTE, 60);
        final TextView value = widget(DEFAULT).findViewById(R.id.glucoseWidgetValue);
        assertThat(value.getTypeface().getStyle()).isEqualTo(android.graphics.Typeface.BOLD);
        assertThat(spans(widget(DEFAULT), StyleSpan.class)).isEqualTo(1);
        assertThat(value.getCurrentTextColor()).isEqualTo(ColorCache.getCol(ColorCache.X.color_low_bg_values));
    }

    @Test
    public void oldReading_isObviouslyOld() {
        reading(now - 45 * MINUTE, 110);
        reading(now - 40 * MINUTE, 120);
        final View widget = widget(DEFAULT);
        assertThat(struckThrough(widget)).isTrue();
        assertThat(text(widget, R.id.glucoseWidgetArrow)).isEqualTo("--");
        assertThat(text(widget, R.id.glucoseWidgetChange)).isEmpty();
        assertThat(((TextView) widget.findViewById(R.id.glucoseWidgetValue)).getCurrentTextColor())
                .isEqualTo(context.getColor(R.color.look_disabled_text));
        assertThat(((TextView) widget.findViewById(R.id.glucoseWidgetAge)).getCurrentTextColor())
                .isEqualTo(context.getColor(R.color.look_carbs));
    }

    @Test
    public void noReading_saysSo_andTheButtonsStillOpenTheirWindows() {
        final View widget = widget(DEFAULT);
        assertThat(text(widget, R.id.glucoseWidgetAge)).isEqualTo("No reading");
        assertThat(opened(widget, R.id.glucoseWidgetDose)).isEqualTo(DoseLogActivity.class.getName());
        assertThat(opened(widget, R.id.glucoseWidgetSnack)).isEqualTo(SnackLogActivity.class.getName());
        assertThat(opened(widget, R.id.glucoseWidgetMeal)).isEqualTo(CarbLookupActivity.class.getName());
        assertThat(opened(widget, R.id.glucoseWidget)).isEqualTo("com.eveningoutpost.dexdrip.Home");
    }

    // ===== clock and reminder ====================================================================

    @Test
    public void clock_isAlways24Hour() {
        final TextClock clock = widget(DEFAULT).findViewById(R.id.glucoseWidgetClock);
        assertThat(clock.getFormat12Hour().toString()).isEqualTo("HH:mm");
        assertThat(clock.getFormat24Hour().toString()).isEqualTo("HH:mm");
    }

    @Test
    public void reminder_showsTheSoonest_countingSnoozes() {
        reminder("Later", now + 3 * Constants.HOUR_IN_MS, 0);
        reminder("Snoozed", now - MINUTE, now + 80 * MINUTE);
        assertThat(NextReminder.text(context, now)).isEqualTo("Snoozed in 1 h 20 min (" + DateFormat.format("HH:mm", now + 80 * MINUTE) + ")");
    }

    @Test
    public void reminder_withADose_saysHowMuch() {
        reminder("Semglee", now - MINUTE, 0);
        final Reminder reminder = Reminder.getNextUpcoming();
        reminder.dose_units = 12;
        reminder.dose_insulin = "Semglee";
        reminder.save();
        assertThat(NextReminder.text(context, now)).isEqualTo("Semglee 12 U due now");
    }

    @Test
    public void reminder_dueNow_andNoneWhenAllAreOff() {
        reminder("Semglee", now - MINUTE, 0);
        assertThat(NextReminder.text(context, now)).isEqualTo("Semglee due now");
        Pref.setBoolean(Reminder.REMINDERS_ALL_DISABLED, true);
        assertThat(NextReminder.text(context, now)).isNull();
    }

    @Test
    public void reminder_atMidnight_isZeroHours() {
        final java.util.Calendar midnight = java.util.Calendar.getInstance();
        midnight.set(java.util.Calendar.HOUR_OF_DAY, 0);
        midnight.set(java.util.Calendar.MINUTE, 5);
        midnight.add(java.util.Calendar.DATE, 1);
        reminder("Late", midnight.getTimeInMillis(), 0);
        assertThat(NextReminder.text(context, now)).endsWith("(00:05)");
    }

    @Test
    public void timeLeft_isShort() {
        assertThat(NextReminder.timeLeft(context, 30_000)).isEqualTo("1 min");
        assertThat(NextReminder.timeLeft(context, 60 * MINUTE)).isEqualTo("1 h 0 min");
        assertThat(NextReminder.timeLeft(context, 50 * Constants.HOUR_IN_MS)).isEqualTo("2 d 2 h");
    }

    // ===== size ==================================================================================

    @Test
    public void smallest_keepsReadingAndButtons_dropsTheRest() {
        final GlucoseWidgetSize size = new GlucoseWidgetSize(208, 110);
        assertThat(size.hasReminder()).isFalse();
        assertThat(size.hasAverages()).isFalse();
        assertThat(size.chartHeight(false)).isEqualTo(0);
    }

    @Test
    public void tallest_hasEverything_andTheChartTakesTheSpareRoom() {
        final GlucoseWidgetSize size = new GlucoseWidgetSize(360, 400);
        assertThat(size.hasAverages()).isTrue();
        assertThat(size.chartHeight(true)).isEqualTo(400 - 16 - 112 - 48 - 20 - 54); // the averages are beside the reading
        assertThat(new GlucoseWidgetSize(360, 350).chartHeight(true)).isEqualTo(350 - 16 - 48 - 20 - 22 - 54);
    }

    @Test
    public void largeClock_replacesTheSmallOne_fromFourRows() {
        final View three = widget(new GlucoseWidgetSize(430, 353));
        assertThat(three.findViewById(R.id.glucoseWidgetLargeClockArea).getVisibility()).isEqualTo(View.GONE);
        assertThat(three.findViewById(R.id.glucoseWidgetClockArea).getVisibility()).isEqualTo(View.VISIBLE);
        final View four = widget(new GlucoseWidgetSize(430, 440));
        assertThat(four.findViewById(R.id.glucoseWidgetLargeClockArea).getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(four.findViewById(R.id.glucoseWidgetClockArea).getVisibility()).isEqualTo(View.GONE);
        final TextClock clock = four.findViewById(R.id.glucoseWidgetLargeClock);
        assertThat(clock.getFormat12Hour().toString()).isEqualTo("HH:mm");
        assertThat(clock.getFormat24Hour().toString()).isEqualTo("HH:mm");
    }

    @Test
    public void withTheLargeClock_averagesAreBesideTheReading_andTheReminderIsBelow() {
        reminder("Semglee", now + Constants.HOUR_IN_MS, 0);
        final View four = widget(new GlucoseWidgetSize(430, 440)), three = widget(new GlucoseWidgetSize(430, 353));
        assertThat(shown(four)).containsExactly(R.id.glucoseWidgetAveragesArea, R.id.glucoseWidgetReminderBelow);
        assertThat(shown(three)).containsExactly(R.id.glucoseWidgetAverages, R.id.glucoseWidgetReminder);
        assertThat(text(four, R.id.glucoseWidgetAverage7)).isEqualTo("--");
        for (int day = 1; day < 7; day++) reading(now - day * Constants.DAY_IN_MS, 150);
        assertThat(text(widget(new GlucoseWidgetSize(430, 440)), R.id.glucoseWidgetAverage7)).isEqualTo("150 mg/dL");
    }

    private static List<Integer> shown(final View widget) {
        final List<Integer> shown = new ArrayList<>();
        for (final int id : new int[]{R.id.glucoseWidgetAverages, R.id.glucoseWidgetAveragesArea, R.id.glucoseWidgetReminder, R.id.glucoseWidgetReminderBelow}) {
            if (widget.findViewById(id).getVisibility() == View.VISIBLE) shown.add(id);
        }
        return shown;
    }

    @Test
    public void size_usesThePortraitPair_andADefaultBeforeTheFirstLayout() {
        final Bundle options = new Bundle();
        assertThat(GlucoseWidgetSize.of(options, context.getResources()).height).isEqualTo(GlucoseWidgetSize.DEFAULT_HEIGHT);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 600);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 250);
        final GlucoseWidgetSize size = GlucoseWidgetSize.of(options, context.getResources());
        assertThat(size.width).isEqualTo(300);
        assertThat(size.height).isEqualTo(250);
    }

    // ===== background ============================================================================

    @Test
    public void transparency_fadesOnlyTheBackground() {
        assertThat(backgroundAlpha()).isEqualTo(255); // solid until it is changed
        Pref.setInt(GlucoseWidget.PREF_TRANSPARENCY, 60);
        assertThat(backgroundAlpha()).isEqualTo(102);
        Pref.setInt(GlucoseWidget.PREF_TRANSPARENCY, 100);
        final View widget = widget(DEFAULT);
        assertThat(backgroundAlpha()).isEqualTo(0);
        assertThat(widget.getAlpha()).isEqualTo(1f);
        assertThat(widget.findViewById(R.id.glucoseWidgetClock).getAlpha()).isEqualTo(1f);
        assertThat(widget.findViewById(R.id.glucoseWidgetDose).getBackground().getAlpha()).isEqualTo(255);
    }

    private int backgroundAlpha() {
        return ((ImageView) widget(DEFAULT).findViewById(R.id.glucoseWidgetBackground)).getImageAlpha();
    }

    // ===== averages ==============================================================================

    @Test
    public void average_needsReadingsFromHalfOfTheDays() {
        reading(now - Constants.DAY_IN_MS, 100);
        assertThat(GlucoseAverages.lastDays(7, now)).isEqualTo(0.0);
        reading(now - 5 * Constants.DAY_IN_MS, 200);
        assertThat(GlucoseAverages.lastDays(7, now)).isEqualTo(150.0);
        assertThat(GlucoseAverages.lastDays(30, now)).isEqualTo(0.0);
    }

    // ===== helpers ===============================================================================

    private View widget(final GlucoseWidgetSize size) {
        return GlucoseWidget.build(context, size, now).apply(context, new FrameLayout(context));
    }

    private static String text(final View widget, final int id) {
        return ((TextView) widget.findViewById(id)).getText().toString();
    }

    private static boolean struckThrough(final View widget) {
        return spans(widget, StrikethroughSpan.class) > 0;
    }

    private static int spans(final View widget, final Class<?> kind) {
        final Spanned value = (Spanned) ((TextView) widget.findViewById(R.id.glucoseWidgetValue)).getText();
        return value.getSpans(0, value.length(), kind).length;
    }

    private String opened(final View widget, final int id) {
        final ShadowApplication application = Shadows.shadowOf(RuntimeEnvironment.getApplication());
        while (application.getNextStartedActivity() != null) ; // forget earlier ones
        widget.findViewById(id).performClick();
        final Intent intent = application.getNextStartedActivity();
        return intent == null ? null : intent.getComponent().getClassName();
    }

    private static void reading(final long when, final double mgdl) {
        final BgReading reading = new BgReading();
        reading.timestamp = when;
        reading.calculated_value = mgdl;
        reading.raw_data = mgdl;
        reading.uuid = "test-" + when;
        reading.sensor = Sensor.currentSensor();
        reading.save();
    }

    private static void reminder(final String title, final long due, final long snoozedTill) {
        final Reminder reminder = Reminder.create(title, Constants.DAY_IN_MS);
        reminder.next_due = due;
        reminder.snoozed_till = snoozedTill;
        reminder.save();
    }
}

package com.eveningoutpost.dexdrip.carblookup;

import static com.eveningoutpost.dexdrip.utilitymodels.ColorCache.getCol;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.os.PowerManager;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import com.eveningoutpost.dexdrip.BestGlucose;
import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.WidgetUpdateService;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.ui.ReadingAge;
import com.eveningoutpost.dexdrip.utilitymodels.BgGraphBuilder;
import com.eveningoutpost.dexdrip.utilitymodels.BgSparklineBuilder;
import com.eveningoutpost.dexdrip.utilitymodels.ColorCache.X;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.GlucoseAverages;
import com.eveningoutpost.dexdrip.utilitymodels.Notifications;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utilitymodels.Unitized;

/**
 * Home screen widget: glucose, clock, next reminder, chart and the Dose, Snack and Meal buttons.
 * The buttons only open their windows; nothing is logged from the widget itself.
 */
public class GlucoseWidget extends AppWidgetProvider {

    /** How see-through the background is, 0 to 100. */
    public static final String PREF_TRANSPARENCY = "glucose_widget_transparency";

    private static final String NO_AVERAGE = "--";
    private static final String TAG = "GlucoseWidget";
    private static final long AGE_WARNING = 15 * Constants.MINUTE_IN_MS;
    private static final long CHART_SPAN = Notifications.NOTIFICATION_CHART_HOURS * Constants.HOUR_IN_MS;
    private static final int AXIS_TEXT_SIZE = 9;

    @Override
    public void onEnabled(final Context context) {
        WidgetUpdateService.staticRefreshWidgets();
    }

    @Override
    public void onUpdate(final Context context, final AppWidgetManager manager, final int[] ids) {
        WidgetUpdateService.keepRunning();
        final PowerManager.WakeLock wakeLock = JoH.getWakeLock("xdrip-glucose-widget", 20000);
        try {
            for (final int id : ids) update(context, manager, id, manager.getAppWidgetOptions(id));
        } finally {
            JoH.releaseWakeLock(wakeLock);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(final Context context, final AppWidgetManager manager, final int id, final Bundle options) {
        update(context, manager, id, options);
    }

    /** Asks the launcher to add the widget. @return false if it can't be done from here */
    public static boolean requestAdd(final Context context) {
        final AppWidgetManager manager = context.getSystemService(AppWidgetManager.class);
        return manager != null && manager.isRequestPinAppWidgetSupported()
                && manager.requestPinAppWidget(new ComponentName(context, GlucoseWidget.class), null, null);
    }

    private static void update(final Context context, final AppWidgetManager manager, final int id, final Bundle options) {
        final GlucoseWidgetSize size = GlucoseWidgetSize.of(options, context.getResources());
        try {
            manager.updateAppWidget(id, build(context, size, JoH.tsl()));
        } catch (RuntimeException e) { // such as a picture the launcher won't take
            UserError.Log.e(TAG, "Could not update the widget: " + e);
        }
    }

    static RemoteViews build(final Context context, final GlucoseWidgetSize size, final long now) {
        final RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.glucose_widget);
        addActions(context, views);
        views.setInt(R.id.glucoseWidgetBackground, "setImageAlpha", backgroundAlpha());
        views.setTextViewTextSize(R.id.glucoseWidgetValue, TypedValue.COMPLEX_UNIT_DIP, size.largeText() ? 34 : 26);
        views.setTextViewTextSize(R.id.glucoseWidgetArrow, TypedValue.COMPLEX_UNIT_DIP, size.largeText() ? 26 : 20);
        views.setTextViewTextSize(R.id.glucoseWidgetClock, TypedValue.COMPLEX_UNIT_DIP, size.largeText() ? 30 : 24);
        views.setTextViewTextSize(R.id.glucoseWidgetLargeClock, TypedValue.COMPLEX_UNIT_DIP, size.largeText() ? 78 : 62);
        views.setViewVisibility(R.id.glucoseWidgetLargeClockArea, size.hasLargeClock() ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.glucoseWidgetClockArea, size.hasLargeClock() ? View.GONE : View.VISIBLE);

        final BgGraphBuilder graph = new BgGraphBuilder(context, now - CHART_SPAN, now + 5 * Constants.MINUTE_IN_MS);
        try {
            showReading(context, views, graph, now);
        } catch (RuntimeException e) {
            UserError.Log.e(TAG, "Could not show the reading: " + e);
            showNoReading(context, views); // never leave an old number looking current
        }

        final String reminder = size.hasReminder() ? reminder(context, now) : null;
        // with the large clock, the averages take the small one's place and the reminder goes under the chart
        show(views, R.id.glucoseWidgetReminder, size.hasLargeClock() ? null : reminder);
        show(views, R.id.glucoseWidgetReminderBelow, size.hasLargeClock() ? reminder : null);
        views.setViewVisibility(R.id.glucoseWidgetAveragesArea, size.hasLargeClock() ? View.VISIBLE : View.GONE);
        final String week = size.hasAverages() ? average(graph, 7, now) : null, month = size.hasAverages() ? average(graph, 30, now) : null;
        if (size.hasLargeClock()) {
            views.setTextViewText(R.id.glucoseWidgetAverage7, withUnit(week));
            views.setTextViewText(R.id.glucoseWidgetAverage30, withUnit(month));
        }
        show(views, R.id.glucoseWidgetAverages, size.hasAverages() && !size.hasLargeClock()
                ? context.getString(R.string.glucose_widget_averages, week, month) : null);

        final Bitmap chart = chart(context, graph, size.chartWidth(), size.chartHeight(reminder != null), now);
        views.setImageViewBitmap(R.id.glucoseWidgetChart, chart);
        views.setViewVisibility(R.id.glucoseWidgetChart, chart != null ? View.VISIBLE : View.INVISIBLE);
        return views;
    }

    private static int backgroundAlpha() {
        final int transparency = Math.max(0, Math.min(100, Pref.getInt(PREF_TRANSPARENCY, 0)));
        return Math.round(255 * (100 - transparency) / 100f);
    }

    private static void showReading(final Context context, final RemoteViews views, final BgGraphBuilder graph, final long now) {
        final BgReading last = BgReading.lastNoSenssor();
        final BestGlucose.DisplayGlucose best = last != null ? BestGlucose.getDisplayGlucose() : null;
        if (best == null) {
            showNoReading(context, views);
            return;
        }
        final long age = now - last.timestamp;
        final boolean stale = age > Home.stale_data_millis();
        final int colour = stale ? context.getColor(R.color.look_disabled_text) : rangeColour(graph, best.mgdl);

        views.setTextViewText(R.id.glucoseWidgetValue, value(graph.unitized_string(best.mgdl), stale));
        views.setTextColor(R.id.glucoseWidgetValue, colour);
        views.setTextViewText(R.id.glucoseWidgetArrow, stale || last.hide_slope || best.warning > 1 ? "--" : best.delta_arrow);
        views.setTextColor(R.id.glucoseWidgetArrow, colour);
        views.setTextViewText(R.id.glucoseWidgetAge, ReadingAge.text(context.getResources(), age));
        views.setTextColor(R.id.glucoseWidgetAge, context.getColor(age > AGE_WARNING ? R.color.look_carbs : R.color.look_muted));
        views.setTextViewText(R.id.glucoseWidgetChange, stale ? "" : ReadingAge.change(best.unitized_delta));
    }

    private static void showNoReading(final Context context, final RemoteViews views) {
        views.setTextViewText(R.id.glucoseWidgetValue, value("--", false));
        views.setTextColor(R.id.glucoseWidgetValue, context.getColor(R.color.look_disabled_text));
        views.setTextViewText(R.id.glucoseWidgetArrow, "");
        views.setTextViewText(R.id.glucoseWidgetAge, context.getString(R.string.glucose_widget_no_reading));
        views.setTextColor(R.id.glucoseWidgetAge, context.getColor(R.color.look_carbs));
        views.setTextViewText(R.id.glucoseWidgetChange, "");
    }

    /** Styled in the text itself: setting paint flags, for the line through it, can take the bold away. */
    private static CharSequence value(final String text, final boolean stale) {
        final SpannableString value = new SpannableString(text);
        value.setSpan(new StyleSpan(Typeface.BOLD), 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (stale) value.setSpan(new StrikethroughSpan(), 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return value;
    }

    private static int rangeColour(final BgGraphBuilder graph, final double mgdl) {
        final double value = graph.unitized(mgdl);
        return getCol(value <= graph.lowMark ? X.color_low_bg_values
                : value >= graph.highMark ? X.color_high_bg_values : X.color_inrange_bg_values);
    }

    private static String reminder(final Context context, final long now) {
        try {
            return NextReminder.text(context, now);
        } catch (RuntimeException e) {
            UserError.Log.e(TAG, "Could not read the reminders: " + e);
            return null;
        }
    }

    private static String average(final BgGraphBuilder graph, final int days, final long now) {
        final double average = GlucoseAverages.lastDays(days, now);
        return average > 0 ? graph.unitized_string(average) : NO_AVERAGE;
    }

    /** The unit is small, after the figure, and left out while there is none. */
    private static CharSequence withUnit(final String figure) {
        if (figure.equals(NO_AVERAGE)) return figure;
        final SpannableString text = new SpannableString(figure + " " + (Unitized.usingMgDl() ? "mg/dL" : "mmol/L"));
        text.setSpan(new RelativeSizeSpan(0.55f), figure.length(), text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }

    /** @return null if there is no room for it or it could not be drawn */
    private static Bitmap chart(final Context context, final BgGraphBuilder graph, final int widthDp, final int heightDp, final long now) {
        if (widthDp <= 0 || heightDp <= 0) return null;
        final DisplayMetrics screen = context.getResources().getDisplayMetrics();
        float width = widthDp * screen.density;
        float height = heightDp * screen.density;
        // Android refuses a widget whose pictures are much bigger than the screen
        final double most = screen.widthPixels * (double) screen.heightPixels * 0.8;
        final double shrink = Math.min(1, Math.sqrt(most / (width * height)));
        try {
            return new BgSparklineBuilder(context)
                    .setBgGraphBuilder(graph)
                    .setWidthPx((int) (width * shrink))
                    .setHeightPx((int) (height * shrink))
                    .setStart(now - CHART_SPAN)
                    .showHighLine()
                    .showLowLine()
                    .showAxes()
                    .setAxisTextSize(AXIS_TEXT_SIZE)
                    .alwaysGlucoseLine()
                    .showTreatments()
                    .build();
        } catch (RuntimeException e) {
            UserError.Log.e(TAG, "Could not draw the chart: " + e);
            return null;
        }
    }

    private static void show(final RemoteViews views, final int id, final String text) {
        views.setTextViewText(id, text != null ? text : "");
        views.setViewVisibility(id, text != null ? View.VISIBLE : View.GONE);
    }

    private static void addActions(final Context context, final RemoteViews views) {
        opens(context, views, R.id.glucoseWidget, Constants.WIDGET_OPEN_ID, new Intent(context, Home.class));
        opens(context, views, R.id.glucoseWidgetDose, Constants.WIDGET_DOSE_ID, DoseLogActivity.intent(context, 0));
        opens(context, views, R.id.glucoseWidgetSnack, Constants.WIDGET_SNACK_ID, SnackLogActivity.intent(context));
        opens(context, views, R.id.glucoseWidgetMeal, Constants.WIDGET_MEAL_ID, NotificationButtons.mealIntent(context));
    }

    private static void opens(final Context context, final RemoteViews views, final int id, final int requestCode, final Intent intent) {
        views.setOnClickPendingIntent(id, PendingIntent.getActivity(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    }
}

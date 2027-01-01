package com.eveningoutpost.dexdrip.carblookup.link;

import static com.eveningoutpost.dexdrip.utilitymodels.ColorCache.getCol;

import android.content.Context;
import android.graphics.Bitmap;

import com.eveningoutpost.dexdrip.BestGlucose;
import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.utilitymodels.BgGraphBuilder;
import com.eveningoutpost.dexdrip.utilitymodels.BgSparklineBuilder;
import com.eveningoutpost.dexdrip.utilitymodels.ColorCache.X;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.GlucoseAverages;
import com.eveningoutpost.dexdrip.utilitymodels.Notifications;

/** The latest reading, averages and small chart as xDrip shows them, in the user's unit and colours. */
public final class GlucoseDisplay {

    private static final long CHART_SPAN = Notifications.NOTIFICATION_CHART_HOURS * Constants.HOUR_IN_MS;
    private static final String NO_ARROW = "--";

    public static final class Latest {
        public final String value, arrow;
        /** Since the reading before, as xDrip words it. */
        public final String change;
        public final long age;
        /** Too old to go by. */
        public final boolean stale;
        /** For low, in range or high. */
        public final int colour;

        private Latest(final String value, final String arrow, final String change, final long age, final boolean stale, final int colour) {
            this.value = value;
            this.arrow = arrow;
            this.change = change;
            this.age = age;
            this.stale = stale;
            this.colour = colour;
        }
    }

    private final Context context;
    private final long now;
    private final BgGraphBuilder graph;

    public GlucoseDisplay(final Context context, final long now) {
        this.context = context;
        this.now = now;
        graph = new BgGraphBuilder(context, now - CHART_SPAN, now + 5 * Constants.MINUTE_IN_MS);
    }

    /** Null when there is no reading at all. */
    public Latest latest() {
        final BgReading last = BgReading.lastNoSenssor();
        final BestGlucose.DisplayGlucose best = last != null ? BestGlucose.getDisplayGlucose() : null;
        if (best == null) return null;
        final long age = now - last.timestamp;
        final boolean stale = age > Home.stale_data_millis();
        return new Latest(graph.unitized_string(best.mgdl),
                stale || last.hide_slope || best.warning > 1 ? NO_ARROW : best.delta_arrow,
                best.unitized_delta, age, stale, rangeColour(best.mgdl));
    }

    private int rangeColour(final double mgdl) {
        final double value = graph.unitized(mgdl);
        return getCol(value <= graph.lowMark ? X.color_low_bg_values
                : value >= graph.highMark ? X.color_high_bg_values : X.color_inrange_bg_values);
    }

    /** Null while there are too few readings for it. */
    public String average(final int days) {
        final double average = GlucoseAverages.lastDays(days, now);
        return average > 0 ? graph.unitized_string(average) : null;
    }

    public Bitmap chart(final int widthPx, final int heightPx, final int axisTextSize) {
        return new BgSparklineBuilder(context)
                .setBgGraphBuilder(graph)
                .setWidthPx(widthPx)
                .setHeightPx(heightPx)
                .setStart(now - CHART_SPAN)
                .showHighLine()
                .showLowLine()
                .showAxes()
                .setAxisTextSize(axisTextSize)
                .alwaysGlucoseLine()
                .showTreatments()
                .build();
    }
}

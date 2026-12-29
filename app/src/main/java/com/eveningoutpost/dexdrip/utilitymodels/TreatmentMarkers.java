package com.eveningoutpost.dexdrip.utilitymodels;

import static com.eveningoutpost.dexdrip.utilitymodels.ColorCache.getCol;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import androidx.annotation.VisibleForTesting;
import androidx.core.content.ContextCompat;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.WidgetUpdateService;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.ui.LockScreenWallPaper;
import com.eveningoutpost.dexdrip.utilitymodels.ColorCache.X;
import com.eveningoutpost.dexdrip.xdrip;

import java.util.ArrayList;
import java.util.List;

/**
 * Marks when insulin and carbs were logged on the small charts: the glucose widget, the glucose
 * notification and the lock screen. They look as they do on the main chart, without the amounts.
 */
public final class TreatmentMarkers {

    static final int MAX_MARKERS = 100;
    private static final float RADIUS_DP = 5;
    private static final float SMALLEST_SHARE = 1 / 14f; // of the chart's height, so a short chart isn't filled by them
    private static final float SPACING = 2.2f; // between the centres of two that would touch, in radii

    public enum Kind {CARBS, INSULIN, LONG_ACTING}

    public static final class Marker {
        final long timestamp;
        final Kind kind;

        Marker(final long timestamp, final Kind kind) {
            this.timestamp = timestamp;
            this.kind = kind;
        }
    }

    private TreatmentMarkers() {
    }

    /** What was logged between the two times, oldest first. Empty while treatments are hidden on the main chart. */
    public static List<Marker> load(final long start, final long end) {
        final List<Marker> markers = new ArrayList<>();
        if (!ChartLayers.Layer.TREATMENTS.isShown()) return markers;
        final List<Treatments> treatments = Treatments.latestForGraph(MAX_MARKERS, start, end);
        if (treatments == null) return markers;
        for (final Treatments treatment : treatments) {
            if (treatment.carbs > 0) markers.add(new Marker(treatment.timestamp, Kind.CARBS));
            if (treatment.insulin > 0) {
                markers.add(new Marker(treatment.timestamp, treatment.isBasalOnly() ? Kind.LONG_ACTING : Kind.INSULIN));
            }
        }
        return markers;
    }

    /**
     * @param plot    where the readings are drawn, from {@code start} on its left to {@code end} on its right
     * @param glucose the readings as drawn, from left to right, which the markers keep clear of
     */
    public static void draw(final Canvas canvas, final RectF plot, final long start, final long end,
                            final List<Marker> markers, final List<PointF> glucose, final float density) {
        if (markers.isEmpty() || end <= start) return;
        final float radius = Math.min(RADIUS_DP * density, plot.height() * SMALLEST_SHARE);
        final List<PointF> places = place(plot, start, end, markers, glucose, radius);
        for (int i = 0; i < places.size(); i++) {
            drawOne(canvas, markers.get(i).kind, places.get(i), radius);
        }
    }

    /** Each marker's centre: as low as it can go without covering the glucose line or an earlier marker. */
    @VisibleForTesting
    static List<PointF> place(final RectF plot, final long start, final long end,
                              final List<Marker> markers, final List<PointF> glucose, final float radius) {
        final List<PointF> places = new ArrayList<>();
        final float lowest = plot.bottom - radius * SPACING / 2;
        for (final Marker marker : markers) {
            final float fraction = (float) ((double) (marker.timestamp - start) / (end - start));
            // kept whole at the edges, so one logged just now can be seen
            final float x = Math.max(plot.left + radius, Math.min(plot.right - radius, plot.left + plot.width() * fraction));
            float y = lowest;
            while (y > plot.top + radius && !isFree(x, y, radius, places, glucose)) y -= radius / 2;
            places.add(new PointF(x, y > plot.top + radius ? y : lowest));
        }
        return places;
    }

    private static boolean isFree(final float x, final float y, final float radius,
                                  final List<PointF> places, final List<PointF> glucose) {
        for (final PointF other : places) {
            if (Math.hypot(other.x - x, other.y - y) < radius * SPACING - 0.01) return false;
        }
        final float reach = radius * SPACING / 2;
        for (int i = 0; i < glucose.size(); i++) {
            final PointF from = glucose.get(i), to = glucose.get(Math.min(i + 1, glucose.size() - 1));
            if (to.x < x - reach || from.x > x + reach) continue;
            final float enters = heightAt(from, to, x - reach), leaves = heightAt(from, to, x + reach);
            if (Math.max(enters, leaves) > y - reach && Math.min(enters, leaves) < y + reach) return false;
        }
        return true;
    }

    /** Height of the line between two readings at x, or of the nearer reading when x is outside them. */
    private static float heightAt(final PointF from, final PointF to, final float x) {
        if (x <= from.x || to.x <= from.x) return from.y;
        if (x >= to.x) return to.y;
        return from.y + (to.y - from.y) * (x - from.x) / (to.x - from.x);
    }

    private static void drawOne(final Canvas canvas, final Kind kind, final PointF at, final float radius) {
        if (kind == Kind.LONG_ACTING) {
            final Drawable syringe = ContextCompat.getDrawable(xdrip.getAppContext(), R.drawable.ic_eyedropper_variant_grey600_24dp);
            if (syringe == null) return;
            final int half = Math.round(radius * 1.6f);
            final int x = Math.round(at.x), y = Math.round(at.y);
            syringe.mutate().setTint(getCol(X.color_basal_tbr));
            syringe.setBounds(x - half, y - half, x + half, y + half);
            syringe.draw(canvas);
            return;
        }
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(getCol(X.color_treatment_dot_background));
        canvas.drawCircle(at.x, at.y, radius, paint);
        if (kind == Kind.INSULIN) {
            paint.setColor(getCol(X.color_treatment) | Color.BLACK); // the insulin line can be see-through, the dot isn't
            canvas.drawCircle(at.x, at.y, radius * 0.6f, paint);
        } else {
            final float half = radius * 0.7f;
            final Path diamond = new Path();
            diamond.moveTo(at.x, at.y - half);
            diamond.lineTo(at.x + half, at.y);
            diamond.lineTo(at.x, at.y + half);
            diamond.lineTo(at.x - half, at.y);
            diamond.close();
            paint.setColor(getCol(X.color_treatment_dot_foreground));
            canvas.drawPath(diamond, paint);
        }
    }

    /** Redraws the small charts after a change to something they show, rather than at the next reading. */
    public static void changed(final Treatments treatment) {
        if (treatment.insulin <= 0 && treatment.carbs <= 0) return;
        if (JoH.msSince(treatment.timestamp) > Notifications.NOTIFICATION_CHART_HOURS * Constants.HOUR_IN_MS) return;
        Inevitable.task("redraw-small-charts", 1000, () -> {
            ProjectionLog.entryChanged();
            WidgetUpdateService.staticRefreshWidgets();
            BgGraphBuilder.forgetLowOccursAt();
            Notifications.staticUpdateNotification();
            LockScreenWallPaper.setIfEnabled();
        });
    }
}

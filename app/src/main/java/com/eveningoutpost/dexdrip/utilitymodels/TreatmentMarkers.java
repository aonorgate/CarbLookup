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
 * notification and the lock screen. They look as they do on the main chart, at the same height, without the amounts.
 */
public final class TreatmentMarkers {

    private static final float RADIUS_DP = 5;
    private static final float SMALLEST_SHARE = 1 / 14f; // of the chart's height, so a short chart isn't filled by them

    public enum Kind {CARBS, INSULIN, LONG_ACTING}

    public static final class Marker {
        final long timestamp;
        final Kind kind;
        /** The glucose value it is level with. */
        final double mgdl;

        Marker(final long timestamp, final Kind kind, final double mgdl) {
            this.timestamp = timestamp;
            this.kind = kind;
            this.mgdl = mgdl;
        }
    }

    private TreatmentMarkers() {
    }

    /** What was logged between the two times, oldest first. Empty while treatments are hidden on the main chart. */
    public static List<Marker> load(final long start, final long end) {
        if (!ChartLayers.Layer.TREATMENTS.isShown()) return new ArrayList<>();
        final List<Marker> markers = new BgGraphBuilder(xdrip.getAppContext(), start, end).treatmentMarkers();
        markers.removeIf(marker -> marker.timestamp < start || marker.timestamp > end);
        return markers;
    }

    /** Where a chart draws a glucose value. */
    public interface Scale {
        float y(double mgdl);
    }

    /** @param plot where the readings are drawn, from {@code start} on its left to {@code end} on its right */
    public static void draw(final Canvas canvas, final RectF plot, final long start, final long end,
                            final List<Marker> markers, final Scale scale, final float density) {
        if (end <= start) return;
        final float radius = Math.min(RADIUS_DP * density, plot.height() * SMALLEST_SHARE);
        for (final Marker marker : markers) {
            drawOne(canvas, marker.kind, place(plot, start, end, marker, scale, radius), radius);
        }
    }

    /** The marker's centre: as high as on the main chart, or at the edge if this chart doesn't reach that far. */
    @VisibleForTesting
    static PointF place(final RectF plot, final long start, final long end, final Marker marker, final Scale scale, final float radius) {
        final float fraction = (float) ((double) (marker.timestamp - start) / (end - start));
        return new PointF(within(plot.left + plot.width() * fraction, plot.left + radius, plot.right - radius),
                within(scale.y(marker.mgdl), plot.top + radius, plot.bottom - radius));
    }

    private static float within(final float value, final float least, final float most) {
        return Math.max(least, Math.min(most, value));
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

package com.eveningoutpost.dexdrip.utilitymodels;

import com.eveningoutpost.dexdrip.insulin.LongTailInsulin;
import com.eveningoutpost.dexdrip.models.Profile;
import com.eveningoutpost.dexdrip.models.ProjectionRecord;
import com.eveningoutpost.dexdrip.models.UserError;

/**
 * Keeps the projected line every 15 minutes for the projection report. One is also kept when a low is first
 * predicted, and after insulin or carbs are logged, as those are when it really changes.
 */
public final class ProjectionLog {

    public static final int KEPT_DAYS = 180;
    private static final String TAG = "ProjectionLog";
    private static final long EVERY = ProjectionRecord.STEP_MINUTES * Constants.MINUTE_IN_MS;
    /** With an older reading than this the line starts from the past. */
    private static final long FRESH = 8 * Constants.MINUTE_IN_MS;

    private static boolean loaded, entryChanged, projectedLow, trendLow;
    private static long lastRegular;

    private ProjectionLog() {
    }

    /** Call for each new reading, as the line is otherwise only worked out while a chart that has it is drawn. */
    static void update() {
        if (Pref.getBoolean("simulations_enabled", true)) BgGraphBuilder.getCurrentLowOccursAt();
    }

    /** Insulin or carbs were logged, changed or deleted, so the next line is worth keeping. */
    static synchronized void entryChanged() {
        entryChanged = true;
    }

    /** Forgets what was kept last, as a restart does. */
    static synchronized void reset() {
        loaded = entryChanged = false;
    }

    /**
     * Keeps the line if it is time to.
     *
     * @param readAt   when the reading it starts from was taken
     * @param lowMark  in the line's own units
     * @param trendLow when the trend alone predicts a low, {@link GlucoseProjection#NONE}, or NaN if that is switched off
     * @param toMgdl   from the line's own units
     */
    static synchronized void note(final GlucoseProjection line, final long readAt, final double lowMark,
                                  final double trendLow, final double toMgdl) {
        final long now = line.startsAt();
        if (now - readAt > FRESH) return;
        try {
            if (!loaded) load();
            final double low = line.lowAt(lowMark, Double.isNaN(trendLow) ? GlucoseProjection.NONE : trendLow);
            final boolean lowBegins = low > 0 && !projectedLow || trendLow > 0 && !ProjectionLog.trendLow; // false for NaN
            projectedLow = low > 0;
            ProjectionLog.trendLow = trendLow > 0;
            final boolean regular = now / EVERY != lastRegular / EVERY;
            if (!regular && !lowBegins && !entryChanged) return;
            entryChanged = false;
            if (regular) lastRegular = now;

            final ProjectionRecord record = new ProjectionRecord();
            record.timestamp = now;
            record.extra = !regular;
            record.glucose = line.valueAt(now) * toMgdl;
            final double[] points = new double[ProjectionRecord.POINTS];
            for (int i = 0; i < points.length; i++) points[i] = line.valueAt(now + (i + 1) * EVERY) * toMgdl;
            record.setLine(points);
            record.lowMark = lowMark * toMgdl;
            record.projectedLow = low > 0 ? (long) low : ProjectionRecord.NO_LOW;
            record.trendLow = Double.isNaN(trendLow) ? ProjectionRecord.NOT_KNOWN : trendLow > 0 ? (long) trendLow : ProjectionRecord.NO_LOW;
            record.sensitivity = Profile.getSensitivity(now) * toMgdl;
            record.carbRatio = Profile.getCarbRatio(now);
            record.longCurve = LongTailInsulin.isOn();
            record.save();
        } catch (RuntimeException e) {
            UserError.Log.e(TAG, "Could not keep the projection: " + e); // the chart matters more
        }
    }

    private static void load() {
        final ProjectionRecord last = ProjectionRecord.last(false), regular = ProjectionRecord.last(true);
        projectedLow = last != null && last.projectedLow > 0;
        trendLow = last != null && last.trendLow > 0;
        lastRegular = regular == null ? 0 : regular.timestamp;
        loaded = true;
    }
}

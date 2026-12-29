package com.eveningoutpost.dexdrip.models;

import android.provider.BaseColumns;

import com.activeandroid.annotation.Column;
import com.activeandroid.annotation.Table;
import com.activeandroid.query.Delete;
import com.activeandroid.query.Select;

import java.util.List;

/**
 * The projected glucose line as it was at one moment, with the settings behind it, so that it can later be
 * compared with what happened. Glucose is in mg/dL. It stays on the phone: nothing here is uploaded or synced.
 */
@Table(name = "ProjectionRecord", id = BaseColumns._ID)
public class ProjectionRecord extends PlusModel {

    /** In place of a time: no low was predicted, or predicting lows from the trend was switched off. */
    public static final long NO_LOW = 0, NOT_KNOWN = -1;

    /** Minutes between the points that are kept, and how many of them there are. */
    public static final int STEP_MINUTES = 15, POINTS = 6;

    private static final String[] SCHEMA = {
            "CREATE TABLE ProjectionRecord (_id INTEGER PRIMARY KEY AUTOINCREMENT);",
            "ALTER TABLE ProjectionRecord ADD COLUMN timestamp INTEGER;",
            "ALTER TABLE ProjectionRecord ADD COLUMN extra INTEGER;",
            "ALTER TABLE ProjectionRecord ADD COLUMN glucose REAL;",
            "ALTER TABLE ProjectionRecord ADD COLUMN line TEXT;",
            "ALTER TABLE ProjectionRecord ADD COLUMN low_mark REAL;",
            "ALTER TABLE ProjectionRecord ADD COLUMN projected_low INTEGER;",
            "ALTER TABLE ProjectionRecord ADD COLUMN trend_low INTEGER;",
            "ALTER TABLE ProjectionRecord ADD COLUMN sensitivity REAL;",
            "ALTER TABLE ProjectionRecord ADD COLUMN carb_ratio REAL;",
            "ALTER TABLE ProjectionRecord ADD COLUMN long_curve INTEGER;",
            "CREATE UNIQUE INDEX index_ProjectionRecord_timestamp on ProjectionRecord(timestamp);"};

    private static boolean patched;

    @Column(name = "timestamp", unique = true, onUniqueConflicts = Column.ConflictAction.IGNORE)
    public long timestamp;

    /** Saved because something changed, in between the regular ones. */
    @Column(name = "extra")
    public boolean extra;

    /** The latest reading, where the line starts. */
    @Column(name = "glucose")
    public double glucose;

    /** The points, separated by commas. Those beyond the end of the line are left empty. */
    @Column(name = "line")
    public String line;

    @Column(name = "low_mark")
    public double lowMark;

    /** When each method expected glucose to fall to the low mark. */
    @Column(name = "projected_low")
    public long projectedLow;

    @Column(name = "trend_low")
    public long trendLow;

    /** mg/dL for a unit. */
    @Column(name = "sensitivity")
    public double sensitivity;

    /** Grams for a unit. */
    @Column(name = "carb_ratio")
    public double carbRatio;

    @Column(name = "long_curve")
    public boolean longCurve;

    /** @param points NaN beyond the end of the line */
    public void setLine(final double[] points) {
        final StringBuilder text = new StringBuilder();
        for (int i = 0; i < points.length; i++) {
            if (i > 0) text.append(',');
            if (!Double.isNaN(points[i])) text.append(Math.round(points[i]));
        }
        line = text.toString();
    }

    /** What was projected for this many minutes later, or NaN if the line had ended. */
    public double projected(final int minutes) {
        final String[] points = line == null ? new String[0] : line.split(",", -1);
        final int i = minutes / STEP_MINUTES - 1;
        return i < 0 || i >= points.length || points[i].isEmpty() ? Double.NaN : Double.parseDouble(points[i]);
    }

    /** Oldest first. */
    public static List<ProjectionRecord> since(final long start) {
        return new Select().from(ProjectionRecord.class).where("timestamp >= ?", start).orderBy("timestamp asc").execute();
    }

    /** The oldest, or null. */
    public static ProjectionRecord first() {
        return new Select().from(ProjectionRecord.class).orderBy("timestamp asc").executeSingle();
    }

    /** The newest, or null. */
    public static ProjectionRecord last(final boolean regularOnly) {
        return new Select().from(ProjectionRecord.class).where("extra <= ?", regularOnly ? 0 : 1).orderBy("timestamp desc").executeSingle();
    }

    public static void cleanup(final int days) {
        new Delete().from(ProjectionRecord.class).where("timestamp < ?", JoH.tsl() - days * 86_400_000L).execute();
    }

    /** Creates the table, without a new version of the database. */
    public static void updateDB() {
        patched = fixUpTable(SCHEMA, patched);
    }
}

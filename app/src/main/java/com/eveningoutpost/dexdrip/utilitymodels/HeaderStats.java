package com.eveningoutpost.dexdrip.utilitymodels;

import android.content.SharedPreferences;
import android.database.Cursor;

import com.activeandroid.Cache;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.stats.StatsResult;

import java.util.Locale;

/**
 * Time in range and estimated HbA1c for the home screen header, over the last 90 days or
 * however many days of readings the phone holds.
 * Uses xDrip's own StatsResult: in range is low to high threshold inclusive, and the A1c
 * estimate is the ADAG formula on the average glucose, as on xDrip's statistics screen.
 */
public final class HeaderStats {

    public static final String PREF_ENABLED = "header_90day_stats";
    public static final String PREF_A1C_UNIT = "header_a1c_unit";
    public static final int DAYS = 90;
    static final long REFRESH_MS = 30 * Constants.MINUTE_IN_MS;

    private static volatile Summary cached;
    private static volatile long cachedAt;

    private HeaderStats() {
    }

    public static final class Summary {
        public final int inRangePercent;
        public final double averageMgdl;
        public final int readings;
        public final int days; // how many days the readings really cover, up to DAYS

        public Summary(final int inRangePercent, final double averageMgdl, final int readings, final int days) {
            this.inRangePercent = inRangePercent;
            this.averageMgdl = averageMgdl;
            this.readings = readings;
            this.days = days;
        }
    }

    public static boolean isEnabled() {
        return Pref.getBoolean(PREF_ENABLED, true);
    }

    /** The last summary if it is recent enough to show without recalculating, else null. */
    public static Summary fresh() {
        return (cached != null && JoH.msSince(cachedAt) < REFRESH_MS) ? cached : null;
    }

    /** Last summary however old, for showing while a new one is worked out. */
    public static Summary last() {
        return cached;
    }

    /** Works out the 90 day figures. Database work: call off the main thread. */
    public static Summary calculate(final long now) {
        final SharedPreferences prefs = Pref.getInstance(); // same settings object as the rest of xDrip
        final long from = now - DAYS * Constants.DAY_IN_MS;
        final StatsResult stats = new StatsResult(prefs, from, now);
        final int total = stats.getTotalReadings();
        final Summary summary = total > 0
                ? new Summary((int) Math.round(stats.getIn() * 100.0 / total), stats.getAvg(), total, daysCovered(from, now))
                : null;
        cached = summary;
        cachedAt = JoH.tsl();
        return summary;
    }

    /**
     * Days of readings behind the figures: the age of the oldest one, less any whole days without
     * readings. At least 1.
     */
    static int daysCovered(final long from, final long now) {
        // same readings as StatsResult counts
        try (Cursor cursor = Cache.openDatabase().rawQuery("select min(timestamp), count(distinct (? - timestamp) / ?)"
                        + " from bgreadings where timestamp >= ? and timestamp <= ? and calculated_value > 38 and snyced == 0",
                new String[]{"" + now, "" + Constants.DAY_IN_MS, "" + from, "" + now})) {
            if (!cursor.moveToFirst() || cursor.isNull(0)) return 1;
            final long age = Math.round((double) (now - cursor.getLong(0)) / Constants.DAY_IN_MS);
            return (int) Math.max(1, Math.min(DAYS, Math.min(age, cursor.getLong(1))));
        }
    }

    static void clearCache() {
        cached = null;
        cachedAt = 0;
    }

    /** Estimated HbA1c in % (DCCT), from average glucose in mg/dL. */
    public static double a1cPercent(final double averageMgdl) {
        return (averageMgdl + 46.7) / 28.7;
    }

    /** Estimated HbA1c in mmol/mol (IFCC), from average glucose in mg/dL. */
    public static double a1cMmolMol(final double averageMgdl) {
        return (a1cPercent(averageMgdl) - 2.15) * 10.929;
    }

    /** Whether to show A1c in mmol/mol rather than %. % unless mmol/mol is chosen in settings. */
    public static boolean useMmolMol() {
        return "mmolmol".equals(Pref.getString(PREF_A1C_UNIT, "auto"));
    }

    /** "90d TIR", or fewer days while less history than that is held. */
    public static String label(final Summary s, final String name) {
        return s == null ? name : String.format(Locale.getDefault(), "%dd %s", s.days, name);
    }

    public static String inRangeText(final Summary s) {
        return s == null ? "–" : String.format(Locale.getDefault(), "%d%%", s.inRangePercent);
    }

    public static String a1cText(final Summary s, final boolean mmolMol) {
        if (s == null) return "–";
        return mmolMol
                ? String.format(Locale.getDefault(), "%d", Math.round(a1cMmolMol(s.averageMgdl)))
                : String.format(Locale.getDefault(), "%.1f%%", a1cPercent(s.averageMgdl));
    }
}

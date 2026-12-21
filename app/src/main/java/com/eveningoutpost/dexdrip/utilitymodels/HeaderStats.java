package com.eveningoutpost.dexdrip.utilitymodels;

import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.stats.StatsResult;
import com.eveningoutpost.dexdrip.xdrip;

import java.util.Locale;

/**
 * 90 day time in range and estimated HbA1c for the home screen header.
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

        public Summary(final int inRangePercent, final double averageMgdl, final int readings) {
            this.inRangePercent = inRangePercent;
            this.averageMgdl = averageMgdl;
            this.readings = readings;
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
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext());
        final StatsResult stats = new StatsResult(prefs, now - DAYS * Constants.DAY_IN_MS, now);
        final int total = stats.getTotalReadings();
        final Summary summary = total > 0
                ? new Summary((int) Math.round(stats.getIn() * 100.0 / total), stats.getAvg(), total)
                : null;
        cached = summary;
        cachedAt = JoH.tsl();
        return summary;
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

    /** Whether to show A1c in mmol/mol: the setting, or automatic from the glucose units. */
    public static boolean useMmolMol() {
        final String unit = Pref.getString(PREF_A1C_UNIT, "auto");
        if ("mmolmol".equals(unit)) return true;
        if ("percent".equals(unit)) return false;
        return !"mgdl".equals(Pref.getString("units", "mgdl"));
    }

    public static String inRangeText(final Summary s) {
        return s == null ? "90d TIR –" : String.format(Locale.getDefault(), "90d TIR %d%%", s.inRangePercent);
    }

    public static String a1cText(final Summary s, final boolean mmolMol) {
        if (s == null) return "eA1c –";
        return mmolMol
                ? String.format(Locale.getDefault(), "eA1c %d", Math.round(a1cMmolMol(s.averageMgdl)))
                : String.format(Locale.getDefault(), "eA1c %.1f%%", a1cPercent(s.averageMgdl));
    }
}

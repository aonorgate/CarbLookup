package com.eveningoutpost.dexdrip.utilitymodels;

import android.database.Cursor;

import com.activeandroid.Cache;
import com.eveningoutpost.dexdrip.models.UserError;

/** Average glucose over a number of days, for the widgets. */
public final class GlucoseAverages {

    private static final String TAG = "GlucoseAverages";
    private static final int LOWEST = 38; // readings at or below this are errors, as in the statistics

    private GlucoseAverages() {
    }

    /** @return mg/dL, or 0 if the readings don't cover at least half of the days */
    public static double lastDays(final int days, final long now) {
        final long length = days * Constants.DAY_IN_MS;
        try (Cursor cursor = Cache.openDatabase().rawQuery("select avg(calculated_value), min(timestamp) from BgReadings"
                        + " where timestamp >= ? and timestamp <= ? and calculated_value > ? and raw_data != 0",
                new String[]{"" + (now - length), "" + now, "" + LOWEST})) {
            if (!cursor.moveToFirst() || cursor.isNull(0)) return 0;
            return now - cursor.getLong(1) >= length / 2 ? cursor.getDouble(0) : 0;
        } catch (RuntimeException e) {
            UserError.Log.e(TAG, "Could not work out the average: " + e);
            return 0;
        }
    }
}

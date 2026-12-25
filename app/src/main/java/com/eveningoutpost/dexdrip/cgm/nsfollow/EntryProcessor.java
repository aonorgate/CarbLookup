package com.eveningoutpost.dexdrip.cgm.nsfollow;

import androidx.annotation.VisibleForTesting;

import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Inevitable;
import com.eveningoutpost.dexdrip.utilitymodels.RememberedIds;
import com.eveningoutpost.dexdrip.utilitymodels.Unitized;
import com.eveningoutpost.dexdrip.cgm.nsfollow.messages.Entry;

import java.util.List;
import java.util.UUID;

import static com.eveningoutpost.dexdrip.models.BgReading.SPECIAL_FOLLOWER_PLACEHOLDER;

/**
 * jamorham
 *
 * Take a list of Nightscout entries and inject as BgReadings
 */

public class EntryProcessor {

    private static final String TAG = "NightscoutFollowEP";

    // A little ahead is normal clock drift. Further ahead means a clock is wrong.
    private static final long MAX_FUTURE_MS = Constants.MINUTE_IN_MS * 5;

    // Kept so that a wrongly dated reading is not taken as current once its time comes round
    @VisibleForTesting
    static final RememberedIds rejected = new RememberedIds("nsfollow-rejected-future-readings", 1500);

    static synchronized void processEntries(final List<Entry> entries, final boolean live) {

        if (entries == null) return;

        final Sensor sensor = Sensor.createDefaultIfMissing();
        final BgReading last = BgReading.last(true);
        final long previousTimestamp = last != null ? last.timestamp : 0;

        BgReading newest = null;
        boolean anyNew = false;

        for (final Entry entry : entries) {
            if (entry != null) {
                UserError.Log.d(TAG, "ENTRY: " + entry.toS());
                UserError.Log.d(TAG, "Glucose value: " + Unitized.unitized_string_static(entry.sgv));

                final long recordTimestamp = entry.getTimeStamp();
                if (recordTimestamp > 0) {
                    if (isRejected(entry, recordTimestamp, previousTimestamp)) continue;
                    // not tied to the current sensor, as older readings may belong to a previous one
                    final BgReading existing = BgReading.getForPreciseTimestamp(recordTimestamp, 10000, false);
                    if (existing == null) {
                        UserError.Log.d(TAG, "NEW NEW NEW New entry: " + entry.toS());

                        if (live) {
                            final BgReading bg = new BgReading();
                            bg.uuid = UUID.randomUUID().toString();
                            bg.timestamp = recordTimestamp;
                            bg.calculated_value = entry.sgv;
                            bg.raw_data = entry.unfiltered != 0 ? entry.unfiltered : SPECIAL_FOLLOWER_PLACEHOLDER;
                            bg.filtered_data = entry.filtered;
                            bg.noise = entry.noise + "";
                            // TODO need to handle slope??
                            bg.sensor = sensor;
                            bg.sensor_uuid = sensor.uuid;
                            bg.source_info = "Nightscout Follow";
                            bg.save();
                            anyNew = true;
                            if (newest == null || bg.timestamp > newest.timestamp) newest = bg;
                        }
                    }
                } else {
                    UserError.Log.e(TAG, "Could not parse a timestamp from: " + entry.toS());
                }

            } else {
                UserError.Log.d(TAG, "Entry is null");
            }
        }

        if (newest != null && newest.timestamp > previousTimestamp) {
            final BgReading bg = newest;
            Inevitable.task("entry-proc-post-pr", 500, () -> bg.postProcess(false));
        } else if (anyNew) {
            // only filled gaps: redraw, but don't announce an old reading as if it were current
            Home.staticRefreshBGCharts();
        }
    }

    private static boolean isRejected(final Entry entry, final long timestamp, final long previousTimestamp) {
        final String id = entry._id + "@" + timestamp;
        if (rejected.contains(id)) return true;
        final long limit = JoH.tsl() + MAX_FUTURE_MS;
        if (timestamp <= limit) return false;
        // If our own last reading is also in the future, this phone's clock may be the wrong one,
        // so the reading may still turn out to be good: skip it for now but don't remember it.
        if (previousTimestamp <= limit) rejected.add(id);
        if (JoH.ratelimit("nsfollow-future-reading", 3600)) {
            UserError.Log.wtf(TAG, "Ignoring a Nightscout reading dated in the future: " + JoH.dateTimeText(timestamp)
                    + ". Check the clock on the phone that uploads it.");
        }
        return true;
    }
}

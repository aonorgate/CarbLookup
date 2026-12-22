package com.eveningoutpost.dexdrip.cgm.nsfollow;

import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.utilitymodels.Inevitable;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;

/**
 * Fetch from Nightscout now, from the refresh icon next to "x minutes ago" on the home screen,
 * instead of waiting for the next scheduled poll. Only for Nightscout follower mode.
 */
public final class ManualRefresh {

    static final String RATE_LIMIT = "nsfollow-manual-refresh";
    static final int MIN_SECONDS_APART = 5;

    private ManualRefresh() {
    }

    public static boolean isAvailable() {
        return DexCollectionType.getDexCollectionType() == DexCollectionType.NSFollow;
    }

    /** Starts a fetch in the background. False if not in follower mode or asked again within a few seconds. */
    public static boolean request() {
        if (!isAvailable() || !JoH.ratelimit(RATE_LIMIT, MIN_SECONDS_APART)) return false;
        // let the scheduled poll and the treatment download run again straight away
        JoH.clearRatelimit("last-ns-follow-poll");
        JoH.clearRatelimit("nsfollow-treatment-download");
        Inevitable.task("NS-Follow-Manual", 100, () -> NightscoutFollow.work(true));
        return true;
    }
}

package com.eveningoutpost.dexdrip.cgm.nsfollow;

import androidx.annotation.StringRes;

import com.eveningoutpost.dexdrip.R;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;

/**
 * What last went wrong with each kind of Nightscout download, until that kind next succeeds.
 * The chart screen says it in plain words; the status page and the log keep the detail.
 */
final class ConnectionProblems {

    static final String ENTRIES = "entries";
    static final String TREATMENTS = "treatments";

    private static final Map<String, String> problems = new ConcurrentSkipListMap<>();

    private ConnectionProblems() {
    }

    static void failed(final String download, final String detail) {
        problems.put(download, detail == null ? "" : detail);
    }

    static void succeeded(final String download) {
        problems.remove(download);
    }

    static void clear() {
        problems.clear();
    }

    static Collection<String> details() {
        return problems.values();
    }

    /** The message for the chart screen, or 0 when all is well. */
    @StringRes
    static int message() {
        if (problems.isEmpty()) return 0;
        for (final String detail : problems.values()) {
            // answers, but not to us: trying again will not help
            if (detail.contains("successful: 401") || detail.contains("successful: 403")) {
                return R.string.nightscout_refused;
            }
        }
        return R.string.nightscout_unreachable;
    }
}

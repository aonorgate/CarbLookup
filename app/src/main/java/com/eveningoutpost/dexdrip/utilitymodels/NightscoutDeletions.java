package com.eveningoutpost.dexdrip.utilitymodels;

import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.models.DateUtil;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.models.UserError;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Removes treatments here that were deleted in Nightscout. Nightscout doesn't say what was deleted, so
 * this looks for recent ones it used to have and no longer lists, then asks for each by its id.
 * Only a clear "there is no such treatment" removes anything.
 */
public class NightscoutDeletions {

    private static final String TAG = "NightscoutDeletions";

    static final long WINDOW = 3 * Constants.DAY_IN_MS;
    static final int LIST_LIMIT = 1000;
    /** More than this at once is more likely a problem with the site than someone tidying up. */
    static final int MOST_AT_ONCE = 10;
    /** Without a date Nightscout only looks at the last four days, even for a particular uuid. */
    static final String ANY_DATE = "2000-01-01T00:00:00.000Z";

    private static final RememberedIds seen = new RememberedIds("nightscout-treatments-seen-there", 2000);

    /** Requests to one Nightscout site. Each gives the reply, or throws if there was no good one. */
    interface Site {
        String listSince(String created, int limit) throws IOException;

        String find(String id) throws IOException;
    }

    private NightscoutDeletions() {
    }

    /** Nightscout has this treatment, so if it goes missing later it was deleted. */
    static void seenThere(final String uuid) {
        seen.add(uuid);
    }

    /** @return true if anything was removed */
    static boolean check(final Site site) throws IOException, JSONException {
        final long since = JoH.tsl() - WINDOW;
        final List<Treatments> expected = new ArrayList<>();
        // not right up to the edge, where the two clocks may disagree
        for (final Treatments treatment : Treatments.latestForGraph(LIST_LIMIT, since + Constants.HOUR_IN_MS, JoH.tsl() + Constants.DAY_IN_MS)) {
            if (isExpectedThere(treatment)) expected.add(treatment);
        }
        if (expected.isEmpty()) return false;

        final JSONArray listed = new JSONArray(site.listSince(DateUtil.toISOString(since), LIST_LIMIT));
        if (listed.length() >= LIST_LIMIT) return false; // there may be more that we weren't given
        final Set<String> there = new HashSet<>();
        for (int i = 0; i < listed.length(); i++) {
            final JSONObject record = listed.getJSONObject(i);
            there.add(record.optString("_id"));
            there.add(record.optString("uuid"));
        }

        final List<Treatments> missing = new ArrayList<>();
        for (final Treatments treatment : expected) {
            if (!there.contains(treatment.uuid)) missing.add(treatment);
        }
        if (missing.isEmpty()) return false;
        if (missing.size() == expected.size() || missing.size() > MOST_AT_ONCE) {
            // an empty, new or restored site, rather than deletions
            UserError.Log.e(TAG, "Not removing anything: Nightscout lacks " + missing.size() + " of " + expected.size() + " treatments");
            return false;
        }

        boolean removed = false;
        for (final Treatments treatment : missing) {
            if (new JSONArray(site.find(treatment.uuid)).length() > 0) continue; // moved to another day
            final Treatments current = Treatments.byuuid(treatment.uuid);
            if (current == null || !isExpectedThere(current)) continue; // changed here while we were asking
            UserError.Log.ueh(TAG, "Removing treatment deleted in Nightscout: " + JoH.dateTimeText(current.timestamp)
                    + " Carbs: " + current.carbs + " Insulin: " + current.insulin);
            if (Home.get_show_wear_treatments()) UploaderQueue.newEntryForWatch("delete", current);
            current.delete(); // not the usual way, which would tell Nightscout to delete it
            removed = true;
        }
        return removed;
    }

    private static boolean isExpectedThere(final Treatments treatment) {
        return seen.contains(treatment.uuid) && !UploaderQueue.isTreatmentWaitingForNightscout(treatment.uuid);
    }
}

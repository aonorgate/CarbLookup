package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.DateUtil;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;

import org.json.JSONException;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Treatments deleted in Nightscout are removed here, and nothing else is. */
public class NightscoutDeletionsTest extends RobolectricTestWithConfig {

    private static int counter = 0;

    private final PretendSite site = new PretendSite();

    /** Has the records given, by id. */
    private static class PretendSite implements NightscoutDeletions.Site {
        final Map<String, String> records = new LinkedHashMap<>();
        final Map<String, String> outsideTheList = new LinkedHashMap<>();
        final List<String> asked = new ArrayList<>();
        String list = null;
        boolean findFails = false;

        @Override
        public String listSince(final String created, final int limit) {
            return list != null ? list : "[" + String.join(",", records.values()) + "]";
        }

        @Override
        public String find(final String id) throws IOException {
            asked.add(id);
            if (findFails) throw new IOException("Nightscout replied 502");
            final String record = records.containsKey(id) ? records.get(id) : outsideTheList.get(id);
            return record == null ? "[]" : "[" + record + "]";
        }
    }

    @Before
    public void startEmpty() {
        Treatments.delete_all();
    }

    /** A treatment that was added in Nightscout and downloaded. */
    private String fromNightscout(final long ago) throws Exception {
        final String id = String.format("%024x", 0xdef000 + counter++);
        final String record = "{\"_id\":\"" + id + "\",\"created_at\":\"" + DateUtil.toISOString(JoH.tsl() - ago) + "\",\"carbs\":" + (10 + counter) + "}";
        site.records.put(id, record);
        NightscoutTreatments.processTreatmentResponse("[" + record + "]");
        assertThat(Treatments.byuuid(id)).isNotNull();
        return id;
    }

    /** A dose typed on the phone, which Nightscout has since listed. */
    private String fromPhone(final long ago) throws Exception {
        final Treatments dose = Treatments.create(0, 3 + counter++, JoH.tsl() - ago);
        final String record = "{\"_id\":\"" + String.format("%024x", 0xaaa000 + counter) + "\",\"uuid\":\"" + dose.uuid + "\",\"enteredBy\":\"xdrip\",\"created_at\":\""
                + dose.created_at + "\",\"insulin\":" + dose.insulin + "}";
        site.records.put(dose.uuid, record);
        NightscoutTreatments.processTreatmentResponse("[" + record + "]");
        return dose.uuid;
    }

    private static boolean isHere(final String id) {
        return Treatments.byuuid(id) != null;
    }

    @Test
    public void nothingDeleted_nothingRemoved() throws Exception {
        final String a = fromNightscout(Constants.HOUR_IN_MS), b = fromPhone(2 * Constants.HOUR_IN_MS);

        assertThat(NightscoutDeletions.check(site)).isFalse();

        assertThat(isHere(a) && isHere(b)).isTrue();
        assertThat(site.asked).isEmpty();
    }

    @Test
    public void deletedThere_isRemovedHere_whereverItWasEntered() throws Exception {
        final String kept = fromNightscout(Constants.HOUR_IN_MS);
        final String theirs = fromNightscout(2 * Constants.HOUR_IN_MS), ours = fromPhone(3 * Constants.HOUR_IN_MS);
        site.records.remove(theirs);
        site.records.remove(ours);

        assertThat(NightscoutDeletions.check(site)).isTrue();

        assertThat(isHere(kept)).isTrue();
        assertThat(isHere(theirs) || isHere(ours)).isFalse();
    }

    @Test
    public void neverSeenThere_isKept() throws Exception {
        fromNightscout(Constants.HOUR_IN_MS);
        final String notUploaded = Treatments.create(0, 4, JoH.tsl() - 2 * Constants.HOUR_IN_MS).uuid;

        assertThat(NightscoutDeletions.check(site)).isFalse();

        assertThat(isHere(notUploaded)).isTrue();
    }

    @Test
    public void emptySite_removesNothing() throws Exception {
        final String a = fromNightscout(Constants.HOUR_IN_MS), b = fromPhone(2 * Constants.HOUR_IN_MS);
        site.records.clear();

        assertThat(NightscoutDeletions.check(site)).isFalse();

        assertThat(isHere(a) && isHere(b)).isTrue();
    }

    @Test
    public void manyMissingAtOnce_removesNothing() throws Exception {
        fromNightscout(Constants.HOUR_IN_MS);
        final List<String> gone = new ArrayList<>();
        for (int i = 0; i <= NightscoutDeletions.MOST_AT_ONCE; i++) {
            gone.add(fromNightscout((2 + i) * Constants.HOUR_IN_MS));
        }
        site.records.keySet().removeAll(gone);

        assertThat(NightscoutDeletions.check(site)).isFalse();

        for (final String id : gone) assertThat(isHere(id)).isTrue();
    }

    @Test
    public void movedToAnEarlierDay_isKept() throws Exception {
        fromNightscout(Constants.HOUR_IN_MS);
        final String moved = fromNightscout(2 * Constants.HOUR_IN_MS);
        site.outsideTheList.put(moved, site.records.remove(moved));

        assertThat(NightscoutDeletions.check(site)).isFalse();

        assertThat(site.asked).containsExactly(moved);
        assertThat(isHere(moved)).isTrue();
    }

    @Test
    public void noClearAnswer_removesNothing() throws Exception {
        fromNightscout(Constants.HOUR_IN_MS);
        final String missing = fromNightscout(2 * Constants.HOUR_IN_MS);
        site.records.remove(missing);

        site.findFails = true;
        try {
            NightscoutDeletions.check(site);
            throw new AssertionError("should have failed");
        } catch (IOException expected) {
            // the caller logs it
        }
        site.list = "{\"status\":401}";
        try {
            NightscoutDeletions.check(site);
            throw new AssertionError("should have failed");
        } catch (JSONException expected) {
            // not a list
        }

        assertThat(isHere(missing)).isTrue();
    }

    @Test
    public void olderThanTheListCovers_isKept() throws Exception {
        fromNightscout(Constants.HOUR_IN_MS);
        final String old = fromNightscout(NightscoutDeletions.WINDOW + Constants.HOUR_IN_MS);
        site.records.remove(old);

        assertThat(NightscoutDeletions.check(site)).isFalse();

        assertThat(isHere(old)).isTrue();
    }

    @Test
    public void impossibleAmounts_areNotAccepted() throws Exception {
        final String when = DateUtil.toISOString(JoH.tsl() - Constants.HOUR_IN_MS);
        NightscoutTreatments.processTreatmentResponse("[{\"_id\":\"" + String.format("%024x", 1) + "\",\"created_at\":\"" + when + "\",\"insulin\":-5,\"carbs\":10},"
                + "{\"_id\":\"" + String.format("%024x", 2) + "\",\"created_at\":\"" + when + "\",\"insulin\":500}]");

        assertThat(isHere(String.format("%024x", 1)) || isHere(String.format("%024x", 2))).isFalse();
        assertThat(Treatments.pushTreatmentFromJson("{\"timestamp\":" + JoH.tsl() + ",\"insulin\":-2,\"carbs\":0,\"uuid\":\"x\"}")).isFalse();
        assertThat(Treatments.isPossible(Double.NaN, 1) || Treatments.isPossible(1, Double.NaN)).isFalse();
        assertThat(Treatments.isPossible(-10, 0) && Treatments.isPossible(60, 66)).isTrue();
    }
}

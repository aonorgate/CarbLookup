package com.eveningoutpost.dexdrip.cgm.nsfollow;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.cgm.nsfollow.messages.Entry;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Inevitable;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;

/** Readings dated in the future, and readings which reach Nightscout late. */
public class EntryProcessorTest extends RobolectricTestWithConfig {

    private static final String POST_PROCESS = "entry-proc-post-pr";

    @Before
    public void startEmpty() {
        BgReading.deleteALL();
        EntryProcessor.rejected.clear();
        Inevitable.kill(POST_PROCESS);
    }

    @After
    public void tidy() {
        startEmpty();
        Sensor.deleteAll(); // processing creates one, which other test classes would see
    }

    private static Entry entry(final String id, final long timestamp, final int sgv) {
        final Entry entry = new Entry();
        entry._id = id;
        entry.date = timestamp;
        entry.sgv = sgv;
        return entry;
    }

    @Test
    public void futureReading_isIgnored_andGoodOnesStillArrive() {
        final long now = JoH.tsl();

        EntryProcessor.processEntries(Arrays.asList(
                entry("ahead", now + Constants.HOUR_IN_MS, 200), entry("good", now - 1000, 100)), true);

        assertThat(BgReading.latest(10, true)).hasSize(1);
        assertThat(BgReading.last(true).calculated_value).isEqualTo(100.0);
        // remembered, so that it isn't taken as current when that time comes
        assertThat(EntryProcessor.rejected.contains("ahead@" + (now + Constants.HOUR_IN_MS))).isTrue();
    }

    @Test
    public void slightlyFastClock_isAccepted() {
        EntryProcessor.processEntries(Arrays.asList(entry("a", JoH.tsl() + Constants.MINUTE_IN_MS, 100)), true);

        assertThat(BgReading.last(true)).isNotNull();
    }

    @Test
    public void rejectedReading_isNeverAcceptedLater() {
        final long when = JoH.tsl() - 1000;
        EntryProcessor.rejected.add("old@" + when);

        EntryProcessor.processEntries(Arrays.asList(entry("old", when, 100)), true);

        assertThat(BgReading.last(true)).isNull();
    }

    @Test
    public void lateReading_fillsTheGap_withoutBeingAnnounced() {
        final long now = JoH.tsl();
        EntryProcessor.processEntries(Arrays.asList(entry("new", now, 100)), true);
        assertThat(Inevitable.waiting(POST_PROCESS)).isTrue();
        Inevitable.kill(POST_PROCESS);

        EntryProcessor.processEntries(Arrays.asList(entry("new", now, 100), entry("late", now - 600_000, 90)), true);

        assertThat(BgReading.latest(10, true)).hasSize(2);
        assertThat(BgReading.last(true).timestamp).isEqualTo(now);
        assertThat(Inevitable.waiting(POST_PROCESS)).isFalse();
    }
}

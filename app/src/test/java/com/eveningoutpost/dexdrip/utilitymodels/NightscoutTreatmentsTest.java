package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.DateUtil;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;

import org.junit.Before;
import org.junit.Test;

/** Treatments downloaded from Nightscout. */
public class NightscoutTreatmentsTest extends RobolectricTestWithConfig {

    private static int counter = 0;
    private String id; // new for each test, as deleted ones are remembered

    @Before
    public void startEmpty() {
        Treatments.delete_all();
        id = String.format("%024x", 0xabc000 + counter++);
    }

    private static String record(final String id, final long when, final String fields) {
        return "{\"_id\":\"" + id + "\",\"created_at\":\"" + DateUtil.toISOString(when) + "\"," + fields + "}";
    }

    private static boolean download(final String... records) throws Exception {
        return NightscoutTreatments.processTreatmentResponse("[" + String.join(",", records) + "]");
    }

    @Test
    public void badRecords_doNotStopTheOnesAfterThem() throws Exception {
        final long now = JoH.tsl();

        download("{\"carbs\":10}", "{\"_id\":\"nodate\",\"carbs\":10}", "null",
                record("ahead", now + 3 * Constants.HOUR_IN_MS, "\"carbs\":10"),
                record(id, now - 60_000, "\"carbs\":20"));

        assertThat(Treatments.byuuid(id).carbs).isEqualTo(20.0);
        assertThat(Treatments.byuuid("ahead")).isNull();
    }

    @Test
    public void clearedTreatment_isRemoved() throws Exception {
        final long when = JoH.tsl() - 60_000;
        download(record(id, when, "\"carbs\":20,\"insulin\":3"));
        assertThat(Treatments.byuuid(id)).isNotNull();

        assertThat(download(record(id, when, "\"carbs\":0,\"insulin\":null,\"notes\":\"\""))).isTrue();

        assertThat(Treatments.byuuid(id)).isNull();
    }

    @Test
    public void unreadableAmount_doesNotRemoveTheTreatment() throws Exception {
        final long when = JoH.tsl() - 60_000;
        download(record(id, when, "\"insulin\":3"));

        download(record(id, when, "\"insulin\":\"three\""));

        assertThat(Treatments.byuuid(id).insulin).isEqualTo(3.0);
    }

    @Test
    public void changedNote_replacesTheOldOne() throws Exception {
        final long when = JoH.tsl() - 60_000;
        download(record(id, when, "\"carbs\":20,\"notes\":\"Toast\""));

        download(record(id, when, "\"carbs\":20,\"notes\":\"Porridge\""));

        assertThat(Treatments.byuuid(id).notes).isEqualTo("Porridge");
    }

    @Test
    public void changedCarbs_keepTheNote() throws Exception {
        final long when = JoH.tsl() - 60_000;
        download(record(id, when, "\"carbs\":20,\"notes\":\"Toast\""));

        download(record(id, when, "\"carbs\":30,\"notes\":\"Toast\""));

        assertThat(Treatments.byuuid(id).carbs).isEqualTo(30.0);
        assertThat(Treatments.byuuid(id).notes).isEqualTo("Toast");
    }

    @Test
    public void treatmentDeletedHere_doesNotComeBack() throws Exception {
        final String record = record(id, JoH.tsl() - 60_000, "\"carbs\":20");
        download(record);
        Treatments.delete_by_uuid(id, true);

        assertThat(download(record)).isFalse();

        assertThat(Treatments.byuuid(id)).isNull();
    }

    @Test
    public void rememberedIds_surviveARestart_andDropTheOldest() {
        final RememberedIds ids = new RememberedIds("remembered-ids-test", 2);
        ids.clear();
        ids.add("a");
        ids.add("b");
        ids.add("c");

        final RememberedIds reloaded = new RememberedIds("remembered-ids-test", 2);
        assertThat(reloaded.contains("a")).isFalse();
        assertThat(reloaded.contains("b")).isTrue();
        assertThat(reloaded.contains("c")).isTrue();
    }
}

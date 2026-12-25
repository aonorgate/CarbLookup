package com.eveningoutpost.dexdrip.carblookup;

import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.LONG_ACTING;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.MINUTE;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.RAPID;
import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.models.InsulinInjection;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class RapidDosesTest extends RobolectricTestWithConfig {

    private final long now = JoH.tsl();

    @Before
    public void clear() {
        MealHistoryFixture.reset();
    }

    @After
    public void restoreSettings() {
        MealHistoryFixture.restore();
    }

    private double unitsInLastHour() {
        return RapidDoses.total(RapidDoses.between(now - 60 * MINUTE, now));
    }

    @Test
    public void countsOnlyDosesInTheWindow() {
        MealHistoryFixture.dose(now - 61 * MINUTE, 3, RAPID);
        MealHistoryFixture.dose(now - 60 * MINUTE, 4, RAPID);
        MealHistoryFixture.dose(now - MINUTE, 2, RAPID);
        final List<RapidDoses.Dose> doses = RapidDoses.between(now - 60 * MINUTE, now);
        assertThat(doses).hasSize(2);
        assertThat(doses.get(0).units).isEqualTo(4.0);
        assertThat(RapidDoses.total(doses)).isEqualTo(6.0);
    }

    @Test
    public void longActingNeverCounts() {
        MealHistoryFixture.dose(now - MINUTE, 14, LONG_ACTING);
        assertThat(RapidDoses.between(now - 60 * MINUTE, now)).isEmpty();
    }

    @Test
    public void rapidAndLongActingInOneTreatment_countsTheRapidPart() {
        Treatments.create(0, 20, Arrays.asList(
                new InsulinInjection(InsulinManager.getProfile(RAPID), 6),
                new InsulinInjection(InsulinManager.getProfile(LONG_ACTING), 14)), now - MINUTE, "mixed");
        assertThat(unitsInLastHour()).isEqualTo(6.0);
    }

    @Test
    public void unknownInsulinCountsAsRapid() {
        Treatments.create(0, 5, Arrays.asList(new InsulinInjection(null, 5)), now - MINUTE, "unknown");
        assertThat(unitsInLastHour()).isEqualTo(5.0);
    }

    @Test
    public void unnamedInsulinCountsAsRapid() {
        final Treatments treatment = new Treatments();
        treatment.timestamp = now - MINUTE;
        treatment.insulin = 3;
        treatment.uuid = "unnamed";
        treatment.save();
        assertThat(unitsInLastHour()).isEqualTo(3.0);
    }

    @Test
    public void carbsAloneAreNotADose() {
        Treatments.create(40, 0, null, now - MINUTE, "carbs");
        assertThat(RapidDoses.between(now - 60 * MINUTE, now)).isEmpty();
    }

    @Test
    public void noticesPenScans() {
        final Treatments scanned = MealHistoryFixture.dose(now - MINUTE, 6, RAPID);
        scanned.enteredBy = "xDrip NFC scan @ 12:00";
        scanned.save();
        assertThat(RapidDoses.between(now - 60 * MINUTE, now).get(0).fromPenScan).isTrue();
    }
}

package com.eveningoutpost.dexdrip.models;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.List;

/** A dose whose insulin name xDrip does not know, e.g. from another app through Nightscout. */
public class TreatmentsUnknownInsulinTest extends RobolectricTestWithConfig {

    @Before
    public void startEmpty() {
        Treatments.delete_all();
        InsulinManager.getDefaultInstance();
        Pref.setBoolean("multiple_insulin_types", true);
    }

    @After
    public void tidy() {
        Treatments.delete_all();
        Pref.removeItem("multiple_insulin_types");
    }

    private static double highestIob() {
        final List<Iob> iobs = Treatments.ioBForGraph_new(JoH.tsl() - 3_600_000);
        double highest = 0;
        for (final Iob iob : iobs) highest = Math.max(highest, iob.iob);
        return highest;
    }

    @Test
    public void unknownInsulin_countsAsBolus() {
        final long when = JoH.tsl() - 600_000;
        Treatments.create(0, 4, when, "known-dose");
        final double known = highestIob();
        assertThat(known).isGreaterThan(0.0);
        Treatments.delete_all();

        final Treatments dose = Treatments.create(0, 4, when, "unknown-dose");
        dose.setInsulinJSON("[{\"insulin\":\"NoSuchInsulin\",\"units\":4.0}]");
        dose.save();

        assertThat(highestIob()).isWithin(0.001).of(known);
        final Treatments loaded = Treatments.byuuid("unknown-dose");
        assertThat(loaded.isBasalOnly()).isFalse();
        assertThat(loaded.getInsulinInjectionsShortString()).contains("NoSuchInsulin");
        assertThat(loaded.notes).isNull();
    }
}

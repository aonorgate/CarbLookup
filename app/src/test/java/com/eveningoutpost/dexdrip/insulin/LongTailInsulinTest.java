package com.eveningoutpost.dexdrip.insulin;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.InsulinInjection;
import com.eveningoutpost.dexdrip.models.Iob;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import com.activeandroid.query.Delete;
import com.google.gson.JsonObject;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class LongTailInsulinTest extends RobolectricTestWithConfig {

    private Insulin novorapid;

    @Before
    public void load() {
        InsulinManager.getDefaultInstance();
        novorapid = InsulinManager.getProfile("Novorapid");
        Pref.setBoolean("multiple_insulin_types", true);
        Pref.setBoolean(LongTailInsulin.PREF_LONG_CURVE, false);
        new Delete().from(Treatments.class).execute();
    }

    @After
    public void reset() {
        Pref.setBoolean("multiple_insulin_types", false);
        Pref.setBoolean(LongTailInsulin.PREF_LONG_CURVE, false);
        new Delete().from(Treatments.class).execute();
    }

    @Test
    public void off_isExactlyTheOriginalCurve() {
        final Insulin original = original();
        assertThat(novorapid).isInstanceOf(LongTailInsulin.class);
        assertThat(novorapid.getMaxEffect()).isEqualTo(180);
        for (long t = -10; t <= 400; t++) {
            assertThat(novorapid.calculateIOB(t)).isEqualTo(original.calculateIOB(t));
            assertThat(novorapid.calculateActivity(t)).isEqualTo(original.calculateActivity(t));
        }
    }

    @Test
    public void on_countsForSixHours_andOnlyFalls() {
        Pref.setBoolean(LongTailInsulin.PREF_LONG_CURVE, true);
        assertThat(novorapid.getMaxEffect()).isEqualTo(360);
        assertThat(novorapid.calculateIOB(-1)).isEqualTo(0.0);
        assertThat(novorapid.calculateIOB(0)).isWithin(1e-9).of(1);
        assertThat(novorapid.calculateIOB(120)).isWithin(0.005).of(0.45);
        assertThat(novorapid.calculateIOB(180)).isWithin(0.005).of(0.208);
        assertThat(novorapid.calculateIOB(359)).isWithin(0.001).of(0);
        assertThat(novorapid.calculateIOB(360)).isEqualTo(0.0);
        for (long t = 1; t <= 360; t++) {
            assertThat(novorapid.calculateIOB(t)).isAtMost(novorapid.calculateIOB(t - 1));
        }
    }

    @Test
    public void on_activityPeaksAt75_andAddsUpToTheWholeDose() {
        Pref.setBoolean(LongTailInsulin.PREF_LONG_CURVE, true);
        double total = 0;
        long peak = 0;
        for (long t = 0; t < 360; t++) {
            total += novorapid.calculateActivity(t);
            if (novorapid.calculateActivity(t) > novorapid.calculateActivity(peak)) peak = t;
            // what is used up in a minute is what leaves insulin on board
            assertThat(novorapid.calculateIOB(t) - novorapid.calculateIOB(t + 1))
                    .isWithin(1e-4).of((novorapid.calculateActivity(t) + novorapid.calculateActivity(t + 1)) / 2);
        }
        assertThat(peak).isEqualTo(75);
        assertThat(total).isWithin(0.001).of(1);
    }

    @Test
    public void on_changesNoOtherInsulin() {
        final List<Double> before = others();
        Pref.setBoolean(LongTailInsulin.PREF_LONG_CURVE, true);
        assertThat(others()).isEqualTo(before);
        assertThat(new InsulinInjection(novorapid, 5).isBasal()).isFalse();
    }

    @Test
    public void insulinOnBoard_followsTheSetting_forDosesAlreadyLogged() {
        final long now = JoH.tsl();
        final long given = now - 200 * Constants.MINUTE_IN_MS;
        final Treatments dose = Treatments.create(0, 5, new ArrayList<>(Collections.singletonList(
                new InsulinInjection(novorapid, 5))), given);
        assertThat(dose).isNotNull();
        assertThat(iobAt(now)).isEqualTo(0.0);
        Pref.setBoolean(LongTailInsulin.PREF_LONG_CURVE, true);
        assertThat(iobAt(now)).isWithin(0.1).of(5 * novorapid.calculateIOB(200));
        Pref.setBoolean(LongTailInsulin.PREF_LONG_CURVE, false);
        assertThat(iobAt(now)).isEqualTo(0.0);
    }

    private static double iobAt(final long when) {
        final List<Iob> all = Treatments.ioBForGraph_new(when - Constants.DAY_IN_MS);
        double iob = 0;
        if (all != null) {
            for (final Iob slot : all) {
                if (Math.abs(slot.timestamp - when) <= 150_000) iob = Math.max(iob, slot.iob);
            }
        }
        return iob;
    }

    private List<Double> others() {
        final List<Double> values = new ArrayList<>();
        for (final Insulin insulin : InsulinManager.getAllProfiles()) {
            if (insulin == novorapid) continue;
            values.add((double) insulin.getMaxEffect());
            for (long t = 0; t < 2600; t += 7) {
                values.add(insulin.calculateIOB(t));
                values.add(insulin.calculateActivity(t));
            }
        }
        return values;
    }

    private static Insulin original() {
        final JsonObject curve = new JsonObject();
        curve.addProperty("onset", "10");
        curve.addProperty("peak", "75");
        curve.addProperty("duration", "180");
        return new LinearTrapezoidInsulin("x", "x", new ArrayList<>(), "U100", curve);
    }
}

package com.eveningoutpost.dexdrip.stats;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.models.InsulinInjection;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;

import org.junit.Before;
import org.junit.Test;

import java.util.Collections;

/** Average insulin by type and carbs a day. */
public class DailyTotalsTest extends RobolectricTestWithConfig {

    private long today;

    @Before
    public void startEmpty() {
        Treatments.delete_all();
        InsulinManager.getDefaultInstance();
        today = DBSearchUtil.getTodayTimestamp();
    }

    private static void dose(final String insulin, final double units, final long when) {
        Treatments.create(0, units, Collections.singletonList(new InsulinInjection(InsulinManager.getProfile(insulin), units)), when);
    }

    @Test
    public void insulins_areKeptApart_andOnlyLoggedFullDaysCount() {
        final long noon = 12 * Constants.HOUR_IN_MS;
        for (int day = 1; day <= 2; day++) {
            final long when = today - day * Constants.DAY_IN_MS + noon;
            dose("Novorapid", 4 * day, when);
            dose("Semglee", 14, when + 60_000);
            Treatments.create(60, 0, when + 120_000);
        }
        dose("Novorapid", 50, today + 1); // an unfinished day

        final DailyTotals totals = DailyTotals.between(today - 7 * Constants.DAY_IN_MS, today + 1000, "Insulin");

        assertThat(totals.days).isEqualTo(2);
        assertThat(totals.insulin).containsExactly("Novorapid", 6.0, "Semglee", 14.0);
        assertThat(totals.carbs).isEqualTo(60.0);
        assertThat(totals.lines("Carbs")).isEqualTo("Novorapid: 6 u\nSemglee: 14 u\nCarbs: 60 g");
    }

    @Test
    public void todayAlone_isCounted() {
        dose("Novorapid", 5, today + 1);

        assertThat(DailyTotals.between(today, today + 1000, "Insulin").insulin).containsExactly("Novorapid", 5.0);
    }

    @Test
    public void nothingLogged_isNotAnAverage() {
        final DailyTotals totals = DailyTotals.between(today - Constants.DAY_IN_MS, today, "Insulin");

        assertThat(totals.days).isEqualTo(0);
        assertThat(totals.lines("Carbs")).isEmpty();
    }
}

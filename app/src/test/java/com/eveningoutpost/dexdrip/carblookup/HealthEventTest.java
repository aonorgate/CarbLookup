package com.eveningoutpost.dexdrip.carblookup;

import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.DAY;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.HOUR;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.MINUTE;
import static com.google.common.truth.Truth.assertThat;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.PhoneKeypadInputActivity;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.HealthEvent.Effort;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.carblookup.link.LoggedEntry;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.UndoRedo;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;

import java.util.List;

public class HealthEventTest extends RobolectricTestWithConfig {

    private final long now = JoH.tsl();
    private Context context;

    @Before
    public void start() {
        MealHistoryFixture.reset();
        context = RuntimeEnvironment.getApplication();
    }

    @After
    public void restoreSettings() {
        MealHistoryFixture.restore();
    }

    @Test
    public void notes_readBackAsTheSameEvent() {
        for (final HealthEvent event : new HealthEvent[]{HealthEvent.exercise(Effort.HARD, 45, now),
                HealthEvent.illness(1, now), HealthEvent.illness(3, now), HealthEvent.alcohol(1, now), HealthEvent.alcohol(4, now)}) {
            final HealthEvent read = HealthEvent.parse(event.note(), now);
            assertThat(read.type).isEqualTo(event.type);
            assertThat(read.effort).isEqualTo(event.effort);
            assertThat(read.amount).isEqualTo(event.amount);
            assertThat(read.affectsUntil()).isEqualTo(event.affectsUntil());
        }
        assertThat(HealthEvent.parse("Lunch → Exercise: light, 30 min → felt fine", now).amount).isEqualTo(30);
    }

    @Test
    public void otherNotes_areNotEvents() {
        for (final String note : new String[]{null, "", "Exercise", "Exercise: later", "Exercise: light, 0 min", "Exercise: light, 999 min",
                "Illness: 40 days", "Alcohol: none", "NoExercise: light, 30 min"}) {
            assertThat(HealthEvent.parse(note, now)).isNull();
        }
    }

    @Test
    public void effects_lastLongerThanTheEvent() {
        assertThat(HealthEvent.exercise(Effort.HARD, 60, now).affectsUntil()).isEqualTo(now + 25 * HOUR);
        assertThat(HealthEvent.exercise(Effort.MODERATE, 60, now).affectsUntil()).isEqualTo(now + 13 * HOUR);
        assertThat(HealthEvent.exercise(Effort.LIGHT, 60, now).affectsUntil()).isEqualTo(now + 7 * HOUR);
        assertThat(HealthEvent.alcohol(2, now).affectsUntil()).isEqualTo(now + 26 * HOUR);
        assertThat(HealthEvent.illness(2, now).affectsUntil()).isEqualTo(now + 2 * DAY);
    }

    @Test
    public void anEvent_isAnEntryOfItsOwn_evenBesideADose() {
        final Treatments dose = MealHistoryFixture.dose(now - MINUTE, 5, MealHistoryFixture.RAPID);
        final LoggedEntry saved = HealthEvent.alcohol(2, now).save();
        assertThat(saved.uuid).isNotEqualTo(dose.uuid);
        assertThat(Treatments.byuuid(dose.uuid).notes).isNull();
        assertThat(HealthEvent.affecting(now, now + 1)).hasSize(1);

        assertThat(UndoRedo.undoTreatment(saved.uuid)).isTrue();
        assertThat(HealthEvent.affecting(now, now + 1)).isEmpty();
    }

    @Test
    public void cautions_showOnlyWhileTheyMatter() {
        assertThat(HealthEvent.cautions(context, now)).isEmpty();
        HealthEvent.exercise(Effort.HARD, 30, now - 10 * HOUR).save();
        HealthEvent.exercise(Effort.LIGHT, 30, now - 2 * HOUR).save();
        HealthEvent.illness(7, now - 6 * DAY).save();
        HealthEvent.alcohol(1, now - 2 * DAY).save();
        final String[] lines = HealthEvent.cautions(context, now).split("\n");
        assertThat(lines).hasLength(2);
        assertThat(lines[0]).contains(ClockTime.format(now - 10 * HOUR + 30 * MINUTE + 24 * HOUR)); // the later of the two
        assertThat(lines[1]).startsWith("Illness");
        assertThat(HealthEvent.cautions(context, now + 2 * DAY)).isEmpty();
    }

    @Test
    public void thePage_logsNothingUntilAnAmountIsChosen() {
        final HealthEventActivity page = Robolectric.buildActivity(HealthEventActivity.class).setup().get();
        final Button log = page.findViewById(R.id.eventLogButton);
        assertThat(log.isEnabled()).isFalse();
        page.findViewById(R.id.eventHard).performClick();
        page.findViewById(R.id.eventAmount3).performClick();
        assertThat(log.getText().toString()).contains("Exercise: hard, 45 min");
        page.findViewById(R.id.eventAlcohol).performClick();
        assertThat(log.isEnabled()).isFalse(); // 45 of something else
        assertThat(page.findViewById(R.id.eventEfforts).getVisibility()).isEqualTo(View.GONE);
        page.findViewById(R.id.eventAmount2).performClick();
        log.performClick();
        log.performClick();
        final List<Treatments> all = Treatments.latest(10);
        assertThat(all).hasSize(1);
        assertThat(all.get(0).notes).isEqualTo("Alcohol: 2 drinks");
        assertThat(page.isFinishing()).isTrue();
    }

    @Test
    public void theDoseWindow_warns_whicheverWayItIsOpened() {
        HealthEvent.exercise(Effort.MODERATE, 45, now - HOUR).save();
        final TextView main = Robolectric.buildActivity(PhoneKeypadInputActivity.class).setup().get().findViewById(R.id.entryCautions);
        assertThat(main.getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(main.getText().toString()).startsWith("Exercise: lows more likely until");
        final Intent doseOnly = new Intent().putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_ONLY, true);
        final TextView forMeal = Robolectric.buildActivity(PhoneKeypadInputActivity.class, doseOnly).setup().get().findViewById(R.id.entryCautions);
        assertThat(forMeal.getText().toString()).startsWith("Exercise: lows more likely until");
    }

    @Test
    public void theClinicReport_isToldAboutEvents() {
        HealthEvent.illness(3, now - 4 * DAY).save();
        assertThat(ClinicReportLoader.load(context, new ClinicDetails(), now).events).hasSize(1);
    }
}

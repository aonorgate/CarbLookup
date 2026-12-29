package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import org.junit.Test;

import java.util.function.Consumer;

/** On made-up patients whose real ratios are known. */
public class RatioEstimateTest {

    private static final int PATIENTS = 60;

    private int shown, close;

    private void estimate(final int days, final Consumer<MadeUpPatient.Habits> change) {
        shown = close = 0;
        for (int p = 0; p < PATIENTS; p++) {
            final MadeUpPatient.Habits habits = new MadeUpPatient.Habits();
            habits.days = days;
            change.accept(habits);
            final MadeUpPatient patient = new MadeUpPatient(p, habits);
            final RatioEstimate estimate = RatioEstimate.of(patient.input);
            for (int m = 0; m < RatioEstimate.MEALS; m++) {
                final RatioEstimate.Ratio ratio = estimate.ratios[m];
                if (ratio == null) {
                    assertThat(estimate.why[m]).isNotNull();
                    continue;
                }
                shown++;
                if (Math.abs(ratio.gramsPerUnit / patient.ratios[m] - 1) <= 0.2) close++;
                assertThat(ratio.low).isAtMost(ratio.gramsPerUnit * 1.2);
                assertThat(ratio.high).isAtLeast(ratio.gramsPerUnit * 0.8);
            }
        }
    }

    private void assertNineInTenClose(final int fewest) {
        assertWithMessage("shown").that(shown).isAtLeast(fewest);
        assertWithMessage("close of " + shown).that(close).isAtLeast((int) Math.ceil(shown * 0.9));
    }

    @Test
    public void ninetyDays_shownRatiosAreCloseToTheTruth() {
        estimate(90, habits -> { });
        assertNineInTenClose(60);
    }

    @Test
    public void thirtyDays_shownRatiosAreCloseToTheTruth() {
        estimate(30, habits -> { });
        assertNineInTenClose(40);
    }

    @Test
    public void entriesNeverLogged_shownRatiosAreStillCloseToTheTruth() {
        estimate(90, habits -> {
            habits.missedDoses = 0.1;
            habits.missedSnacks = 0.3;
            habits.missedCorrections = 0.3;
        });
        assertNineInTenClose(40);
    }

    @Test
    public void aQuarterOfDosesNeverLogged_shownRatiosAreStillCloseToTheTruth() {
        estimate(90, habits -> habits.missedDoses = habits.missedCorrections = 0.25);
        assertNineInTenClose(30);
    }

    @Test
    public void tooFewDays_showsNothing() {
        estimate(20, habits -> { });
        assertThat(shown).isEqualTo(0);
    }

    @Test
    public void noDoses_showsNothing() {
        estimate(90, habits -> habits.noDoses = true);
        assertThat(shown).isEqualTo(0);
    }

    @Test
    public void oneRepeatedMeal_showsNothing() {
        estimate(90, habits -> habits.oneRepeatedMeal = true);
        assertThat(shown).isEqualTo(0);
    }

    @Test
    public void agreedCorrectionFarFromTheReadings_showsNothingAndSaysWhy() {
        for (int p = 0; p < 10; p++) {
            final MadeUpPatient patient = new MadeUpPatient(p, new MadeUpPatient.Habits());
            patient.input.agreedCorrection = patient.insulinEffect * 2.5;
            final RatioEstimate estimate = RatioEstimate.of(patient.input);
            assertThat(estimate.disagreesWithCorrection).isTrue();
            for (final RatioEstimate.Ratio ratio : estimate.ratios) assertThat(ratio).isNull();
        }
    }

    @Test
    public void theSameDataAlwaysGivesTheSameAnswer() {
        final MadeUpPatient patient = new MadeUpPatient(3, new MadeUpPatient.Habits());
        final RatioEstimate first = RatioEstimate.of(patient.input), second = RatioEstimate.of(patient.input);
        for (int m = 0; m < RatioEstimate.MEALS; m++) {
            assertThat(first.why[m]).isEqualTo(second.why[m]);
            if (first.ratios[m] != null) assertThat(first.ratios[m].low).isEqualTo(second.ratios[m].low);
        }
    }

    @Test
    public void nothingAtAll_showsNothing() {
        final RatioEstimate estimate = RatioEstimate.of(new RatioEstimate.Input());
        for (final RatioEstimate.Ratio ratio : estimate.ratios) assertThat(ratio).isNull();
    }

    @Test
    public void insulinIsUsedUpOverSixHours() {
        assertThat(RatioEstimate.insulinAbsorbed(0)).isEqualTo(0.0);
        assertThat(RatioEstimate.insulinAbsorbed(180)).isWithin(0.08).of(0.77);
        assertThat(RatioEstimate.insulinAbsorbed(359)).isWithin(0.001).of(1);
        assertThat(RatioEstimate.insulinAbsorbed(360)).isEqualTo(1.0);
    }

    @Test
    public void timeAffectedByEvents_isNotUsed() {
        final MadeUpPatient patient = new MadeUpPatient(1, new MadeUpPatient.Habits());
        // two days in every seven are affected, and glucose is far higher during them
        patient.input.unusual = new long[26];
        for (int week = 0; week < 13; week++) {
            patient.input.unusual[2 * week] = MadeUpPatient.START + week * 7 * MadeUpPatient.DAY;
            patient.input.unusual[2 * week + 1] = patient.input.unusual[2 * week] + 2 * MadeUpPatient.DAY;
        }
        final double before = RatioEstimate.of(patient.input).insulinEffect;
        for (int i = 0; i < patient.input.readingTimes.length; i++) {
            final long intoWeek = (patient.input.readingTimes[i] - MadeUpPatient.START) % (7 * MadeUpPatient.DAY);
            if (intoWeek > MadeUpPatient.DAY / 2 && intoWeek < MadeUpPatient.DAY) patient.input.mmol[i] += 5;
        }
        assertThat(RatioEstimate.of(patient.input).insulinEffect).isEqualTo(before);
        patient.input.unusual = new long[0];
        assertThat(RatioEstimate.of(patient.input).insulinEffect).isNotEqualTo(before);
    }
}

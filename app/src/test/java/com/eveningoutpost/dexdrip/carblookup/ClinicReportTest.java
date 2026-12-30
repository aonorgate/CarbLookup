package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.stats.BgReadingStats;

import org.junit.Before;
import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;
import java.util.function.LongToDoubleFunction;

public class ClinicReportTest {

    private static final long MINUTE = 60_000L, HOUR = 60 * MINUTE;
    private static final TimeZone LONDON = TimeZone.getTimeZone("Europe/London");
    private static final int BREAKFAST = 0, LUNCH = 1, DINNER = 2, SNACK = 3;

    private ClinicReport.Data data;

    @Before
    public void start() {
        data = new ClinicReport.Data();
        data.zone = LONDON;
        data.now = at(2026, 12, 20, 12, 0);
    }

    private static long at(final int year, final int month, final int day, final int hour, final int minute) {
        final Calendar calendar = Calendar.getInstance(LONDON);
        calendar.clear();
        calendar.set(year, month - 1, day, hour, minute);
        return calendar.getTimeInMillis();
    }

    private static long december(final int day, final int hour, final int minute) {
        return at(2026, 12, day, hour, minute);
    }

    private void readings(final long from, final long to, final LongToDoubleFunction mmol) {
        for (long t = from; t < to; t += 5 * MINUTE) {
            final BgReadingStats reading = new BgReadingStats();
            reading.timestamp = t;
            reading.calculated_value = mmol.applyAsDouble(t) * data.mgdlPerMmol;
            data.readings.add(reading);
        }
    }

    private ClinicReport tenDaysAtSeven() {
        readings(december(11, 0, 0), data.now, t -> 7);
        return ClinicReport.from(data);
    }

    private void carbs(final long time, final double grams, final int meal) {
        data.carbs.add(new ClinicReport.Carbs(time, grams, meal));
    }

    private void rapid(final long time, final double units) {
        data.rapid.add(new ClinicReport.Dose(time, units, "Novorapid"));
    }

    private void basal(final long time, final double units) {
        data.basal.add(new ClinicReport.Dose(time, units, "Semglee"));
    }

    @Test
    public void noReadings_noReport() {
        assertThat(ClinicReport.from(data)).isNull();
    }

    @Test
    public void threeDays_haveNoComparison() {
        readings(december(18, 0, 0), data.now, t -> 7);
        final ClinicReport report = ClinicReport.from(data);
        assertThat(report.days).isEqualTo(3);
        assertThat(report.blocks).isEmpty();
        assertThat(report.coveragePercent).isEqualTo(3);
        assertThat(report.all.inRange).isWithin(0.001).of(100);
        assertThat(report.all.variability).isWithin(0.001).of(0);
    }

    @Test
    public void tenDays_compareTwoHalves() {
        readings(december(11, 0, 0), data.now, t -> t < december(16, 0, 0) ? 12 : 8);
        final ClinicReport report = ClinicReport.from(data);
        assertThat(report.days).isEqualTo(10);
        assertThat(report.blocks).hasSize(2);
        assertThat(report.blocks.get(0).lastDay).isEqualTo(december(15, 0, 0));
        assertThat(report.blocks.get(1).firstDay).isEqualTo(december(16, 0, 0));
        assertThat(report.blocks.get(0).average).isWithin(0.001).of(12);
        assertThat(report.blocks.get(1).inRange).isWithin(0.001).of(100);
    }

    @Test
    public void ninetyDays_compareThreeBlocks_acrossTheClockChange() {
        readings(at(2026, 9, 1, 0, 0), data.now, t -> 7); // the clocks go back on 25 October
        final ClinicReport report = ClinicReport.from(data);
        assertThat(report.days).isEqualTo(90);
        assertThat(report.firstDay).isEqualTo(at(2026, 9, 22, 0, 0));
        assertThat(report.coveragePercent).isEqualTo(100);
        assertThat(report.blocks).hasSize(3);
        assertThat(report.blocks.get(1).firstDay).isEqualTo(at(2026, 10, 22, 0, 0));
        assertThat(report.blocks.get(2).firstDay).isEqualTo(at(2026, 11, 21, 0, 0));
        int readings = 0;
        for (final ClinicReport.Stretch block : report.blocks) readings += block.readings;
        assertThat(readings).isEqualTo(report.all.readings);
    }

    @Test
    public void sharesOfTime_splitAtTheUsualLimits() {
        final double[] values = {2.9, 3.0, 3.89, 3.91, 9.99, 10.01, 13.89, 13.91};
        readings(december(19, 0, 0), december(19, 0, 40), t -> values[(int) ((t - december(19, 0, 0)) / (5 * MINUTE))]);
        final ClinicReport.Stretch all = ClinicReport.from(data).all;
        assertThat(all.veryLow).isWithin(0.01).of(12.5);
        assertThat(all.low).isWithin(0.01).of(25);
        assertThat(all.inRange).isWithin(0.01).of(25);
        assertThat(all.high).isWithin(0.01).of(25);
        assertThat(all.veryHigh).isWithin(0.01).of(12.5);
    }

    @Test
    public void lows_need15Minutes_andCountByWhenTheyStarted() {
        final long night = december(12, 2, 0), short_ = december(13, 8, 0), morning = december(14, 10, 50);
        readings(december(11, 0, 0), data.now, t -> t >= night && t <= night + 40 * MINUTE ? 3.2
                : t >= short_ && t <= short_ + 10 * MINUTE ? 3.0
                : t >= morning && t <= morning + 20 * MINUTE ? 2.8 : 7);
        final ClinicReport report = ClinicReport.from(data);
        assertThat(report.lowCount).isEqualTo(2);
        assertThat(report.lows[0].count).isEqualTo(1);
        assertThat(report.lows[0].longest).isEqualTo(40 * MINUTE);
        assertThat(report.lows[0].extreme).isWithin(0.001).of(3.2);
        assertThat(report.lows[1].count).isEqualTo(1);
        assertThat(report.lows[1].extreme).isWithin(0.001).of(2.8);
        assertThat(report.lows[2].count).isEqualTo(0);
    }

    @Test
    public void aBriefReturn_doesNotSplitAHigh_butAGapInReadingsDoes() {
        final long start = december(12, 18, 0);
        readings(december(12, 0, 0), start + 30 * MINUTE, t -> t < start ? 8 : 15);
        readings(start + 30 * MINUTE, start + 40 * MINUTE, t -> 13); // two readings back
        readings(start + 40 * MINUTE, start + 60 * MINUTE, t -> 16);
        readings(start + 2 * HOUR, start + 150 * MINUTE, t -> 15); // after an hour without any
        readings(start + 150 * MINUTE, start + 5 * HOUR, t -> 8);
        final ClinicReport report = ClinicReport.from(data);
        assertThat(report.highs[3].count).isEqualTo(2);
        assertThat(report.highs[3].longest).isEqualTo(55 * MINUTE);
        assertThat(report.highs[3].extreme).isWithin(0.001).of(16);
    }

    @Test
    public void meals_joinEntriesWithinHalfAnHour_andTakeTheBiggestPartsType() {
        carbs(december(15, 12, 0), 10, SNACK);
        carbs(december(15, 12, 20), 50, LUNCH);
        carbs(december(15, 12, 40), 5, SNACK); // more than 30 minutes after the first
        carbs(december(15, 18, 0), 3, -1); // too small to be a meal
        carbs(december(16, 18, 0), 80, -1); // no type: dinner by its time
        final ClinicReport report = tenDaysAtSeven();
        assertThat(report.mealtimes[LUNCH].meals).isEqualTo(1);
        assertThat(report.mealtimes[LUNCH].averageCarbs).isWithin(0.001).of(60);
        assertThat(report.mealtimes[SNACK].meals).isEqualTo(1);
        assertThat(report.mealtimes[DINNER].meals).isEqualTo(1);
        assertThat(report.placedByTime).isEqualTo(1);
    }

    @Test
    public void aDose_countsForTheNearestMealOnly() {
        carbs(december(15, 12, 0), 60, LUNCH);
        carbs(december(15, 12, 50), 20, SNACK);
        rapid(december(15, 11, 14), 1); // 46 minutes before: for neither
        rapid(december(15, 11, 15), 4);
        rapid(december(15, 12, 40), 2);
        rapid(december(15, 13, 50), 3); // 60 minutes after the snack: for neither
        final ClinicReport report = tenDaysAtSeven();
        assertThat(report.mealtimes[LUNCH].dosed).isEqualTo(1);
        assertThat(report.mealtimes[LUNCH].actualRatio).isWithin(0.001).of(15);
        assertThat(report.mealtimes[SNACK].actualRatio).isWithin(0.001).of(10);
        assertThat(report.rapidName).isEqualTo("Novorapid");
    }

    @Test
    public void theActualRatio_isAllCarbsOverAllUnits_ofMealsWithADose() {
        for (int day = 12; day <= 16; day++) {
            carbs(december(day, 8, 0), day == 12 ? 60 : 40, BREAKFAST);
            rapid(december(day, 8, 0), day == 12 ? 4 : 5);
        }
        carbs(december(17, 8, 0), 90, BREAKFAST); // no dose
        final ClinicReport.Mealtime breakfast = tenDaysAtSeven().mealtimes[BREAKFAST];
        assertThat(breakfast.meals).isEqualTo(6);
        assertThat(breakfast.dosed).isEqualTo(5);
        assertThat(breakfast.actualRatio).isWithin(0.001).of(220 / 24d);
        assertThat(breakfast.averageDose).isWithin(0.001).of(4.8);
        assertThat(breakfast.mayMislead).isFalse();
    }

    @Test
    public void estimatedMeals_countAsEaten_butNotInTheRatio() {
        carbs(december(12, 8, 0), 60, BREAKFAST);
        rapid(december(12, 8, 0), 5);
        carbs(december(13, 8, 0), 100, BREAKFAST);
        data.carbs.get(1).estimated = true;
        rapid(december(13, 8, 0), 5);
        final ClinicReport report = tenDaysAtSeven();
        final ClinicReport.Mealtime breakfast = report.mealtimes[BREAKFAST];
        assertThat(breakfast.meals).isEqualTo(2);
        assertThat(breakfast.dosed).isEqualTo(2);
        assertThat(breakfast.averageCarbs).isWithin(0.001).of(80);
        assertThat(breakfast.rated).isEqualTo(1);
        assertThat(breakfast.actualRatio).isWithin(0.001).of(12);
        assertThat(report.estimatedMeals).isEqualTo(1);
    }

    @Test
    public void fewDosedMeals_orOneStartedHigh_mayMislead() {
        carbs(december(15, 8, 0), 40, BREAKFAST);
        rapid(december(15, 8, 0), 4);
        for (int day = 12; day <= 17; day++) {
            carbs(december(day, 18, 0), 40, DINNER);
            rapid(december(day, 18, 0), 4);
        }
        readings(december(11, 0, 0), data.now, t -> Math.abs(t - december(14, 18, 0)) < HOUR ? 12 : 7);
        final ClinicReport report = ClinicReport.from(data);
        assertThat(report.mealtimes[BREAKFAST].mayMislead).isTrue();
        assertThat(report.mealtimes[DINNER].mayMislead).isTrue();
        assertThat(report.estimate.ratios[DINNER]).isNull();
    }

    @Test
    public void entriesBeforeTheChosenDay_areLeftOut() {
        data.dosesFrom = december(15, 0, 0);
        carbs(december(14, 8, 0), 40, BREAKFAST);
        rapid(december(14, 23, 50), 60);
        carbs(december(15, 0, 10), 30, SNACK);
        carbs(december(19, 8, 0), 50, BREAKFAST);
        rapid(december(19, 8, 0), 5);
        carbs(december(20, 8, 0), 70, BREAKFAST); // today isn't a full day
        final ClinicReport report = tenDaysAtSeven();
        assertThat(report.earlierLeftOut).isTrue();
        assertThat(report.mealsFrom).isEqualTo(december(15, 0, 0));
        assertThat(report.mealtimes[BREAKFAST].meals).isEqualTo(2);
        assertThat(report.mealtimes[SNACK].dosed).isEqualTo(0);
        assertThat(report.carbDays).isEqualTo(2);
        assertThat(report.carbsPerDay).isWithin(0.001).of(40);
        assertThat(report.rapidPerDay).isWithin(0.001).of(5);
    }

    @Test
    public void withNothingLeftOut_mealsRunFromTheFirstEntry() {
        carbs(december(13, 8, 0), 40, BREAKFAST);
        final ClinicReport report = tenDaysAtSeven();
        assertThat(report.earlierLeftOut).isFalse();
        assertThat(report.mealsFrom).isEqualTo(december(13, 0, 0));
    }

    @Test
    public void basalDays_joinIntoPeriods() {
        for (int day = 11; day <= 15; day++) basal(december(day, 9, 20 + day % 3 * 10), 45);
        for (int day = 16; day <= 19; day++) {
            basal(december(day, 9, 15), 25);
            basal(december(day, 21, 30), 25);
        }
        basal(december(20, 9, 10), 25); // the second is still to come
        final ClinicReport report = tenDaysAtSeven();
        assertThat(report.basal).hasSize(2);
        final ClinicReport.BasalPeriod once = report.basal.get(0), twice = report.basal.get(1);
        assertThat(once.name).isEqualTo("Semglee");
        assertThat(once.units).isEqualTo(new double[]{45});
        assertThat(once.minuteOfDay[0]).isEqualTo(9 * 60 + 30);
        assertThat(once.lastDay).isEqualTo(december(15, 0, 0));
        assertThat(once.otherDays).isEqualTo(0);
        assertThat(twice.units).isEqualTo(new double[]{25, 25});
        assertThat(twice.minuteOfDay[1]).isEqualTo(21 * 60 + 30);
        assertThat(twice.lastDay).isEqualTo(december(20, 0, 0));
        assertThat(twice.otherDays).isEqualTo(0);
    }

    @Test
    public void aMissedBasalDose_doesNotEndThePeriod_butIsCounted() {
        for (int day = 11; day <= 19; day++) {
            if (day == 17) continue; // nothing logged
            basal(december(day, 9, 0), 25);
            if (day != 14) basal(december(day, 21, 0), 25);
        }
        final ClinicReport report = tenDaysAtSeven();
        assertThat(report.basal).hasSize(1);
        assertThat(report.basal.get(0).firstDay).isEqualTo(december(11, 0, 0));
        assertThat(report.basal.get(0).lastDay).isEqualTo(december(19, 0, 0));
        assertThat(report.basal.get(0).otherDays).isEqualTo(2);
    }

    @Test
    public void noMealsOrInsulin_stillReportsGlucose() {
        final ClinicReport report = tenDaysAtSeven();
        assertThat(report.basal).isEmpty();
        assertThat(report.rapidName).isNull();
        assertThat(report.rapidDays).isEqualTo(0);
        for (final ClinicReport.Mealtime meal : report.mealtimes) assertThat(meal.meals).isEqualTo(0);
        for (final RatioEstimate.Ratio ratio : report.estimate.ratios) assertThat(ratio).isNull();
    }

    @Test
    public void progress_isBetterWorseOrLittleChange() {
        assertThat(ClinicReport.progress(0, 10.0, 9.5)).isEqualTo(ClinicReport.Rag.GREEN);
        assertThat(ClinicReport.progress(0, 9.0, 9.5)).isEqualTo(ClinicReport.Rag.RED);
        assertThat(ClinicReport.progress(0, 9.0, 9.4)).isEqualTo(ClinicReport.Rag.AMBER);
        assertThat(ClinicReport.progress(1, 50, 55)).isEqualTo(ClinicReport.Rag.GREEN);
        assertThat(ClinicReport.progress(1, 80, 74)).isEqualTo(ClinicReport.Rag.RED); // even though still at the goal
        assertThat(ClinicReport.progress(2, 40, 37)).isEqualTo(ClinicReport.Rag.AMBER);
        assertThat(ClinicReport.progress(3, 1.0, 2.0)).isEqualTo(ClinicReport.Rag.RED);
        assertThat(ClinicReport.progress(3, 6.0, 5.5)).isEqualTo(ClinicReport.Rag.AMBER);
    }

    @Test
    public void progress_steadyAtTheGoal_isLittleChange() {
        assertThat(ClinicReport.progress(0, 7.5, 7.7)).isEqualTo(ClinicReport.Rag.AMBER);
        assertThat(ClinicReport.progress(1, 86, 88)).isEqualTo(ClinicReport.Rag.AMBER);
        assertThat(ClinicReport.progress(2, 19.7, 22.5)).isEqualTo(ClinicReport.Rag.AMBER);
        assertThat(ClinicReport.progress(3, 0, 0)).isEqualTo(ClinicReport.Rag.AMBER);
    }

    @Test
    public void goals_areMetJustMissedOrMissed_asPrinted() {
        assertThat(ClinicReport.under(25, 24.9, 5)).isEqualTo(ClinicReport.Rag.GREEN);
        assertThat(ClinicReport.under(25, 24.96, 5)).isEqualTo(ClinicReport.Rag.AMBER); // printed as 25.0
        assertThat(ClinicReport.under(25, 29.9, 5)).isEqualTo(ClinicReport.Rag.AMBER);
        assertThat(ClinicReport.under(25, 30, 5)).isEqualTo(ClinicReport.Rag.RED);
        assertThat(ClinicReport.under(1, 0, 1)).isEqualTo(ClinicReport.Rag.GREEN);
        assertThat(ClinicReport.atLeast(70, 70, 5)).isEqualTo(ClinicReport.Rag.GREEN);
        assertThat(ClinicReport.atLeast(70, 65.1, 5)).isEqualTo(ClinicReport.Rag.AMBER);
        assertThat(ClinicReport.atLeast(70, 65, 5)).isEqualTo(ClinicReport.Rag.RED);
    }

    @Test
    public void chosenLimits_splitTheReadings() {
        readings(december(11, 0, 0), december(12, 0, 0), t -> 7.9);
        readings(december(12, 0, 0), december(13, 0, 0), t -> 3.6);
        assertThat(ClinicReport.from(data).all.inRange).isWithin(0.001).of(50);
        data.limits = GlucoseLimits.of(new double[]{0, 3.5, 7.8, 0});
        final ClinicReport.Stretch all = ClinicReport.from(data).all;
        assertThat(all.inRange).isWithin(0.001).of(50);
        assertThat(all.high).isWithin(0.001).of(50);
        assertThat(all.allLow()).isEqualTo(0.0);
    }

    @Test
    public void limits_fallBackToTheUsual_andMustRise() {
        assertThat(GlucoseLimits.of(new double[4]).areUsual()).isTrue();
        assertThat(GlucoseLimits.of(new double[]{54 / 18.0, 70 / 18.01559, 180 / 18.01559, 250 / 18.01559}).areUsual()).isTrue();
        final GlucoseLimits chosen = GlucoseLimits.of(new double[]{0, 3.5f, 7.8f, 0});
        assertThat(chosen.areUsual()).isFalse();
        assertThat(chosen.veryLow).isEqualTo(3.0);
        assertThat(chosen.high).isWithin(0.001).of(7.8);
        assertThat(GlucoseLimits.of(new double[]{4, 0, 0, 0})).isNull(); // above the usual low
        assertThat(GlucoseLimits.of(new double[]{0, 0, 8, 8})).isNull();
    }
}

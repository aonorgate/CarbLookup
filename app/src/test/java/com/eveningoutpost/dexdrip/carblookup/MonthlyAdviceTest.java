package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.carblookup.MonthlyAdvice.Item;
import com.eveningoutpost.dexdrip.carblookup.MonthlyAdvice.Rule;
import com.eveningoutpost.dexdrip.stats.BgReadingStats;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Comparator;
import java.util.List;
import java.util.TimeZone;

/** A made-up December with steady glucose, and one pattern at a time added to it. */
public class MonthlyAdviceTest {

    private static final long MINUTE = 60_000L, HOUR = 60 * MINUTE;
    private static final TimeZone LONDON = TimeZone.getTimeZone("Europe/London");
    private static final int BREAKFAST = 0, DINNER = 2, DAYS = 31;

    private final long start = december(1, 0, 0);
    private final double[] glucose = new double[DAYS * 288];
    private final double[] agreed = new double[RatioEstimate.MEALS];
    private ClinicReport.Data data;
    private RatioEstimate ratios;

    @Before
    public void steadyMonth() {
        Arrays.fill(glucose, 7);
        data = new ClinicReport.Data();
        data.zone = LONDON;
        data.now = december(32, 0, 0) - 1;
        ratios = RatioEstimate.of(nothing());
    }

    private static RatioEstimate.Input nothing() {
        final RatioEstimate.Input in = new RatioEstimate.Input();
        in.carbs = new ArrayList<>();
        in.doses = new ArrayList<>();
        return in;
    }

    private static long december(final int day, final int hour, final int minute) {
        final Calendar calendar = Calendar.getInstance(LONDON);
        calendar.clear();
        calendar.set(2026, Calendar.DECEMBER, day, hour, minute);
        return calendar.getTimeInMillis();
    }

    private void set(final long from, final long to, final double mmol) {
        for (long t = from; t < to; t += 5 * MINUTE) {
            final int i = (int) ((t - start) / (5 * MINUTE));
            if (i >= 0 && i < glucose.length) glucose[i] = mmol;
        }
    }

    private void low(final int day, final int hour, final int minute) {
        set(december(day, hour, minute), december(day, hour, minute + 25), 3.5);
    }

    /** A meal with a rise of this much over the next hours. */
    private void meal(final int day, final int hour, final double grams, final int type, final double rise, final String food) {
        data.carbs.add(new ClinicReport.Carbs(december(day, hour, 0), grams, type, food));
        if (rise > 0) set(december(day, hour, 30), december(day, hour + 2, 0), 7 + rise);
    }

    private void dose(final int day, final int hour, final int minute) {
        data.rapid.add(new ClinicReport.Dose(december(day, hour, minute), 5, "Novorapid"));
    }

    private MonthlyAdvice advice() {
        data.readings.clear();
        for (int i = 0; i < glucose.length; i++) {
            if (glucose[i] == 0) continue;
            final BgReadingStats reading = new BgReadingStats();
            reading.timestamp = start + i * 5 * MINUTE;
            reading.calculated_value = glucose[i] * data.mgdlPerMmol;
            data.readings.add(reading);
        }
        data.carbs.sort(Comparator.comparingLong(carbs -> carbs.time));
        data.rapid.sort(Comparator.comparingLong(dose -> dose.time));
        final ClinicReport.Data month = data.over(DAYS, data.now, false, GlucoseLimits.USUAL);
        return new MonthlyAdvice(ClinicReport.from(month), month, ratios, agreed);
    }

    private static List<Rule> rules(final MonthlyAdvice advice) {
        final List<Rule> rules = new ArrayList<>();
        for (final Item item : advice.items) rules.add(item.rule);
        return rules;
    }

    private void overnight(final int nights, final double change) {
        for (int day = 2; day < 2 + nights; day++) {
            meal(day - 1, 18, 40, DINNER, 0, null);
            dose(day - 1, 18, 0);
            for (int m = 0; m < 360; m += 5) set(december(day, 0, m), december(day, 0, m + 5), 9 + change * m / 360);
        }
    }

    private void projects(final int meal, final double gramsPerUnit) {
        ratios.ratios[meal] = new RatioEstimate.Ratio(gramsPerUnit, gramsPerUnit * 0.9, gramsPerUnit * 1.1);
    }

    // ---- each pattern

    @Test
    public void steadyMonth_hasNothingToSay() {
        final MonthlyAdvice advice = advice();
        assertThat(advice.tooLittle).isFalse();
        assertThat(advice.items).isEmpty();
    }

    @Test
    public void lowsAtTheSameTime_overMidnight_areOnePattern() {
        low(3, 23, 30);
        low(10, 0, 20);
        assertThat(advice().items).isEmpty(); // two are not enough
        low(17, 0, 50);
        dose(16, 22, 0);
        final Item item = advice().items.get(0);
        assertThat(item.rule).isEqualTo(Rule.LOWS_SAME_TIME);
        assertThat(item.count).isEqualTo(3);
        assertThat(item.fromMinute).isEqualTo(23 * 60 + 30);
        assertThat(item.toMinute).isEqualTo(60);
        assertThat(item.withRapid).isEqualTo(1);
        assertThat(item.dosesKnown).isEqualTo(3);
        assertThat(item.clear).isFalse();
    }

    @Test
    public void lowsAtDifferentTimes_areNoPattern() {
        low(3, 2, 0);
        low(9, 9, 0);
        low(15, 15, 0);
        low(21, 20, 0);
        assertThat(advice().items).isEmpty();
    }

    @Test
    public void manyLowsAllOverTheDay_areNoPattern_evenWithThreeCloseTogether() {
        for (int day = 2; day < 8; day++) low(day, 2 + 3 * (day - 2), 0);
        for (int day = 10; day < 13; day++) low(day, 21, 0);
        assertThat(rules(advice())).doesNotContain(Rule.LOWS_SAME_TIME);
    }

    @Test
    public void lowsAfterExercise_areCounted() {
        for (final int day : new int[]{4, 11, 18}) low(day, 20, 0);
        data.events.add(HealthEvent.exercise(HealthEvent.Effort.HARD, 60, december(11, 17, 0)));
        data.events.add(HealthEvent.illness(3, december(17, 0, 0)));
        assertThat(advice().items.get(0).afterEvent).isEqualTo(1);
    }

    @Test
    public void belowThree_onTwoDays_isForTheClinic() {
        set(december(5, 14, 0), december(5, 14, 5), 2.8);
        assertThat(advice().items).isEmpty();
        set(december(20, 9, 0), december(20, 9, 5), 2.8);
        assertThat(rules(advice())).containsExactly(Rule.LOWS_SERIOUS);
        assertThat(Rule.LOWS_SERIOUS.forClinic).isTrue();
    }

    @Test
    public void overnightFall_needsFiveNights() {
        overnight(4, -3);
        assertThat(rules(advice())).doesNotContain(Rule.OVERNIGHT_FALL);
        data.carbs.clear();
        overnight(6, -3);
        final Item item = advice().items.get(0);
        assertThat(item.rule).isEqualTo(Rule.OVERNIGHT_FALL);
        assertThat(item.count).isEqualTo(6);
        assertThat(item.value).isWithin(0.3).of(2.8);
    }

    @Test
    public void overnight_leavesOutNightsWithFoodOrRapidInsulinOrEvents() {
        overnight(6, -3);
        dose(3, 1, 30); // leaves under four hours
        data.events.add(HealthEvent.alcohol(2, december(4, 20, 0)));
        assertThat(rules(advice())).doesNotContain(Rule.OVERNIGHT_FALL);
    }

    @Test
    public void overnight_countsOnlyNightsSinceTheLongActingDoseChanged() {
        overnight(12, -3);
        for (int day = 1; day <= 31; day++) data.basal.add(new ClinicReport.Dose(december(day, 9, 0), day < 5 ? 20 : 18, "Semglee"));
        final Item item = advice().items.get(0);
        assertThat(item.rule).isEqualTo(Rule.OVERNIGHT_FALL);
        assertThat(item.count).isEqualTo(8); // nights of the 6th to the 13th
        assertThat(item.since).isEqualTo(december(5, 0, 0));
    }

    @Test
    public void ratio_isRaisedOnlyWhenFarFromTheAgreedOne() {
        agreed[BREAKFAST] = 10;
        projects(BREAKFAST, 8.5);
        assertThat(advice().items).isEmpty();
        projects(BREAKFAST, 7);
        final Item item = advice().items.get(0);
        assertThat(item.rule).isEqualTo(Rule.RATIO);
        assertThat(item.compared).isEqualTo(10.0);
        assertThat(item.comparedIsAgreed).isTrue();
    }

    @Test
    public void lateDoses_needARiseToo() {
        for (int day = 3; day < 9; day++) {
            meal(day, 8, 40, BREAKFAST, 3, null);
            dose(day, 8, 20);
        }
        assertThat(rules(advice())).doesNotContain(Rule.LATE_DOSES);
        for (int day = 3; day < 9; day++) set(december(day, 8, 30), december(day, 10, 0), 12);
        final Item item = advice().items.get(0);
        assertThat(item.rule).isEqualTo(Rule.LATE_DOSES);
        assertThat(item.meal).isEqualTo(BREAKFAST);
        assertThat(item.count).isEqualTo(6);
    }

    @Test
    public void undosedMeals_areCounted_butNotSmallOnesOrThoseForALow() {
        for (int day = 3; day < 7; day++) meal(day, 13, 40, 1, 0, null);
        meal(8, 13, 15, 1, 0, null);
        set(december(9, 12, 30), december(9, 13, 5), 3.5);
        meal(9, 13, 40, 1, 0, null);
        assertThat(advice().items).isEmpty();
        meal(10, 13, 40, 1, 0, null);
        final Item item = advice().items.get(0);
        assertThat(item.rule).isEqualTo(Rule.UNDOSED_MEALS);
        assertThat(item.count).isEqualTo(5);
    }

    @Test
    public void sameFood_isNamed_unlessItUsuallyGoesWell() {
        for (final int day : new int[]{4, 11, 18}) {
            meal(day, 18, 60, DINNER, 5, "Pasta");
            dose(day, 18, 0);
        }
        final Item item = advice().items.get(0);
        assertThat(item.rule).isEqualTo(Rule.SAME_FOOD);
        assertThat(item.food).isEqualTo("Pasta");
        for (int day = 20; day < 24; day++) {
            meal(day, 18, 60, DINNER, 1, "pasta");
            dose(day, 18, 0);
        }
        assertThat(advice().items).isEmpty();
    }

    @Test
    public void atMostThree_theMostImportantFirst() {
        for (int day = 2; day < 12; day++) {
            low(day, 15, 0);
            meal(day, 18, 60, DINNER, 5, "Pasta");
        }
        set(december(20, 9, 0), december(20, 9, 30), 2.8);
        set(december(21, 9, 0), december(21, 9, 30), 2.8);
        assertThat(rules(advice())).containsExactly(Rule.LOWS_SAME_TIME, Rule.LOWS_SERIOUS, Rule.UNDOSED_MEALS).inOrder();
    }

    // ---- safety

    @Test
    public void lowsAfterAMeal_ruleOutAStrongerRatioForIt() {
        for (int day = 2; day < 20; day++) {
            meal(day, 8, 40, BREAKFAST, 0, null);
            dose(day, 8, 0);
        }
        agreed[BREAKFAST] = 10;
        projects(BREAKFAST, 6);
        low(4, 11, 0);
        assertThat(rules(advice())).containsExactly(Rule.RATIO);
        low(12, 10, 0);
        assertThat(rules(advice())).containsExactly(Rule.LOWS_FIRST);
        projects(BREAKFAST, 15); // a weaker one is still raised
        assertThat(rules(advice())).containsExactly(Rule.RATIO);
    }

    @Test
    public void lowsAtAMealsTimeOfDay_countOnDaysWithoutTheMealToo() {
        for (int day = 2; day < 10; day++) {
            meal(day, 8, 40, BREAKFAST, 0, null);
            dose(day, 8, 0);
        }
        agreed[BREAKFAST] = 10;
        projects(BREAKFAST, 6);
        low(20, 10, 0);
        low(25, 10, 0);
        assertThat(rules(advice())).containsExactly(Rule.LOWS_FIRST);
    }

    @Test
    public void seriousLows_ruleOutMoreInsulinAtAnyTime() {
        agreed[BREAKFAST] = 10;
        projects(BREAKFAST, 6);
        overnight(8, 3);
        set(december(20, 16, 0), december(20, 16, 5), 2.8);
        set(december(24, 16, 0), december(24, 16, 5), 2.8);
        assertThat(rules(advice())).containsExactly(Rule.LOWS_SERIOUS);
    }

    @Test
    public void timeLowOfFourPercent_countsAsItIsPrinted() {
        agreed[BREAKFAST] = 10;
        projects(BREAKFAST, 6);
        final int readings = (int) Math.ceil(glucose.length * 0.0396); // printed as 4.0%
        for (int i = 0; i < readings; i++) glucose[2000 + i] = 3.5;
        assertThat(rules(advice())).containsExactly(Rule.LOWS_SERIOUS);
    }

    @Test
    public void overnightRise_isNotRaisedWithLowsOnTwoDays() {
        overnight(8, 3);
        assertThat(rules(advice())).containsExactly(Rule.OVERNIGHT_RISE);
        low(20, 15, 0);
        low(25, 11, 0);
        assertThat(rules(advice())).containsExactly(Rule.LOWS_FIRST);
    }

    @Test
    public void riseAfterAnOvernightLow_isNotARise() {
        overnight(8, 3);
        for (int day = 2; day < 6; day++) set(december(day, 2, 0), december(day, 2, 10), 3.8); // too short to count as lows
        assertThat(rules(advice())).doesNotContain(Rule.OVERNIGHT_RISE);
    }

    @Test
    public void dosesFromBeforeTheChosenDay_areNotUsed() {
        for (int day = 3; day < 9; day++) {
            meal(day, 8, 40, BREAKFAST, 5, "Toast");
            dose(day, 8, 20);
        }
        overnight(6, -3);
        data.dosesFrom = december(25, 0, 0);
        assertThat(advice().items).isEmpty();
        for (final int day : new int[]{4, 11, 18}) low(day, 20, 0);
        assertThat(advice().items.get(0).dosesKnown).isEqualTo(0); // the lows still count
    }

    @Test
    public void poorCoverage_leavesOutWhatNeedsWholeDays() {
        overnight(8, -3);
        agreed[BREAKFAST] = 10;
        projects(BREAKFAST, 15);
        for (int i = 12 * 288; i < 23 * 288; i++) glucose[i] = 0;
        assertThat(rules(advice())).isEmpty();
    }

    @Test
    public void underFourteenDays_saysNothing() {
        for (int i = 13 * 288; i < glucose.length; i++) glucose[i] = 0;
        for (int day = 2; day < 10; day++) low(day, 15, 0);
        final MonthlyAdvice advice = advice();
        assertThat(advice.tooLittle).isTrue();
        assertThat(advice.items).isEmpty();
    }

    @Test(expected = IllegalArgumentException.class)
    public void chosenRanges_cannotHideLows() {
        advice(); // fills in the readings
        final ClinicReport.Data lower = data.over(DAYS, data.now, false, GlucoseLimits.of(new double[]{2.5, 3.0, 0, 0}));
        new MonthlyAdvice(ClinicReport.from(lower), lower, ratios, agreed);
    }

    /**
     * People whose real ratios are known, living a month without any pattern put in on purpose. Advice on
     * a ratio must point the right way, and never to more insulin where there were lows.
     */
    @Test
    public void madeUpPeople_areRarelyPointedTheWrongWay() {
        int people = 0, ratioItems = 0, wrongWay = 0;
        final int[] given = new int[Rule.values().length];
        for (int seed = 0; seed < 40; seed++) {
            final MadeUpPatient person = new MadeUpPatient(5000 + seed, new MadeUpPatient.Habits());
            final ClinicReport.Data all = new ClinicReport.Data();
            all.zone = TimeZone.getTimeZone("UTC");
            all.now = MadeUpPatient.START + 90 * MadeUpPatient.DAY - 1; // the end of March
            for (int i = 0; i < person.input.mmol.length; i++) {
                final BgReadingStats reading = new BgReadingStats();
                reading.timestamp = person.input.readingTimes[i];
                reading.calculated_value = person.input.mmol[i] * all.mgdlPerMmol;
                all.readings.add(reading);
            }
            for (final RatioEstimate.Entry carbs : person.input.carbs) all.carbs.add(new ClinicReport.Carbs(carbs.time, carbs.amount, carbs.meal));
            for (final RatioEstimate.Entry dose : person.input.doses) all.rapid.add(new ClinicReport.Dose(dose.time, dose.amount, "Novorapid"));
            all.sensorStarts = person.input.sensorStarts;
            final ClinicReport.Data month = all.over(31, all.now, false, GlucoseLimits.USUAL);
            final MonthlyAdvice advice = new MonthlyAdvice(ClinicReport.from(month), month, ClinicReport.from(all).estimate, new double[RatioEstimate.MEALS]);
            people++;
            for (final Item item : advice.items) {
                given[item.rule.ordinal()]++;
                if (item.rule != Rule.RATIO) continue;
                ratioItems++;
                if (item.value < item.compared != person.ratios[item.meal] < item.compared) wrongWay++;
            }
        }
        final StringBuilder counts = new StringBuilder();
        for (final Rule rule : Rule.values()) counts.append(rule).append(' ').append(given[rule.ordinal()]).append(", ");
        System.out.println("ADVICE " + people + " people: " + counts + "ratios the wrong way " + wrongWay + " of " + ratioItems);
        assertThat(wrongWay).isAtMost(ratioItems / 5);
    }
}

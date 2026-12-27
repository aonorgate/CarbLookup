package com.eveningoutpost.dexdrip.stats;

import static com.google.common.truth.Truth.assertThat;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.TimeZone;

/** The median and bands by time of day. */
public class DailyPatternTest {

    private static final TimeZone LONDON = TimeZone.getTimeZone("Europe/London");

    private final List<BgReadingStats> readings = new ArrayList<>();

    private void add(final int month, final int day, final int hour, final int minute, final double value) {
        final Calendar when = new GregorianCalendar(LONDON);
        when.clear();
        when.set(2026, month, day, hour, minute);
        final BgReadingStats reading = new BgReadingStats();
        reading.timestamp = when.getTimeInMillis();
        reading.calculated_value = value;
        readings.add(reading);
    }

    private void addDay(final int month, final int day, final double value) {
        for (int hour = 0; hour < 24; hour++) {
            for (int minute = 0; minute < 60; minute += 5) add(month, day, hour, minute, value);
        }
    }

    private DailyPattern pattern() {
        return new DailyPattern(readings, 70, 180, LONDON);
    }

    @Test
    public void fiveDays_giveTheMedianAndBands() {
        for (int day = 1; day <= 5; day++) addDay(Calendar.MAY, day, day * 50);

        final DailyPattern pattern = pattern();

        assertThat(pattern.days).isEqualTo(5);
        assertThat(pattern.hasEnough()).isTrue();
        assertThat(pattern.q50[0]).isWithin(0.01).of(150);
        assertThat(pattern.q25[20]).isWithin(0.01).of(100);
        assertThat(pattern.q75[47]).isWithin(0.01).of(200);
        assertThat(pattern.top()).isAtLeast(200.0);
        assertThat(pattern.parts[0].median).isWithin(0.01).of(150);
        assertThat(pattern.parts[3].lowPercent).isWithin(0.01).of(20);
        assertThat(pattern.parts[3].inRangePercent).isWithin(0.01).of(40);
    }

    @Test
    public void partDays_doNotCount() {
        for (int day = 1; day <= 4; day++) addDay(Calendar.MAY, day, 100);
        for (int hour = 0; hour < 6; hour++) add(Calendar.MAY, 5, hour, 0, 100);

        assertThat(pattern().days).isEqualTo(4);
        assertThat(pattern().hasEnough()).isFalse();
    }

    @Test
    public void timesWithTooFewDays_areGaps_notZero() {
        for (int day = 1; day <= 6; day++) {
            for (int hour = 8; hour < 24; hour++) {
                add(Calendar.MAY, day, hour, 0, 120);
                add(Calendar.MAY, day, hour, 30, 120);
            }
        }
        add(Calendar.MAY, 1, 3, 0, 300); // one odd night

        final DailyPattern pattern = pattern();

        assertThat(pattern.hasEnough()).isTrue();
        assertThat(pattern.q50[6]).isNaN();
        assertThat(pattern.q50[24]).isWithin(0.01).of(120);
        assertThat(pattern.top()).isWithin(0.01).of(120);
    }

    @Test
    public void clockChange_keepsTheTimeOnTheClock() {
        // the clocks went forward on 29 March 2026
        for (final int day : new int[]{26, 27, 28, 30, 31}) {
            addDay(Calendar.MARCH, day, 100);
            add(Calendar.MARCH, day, 12, 15, 250);
        }

        final DailyPattern pattern = pattern();

        assertThat(pattern.q90[24]).isEqualTo(pattern.q90[25]); // the two points either side of 12:15
        assertThat(pattern.parts[2].highPercent).isGreaterThan(0.0);
        assertThat(pattern.parts[1].highPercent).isEqualTo(0.0);
    }

    @Test
    public void nothing_isNotEnough() {
        assertThat(pattern().hasEnough()).isFalse();
        assertThat(pattern().top()).isEqualTo(0.0);
        assertThat(pattern().parts[0].median).isNaN();
    }

    @Test
    public void percentile_liesBetweenReadings() {
        assertThat(DailyPattern.percentile(Arrays.asList(10d, 20d), 0.5)).isWithin(0.001).of(15);
        assertThat(DailyPattern.percentile(Arrays.asList(7d), 0.9)).isEqualTo(7d);
    }

    @Test
    public void aFewLows_areNotShownAsNone() {
        assertThat(DailyPatternsActivity.percent(0.2)).isEqualTo("<1%");
        assertThat(DailyPatternsActivity.percent(0)).isEqualTo("0%");
        assertThat(DailyPatternsActivity.percent(4.6)).isEqualTo("5%");
    }

    @Test
    public void smoothing_keepsGaps_andGoesRoundMidnight() {
        final double[] smooth = DailyPatternChart.smooth(new double[]{4, 8, Double.NaN, 8});

        assertThat(smooth[0]).isEqualTo(6.0);
        assertThat(smooth[1]).isEqualTo(7.0);
        assertThat(smooth[2]).isNaN();
        assertThat(smooth[3]).isEqualTo(7.0);
    }
}

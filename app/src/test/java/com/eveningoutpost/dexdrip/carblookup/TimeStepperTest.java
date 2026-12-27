package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.Test;

import java.util.Calendar;

public class TimeStepperTest extends RobolectricTestWithConfig {

    private static final long MINUTE = MealHistoryFixture.MINUTE;

    private static long at(final int day, final int hour, final int minute) {
        final Calendar calendar = Calendar.getInstance();
        calendar.clear();
        calendar.set(2026, Calendar.DECEMBER, day, hour, minute, 0);
        return calendar.getTimeInMillis();
    }

    private static String describe(final long time, final long now) {
        return TimeStepper.describe(xdrip.getAppContext(), time, now);
    }

    @Test
    public void saysHowLongAgoAndWhenItWasYesterday() {
        final long now = at(27, 9, 42);
        assertThat(describe(now, now)).isEqualTo("09:42 · Now");
        assertThat(describe(now - 5 * MINUTE, now)).isEqualTo("09:37 · 5 min ago");
        assertThat(describe(now - 60 * MINUTE, now)).isEqualTo("08:42 · 1 h ago");
        assertThat(describe(now - 75 * MINUTE, now)).isEqualTo("08:27 · 1 h 15 min ago");
        assertThat(describe(now + 10 * MINUTE, now)).isEqualTo("09:52 · in 10 min");
        assertThat(describe(at(26, 23, 50), at(27, 0, 10))).isEqualTo("23:50 yesterday · 20 min ago");
        assertThat(describe(at(28, 0, 10), at(27, 23, 50))).isEqualTo("00:10 tomorrow · in 20 min");
    }

    @Test
    public void aPickedTimeIsTheOneTheChartWouldUse() {
        final long now = at(27, 9, 42);
        assertThat(ClockTime.nearest(9, 0, now)).isEqualTo(at(27, 9, 0));
        assertThat(ClockTime.nearest(10, 40, now)).isEqualTo(at(27, 10, 40));
        assertThat(ClockTime.nearest(10, 43, now)).isEqualTo(at(26, 10, 43));
        assertThat(ClockTime.nearest(23, 50, at(27, 0, 10))).isEqualTo(at(26, 23, 50));
        assertThat(ClockTime.nearest(0, 10, at(27, 23, 50))).isEqualTo(at(28, 0, 10));
    }
}

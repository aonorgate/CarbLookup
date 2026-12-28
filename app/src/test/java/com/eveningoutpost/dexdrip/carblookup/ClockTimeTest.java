package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;

import org.junit.Test;

import java.util.Calendar;

public class ClockTimeTest {

    private static long at(final int day, final int hour, final int minute) {
        final Calendar calendar = Calendar.getInstance();
        calendar.set(2026, Calendar.JUNE, day, hour, minute, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    @Test
    public void findsTheNearestDayForATime() {
        assertThat(ClockTime.nearest(9, 5, at(2, 12, 0))).isEqualTo(at(2, 9, 5));
        assertThat(ClockTime.nearest(12, 45, at(2, 12, 0))).isEqualTo(at(2, 12, 45));
        assertThat(ClockTime.nearest(23, 50, at(2, 0, 10))).isEqualTo(at(1, 23, 50));
        assertThat(ClockTime.nearest(0, 10, at(2, 23, 55))).isEqualTo(at(3, 0, 10));
    }
}

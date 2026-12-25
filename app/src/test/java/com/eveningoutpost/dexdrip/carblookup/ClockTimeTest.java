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
    public void resolvesTodayYesterdayAndTheNextHour() {
        assertThat(ClockTime.resolve("9:05", at(2, 12, 0))).isEqualTo(at(2, 9, 5));
        assertThat(ClockTime.resolve("12:45", at(2, 12, 0))).isEqualTo(at(2, 12, 45));
        assertThat(ClockTime.resolve("23:50", at(2, 0, 10))).isEqualTo(at(1, 23, 50));
        // too far ahead, and too long ago yesterday: left for the caller to refuse
        assertThat(ClockTime.resolve("18:00", at(2, 12, 0))).isEqualTo(at(2, 18, 0));
    }

    @Test
    public void refusesWhatIsNotATime() {
        for (final String text : new String[]{"", "9", "24:00", "12:60", "12:5", "ab:cd", "-1:00"}) {
            assertThat(ClockTime.resolve(text, at(2, 12, 0))).isNull();
        }
    }
}

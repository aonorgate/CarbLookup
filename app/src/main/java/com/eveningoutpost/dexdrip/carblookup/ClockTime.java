package com.eveningoutpost.dexdrip.carblookup;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Times of day. */
final class ClockTime {

    // xDrip refuses treatments more than one hour in the future
    static final long MAX_FUTURE_MS = 60 * 60 * 1000L;

    private ClockTime() {
    }

    /**
     * That time of day today, unless it is more than an hour ahead, when it was yesterday's, or
     * over 23 hours ago, when it is tomorrow's: the way the chart reads a time.
     */
    static long nearest(final int hour, final int minute, final long now) {
        final Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(now);
        calendar.set(Calendar.HOUR_OF_DAY, hour);
        calendar.set(Calendar.MINUTE, minute);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        if (calendar.getTimeInMillis() - now > MAX_FUTURE_MS) {
            calendar.add(Calendar.DAY_OF_YEAR, -1);
        } else if (now - calendar.getTimeInMillis() > 23 * MAX_FUTURE_MS) {
            calendar.add(Calendar.DAY_OF_YEAR, 1);
        }
        return calendar.getTimeInMillis();
    }

    static long toMinute(final long timestamp) {
        return timestamp - Math.floorMod(timestamp, 60_000L);
    }

    static boolean isSameDay(final long a, final long b) {
        final Calendar first = Calendar.getInstance();
        first.setTimeInMillis(a);
        final Calendar second = Calendar.getInstance();
        second.setTimeInMillis(b);
        return first.get(Calendar.YEAR) == second.get(Calendar.YEAR)
                && first.get(Calendar.DAY_OF_YEAR) == second.get(Calendar.DAY_OF_YEAR);
    }

    static String format(final long timestamp) {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(timestamp));
    }

    /** e.g. "24 Dec". */
    static String day(final long timestamp) {
        return new SimpleDateFormat("d MMM", Locale.getDefault()).format(new Date(timestamp));
    }
}

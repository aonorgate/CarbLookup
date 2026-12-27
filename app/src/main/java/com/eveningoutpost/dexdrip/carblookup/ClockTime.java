package com.eveningoutpost.dexdrip.carblookup;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Times of day typed as HH:mm. */
final class ClockTime {

    // xDrip refuses treatments more than one hour in the future
    static final long MAX_FUTURE_MS = 60 * 60 * 1000L;
    private static final long MAX_YESTERDAY_AGE_MS = 12 * 60 * 60 * 1000L;
    private static final Pattern PATTERN = Pattern.compile("^(\\d{1,2}):(\\d{2})$");

    private ClockTime() {
    }

    /**
     * The entered clock time today, or yesterday when that would be too far in the future and
     * yesterday's is recent, e.g. 23:50 entered at 00:10. Null when the time is not valid.
     */
    static Long resolve(final String text, final long now) {
        final Matcher matcher = PATTERN.matcher(text.trim());
        if (!matcher.matches()) return null;
        final int hour = Integer.parseInt(matcher.group(1));
        final int minute = Integer.parseInt(matcher.group(2));
        if (hour > 23 || minute > 59) return null;

        final Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(now);
        calendar.set(Calendar.HOUR_OF_DAY, hour);
        calendar.set(Calendar.MINUTE, minute);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        final long today = calendar.getTimeInMillis();
        if (today - now > MAX_FUTURE_MS) {
            calendar.add(Calendar.DAY_OF_YEAR, -1);
            final long yesterday = calendar.getTimeInMillis();
            if (now - yesterday <= MAX_YESTERDAY_AGE_MS) return yesterday;
        }
        return today;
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
}

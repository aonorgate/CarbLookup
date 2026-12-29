package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.text.format.DateFormat;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.Reminder;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.insulin.reminder.ReminderDoseLogger;

/** The next xDrip reminder and how long there is to go, in a few words. */
final class NextReminder {

    private NextReminder() {
    }

    /** @return null when no reminder is coming up */
    static String text(final Context context, final long now) {
        if (Pref.getBooleanDefaultFalse(Reminder.REMINDERS_ALL_DISABLED)) return null;
        final Reminder reminder = Reminder.getNextUpcoming();
        if (reminder == null) return null;
        final long due = reminder.nextAlertTime();
        if (due <= now) return context.getString(R.string.glucose_widget_reminder_due, title(reminder));
        // the clock time stays true even if the widget is not refreshed for a while
        return context.getString(R.string.glucose_widget_reminder, title(reminder),
                timeLeft(context, due - now), DateFormat.format("HH:mm", due));
    }

    private static String title(final Reminder reminder) {
        return reminder.hasDose() ? reminder.getTitle() + " " + ReminderDoseLogger.formatUnits(reminder.dose_units) + " U" : reminder.getTitle();
    }

    static String timeLeft(final Context context, final long ms) {
        final long minutes = (ms + Constants.MINUTE_IN_MS - 1) / Constants.MINUTE_IN_MS; // never early
        if (minutes < 60) return context.getString(R.string.glucose_widget_minutes, minutes);
        final long hours = minutes / 60;
        if (hours < 24) return context.getString(R.string.glucose_widget_hours, hours, minutes % 60);
        return context.getString(R.string.glucose_widget_days, hours / 24, hours % 24);
    }
}

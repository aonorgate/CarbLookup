package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.view.View;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.insulin.reminder.ReminderDoseLogger;

import java.util.List;

/** Says which rapid doses are already logged, so that one isn't logged twice. */
final class AlreadyLogged {

    private static final long RECENT_MS = 30 * Constants.MINUTE_IN_MS;

    private AlreadyLogged() {
    }

    /** @param mealTime also look for doses around this meal, or 0 for only the last half hour */
    static void show(final Activity activity, final TextView view, final long mealTime) {
        final long now = System.currentTimeMillis();
        final long recent = now - RECENT_MS;
        final long start = mealTime > 0 ? Math.min(recent, mealTime - MissedDoseCheck.DOSE_BEFORE_MS) : recent;
        Background.run(() -> {
            final StringBuilder text = new StringBuilder();
            for (final RapidDoses.Dose dose : dosesSince(start, now)) {
                if (text.length() > 0) text.append(", ");
                text.append(activity.getString(R.string.carblookup_units_at_time_format,
                        ReminderDoseLogger.formatUnits(dose.units), ClockTime.format(dose.timestamp)));
            }
            final String cautions = HealthEvent.cautions(activity, now);
            final String logged = text.length() == 0 ? "" : activity.getString(R.string.carblookup_already_logged_format, text);
            final String lines = logged + (logged.isEmpty() || cautions.isEmpty() ? "" : "\n") + cautions;
            activity.runOnUiThread(() -> {
                view.setText(lines);
                view.setVisibility(lines.isEmpty() ? View.GONE : View.VISIBLE);
            });
        });
    }

    private static List<RapidDoses.Dose> dosesSince(final long start, final long now) {
        return RapidDoses.between(start, now + ClockTime.MAX_FUTURE_MS); // some are logged for shortly
    }
}

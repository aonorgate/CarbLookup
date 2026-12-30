package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.text.TextUtils;
import android.widget.Toast;

import com.eveningoutpost.dexdrip.R;

import java.util.ArrayList;
import java.util.List;

/** The checks, questions and messages shared by the pages that log a meal. */
final class MealLogging {

    private MealLogging() {
    }

    /** True, with a message, when it is more than can be logged. */
    static boolean tooLarge(final Context context, final double carbs) {
        if (!MealLogService.isTooLarge(carbs)) return false;
        Toast.makeText(context, context.getString(R.string.carblookup_meal_too_large, MealLogService.MAX_MEAL_CARBS_G),
                Toast.LENGTH_LONG).show();
        return true;
    }

    /** True, with a message, when xDrip would refuse the dose because its time is too far ahead. */
    static boolean doseTooFarAhead(final Context context, final MealDose dose, final long mealTimestamp, final long now) {
        if (dose == null || mealTimestamp + MealLogService.DOSE_OFFSET_MS <= now + ClockTime.MAX_FUTURE_MS) return false;
        Toast.makeText(context, R.string.carblookup_dose_time_ahead, Toast.LENGTH_LONG).show();
        return true;
    }

    /**
     * Logs straight away, or asks first when something looks wrong; anything else can be undone.
     *
     * @param yesterday the time of day, if it is to be logged for yesterday, or null
     */
    static void confirm(final Activity activity, final double carbs, final boolean estimated, final MealDose dose,
                        final String yesterday, final Runnable log) {
        if (tooLarge(activity, carbs)) return;
        final List<String> questions = new ArrayList<>();
        if (yesterday != null) questions.add(activity.getString(R.string.carblookup_confirm_log_yesterday, yesterday));
        if (MealLogService.isLarge(carbs)) {
            questions.add(activity.getString(R.string.carblookup_confirm_large_meal, MealLogService.LARGE_MEAL_CARBS_G));
        }
        if (questions.isEmpty()) {
            log.run();
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.carblookup_log_question_format,
                        MealLogService.describe(activity, carbs, estimated, dose)))
                .setMessage(TextUtils.join("\n\n", questions))
                .setPositiveButton(R.string.carblookup_log, (dialog, which) -> log.run())
                .setNegativeButton(R.string.carblookup_cancel, null)
                .show();
    }

    static void sayNotLogged(final Context context) {
        Toast.makeText(context, R.string.carblookup_meal_not_logged, Toast.LENGTH_LONG).show();
    }

    /**
     * After the meal is logged: logs its dose, if any, and offers Undo for both.
     *
     * @param original the logged meal this one corrects, which is then taken out, or null
     * @return what to tell the user: done, with the dose added, or that the dose was not logged
     */
    static String finish(final Context context, final MealLogService service, final MealEdit original,
                         final MealSummary meal, final double carbs, final MealDose dose, final long timestamp,
                         final String done) {
        final String doseUuid = dose != null ? service.logDose(dose, timestamp) : null;
        final boolean doseFailed = dose != null && doseUuid == null;
        if (original != null) original.removeOriginal(!doseFailed);
        UndoLogged.offer(meal, doseUuid, MealLogService.describe(context, carbs, meal.estimated, doseUuid != null ? dose : null), timestamp);
        if (dose == null) return done;
        if (!doseFailed) return done + " + " + dose.describe();
        return original != null && original.dose != null ? context.getString(R.string.carblookup_dose_change_failed)
                : context.getString(R.string.carblookup_dose_log_failed, dose.describe());
    }

    /** For a dose that is entered but not logged yet. */
    static void askAboutDose(final Activity activity, final MealDose dose, final String message, final Runnable change,
                             final Runnable remove) {
        new AlertDialog.Builder(activity)
                .setTitle(dose.describe())
                .setMessage(message)
                .setPositiveButton(R.string.carblookup_dose_change, (dialog, which) -> change.run())
                .setNegativeButton(R.string.carblookup_dose_remove, (dialog, which) -> remove.run())
                .setNeutralButton(R.string.carblookup_cancel, null)
                .show();
    }
}

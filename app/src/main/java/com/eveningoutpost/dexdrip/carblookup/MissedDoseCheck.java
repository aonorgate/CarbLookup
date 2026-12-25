package com.eveningoutpost.dexdrip.carblookup;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationCompat;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.NotificationChannels;
import com.eveningoutpost.dexdrip.utilitymodels.PersistentStore;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utilitymodels.XdripNotificationCompat;
import com.eveningoutpost.dexdrip.xdrip;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * One quiet reminder when a breakfast, lunch or dinner is logged and no insulin is. The meals still
 * to check are kept in storage, so the check survives the app being closed and the phone restarting.
 */
public final class MissedDoseCheck {

    static final String PREF_ENABLED = "carblookup_missed_dose_check";
    static final String STORE_PENDING = "carblookup-missed-dose-pending";
    static final long CHECK_DELAY_MS = 15 * Constants.MINUTE_IN_MS;
    static final long DOSE_BEFORE_MS = 60 * Constants.MINUTE_IN_MS;
    private static final long MAX_AGE_WHEN_LOGGED_MS = 2 * Constants.HOUR_IN_MS;
    // e.g. the phone was off when the check was due
    private static final long MAX_AGE_WHEN_CHECKED_MS = 4 * Constants.HOUR_IN_MS;

    /** A meal waiting to be checked. */
    private static final class Pending {
        final long mealId;
        final long due;

        Pending(final long mealId, final long due) {
            this.mealId = mealId;
            this.due = due;
        }
    }

    private MissedDoseCheck() {
    }

    static boolean isEnabled() {
        return Pref.getBoolean(PREF_ENABLED, true);
    }

    /** The dose is logged after its meal, so whether there is one is only looked at later. */
    static synchronized void mealLogged(final MealSummary meal, final long now) {
        if (!isEnabled() || meal.id <= 0 || !(meal.totalCarbs > 0) || mainMealName(meal) == 0
                || now - meal.savedAt > MAX_AGE_WHEN_LOGGED_MS) {
            return;
        }
        final List<Pending> pending = load();
        pending.add(new Pending(meal.id, Math.max(now, meal.savedAt) + CHECK_DELAY_MS));
        save(pending);
        schedule(pending, now);
    }

    /** Sets the alarm again, as it is lost when the phone restarts. Call when the app starts. */
    public static synchronized void resume() {
        schedule(load(), JoH.tsl());
    }

    /** A rapid dose has been logged, so the reminder has done its job. */
    static void doseLogged() {
        dismiss();
    }

    static void dismiss() {
        JoH.cancelNotification(Constants.MISSED_DOSE_NOTIFICATION_ID);
    }

    static synchronized void check(final MealRepository repository, final long now) {
        final List<Pending> remaining = new ArrayList<>();
        final List<MealSummary> missed = new ArrayList<>();
        boolean due = false;
        for (final Pending pending : load()) {
            final MealSummary meal = isEnabled() ? repository.getMealById(pending.mealId) : null;
            if (meal == null || isTreatmentDeleted(meal) || now - meal.savedAt > MAX_AGE_WHEN_CHECKED_MS
                    || hasDose(meal, now)) {
                continue;
            }
            remaining.add(pending);
            missed.add(meal);
            due |= pending.due <= now;
        }
        if (due) {
            // one reminder covers every meal still waiting
            remaining.clear();
            showNotification(missed);
        }
        save(remaining);
        schedule(remaining, now);
    }

    private static boolean isTreatmentDeleted(final MealSummary meal) {
        return meal.treatmentUuid != null && Treatments.byuuid(meal.treatmentUuid) == null;
    }

    private static boolean hasDose(final MealSummary meal, final long now) {
        return !RapidDoses.between(meal.savedAt - DOSE_BEFORE_MS,
                Math.max(now, meal.savedAt) + Constants.MINUTE_IN_MS).isEmpty();
    }

    /** The name of the breakfast, lunch or dinner this is, or 0 for a snack. */
    private static int mainMealName(final MealSummary meal) {
        String key = meal.mealTime;
        if (key == null || key.equals(FavoriteQuickLog.MEAL_KEYS[0])) {
            final Calendar calendar = Calendar.getInstance();
            calendar.setTimeInMillis(meal.savedAt);
            key = FavoriteQuickLog.MEAL_KEYS[
                    FavoriteQuickLog.mealTimeIndexForHour(calendar.get(Calendar.HOUR_OF_DAY))];
        }
        return key.equals("snack") ? 0 : FavoriteQuickLog.mealName(key);
    }

    private static void showNotification(final List<MealSummary> meals) {
        final Context context = xdrip.getAppContext();
        final MealSummary first = meals.get(0);
        double carbs = 0;
        for (final MealSummary meal : meals) carbs += meal.totalCarbs;

        final PendingIntent addDose = PendingIntent.getActivity(context, Constants.MISSED_DOSE_ADD_ID,
                DoseLogActivity.intent(context, first.savedAt),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        final NotificationCompat.Builder builder = new NotificationCompat.Builder(context, NotificationChannels.GENERAL_CHANNEL)
                .setSmallIcon(R.drawable.ic_action_communication_invert_colors_on)
                .setContentTitle(context.getString(R.string.carblookup_missed_dose_title,
                        context.getString(mainMealName(first)).toLowerCase(Locale.getDefault()),
                        FavoriteQuickLog.number(Math.round(carbs))))
                .setContentText(context.getString(R.string.carblookup_missed_dose_text, ClockTime.format(first.savedAt)))
                .setWhen(first.savedAt)
                .setContentIntent(addDose)
                .addAction(new NotificationCompat.Action.Builder(0,
                        context.getString(R.string.carblookup_missed_dose_add), addDose)
                        .setAuthenticationRequired(true).build())
                .addAction(0, context.getString(R.string.carblookup_missed_dose_not_needed),
                        broadcast(context, MissedDoseReceiver.ACTION_NOT_NEEDED, Constants.MISSED_DOSE_NOT_NEEDED_ID));
        final NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        manager.notify(Constants.MISSED_DOSE_NOTIFICATION_ID, XdripNotificationCompat.build(builder));
    }

    private static PendingIntent broadcast(final Context context, final String action, final int requestCode) {
        return PendingIntent.getBroadcast(context, requestCode,
                new Intent(context, MissedDoseReceiver.class).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void schedule(final List<Pending> meals, final long now) {
        if (meals.isEmpty()) return;
        long next = Long.MAX_VALUE;
        for (final Pending pending : meals) next = Math.min(next, pending.due);
        final Context context = xdrip.getAppContext();
        JoH.wakeUpIntent(context, Math.max(Constants.SECOND_IN_MS, next - now),
                broadcast(context, MissedDoseReceiver.ACTION_CHECK, Constants.MISSED_DOSE_CHECK_ID));
    }

    // stored as "meal id:time due", separated by commas
    private static List<Pending> load() {
        final List<Pending> meals = new ArrayList<>();
        for (final String entry : PersistentStore.getString(STORE_PENDING).split(",")) {
            final String[] parts = entry.split(":");
            if (parts.length != 2) continue;
            try {
                meals.add(new Pending(Long.parseLong(parts[0]), Long.parseLong(parts[1])));
            } catch (NumberFormatException e) {
                // not something we wrote
            }
        }
        return meals;
    }

    private static void save(final List<Pending> meals) {
        final StringBuilder text = new StringBuilder();
        for (final Pending pending : meals) {
            if (text.length() > 0) text.append(',');
            text.append(pending.mealId).append(':').append(pending.due);
        }
        PersistentStore.setString(STORE_PENDING, text.toString());
    }
}

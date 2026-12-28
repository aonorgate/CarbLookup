package com.eveningoutpost.dexdrip.carblookup;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.core.app.NotificationCompat;

import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.NotificationChannels;
import com.eveningoutpost.dexdrip.utilitymodels.UndoRedo;
import com.eveningoutpost.dexdrip.xdrip;

import java.util.HashMap;
import java.util.Map;

/**
 * Undo for what Carb Lookup has logged. A quiet notification offers it wherever the user is, and
 * the undo arrow on the chart screen does the same: a meal goes with its dose and its Meal History
 * entry, and comes back with them on redo.
 */
public final class UndoLogged {

    private static final String CHANNEL = NotificationChannels.UNDO_LOGGED_CHANNEL;
    private static final long OFFERED_FOR_MS = 10 * Constants.MINUTE_IN_MS;
    static final String EXTRA_MEAL_ID = "meal_id";
    static final String EXTRA_TREATMENTS = "treatments";
    static final String EXTRA_WHAT = "what";

    /** Meal History entries taken out by an undo, by treatment, in case of a redo. */
    private static final Map<String, MealSummary> removedMeals = new HashMap<>();

    private UndoLogged() {
    }

    /**
     * Says what was logged, with an Undo button, and an Edit button for a meal.
     *
     * @param meal     null when only a dose was logged
     * @param doseUuid null when only a meal was logged
     * @param what     e.g. "40 g carbs + 5 U Novorapid"
     */
    static void offer(final MealSummary meal, final String doseUuid, final String what, final long timestamp) {
        final String mealUuid = meal != null ? meal.treatmentUuid : null;
        if (mealUuid != null && doseUuid != null) UndoRedo.groupTreatments(mealUuid, doseUuid);

        final Context context = xdrip.getAppContext();
        final String tag = tag(meal, doseUuid);
        final Intent undo = new Intent(context, UndoLoggedReceiver.class)
                .setData(Uri.fromParts("carblookup-undo", tag, null))
                .putExtra(EXTRA_MEAL_ID, meal != null ? meal.id : 0)
                .putExtra(EXTRA_TREATMENTS, new String[]{mealUuid, doseUuid})
                .putExtra(EXTRA_WHAT, what);
        final NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channel(context))
                .setSmallIcon(R.drawable.ic_action_communication_invert_colors_on)
                .setContentTitle(context.getString(R.string.carblookup_dose_logged_format, what, ClockTime.format(timestamp)))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setTimeoutAfter(OFFERED_FOR_MS)
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(context, Constants.UNDO_LOGGED_ID,
                        new Intent(context, Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE))
                .addAction(new NotificationCompat.Action.Builder(0, context.getString(R.string.carblookup_undo),
                        PendingIntent.getBroadcast(context, Constants.UNDO_LOGGED_ID, undo,
                                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                        .setAuthenticationRequired(true).build());
        if (meal != null && !meal.items.isEmpty()) {
            builder.addAction(new NotificationCompat.Action.Builder(0, context.getString(R.string.carblookup_context_edit),
                    PendingIntent.getActivity(context, Constants.UNDO_LOGGED_ID,
                            CarbLookupActivity.editIntent(context, meal.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                    .setAuthenticationRequired(true).build());
        }
        manager(context).notify(tag, Constants.UNDO_LOGGED_ID, builder.build());
    }

    /** Each has its own notification, so logging a second thing doesn't take away the first Undo. */
    private static String tag(final MealSummary meal, final String doseUuid) {
        if (meal != null && meal.treatmentUuid != null) return meal.treatmentUuid;
        return doseUuid != null ? doseUuid : "meal-" + (meal != null ? meal.id : 0);
    }

    /** Takes away the notification for a meal that a corrected one has replaced. */
    static void withdraw(final MealSummary meal, final String doseUuid) {
        manager(xdrip.getAppContext()).cancel(tag(meal, doseUuid), Constants.UNDO_LOGGED_ID);
    }

    /** Removes exactly what one notification was for. False when it had already gone. */
    static boolean undo(final Context context, final Intent intent) {
        boolean removed = false;
        final String[] treatments = intent.getStringArrayExtra(EXTRA_TREATMENTS);
        if (treatments != null) {
            for (final String uuid : treatments) {
                if (uuid != null) removed |= UndoRedo.undoTreatment(uuid);
            }
        }
        // a meal with no carbs has no treatment to find it by
        final long mealId = intent.getLongExtra(EXTRA_MEAL_ID, 0);
        final MealRepository repository = new MealRepository(context);
        if (mealId > 0 && repository.getMealById(mealId) != null) {
            repository.deleteMeal(mealId);
            removed = true;
        }
        if (intent.getData() != null) {
            manager(context).cancel(intent.getData().getSchemeSpecificPart(), Constants.UNDO_LOGGED_ID);
        }
        return removed;
    }

    /** A treatment was undone, here or with the arrow on the chart screen. */
    public static void treatmentUndone(final String uuid) {
        try {
            final Context context = xdrip.getAppContext();
            manager(context).cancel(uuid, Constants.UNDO_LOGGED_ID);
            final MealRepository repository = new MealRepository(context);
            final MealSummary meal = repository.getMealByTreatment(uuid);
            if (meal != null) {
                removedMeals.put(uuid, meal);
                repository.deleteMeal(meal.id);
            }
        } catch (RuntimeException e) {
            UserError.Log.e("CarbLookup", "Could not take the meal out of Meal History: " + e);
        }
    }

    public static void treatmentRedone(final String uuid) {
        final MealSummary meal = removedMeals.remove(uuid);
        if (meal == null) return;
        try {
            new MealRepository(xdrip.getAppContext()).saveMeal(meal);
        } catch (RuntimeException e) {
            UserError.Log.e("CarbLookup", "Could not put the meal back in Meal History: " + e);
        }
    }

    private static NotificationManager manager(final Context context) {
        return (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    private static String channel(final Context context) {
        final NotificationChannel channel = new NotificationChannel(CHANNEL,
                context.getString(R.string.carblookup_undo_channel), NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        manager(context).createNotificationChannel(channel);
        return CHANNEL;
    }
}

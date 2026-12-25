package com.eveningoutpost.dexdrip.carblookup;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

/** The Dose, Snack and Meal buttons on the ongoing glucose notification. */
public final class NotificationButtons {

    static final String PREF_ENABLED = "carblookup_notification_buttons";

    private NotificationButtons() {
    }

    /** Android shows at most three buttons, so there is no room for another. */
    public static void addTo(final Notification.Builder builder, final Context context) {
        if (!Pref.getBoolean(PREF_ENABLED, true)) return;
        add(builder, context, R.string.carblookup_button_dose, Constants.NOTIFICATION_DOSE_ID,
                DoseLogActivity.intent(context, 0));
        add(builder, context, R.string.carblookup_button_snack, Constants.NOTIFICATION_SNACK_ID,
                SnackLogActivity.intent(context));
        add(builder, context, R.string.carblookup_button_meal, Constants.NOTIFICATION_MEAL_ID,
                mealIntent(context));
    }

    /** Goes back to a meal that is already being built, rather than starting a second page. */
    static Intent mealIntent(final Context context) {
        return new Intent(context, CarbLookupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    private static void add(final Notification.Builder builder, final Context context, final int label,
                            final int requestCode, final Intent intent) {
        final PendingIntent pendingIntent = PendingIntent.getActivity(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        final Notification.Action.Builder action =
                new Notification.Action.Builder((Icon) null, context.getString(label), pendingIntent);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            action.setAuthenticationRequired(true); // unlock the phone first
        }
        builder.addAction(action.build());
    }
}

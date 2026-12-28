package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.view.View;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.R;

import java.util.Calendar;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Breakfast, lunch, dinner, snack, or any time: how meals and recipes are sorted, and picking one. */
public final class MealType {

    static final int[] NAMES = {R.string.carblookup_meal_time_any, R.string.carblookup_filter_breakfast,
            R.string.carblookup_filter_lunch, R.string.carblookup_filter_dinner, R.string.carblookup_filter_snack};
    private static final int[] BUTTONS = {R.id.mealAny, R.id.mealBreakfast, R.id.mealLunch, R.id.mealDinner,
            R.id.mealSnack};

    private MealType() {
    }

    /** Index into {@link FavoriteQuickLog#MEAL_KEYS} for the time of day. */
    static int indexForTime(final long timestamp) {
        final Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(timestamp);
        return FavoriteQuickLog.mealTimeIndexForHour(calendar.get(Calendar.HOUR_OF_DAY));
    }

    public static String keyForTime(final long timestamp) {
        return FavoriteQuickLog.MEAL_KEYS[indexForTime(timestamp)];
    }

    /** "any" for a key that isn't known. */
    static int index(final String key) {
        for (int i = 0; i < FavoriteQuickLog.MEAL_KEYS.length; i++) {
            if (FavoriteQuickLog.MEAL_KEYS[i].equals(key)) return i;
        }
        return 0;
    }

    static String name(final Context context, final String key) {
        return context.getString(NAMES[index(key)]);
    }

    /** The five buttons of carblookup_meal_types, with one of them picked. */
    static void bindButtons(final View view, final int picked, final IntConsumer onPick) {
        showPicked(view, picked);
        for (int i = 0; i < BUTTONS.length; i++) {
            final int index = i;
            view.findViewById(BUTTONS[i]).setOnClickListener(v -> {
                showPicked(view, index);
                onPick.accept(index);
            });
        }
    }

    static void showPicked(final View view, final int picked) {
        for (int i = 0; i < BUTTONS.length; i++) {
            Look.fill((TextView) view.findViewById(BUTTONS[i]), i == picked, R.color.look_time_selected);
        }
    }

    /** Asks for a type in a pop-up; one tap picks it. */
    static void choose(final Activity activity, final String current, final Consumer<String> onPick) {
        final String[] names = new String[NAMES.length];
        for (int i = 0; i < names.length; i++) names[i] = activity.getString(NAMES[i]);
        new AlertDialog.Builder(activity)
                .setTitle(R.string.carblookup_meal_type)
                .setSingleChoiceItems(names, index(current), (dialog, which) -> {
                    dialog.dismiss();
                    if (which != index(current)) onPick.accept(FavoriteQuickLog.MEAL_KEYS[which]);
                })
                .setNegativeButton(R.string.carblookup_cancel, null)
                .show();
    }
}

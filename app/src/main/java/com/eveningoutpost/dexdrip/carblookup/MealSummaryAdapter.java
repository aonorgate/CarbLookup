package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import com.eveningoutpost.dexdrip.R;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

public class MealSummaryAdapter extends ArrayAdapter<MealSummary> {
    private static final long DAY_MS = 24 * 60 * 60 * 1000L;
    private final DateFormat dateFormat;

    public MealSummaryAdapter(Context context, List<MealSummary> meals) {
        super(context, 0, meals);
        dateFormat = android.text.format.DateFormat.getMediumDateFormat(context);
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        MealSummary meal = getItem(position);

        if (convertView == null) {
            convertView = LayoutInflater.from(getContext()).inflate(R.layout.item_meal_row, parent, false);
        }

        TextView nameTextView = convertView.findViewById(R.id.mealNameTextView);
        TextView detailTextView = convertView.findViewById(R.id.mealDetailTextView);
        TextView carbsTextView = convertView.findViewById(R.id.mealCarbsTextView);

        TextView dayTextView = convertView.findViewById(R.id.mealDayTextView);
        boolean newDay = position == 0 || !ClockTime.isSameDay(getItem(position - 1).savedAt, meal.savedAt);
        dayTextView.setVisibility(newDay ? View.VISIBLE : View.GONE);
        dayTextView.setText(newDay ? day(meal.savedAt) : "");

        nameTextView.setText(MealTitle.of(getContext(), meal));
        StringBuilder detail = new StringBuilder(mealTimeLabel(meal.mealTime));
        if (detail.length() > 0) detail.append(' ');
        detail.append(ClockTime.format(meal.savedAt));
        if (meal.notes != null && !meal.notes.trim().isEmpty()) {
            detail.append(" · ").append(meal.notes.trim());
        }
        detailTextView.setText(detail);
        carbsTextView.setText(getContext().getString(R.string.carblookup_grams_spaced_format, FavoriteQuickLog.number(meal.totalCarbs)));

        return convertView;
    }

    /** "Today", "Yesterday", "Thursday" for the last week, then the date. */
    private String day(long time) {
        long now = System.currentTimeMillis();
        if (ClockTime.isSameDay(time, now)) return getContext().getString(R.string.carblookup_today);
        if (ClockTime.isSameDay(time + DAY_MS, now)) return getContext().getString(R.string.carblookup_yesterday);
        String day = new SimpleDateFormat("EEEE", Locale.getDefault()).format(time);
        return now - time < 6 * DAY_MS ? day
                : new SimpleDateFormat("EEE", Locale.getDefault()).format(time) + " " + dateFormat.format(time);
    }

    private String mealTimeLabel(String mealTime) {
        if (mealTime == null) {
            return "";
        }
        switch (mealTime) {
            case "breakfast":
                return getContext().getString(R.string.carblookup_filter_breakfast);
            case "lunch":
                return getContext().getString(R.string.carblookup_filter_lunch);
            case "dinner":
                return getContext().getString(R.string.carblookup_filter_dinner);
            case "snack":
                return getContext().getString(R.string.carblookup_filter_snack);
            default:
                return "";
        }
    }
}
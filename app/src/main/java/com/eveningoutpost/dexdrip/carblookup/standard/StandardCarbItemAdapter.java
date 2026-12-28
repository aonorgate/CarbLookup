package com.eveningoutpost.dexdrip.carblookup.standard;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.eveningoutpost.dexdrip.R;

import java.util.List;

public class StandardCarbItemAdapter extends ArrayAdapter<StandardCarbItem> {
    private final boolean showGroup;

    public StandardCarbItemAdapter(@NonNull Context context, @NonNull List<StandardCarbItem> items, boolean showGroup) {
        super(context, 0, items);
        this.showGroup = showGroup;
    }

    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(getContext()).inflate(R.layout.item_standard_carb_food, parent, false);
        }
        StandardCarbItem item = getItem(position);
        if (item == null) {
            return view;
        }

        TextView name = view.findViewById(R.id.standardFoodNameTextView);
        TextView carbs = view.findViewById(R.id.standardFoodCarbsTextView);
        TextView portions = view.findViewById(R.id.standardFoodPortionsTextView);
        TextView group = view.findViewById(R.id.standardFoodGroupTextView);

        name.setText(item.name);
        carbs.setText(getContext().getString(R.string.carblookup_standard_food_carbs_unit_format,
            item.carbsPer100PortionUnits(), item.portionUnit));
        portions.setText(getContext().getString(R.string.carblookup_portion_sizes_format,
                portion(R.string.carblookup_portion_small_unit_format, item, item.smallPortionGrams),
                portion(R.string.carblookup_portion_medium_unit_format, item, item.mediumPortionGrams),
                portion(R.string.carblookup_portion_large_unit_format, item, item.largePortionGrams)));
        group.setText(item.category.label());
        group.setVisibility(showGroup ? View.VISIBLE : View.GONE);
        return view;
    }

    /** Its spaces don't break, so a size stays on one line. */
    private String portion(int label, StandardCarbItem item, double grams) {
        return getContext().getString(label, formatAmount(item.displayAmountForGrams(grams)), item.portionUnit)
                .replace(' ', '\u00a0');
    }

    private String formatAmount(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.000001) {
            return String.format(java.util.Locale.US, "%.0f", value);
        }
        return String.format(java.util.Locale.US, "%.1f", value);
    }
}

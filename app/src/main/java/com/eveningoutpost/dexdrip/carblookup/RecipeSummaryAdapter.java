package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.model.RecipeSummary;

import java.util.List;
import java.util.Locale;

public class RecipeSummaryAdapter extends ArrayAdapter<Object> {

    /** @param rows recipes, and headings as text */
    public RecipeSummaryAdapter(Context context, List<Object> rows) {
        super(context, 0, rows);
    }

    @Override
    public boolean areAllItemsEnabled() {
        return false;
    }

    @Override
    public boolean isEnabled(int position) {
        return getItem(position) instanceof RecipeSummary;
    }

    @Override
    public int getViewTypeCount() {
        return 2;
    }

    @Override
    public int getItemViewType(int position) {
        return isEnabled(position) ? 0 : 1;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        if (!isEnabled(position)) {
            TextView heading = (TextView) (convertView != null ? convertView
                    : LayoutInflater.from(getContext()).inflate(R.layout.carblookup_list_heading, parent, false));
            heading.setText((String) getItem(position));
            return heading;
        }
        RecipeSummary recipe = (RecipeSummary) getItem(position);

        if (convertView == null) {
            convertView = LayoutInflater.from(getContext()).inflate(R.layout.item_recipe_row, parent, false);
        }

        TextView nameView = convertView.findViewById(R.id.recipeNameTextView);
        TextView detailView = convertView.findViewById(R.id.recipeDetailTextView);
        TextView carbsView = convertView.findViewById(R.id.recipeCarbsTextView);

        nameView.setText(recipe.name);
        detailView.setText(String.format(Locale.getDefault(),
            getContext().getString(R.string.carblookup_recipe_summary_format),
            getContext().getResources().getQuantityString(R.plurals.carblookup_items, recipe.itemCount, recipe.itemCount),
            getContext().getResources().getQuantityString(R.plurals.carblookup_portions,
                    recipe.portionCount == 1 ? 1 : 2, FavoriteQuickLog.number(recipe.portionCount)),
                MealType.name(getContext(), recipe.mealTime)));
        carbsView.setText(String.format(Locale.getDefault(), getContext().getString(R.string.carblookup_per_portion_format), recipe.carbsPerPortion));

        return convertView;
    }
}

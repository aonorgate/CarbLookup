package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

import androidx.core.content.ContextCompat;

import com.eveningoutpost.dexdrip.R;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Usual foods as buttons, two to a row, outlined while they are in the meal. */
final class UsualFoodGrid {

    private static final int PER_ROW = 2;

    private UsualFoodGrid() {
    }

    static void show(final Activity activity, final LinearLayout grid, final List<UsualFood> foods,
                     final Predicate<UsualFood> chosen, final Consumer<UsualFood> onTap) {
        grid.removeAllViews();
        final int gap = activity.getResources().getDimensionPixelSize(R.dimen.look_gap);
        LinearLayout row = null;
        for (int i = 0; i < foods.size(); i++) {
            final UsualFood food = foods.get(i);
            if (i % PER_ROW == 0) {
                row = new LinearLayout(activity);
                row.setBaselineAligned(false);
                final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                params.bottomMargin = gap;
                grid.addView(row, params);
            }
            final Button button = (Button) activity.getLayoutInflater().inflate(R.layout.carblookup_usual_food, row, false);
            if (i % PER_ROW > 0) ((LinearLayout.LayoutParams) button.getLayoutParams()).setMarginStart(gap);
            final SpannableString text = new SpannableString(food.describe(activity));
            text.setSpan(new ForegroundColorSpan(ContextCompat.getColor(activity, R.color.look_carbs)),
                    text.toString().indexOf('\n'), text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            button.setText(text);
            Look.outline(button, chosen.test(food), R.color.look_carbs);
            button.setOnClickListener(v -> onTap.accept(food));
            row.addView(button);
        }
        if (foods.size() % PER_ROW > 0) { // keeps the last one the same width
            final View space = new View(activity);
            final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, 0, 1);
            params.setMarginStart(gap);
            row.addView(space, params);
        }
    }
}

package com.eveningoutpost.dexdrip.carblookup;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.core.content.ContextCompat;

import com.eveningoutpost.dexdrip.R;

/** The parts of the shared look (carblookup_look.xml) that change as things are chosen. */
public final class Look {

    private Look() {
    }

    /** One of a few things to show, outlined in its own colour while it is the one shown. */
    public static void outline(final View view, final boolean chosen, @ColorRes final int accent) {
        view.setBackground(box(view, chosen ? R.color.look_selected : R.color.look_card, chosen ? accent : 0));
        view.setSelected(chosen);
    }

    /** An amount or choice, filled in its own colour once picked. */
    public static void fill(final TextView view, final boolean chosen, @ColorRes final int accent) {
        view.setBackground(box(view, chosen ? accent : R.color.look_button, 0));
        view.setTextColor(chosen ? Color.BLACK : Color.WHITE);
        view.setSelected(chosen);
    }

    private static Drawable box(final View view, @ColorRes final int fill, @ColorRes final int outline) {
        final GradientDrawable shape = new GradientDrawable();
        shape.setColor(ContextCompat.getColor(view.getContext(), fill));
        shape.setCornerRadius(view.getResources().getDimension(R.dimen.look_corner));
        if (outline != 0) {
            shape.setStroke(Math.round(2 * view.getResources().getDisplayMetrics().density),
                    ContextCompat.getColor(view.getContext(), outline));
        }
        return new RippleDrawable(ColorStateList.valueOf(0x55ffffff), shape, null);
    }
}

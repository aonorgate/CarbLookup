package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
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

    /** e.g. "60 g carbs", with the number standing out. */
    public static CharSequence amount(final String text) {
        final SpannableString amount = new SpannableString(text);
        final int unit = text.indexOf(' ');
        if (unit > 0) {
            amount.setSpan(new RelativeSizeSpan(0.45f), unit, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return amount;
    }

    /** Takes no space while there is nothing to say. */
    static void showOrHide(final TextView view, final String text) {
        view.setText(text);
        view.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** The text with one part of it larger. */
    static CharSequence larger(final String text, final String part) {
        final SpannableString spanned = new SpannableString(text);
        final int start = text.indexOf(part);
        spanned.setSpan(new RelativeSizeSpan(1.35f), start, start + part.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return spanned;
    }

    /** At the bottom of the screen, always the same size there, so that nothing moves while it is used. */
    public static void placeWindow(final Activity activity, final int heightDp) {
        final DisplayMetrics screen = activity.getResources().getDisplayMetrics();
        final boolean wide = screen.widthPixels > screen.heightPixels;
        final Window window = activity.getWindow();
        window.setLayout(Math.round(Math.min((wide ? 760 : 420) * screen.density, screen.widthPixels * 0.96f)),
                Math.round(Math.min((wide ? 420 : heightDp) * screen.density, screen.heightPixels * 0.97f)));
        window.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        final WindowManager.LayoutParams params = window.getAttributes();
        params.y = Math.round(6 * screen.density);
        params.dimAmount = 0.5f;
        window.setAttributes(params);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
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

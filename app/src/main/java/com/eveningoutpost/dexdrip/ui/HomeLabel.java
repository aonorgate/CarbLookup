package com.eveningoutpost.dexdrip.ui;

import android.content.Context;
import android.graphics.Color;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.ColorInt;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.eveningoutpost.dexdrip.R;

/** A small label over the chart, which takes up no room at all while it has nothing to say. */
public class HomeLabel extends AppCompatTextView {

    private static final double READABLE_CONTRAST = 4.5;

    public HomeLabel(final Context context, final AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec); // always, or the text view has no layout to draw
        if (isBlank()) setMeasuredDimension(0, 0);
    }

    @Override
    public void setVisibility(final int visibility) {
        super.setVisibility(visibility == View.INVISIBLE ? View.GONE : visibility);
    }

    /** The colour asked for, made lighter if it would be hard to read on the label. */
    @Override
    public void setTextColor(@ColorInt final int color) {
        super.setTextColor(readable(color, ContextCompat.getColor(getContext(), R.color.look_card)));
    }

    @ColorInt
    static int readable(@ColorInt final int color, @ColorInt final int background) {
        final int solid = ColorUtils.setAlphaComponent(color, 255);
        for (int step = 0; step < 10; step++) {
            final int lighter = ColorUtils.blendARGB(solid, Color.WHITE, step / 10f);
            if (ColorUtils.calculateContrast(lighter, background) >= READABLE_CONTRAST) return lighter;
        }
        return Color.WHITE;
    }

    /** Removes the line breaks and spaces left at either end after building the text up in parts. */
    public void tidy() {
        final CharSequence text = getText();
        int start = 0;
        int end = text.length();
        while (start < end && Character.isWhitespace(text.charAt(start))) start++;
        while (end > start && Character.isWhitespace(text.charAt(end - 1))) end--;
        if (start > 0 || end < text.length()) setText(text.subSequence(start, end).toString());
    }

    private boolean isBlank() {
        return getText().toString().trim().isEmpty();
    }
}

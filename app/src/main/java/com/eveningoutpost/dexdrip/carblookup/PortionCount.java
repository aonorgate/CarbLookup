package com.eveningoutpost.dexdrip.carblookup;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.utils.DecimalInput;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * "How many", beside an amount: typing either works out the other. The amount is what carbs are
 * worked out from; the count is only rounded for display. Hidden while the size of a portion isn't known.
 */
final class PortionCount {

    private static final double STEP = 0.5;
    private static final String STATE_SIZE = "portion_count_size";
    private static final String STATE_TYPED = "portion_count_amount_typed";

    private final View row;
    private final EditText count;
    private final EditText amount;
    private String unit = "g";
    private double size; // one portion, in the same unit as the amount
    private boolean amountTyped;
    private boolean updating;

    /** @param row holds the views of carblookup_portion_count; the plus and minus are optional */
    PortionCount(final View row, final EditText amount) {
        this.row = row;
        this.amount = amount;
        count = row.findViewById(R.id.portionNumberEditText);
        row.setVisibility(View.GONE);
        onChanged(count, () -> {
            amountTyped = false;
            showAmount();
        });
        onChanged(amount, () -> {
            amountTyped = true;
            showCount();
        });
        final View minus = row.findViewById(R.id.portionMinusButton);
        final View plus = row.findViewById(R.id.portionPlusButton);
        if (minus != null) minus.setOnClickListener(v -> step(-STEP));
        if (plus != null) plus.setOnClickListener(v -> step(STEP));
    }

    void setUnit(final String unit) {
        this.unit = unit;
    }

    /** Sets the size of one portion, 0 for not known. An amount already there is kept; otherwise it is one portion. */
    void setSize(final double newSize) {
        showSize(newSize);
        if (size <= 0 || amount.length() > 0) return;
        setText(count, "1");
        showAmount();
    }

    /** As {@link #setSize}, but an empty amount stays empty. */
    void showSize(final double newSize) {
        size = newSize > 0 ? newSize : 0;
        row.setVisibility(size > 0 ? View.VISIBLE : View.GONE);
        if (size <= 0) return;
        ((TextView) row.findViewById(R.id.portionSizeTextView)).setText(
                row.getContext().getString(R.string.carblookup_times_portion_format, text(size), unit));
        showCount();
    }

    /** Another size of the same food: as many portions as before. */
    void changeSize(final double newSize) {
        final double portions = value(count);
        setText(amount, "");
        setSize(newSize);
        if (portions > 0) setText(count, text(portions));
        amountTyped = false;
        showAmount();
    }

    /** One portion, 0 when not known. */
    double size() {
        return size;
    }

    /** What to keep as the usual portion: one portion, unless another amount was typed. */
    double usualPortion() {
        return size > 0 && !amountTyped ? size : value(amount);
    }

    void save(final Bundle state) {
        state.putDouble(STATE_SIZE, size);
        state.putBoolean(STATE_TYPED, amountTyped);
    }

    /** Call once the boxes have their text back. */
    void restore(final Bundle state) {
        if (state.getDouble(STATE_SIZE) > 0) setSize(state.getDouble(STATE_SIZE));
        amountTyped = state.getBoolean(STATE_TYPED);
    }

    private void step(final double by) {
        final double now = value(count);
        final double next = now > 0 ? now + by : 1;
        if (next > 0) count.setText(text(next));
    }

    private void showAmount() {
        final double portions = value(count);
        setText(amount, portions > 0 ? text(portions * size) : "");
    }

    private void showCount() {
        if (size <= 0) return;
        final double total = value(amount);
        setText(count, total > 0 ? text(total / size) : "");
    }

    /** Without this box changing the other one back. Other listeners still hear of it. */
    private void setText(final EditText box, final String text) {
        if (box.getText().toString().equals(text)) return;
        updating = true;
        box.setText(text);
        updating = false;
    }

    private void onChanged(final EditText box, final Runnable action) {
        box.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(final CharSequence s, final int start, final int before, final int after) {
            }

            @Override
            public void onTextChanged(final CharSequence s, final int start, final int before, final int after) {
            }

            @Override
            public void afterTextChanged(final Editable s) {
                if (!updating && size > 0) action.run();
            }
        });
    }

    /** 0 when it isn't a number above 0. */
    private static double value(final EditText box) {
        try {
            return Math.max(0, DecimalInput.parse(box.getText()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** At most two decimals, e.g. "37.5" or "2". */
    static String text(final double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /** e.g. "2 × 37.5 g"; null for a single portion, or an amount that isn't a simple number of them. */
    static String describe(final android.content.Context context, final double grams, final double sizeGrams) {
        if (sizeGrams <= 0 || grams <= 0) return null;
        final double halves = Math.rint(grams / sizeGrams / STEP) * STEP;
        if (halves <= 0 || halves == 1 || Math.abs(halves * sizeGrams - grams) > 0.05) return null;
        return context.getString(R.string.carblookup_portions_of_format, text(halves), text(sizeGrams));
    }
}

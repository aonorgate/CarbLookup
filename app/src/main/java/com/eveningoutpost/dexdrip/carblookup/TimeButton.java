package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.StringRes;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;

/** When something is logged for: a small button that says so, and opens a {@link TimeStepper} to change it. */
public final class TimeButton {

    private final Activity activity;
    private final Button button;
    private final View picker;
    private final TimeStepper stepper;

    /** Fills in carblookup_window_header.xml. */
    public static TimeButton inHeader(final Activity activity, final CharSequence title, final Runnable close,
                                      final Bundle state, final Runnable onChange) {
        ((TextView) activity.findViewById(R.id.windowTitle)).setText(title);
        activity.findViewById(R.id.windowCloseButton).setOnClickListener(v -> close.run());
        return new TimeButton(activity, activity.findViewById(R.id.windowTimeButton), state, onChange);
    }

    public static TimeButton inHeader(final Activity activity, @StringRes final int title, final Runnable close,
                                      final Bundle state, final Runnable onChange) {
        return inHeader(activity, activity.getString(title), close, state, onChange);
    }

    private TimeButton(final Activity activity, final Button button, final Bundle state, final Runnable onChange) {
        this.activity = activity;
        this.button = button;
        picker = activity.getLayoutInflater().inflate(R.layout.carblookup_time_dialog, null);
        stepper = new TimeStepper(activity, picker.findViewById(R.id.timeStepper), state, () -> {
            show();
            onChange.run();
        });
        button.setOnClickListener(v -> open());
        show();
    }

    private void open() {
        final long before = stepper.isNow() ? 0 : stepper.timestamp();
        final ViewGroup last = (ViewGroup) picker.getParent();
        if (last != null) last.removeView(picker);
        new AlertDialog.Builder(activity)
                .setView(picker)
                .setPositiveButton(R.string.carblookup_done, null)
                .setNegativeButton(R.string.carblookup_cancel, (dialog, which) -> stepper.set(before))
                .show();
    }

    /** Stands out unless it is now, so that a changed time is not missed. */
    private void show() {
        final boolean now = stepper.isNow();
        final String time = now ? activity.getString(R.string.carblookup_time_now)
                : TimeStepper.clock(activity, stepper.timestamp(), JoH.tsl());
        button.setText(time);
        button.setContentDescription(time + ". " + activity.getString(R.string.carblookup_time_change));
        Look.outline(button, !now, R.color.look_carbs);
    }

    public void hide() {
        button.setVisibility(View.GONE);
    }

    public void save(final Bundle state) {
        stepper.save(state);
    }

    /** @param time to start at, or 0 for now */
    public void set(final long time) {
        stepper.set(time);
    }

    public boolean isNow() {
        return stepper.isNow();
    }

    public long timestamp() {
        return stepper.timestamp();
    }

    public boolean isYesterday() {
        return stepper.isYesterday();
    }
}

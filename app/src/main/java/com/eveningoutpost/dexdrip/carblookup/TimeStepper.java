package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;

import java.util.Calendar;

/**
 * Now, or a time nudged by 5 minutes or an hour, or picked on Android's clock:
 * carblookup_time_stepper.xml. It never goes further ahead than xDrip will log.
 */
public final class TimeStepper {

    private static final String STATE_TIME = "time_stepper_time";
    // the chart reads a time further back than this as one still to come
    static final long MAX_BACK_MS = 23 * Constants.HOUR_IN_MS - Constants.MINUTE_IN_MS;
    private static final long REFRESH_MS = 5 * Constants.SECOND_IN_MS;

    private final Activity activity;
    private final View view;
    private final TextView value;
    private final TextView now;
    private final Runnable onChange;
    private long chosen; // 0 for now, whenever that is

    public TimeStepper(final Activity activity, final Bundle state, final Runnable onChange) {
        this(activity, activity.findViewById(R.id.timeStepper), state, onChange);
    }

    TimeStepper(final Activity activity, final View view, final Bundle state, final Runnable onChange) {
        this.activity = activity;
        this.onChange = onChange;
        this.view = view;
        value = view.findViewById(R.id.timeStepperValue);
        now = view.findViewById(R.id.timeStepperNow);
        view.findViewById(R.id.timeStepperBackHour).setOnClickListener(v -> step(-Constants.HOUR_IN_MS));
        view.findViewById(R.id.timeStepperBack).setOnClickListener(v -> step(-5 * Constants.MINUTE_IN_MS));
        view.findViewById(R.id.timeStepperForward).setOnClickListener(v -> step(5 * Constants.MINUTE_IN_MS));
        view.findViewById(R.id.timeStepperPick).setOnClickListener(v -> pick());
        now.setOnClickListener(v -> set(0));
        chosen = state != null ? state.getLong(STATE_TIME) : 0;
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(final View v) {
                keepUpToDate();
            }

            @Override
            public void onViewDetachedFromWindow(final View v) {
            }
        });
        show();
    }

    private void keepUpToDate() {
        if (!view.isAttachedToWindow()) return;
        show();
        view.postDelayed(this::keepUpToDate, REFRESH_MS);
    }

    public void save(final Bundle state) {
        state.putLong(STATE_TIME, chosen);
    }

    /** @param time to start at, or 0 for now */
    public void set(final long time) {
        final long current = JoH.tsl();
        if (Math.abs(time - current) < Constants.MINUTE_IN_MS / 2) {
            chosen = 0;
        } else {
            chosen = time == 0 ? 0 : Math.max(current - MAX_BACK_MS, Math.min(current + ClockTime.MAX_FUTURE_MS, time));
        }
        show();
        onChange.run();
    }

    private void step(final long by) {
        set(timestamp() + by);
    }

    private void pick() {
        final Calendar time = Calendar.getInstance();
        time.setTimeInMillis(timestamp());
        new TimePickerDialog(activity, (picker, hour, minute) -> set(ClockTime.nearest(hour, minute, JoH.tsl())),
                time.get(Calendar.HOUR_OF_DAY), time.get(Calendar.MINUTE), true).show();
    }

    public boolean isNow() {
        return chosen == 0;
    }

    public long timestamp() {
        return isNow() ? JoH.tsl() : chosen;
    }

    public boolean isYesterday() {
        final long current = JoH.tsl();
        return timestamp() < current && !ClockTime.isSameDay(timestamp(), current);
    }

    private void show() {
        value.setText(describe(activity, timestamp(), JoH.tsl()));
        view.findViewById(R.id.timeStepperPick).setContentDescription(
                value.getText() + ". " + activity.getString(R.string.carblookup_time_change));
        Look.fill(now, isNow(), R.color.look_time_selected);
    }

    /** e.g. "09:42 · Now", "23:50 yesterday · 25 min ago" or "10:00 · in 18 min". */
    static String describe(final Context context, final long time, final long now) {
        final long minutes = Math.round((now - time) / (double) Constants.MINUTE_IN_MS);
        final long size = Math.abs(minutes);
        final String amount = size < 60 ? context.getString(R.string.carblookup_time_minutes_format, size)
                : size % 60 == 0 ? context.getString(R.string.carblookup_time_hours_format, size / 60)
                : context.getString(R.string.carblookup_time_hours_minutes_format, size / 60, size % 60);
        final String distance = minutes == 0 ? context.getString(R.string.carblookup_time_now)
                : context.getString(minutes > 0 ? R.string.carblookup_time_ago_format
                        : R.string.carblookup_time_in_format, amount);
        return context.getString(R.string.carblookup_time_label_format, clock(context, time, now), distance);
    }

    /** e.g. "09:42", "23:50 yesterday" or "18:30 on 24 Dec". */
    static String clock(final Context context, final long time, final long now) {
        final String clock = ClockTime.format(time);
        if (ClockTime.isSameDay(time, now)) return clock;
        if (time < now && !ClockTime.isSameDay(time + Constants.DAY_IN_MS, now)) {
            return context.getString(R.string.carblookup_time_day_format, clock, ClockTime.day(time));
        }
        return context.getString(time < now ? R.string.carblookup_time_yesterday_format
                : R.string.carblookup_time_tomorrow_format, clock);
    }
}

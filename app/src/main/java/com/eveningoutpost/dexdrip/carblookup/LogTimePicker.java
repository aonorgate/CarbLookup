package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;

/** "Now", "15 min", "30 min" and "1 h" ago buttons, or a typed time: carblookup_log_time.xml. */
final class LogTimePicker {

    private final Activity activity;
    private final RadioGroup choices;
    private final EditText typed;
    private final TextView note;
    private long startTime; // the time it opened with, or 0 for now

    LogTimePicker(final Activity activity) {
        this.activity = activity;
        choices = activity.findViewById(R.id.logTimeChoices);
        typed = activity.findViewById(R.id.logTimeEditText);
        note = activity.findViewById(R.id.logTimeNote);
        choices.setOnCheckedChangeListener((group, checkedId) -> {
            // this is also called, with the old choice, when that choice is cleared
            final RadioButton choice = group.findViewById(checkedId);
            if (choice != null && choice.isChecked()) typed.setText("");
        });
        typed.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(final CharSequence s, final int start, final int count, final int after) {
            }

            @Override
            public void onTextChanged(final CharSequence s, final int start, final int before, final int count) {
            }

            @Override
            public void afterTextChanged(final Editable s) {
                if (s.length() > 0) {
                    choices.clearCheck();
                } else if (choices.getCheckedRadioButtonId() == View.NO_ID) {
                    choices.check(R.id.logTimeNow);
                }
                showNote();
            }
        });
    }

    void startAt(final long timestamp) {
        startTime = timestamp;
        typed.setText(ClockTime.format(timestamp));
    }

    /** Null when the typed time isn't valid. */
    private Long timestamp() {
        final long now = System.currentTimeMillis();
        final String text = typed.getText().toString().trim();
        if (text.isEmpty()) return now - offset();
        if (startTime > 0 && text.equals(ClockTime.format(startTime))) return startTime;
        return ClockTime.resolve(text, now);
    }

    private long offset() {
        final int checked = choices.getCheckedRadioButtonId();
        if (checked == R.id.logTime15) return 15 * Constants.MINUTE_IN_MS;
        if (checked == R.id.logTime30) return 30 * Constants.MINUTE_IN_MS;
        if (checked == R.id.logTime60) return 60 * Constants.MINUTE_IN_MS;
        return 0;
    }

    /** The chosen time, or null after saying what is wrong with it. */
    Long validTimestampOrToast() {
        final Long timestamp = timestamp();
        if (timestamp == null) {
            Toast.makeText(activity, R.string.carblookup_invalid_meal_clock_time, Toast.LENGTH_SHORT).show();
            return null;
        }
        if (timestamp - System.currentTimeMillis() > ClockTime.MAX_FUTURE_MS) {
            Toast.makeText(activity, R.string.toast_treatment_more_than_one_hour_in_the_future, Toast.LENGTH_LONG).show();
            return null;
        }
        return timestamp;
    }

    private void showNote() {
        final Long timestamp = timestamp();
        final boolean yesterday = timestamp != null && timestamp < System.currentTimeMillis()
                && !ClockTime.isSameDay(timestamp, System.currentTimeMillis());
        if (yesterday) {
            note.setText(activity.getString(R.string.carblookup_confirm_log_yesterday, ClockTime.format(timestamp)));
        }
        note.setVisibility(yesterday ? View.VISIBLE : View.GONE);
    }
}

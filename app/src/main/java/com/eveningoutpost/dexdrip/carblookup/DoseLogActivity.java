package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import com.eveningoutpost.dexdrip.PhoneKeypadInputActivity;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;

/** Logs one insulin dose over whatever app is open, in one tap once the amount is entered. */
public class DoseLogActivity extends PhoneKeypadInputActivity {

    static final String EXTRA_MEAL_TIME = "meal_time";

    /** @param mealTime the meal the dose is for, or 0 when it isn't for one */
    static Intent intent(final Context context, final long mealTime) {
        return new Intent(context, DoseLogActivity.class)
                .putExtra(EXTRA_MEAL_TIME, mealTime)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    }

    @Override
    protected void onCreate(final Bundle state) {
        super.onCreate(state);
        if (state == null && mealTime() > 0) time.set(mealTime());
        AlreadyLogged.show(this, findViewById(R.id.alreadyLoggedTextView), mealTime());
    }

    private long mealTime() {
        return getIntent().getLongExtra(EXTRA_MEAL_TIME, 0);
    }

    @Override
    protected boolean insulinOnly() {
        return true;
    }

    @Override
    protected boolean hasTime() {
        return true;
    }

    @Override
    protected String heading() {
        return getString(R.string.carblookup_log_insulin);
    }

    @Override
    protected String logLabel(final String amounts) {
        return getString(R.string.carblookup_log_format, amounts);
    }

    @Override
    protected void submit() {
        final MealDose dose = MealDose.fromResult(doseResult());
        final long timestamp = time.timestamp();
        final String uuid = dose != null ? createMealLogService().logDose(dose, timestamp) : null;
        if (uuid == null) {
            allowResubmit();
            Toast.makeText(this, R.string.carblookup_dose_not_logged, Toast.LENGTH_LONG).show();
            return;
        }
        UndoLogged.offer(null, uuid, dose.describe(), timestamp);
        Toast.makeText(getApplicationContext(), getString(R.string.carblookup_dose_logged_format,
                dose.describe(), ClockTime.format(timestamp)), Toast.LENGTH_LONG).show();
        finishAndRemoveTask(); // back to the app that was open
    }

    protected MealLogService createMealLogService() {
        return new MealLogService(new MealRepository(this));
    }
}

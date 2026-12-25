package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;

/**
 * Logs one insulin dose over whatever app is open: the insulin popup, always empty, then a box to
 * check the dose and its time. Nothing is saved until Log is tapped there.
 */
public class DoseLogActivity extends AppCompatActivity {

    static final String EXTRA_MEAL_TIME = "meal_time";
    private static final String STATE_INSULINS = "dose_insulins";
    private static final String STATE_UNITS = "dose_units";
    private static final int REQUEST_DOSE = 1;

    private MealDose dose;
    private LogTimePicker timePicker;
    private boolean logged;

    /** @param mealTime the meal the dose is for, or 0 when it isn't for one */
    static Intent intent(final Context context, final long mealTime) {
        return new Intent(context, DoseLogActivity.class)
                .putExtra(EXTRA_MEAL_TIME, mealTime)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    }

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dose_log);
        setFinishOnTouchOutside(false); // a stray tap must not lose the dose
        timePicker = new LogTimePicker(this);
        findViewById(R.id.doseLogButton).setOnClickListener(v -> log());
        findViewById(R.id.doseChangeButton).setOnClickListener(v -> openPopup());
        findViewById(R.id.doseCancelButton).setOnClickListener(v -> finishAndRemoveTask());

        if (savedInstanceState == null) {
            if (mealTime() > 0) timePicker.startAt(mealTime());
            openPopup();
        } else {
            dose = MealDose.fromArrays(savedInstanceState.getStringArray(STATE_INSULINS),
                    savedInstanceState.getDoubleArray(STATE_UNITS));
        }
        showDose();
    }

    private long mealTime() {
        return getIntent().getLongExtra(EXTRA_MEAL_TIME, 0);
    }

    private void openPopup() {
        startActivityForResult(MealDose.popupIntent(this, dose), REQUEST_DOSE);
    }

    @Override
    protected void onSaveInstanceState(@NonNull final Bundle outState) {
        super.onSaveInstanceState(outState);
        if (dose != null) {
            outState.putStringArray(STATE_INSULINS, dose.insulinNames());
            outState.putDoubleArray(STATE_UNITS, dose.unitsPerInsulin());
        }
    }

    @Override
    protected void onActivityResult(final int requestCode, final int resultCode, final Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_DOSE) return;
        final MealDose entered = resultCode == RESULT_OK ? MealDose.fromResult(data) : null;
        if (entered != null) dose = entered;
        if (dose == null) {
            finishAndRemoveTask(); // closed the popup without a dose
            return;
        }
        showDose();
    }

    private void showDose() {
        // only the popup shows until there is a dose to check
        final WindowManager.LayoutParams window = getWindow().getAttributes();
        window.alpha = dose != null ? 1 : 0;
        getWindow().setAttributes(window);
        if (dose == null) return;
        ((TextView) findViewById(R.id.doseTextView)).setText(dose.describe());
        AlreadyLogged.show(this, findViewById(R.id.alreadyLoggedTextView), mealTime());
    }

    private void log() {
        if (logged || dose == null) return;
        final Long timestamp = timePicker.validTimestampOrToast();
        if (timestamp == null) return;
        logged = true; // a second tap must not log it twice
        if (!createMealLogService().logDose(dose, timestamp)) {
            logged = false;
            Toast.makeText(this, R.string.carblookup_dose_not_logged, Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(getApplicationContext(), getString(R.string.carblookup_dose_logged_format,
                dose.describe(), ClockTime.format(timestamp)), Toast.LENGTH_LONG).show();
        finishAndRemoveTask(); // back to the app that was open
    }

    protected MealLogService createMealLogService() {
        return new MealLogService(new MealRepository(this));
    }
}

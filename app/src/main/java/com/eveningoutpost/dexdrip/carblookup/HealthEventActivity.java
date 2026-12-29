package com.eveningoutpost.dexdrip.carblookup;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.HealthEvent.Effort;
import com.eveningoutpost.dexdrip.carblookup.HealthEvent.Type;
import com.eveningoutpost.dexdrip.models.Treatments;

/** Logs exercise, illness or alcohol. Nothing is saved until Log is tapped. */
public class HealthEventActivity extends AppCompatActivity {

    private static final String STATE_TYPE = "event_type", STATE_EFFORT = "event_effort", STATE_AMOUNT = "event_amount";
    private static final int[] TYPES = {R.id.eventExercise, R.id.eventIllness, R.id.eventAlcohol};
    private static final int[] EFFORTS = {R.id.eventLight, R.id.eventModerate, R.id.eventHard};
    private static final int[] AMOUNTS = {R.id.eventAmount1, R.id.eventAmount2, R.id.eventAmount3, R.id.eventAmount4, R.id.eventAmount5};
    /** The amounts offered for each type: minutes, days and drinks. */
    private static final int[][] OFFERED = {{15, 30, 45, 60, 90}, {1, 2, 3, 5, 7}, {1, 2, 3, 4, 6}};
    private static final int[] AMOUNT_NAMES = {R.string.health_event_minutes, R.string.health_event_days, R.string.health_event_drinks};
    private static final int[] HELP = {R.string.health_event_exercise_help, R.string.health_event_illness_help, R.string.health_event_alcohol_help};

    private TimeStepper time;
    private Button logButton;
    private int type, effort = 1, amount = -1; // places in the lists above
    private boolean logged;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_health_event);
        Look.placeWindow(this, 560);
        if (savedInstanceState != null) {
            type = savedInstanceState.getInt(STATE_TYPE);
            effort = savedInstanceState.getInt(STATE_EFFORT);
            amount = savedInstanceState.getInt(STATE_AMOUNT);
        }
        logButton = findViewById(R.id.eventLogButton);
        for (int i = 0; i < TYPES.length; i++) {
            final int chosen = i;
            findViewById(TYPES[i]).setOnClickListener(v -> {
                if (type != chosen) amount = -1;
                type = chosen;
                show();
            });
        }
        for (int i = 0; i < EFFORTS.length; i++) {
            final int chosen = i;
            findViewById(EFFORTS[i]).setOnClickListener(v -> {
                effort = chosen;
                show();
            });
        }
        for (int i = 0; i < AMOUNTS.length; i++) {
            final int chosen = i;
            findViewById(AMOUNTS[i]).setOnClickListener(v -> {
                amount = chosen;
                show();
            });
        }
        findViewById(R.id.eventCancelButton).setOnClickListener(v -> finish());
        logButton.setOnClickListener(v -> log());
        time = new TimeStepper(this, savedInstanceState, this::show);
        show();
    }

    @Override
    protected void onSaveInstanceState(@NonNull final Bundle outState) {
        super.onSaveInstanceState(outState);
        time.save(outState);
        outState.putInt(STATE_TYPE, type);
        outState.putInt(STATE_EFFORT, effort);
        outState.putInt(STATE_AMOUNT, amount);
    }

    private void show() {
        for (int i = 0; i < TYPES.length; i++) Look.outline(findViewById(TYPES[i]), i == type, R.color.look_carbs);
        findViewById(R.id.eventEfforts).setVisibility(type == Type.EXERCISE.ordinal() ? View.VISIBLE : View.GONE);
        for (int i = 0; i < EFFORTS.length; i++) Look.fill(findViewById(EFFORTS[i]), i == effort, R.color.look_time_selected);
        ((TextView) findViewById(R.id.eventAmountName)).setText(AMOUNT_NAMES[type]);
        for (int i = 0; i < AMOUNTS.length; i++) {
            final Button button = findViewById(AMOUNTS[i]);
            button.setText(String.valueOf(OFFERED[type][i]));
            Look.fill(button, i == amount, R.color.look_time_selected);
        }
        ((TextView) findViewById(R.id.eventHelp)).setText(HELP[type]);
        logButton.setEnabled(amount >= 0);
        logButton.setText(amount < 0 ? getString(R.string.health_event_choose)
                : getString(R.string.carblookup_log_format, chosen(0).note()));
        setFinishOnTouchOutside(amount < 0); // a stray tap must not lose what was entered
    }

    private HealthEvent chosen(final long start) {
        final int size = OFFERED[type][amount];
        switch (Type.values()[type]) {
            case EXERCISE:
                return HealthEvent.exercise(Effort.values()[effort], size, start);
            case ILLNESS:
                return HealthEvent.illness(size, start);
            default:
                return HealthEvent.alcohol(size, start);
        }
    }

    private void log() {
        if (logged || amount < 0) return;
        logged = true; // a second tap must not log it twice
        final HealthEvent event = chosen(time.timestamp());
        final Treatments saved = event.save();
        if (saved == null) {
            logged = false;
            MealLogging.sayNotLogged(this);
            return;
        }
        UndoLogged.offer(null, saved.uuid, event.note(), event.start);
        Home.staticRefreshBGCharts();
        Toast.makeText(getApplicationContext(), getString(R.string.health_event_logged, event.note()), Toast.LENGTH_LONG).show();
        finish();
    }
}

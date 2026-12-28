package com.eveningoutpost.dexdrip.stats;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utils.ActivityWithMenu;
import com.eveningoutpost.dexdrip.utilitymodels.Unitized;

import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** How glucose usually runs through the day, over the last 7, 14, 30 or 90 days. */
public class DailyPatternsActivity extends ActivityWithMenu {

    private static final String PREF_DAYS = "daily_patterns_days";
    private static final int[] DAYS = {7, 14, 30, 90};
    private static final int[] BUTTONS = {R.id.patterns_7, R.id.patterns_14, R.id.patterns_30, R.id.patterns_90};
    private static final int[] MEDIANS = {R.id.patterns_night_median, R.id.patterns_morning_median, R.id.patterns_afternoon_median, R.id.patterns_evening_median};
    private static final int[] RANGES = {R.id.patterns_night_range, R.id.patterns_morning_range, R.id.patterns_afternoon_range, R.id.patterns_evening_range};
    private static final int[] LOWS = {R.id.patterns_night_low, R.id.patterns_morning_low, R.id.patterns_afternoon_low, R.id.patterns_evening_low};

    private int days;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_daily_patterns);
        JoH.fixActionBar(this);
        for (int i = 0; i < DAYS.length; i++) {
            final int choice = DAYS[i];
            findViewById(BUTTONS[i]).setOnClickListener(v -> {
                Pref.setInt(PREF_DAYS, choice);
                load(choice);
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        load(Pref.getInt(PREF_DAYS, 14));
    }

    @Override
    public String getMenuName() {
        return getString(R.string.daily_patterns);
    }

    private void load(final int wanted) {
        days = wanted;
        for (int i = 0; i < DAYS.length; i++) {
            final Button button = findViewById(BUTTONS[i]);
            button.setSelected(DAYS[i] == wanted); // said aloud by a screen reader
            button.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this,
                    DAYS[i] == wanted ? R.color.look_chosen : R.color.look_button)));
        }
        show(null);
        final long now = JoH.tsl();
        new Thread(() -> {
            final List<BgReadingStats> readings = DBSearchUtil.getReadings(false, DBSearchUtil.getXDaysTimestamp(wanted), now);
            if (readings == null) return; // it has said why
            final DailyPattern pattern = new DailyPattern(readings, DailyPatternView.limit("lowValue", "70"),
                    DailyPatternView.limit("highValue", "170"), TimeZone.getDefault());
            runOnUiThread(() -> {
                if (days == wanted && !isFinishing()) show(pattern);
            });
        }, "daily-patterns").start();
    }

    private void show(final DailyPattern pattern) {
        ((DailyPatternView) findViewById(R.id.patterns_chart)).setPattern(pattern);
        ((TextView) findViewById(R.id.patterns_days)).setText(pattern == null ? "" : getString(R.string.daily_patterns_based_on, pattern.days));
        for (int p = 0; p < DailyPattern.PARTS; p++) {
            final DailyPattern.Part part = pattern == null || !pattern.hasEnough() || pattern.parts[p].readings == 0 ? null : pattern.parts[p];
            set(MEDIANS[p], part == null ? "–" : glucose(part.median));
            set(RANGES[p], part == null ? "–" : percent(part.inRangePercent));
            set(LOWS[p], part == null ? "–" : percent(part.lowPercent));
        }
    }

    private void set(final int id, final String text) {
        ((TextView) findViewById(id)).setText(text);
    }

    private static String glucose(final double mgdl) {
        return Unitized.usingMgDl() ? JoH.qs(mgdl, 0) : String.format(Locale.getDefault(), "%.1f", mgdl * Constants.MGDL_TO_MMOLL);
    }

    /** A few lows must not be rounded away to none. */
    static String percent(final double value) {
        return value > 0 && value < 1 ? "<1%" : Math.round(value) + "%";
    }
}

package com.eveningoutpost.dexdrip.stats;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import java.util.List;
import java.util.TimeZone;

/** The daily pattern for the period chosen in Statistics. */
public class PercentileFragment extends Fragment {

    @Nullable
    @Override
    public View onCreateView(LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        final DailyPatternView view = new DailyPatternView(inflater.getContext());
        view.setTag(2); // for sharing
        view.setOnWhite(Pref.getBooleanDefaultFalse(StatsActivity.SHOW_STATISTICS_PRINT_COLOR));
        new Thread(() -> {
            final List<BgReadingStats> readings = DBSearchUtil.getReadings(false);
            if (readings == null) return;
            final DailyPattern pattern = new DailyPattern(readings, DailyPatternView.limit("lowValue", "70"),
                    DailyPatternView.limit("highValue", "170"), TimeZone.getDefault());
            view.post(() -> view.setPattern(pattern));
        }, "stats-pattern").start();
        return view;
    }
}

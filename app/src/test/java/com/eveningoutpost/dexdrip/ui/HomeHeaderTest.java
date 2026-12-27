package com.eveningoutpost.dexdrip.ui;

import static com.google.common.truth.Truth.assertThat;

import android.content.res.Resources;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;

import androidx.core.graphics.ColorUtils;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.Test;

public class HomeHeaderTest extends RobolectricTestWithConfig {

    private static final long MINUTE = Constants.MINUTE_IN_MS;

    // ===== age and change ========================================================================

    @Test
    public void age_isShortAndNeverHidesAnOldReading() {
        final Resources resources = xdrip.getAppContext().getResources();
        assertThat(ReadingAge.text(resources, -MINUTE)).isEqualTo("0 min ago");
        assertThat(ReadingAge.text(resources, 2 * MINUTE + 59_000)).isEqualTo("2 min ago");
        assertThat(ReadingAge.text(resources, 59 * MINUTE)).isEqualTo("59 min ago");
        assertThat(ReadingAge.text(resources, 65 * MINUTE)).isEqualTo("1 h 5 min ago");
        assertThat(ReadingAge.text(resources, 50 * 60 * MINUTE)).isEqualTo("2 d 2 h ago");
    }

    @Test
    public void change_losesOnlyItsUnit() {
        assertThat(ReadingAge.change("-0.4 mmol/l")).isEqualTo("-0.4");
        assertThat(ReadingAge.change("ERR")).isEqualTo("ERR");
        assertThat(ReadingAge.change(null)).isEmpty();
    }

    // ===== labels over the chart =================================================================

    @Test
    public void label_takesNoRoomUntilItHasSomethingToSay() {
        final HomeLabel label = new HomeLabel(xdrip.getAppContext(), null);
        label.setText("\n ");
        assertThat(height(label)).isEqualTo(0);
        label.append("Signal missed");
        assertThat(height(label)).isGreaterThan(0);
    }

    @Test
    public void label_hiddenLeavesNoGap() {
        final HomeLabel label = new HomeLabel(xdrip.getAppContext(), null);
        label.setVisibility(View.INVISIBLE);
        assertThat(label.getVisibility()).isEqualTo(View.GONE);
    }

    @Test
    public void label_tidyKeepsLineBreaksBetweenMessages() {
        final HomeLabel label = new HomeLabel(xdrip.getAppContext(), null);
        label.setText("\nSignal missed\n All alerts disabled\n");
        label.tidy();
        assertThat(label.getText().toString()).isEqualTo("Signal missed\n All alerts disabled");
    }

    @Test
    public void label_makesDarkColoursReadable_andLeavesOthersAlone() {
        final int card = xdrip.getAppContext().getResources().getColor(R.color.look_card);
        assertThat(ColorUtils.calculateContrast(HomeLabel.readable(0xffaa0000, card), card)).isAtLeast(4.5);
        assertThat(HomeLabel.readable(Color.YELLOW, card)).isEqualTo(Color.YELLOW);
    }

    private static int height(final View view) {
        view.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final int any = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        view.measure(any, any);
        return view.getMeasuredHeight();
    }
}

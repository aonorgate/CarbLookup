package com.eveningoutpost.dexdrip;

import static com.google.common.truth.Truth.assertThat;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

import org.junit.Test;

public class HomeHeaderFitTest extends RobolectricTestWithConfig {

    @Test
    public void countsSlotsAtTheirSetWidthWithMargins() {
        final Context context = xdrip.getAppContext();
        final LinearLayout row = new LinearLayout(context);
        final LinearLayout arrowSlot = new LinearLayout(context); // nothing in it, but still takes its width
        final LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(80, 80);
        slot.leftMargin = 5;
        row.addView(arrowSlot, slot);
        final View stats = new View(context);
        stats.setMinimumWidth(100);
        stats.setVisibility(View.GONE);
        row.addView(stats, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, 10));
        final View hidden = new View(context);
        hidden.setVisibility(View.GONE);
        row.addView(hidden, new LinearLayout.LayoutParams(50, 10));

        assertThat(Home.widthNeeded(row, stats)).isEqualTo(185);
        assertThat(Home.widthNeeded(row, null)).isEqualTo(85);
    }
}

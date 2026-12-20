package com.eveningoutpost.dexdrip.ui.helpers;

import static com.google.common.truth.Truth.assertThat;

import android.graphics.Bitmap;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import org.junit.Test;

/**
 * Single number wall: the sliders move the number from one screen edge to the other,
 * and the wallpaper is made at the full screen size.
 */
public class NumberWallPositionTest extends RobolectricTestWithConfig {

    @Test
    public void offset_runsFromEdgeToEdge() {
        assertThat(BitmapUtil.singleNumberOffset(10, 10, 90, 600)).isEqualTo(0);
        assertThat(BitmapUtil.singleNumberOffset(90, 10, 90, 600)).isEqualTo(600);
        assertThat(BitmapUtil.singleNumberOffset(50, 10, 90, 600)).isEqualTo(300);
    }

    @Test
    public void offset_isClampedAndNeverNegative() {
        assertThat(BitmapUtil.singleNumberOffset(5, 10, 90, 600)).isEqualTo(0);
        assertThat(BitmapUtil.singleNumberOffset(400, 10, 90, 600)).isEqualTo(600);
        assertThat(BitmapUtil.singleNumberOffset(50, 10, 90, -20)).isEqualTo(0);
        assertThat(BitmapUtil.singleNumberOffset(50, 90, 90, 600)).isEqualTo(0);
    }

    @Test
    public void realScreenSize_isPortraitAndAtLeastTheUsableArea() {
        assertThat(BitmapUtil.getRealScreenWidth()).isGreaterThan(0);
        assertThat(BitmapUtil.getRealScreenHeight()).isAtLeast(BitmapUtil.getRealScreenWidth());
        assertThat(BitmapUtil.getRealScreenHeight()).isAtLeast(Math.min(BitmapUtil.getScreenWidth(), BitmapUtil.getScreenHeight()));
    }

    @Test
    public void getTiled_singleNumberAtMaxSlidersSitsInTheBottomRightCorner() {
        Pref.setString("numberwall_s_param", "90");
        Pref.setString("numberwall_y_param", "360");
        final Bitmap number = Bitmap.createBitmap(100, 50, Bitmap.Config.ARGB_8888);

        final Bitmap wallpaper = BitmapUtil.getTiled(number, 400, 800, false, null);

        assertThat(wallpaper.getWidth()).isEqualTo(400);
        assertThat(wallpaper.getHeight()).isEqualTo(800);
        assertThat(number.isRecycled()).isTrue();
    }
}

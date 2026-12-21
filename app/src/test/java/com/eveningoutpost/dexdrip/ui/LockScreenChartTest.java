package com.eveningoutpost.dexdrip.ui;

import static com.google.common.truth.Truth.assertThat;

import android.graphics.Bitmap;
import android.graphics.RectF;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Lock screen number wall chart: layout maths, data loading and the on/off rules.
 */
public class LockScreenChartTest extends RobolectricTestWithConfig {

    private Locale savedLocale;

    @Before
    public void setUp() {
        savedLocale = Locale.getDefault();
        Locale.setDefault(Locale.UK);
        BgReading.deleteALL();
        Pref.setBoolean(LockScreenChart.PREF_ENABLED, false);
        Pref.setString(LockScreenChart.PREF_POSITION, "");
        Pref.setString("units", "mgdl");
        Pref.setString("lowValue", "70");
        Pref.setString("highValue", "180");
    }

    @After
    public void tearDown() {
        BgReading.deleteALL();
        Locale.setDefault(savedLocale);
    }

    // ---------------------------------------------------------------- layout

    @Test
    public void chartArea_isCentredAndSizedToScreen() {
        final RectF area = LockScreenChart.chartArea(1000, 2000, 50);
        assertThat(area.width()).isWithin(0.01f).of(900f);
        assertThat(area.height()).isWithin(0.01f).of(400f);
        assertThat(area.left).isWithin(0.01f).of(50f);
        assertThat(area.top).isWithin(0.01f).of(800f); // half of the 1600 px of free space
    }

    @Test
    public void chartArea_positionRunsFromTopToBottomAndIsClamped() {
        assertThat(LockScreenChart.chartArea(1000, 2000, 0).top).isWithin(0.01f).of(0f);
        assertThat(LockScreenChart.chartArea(1000, 2000, 100).bottom).isWithin(0.01f).of(2000f);
        assertThat(LockScreenChart.chartArea(1000, 2000, 150).bottom).isWithin(0.01f).of(2000f);
        assertThat(LockScreenChart.chartArea(1000, 2000, -5).top).isWithin(0.01f).of(0f);
    }

    @Test
    public void chartArea_keepsRoomForTheTimeStampAtTheBottom() {
        final RectF area = LockScreenChart.chartArea(1000, 2000, 100, 80);
        assertThat(area.bottom).isWithin(0.01f).of(1920f);
        assertThat(LockScreenChart.chartArea(1000, 2000, 0, 80).top).isWithin(0.01f).of(0f);
        assertThat(LockScreenChart.stampSpace(2f)).isGreaterThan(LockScreenChart.STAMP_TEXT_DP * 2f);
    }

    @Test
    public void stampText_showsTheReadingTime() {
        final Calendar calendar = Calendar.getInstance();
        calendar.set(2026, Calendar.DECEMBER, 20, 17, 5, 0);
        final String text = LockScreenChart.stampText(calendar.getTimeInMillis());
        assertThat(text).startsWith("Last reading ");
        assertThat(text).containsMatch("(17:05|5:05)");
    }

    @Test
    public void position_defaultsWhenUnsetAndIsClamped() {
        assertThat(LockScreenChart.getPosition()).isEqualTo(LockScreenChart.DEFAULT_POSITION);
        Pref.setString(LockScreenChart.PREF_POSITION, "30");
        assertThat(LockScreenChart.getPosition()).isEqualTo(30);
        Pref.setString(LockScreenChart.PREF_POSITION, "250");
        assertThat(LockScreenChart.getPosition()).isEqualTo(100);
    }

    @Test
    public void valueRange_coversDefaultsThresholdsAndReadings() {
        double[] range = LockScreenChart.valueRange(Collections.emptyList(), 70, 180);
        assertThat(range[0]).isEqualTo(LockScreenChart.FLOOR_MGDL);
        assertThat(range[1]).isEqualTo(LockScreenChart.CEILING_MGDL);

        range = LockScreenChart.valueRange(Arrays.asList(new LockScreenChart.Point(0, 400), new LockScreenChart.Point(1, 30)), 70, 180);
        assertThat(range[1]).isEqualTo(410d);
        assertThat(range[0]).isEqualTo(20d);

        range = LockScreenChart.valueRange(Collections.emptyList(), 70, 300);
        assertThat(range[1]).isEqualTo(310d);
    }

    @Test
    public void xAndY_mapEndsAndClamp() {
        assertThat(LockScreenChart.xFor(1000, 1000, 2000, 10, 110)).isWithin(0.01f).of(10f);
        assertThat(LockScreenChart.xFor(2000, 1000, 2000, 10, 110)).isWithin(0.01f).of(110f);
        assertThat(LockScreenChart.xFor(1500, 1000, 2000, 10, 110)).isWithin(0.01f).of(60f);
        assertThat(LockScreenChart.xFor(500, 1000, 2000, 10, 110)).isWithin(0.01f).of(10f);

        // higher values sit higher on screen (smaller y)
        assertThat(LockScreenChart.yFor(40, 40, 240, 0, 200)).isWithin(0.01f).of(200f);
        assertThat(LockScreenChart.yFor(240, 40, 240, 0, 200)).isWithin(0.01f).of(0f);
        assertThat(LockScreenChart.yFor(140, 40, 240, 0, 200)).isWithin(0.01f).of(100f);
        assertThat(LockScreenChart.yFor(500, 40, 240, 0, 200)).isWithin(0.01f).of(0f);
    }

    @Test
    public void hourMarks_areWholeHoursInsideTheWindow() {
        final Calendar calendar = Calendar.getInstance();
        calendar.set(2026, Calendar.DECEMBER, 20, 13, 20, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        final long start = calendar.getTimeInMillis();
        final long end = start + 4 * Constants.HOUR_IN_MS;

        final List<Long> marks = LockScreenChart.hourMarks(start, end);

        assertThat(marks).hasSize(4);
        for (int i = 0; i < marks.size(); i++) {
            calendar.setTimeInMillis(marks.get(i));
            assertThat(calendar.get(Calendar.HOUR_OF_DAY)).isEqualTo(14 + i);
            assertThat(calendar.get(Calendar.MINUTE)).isEqualTo(0);
        }
    }

    // ---------------------------------------------------------------- values and colours

    @Test
    public void colorFor_usesThresholds() {
        assertThat(LockScreenChart.colorFor(120, 70, 180, 1, 2, 3)).isEqualTo(1);
        assertThat(LockScreenChart.colorFor(180, 70, 180, 1, 2, 3)).isEqualTo(2);
        assertThat(LockScreenChart.colorFor(250, 70, 180, 1, 2, 3)).isEqualTo(2);
        assertThat(LockScreenChart.colorFor(70, 70, 180, 1, 2, 3)).isEqualTo(3);
        assertThat(LockScreenChart.colorFor(55, 70, 180, 1, 2, 3)).isEqualTo(3);
    }

    @Test
    public void thresholds_convertFromMmolPreferences() {
        Pref.setString("units", "mmol");
        Pref.setString("lowValue", "4.0");
        Pref.setString("highValue", "10.0");
        assertThat(LockScreenChart.lowMgdl()).isWithin(0.01).of(4.0 * Constants.MMOLL_TO_MGDL);
        assertThat(LockScreenChart.highMgdl()).isWithin(0.01).of(10.0 * Constants.MMOLL_TO_MGDL);
    }

    // ---------------------------------------------------------------- data

    @Test
    public void span_matchesTheNotificationChart() {
        assertThat(LockScreenChart.HOURS).isEqualTo(com.eveningoutpost.dexdrip.utilitymodels.Notifications.NOTIFICATION_CHART_HOURS);
        assertThat(LockScreenChart.HOURS).isEqualTo(3);
    }

    @Test
    public void loadPoints_returnsOnlyTheWindowOldestFirst() {
        final long now = JoH.tsl();
        seed(now - 5 * Constants.HOUR_IN_MS, 90);  // too old
        seed(now - 3 * Constants.HOUR_IN_MS, 110);
        seed(now - Constants.HOUR_IN_MS, 150);
        seed(now - 5 * Constants.MINUTE_IN_MS, 200);

        final List<LockScreenChart.Point> points = LockScreenChart.loadPoints(now - 4 * Constants.HOUR_IN_MS, now);

        assertThat(points).hasSize(3);
        assertThat(points.get(0).mgdl).isEqualTo(110d);
        assertThat(points.get(1).mgdl).isEqualTo(150d);
        assertThat(points.get(2).mgdl).isEqualTo(200d);
    }

    // ---------------------------------------------------------------- on/off rules

    @Test
    public void addToWallpaper_leavesWallpaperAloneWhenOffTiledOrNoData() {
        final Bitmap wallpaper = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888);

        assertThat(LockScreenChart.addToWallpaper(wallpaper, false)).isSameInstanceAs(wallpaper); // off

        Pref.setBoolean(LockScreenChart.PREF_ENABLED, true);
        assertThat(LockScreenChart.addToWallpaper(wallpaper, false)).isSameInstanceAs(wallpaper); // no readings

        seed(JoH.tsl() - 10 * Constants.MINUTE_IN_MS, 120);
        assertThat(LockScreenChart.addToWallpaper(wallpaper, true)).isSameInstanceAs(wallpaper); // tiled
        assertThat(LockScreenChart.addToWallpaper(null, false)).isNull();
    }

    @Test
    public void addToWallpaper_drawsOnWallpaperWhenOnWithData() {
        Pref.setBoolean(LockScreenChart.PREF_ENABLED, true);
        final long now = JoH.tsl();
        for (int i = 0; i < 48; i++) {
            seed(now - i * 5 * Constants.MINUTE_IN_MS, 60 + i * 5); // crosses low, in range and high
        }
        final Bitmap wallpaper = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888);

        final Bitmap result = LockScreenChart.addToWallpaper(wallpaper, false);

        assertThat(result).isNotNull();
        assertThat(result.isRecycled()).isFalse();
        assertThat(result.getWidth()).isEqualTo(400);
        assertThat(result.getHeight()).isEqualTo(800);
    }

    @Test
    public void addToWallpaper_copiesAnImmutableWallpaper() {
        Pref.setBoolean(LockScreenChart.PREF_ENABLED, true);
        seed(JoH.tsl() - 10 * Constants.MINUTE_IN_MS, 120);
        final Bitmap immutable = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, false);
        assertThat(immutable.isMutable()).isFalse();

        final Bitmap result = LockScreenChart.addToWallpaper(immutable, false);

        assertThat(result).isNotSameInstanceAs(immutable);
        assertThat(result.isMutable()).isTrue();
        assertThat(result.getWidth()).isEqualTo(400);
    }

    @Test
    public void joinedToNext_breaksOnlyAtGaps() {
        final long t = 1_000_000_000L;
        final List<LockScreenChart.Point> points = Arrays.asList(
                new LockScreenChart.Point(t, 100),
                new LockScreenChart.Point(t + 5 * Constants.MINUTE_IN_MS, 110),
                new LockScreenChart.Point(t + 60 * Constants.MINUTE_IN_MS, 120),
                new LockScreenChart.Point(t + 65 * Constants.MINUTE_IN_MS, 130));

        final boolean[] joined = LockScreenChart.joinedToNext(points);

        assertThat(joined).asList().containsExactly(true, false, true, false).inOrder();
    }

    @Test
    public void band_matchesColourRule() {
        assertThat(LockScreenChart.band(60, 70, 180)).isEqualTo(0);
        assertThat(LockScreenChart.band(70, 70, 180)).isEqualTo(0);
        assertThat(LockScreenChart.band(120, 70, 180)).isEqualTo(1);
        assertThat(LockScreenChart.band(180, 70, 180)).isEqualTo(2);
    }

    @Test
    public void addToWallpaper_drawsWithGlucoseLineOn() {
        Pref.setBoolean(LockScreenChart.PREF_ENABLED, true);
        Pref.setBoolean(com.eveningoutpost.dexdrip.utilitymodels.GlucoseLine.PREF_ENABLED, true);
        try {
            seed(JoH.tsl() - 15 * Constants.MINUTE_IN_MS, 120);
            seed(JoH.tsl() - 10 * Constants.MINUTE_IN_MS, 200);
            seed(JoH.tsl() - 5 * Constants.MINUTE_IN_MS, 60);
            final Bitmap wall = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888);
            assertThat(LockScreenChart.addToWallpaper(wall, false)).isNotNull();
        } finally {
            Pref.setBoolean(com.eveningoutpost.dexdrip.utilitymodels.GlucoseLine.PREF_ENABLED, false);
        }
    }

    private static void seed(final long timestamp, final double mgdl) {
        final BgReading bg = new BgReading();
        bg.timestamp = timestamp;
        bg.calculated_value = mgdl;
        bg.raw_data = mgdl;
        bg.save();
    }
}

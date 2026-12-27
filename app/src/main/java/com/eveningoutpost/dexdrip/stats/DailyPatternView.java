package com.eveningoutpost.dexdrip.stats;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

/** Shows a daily pattern, or says how many more days it needs. */
public class DailyPatternView extends View {

    private DailyPattern pattern;
    private boolean onWhite;

    public DailyPatternView(final Context context) {
        super(context);
    }

    public DailyPatternView(final Context context, @Nullable final AttributeSet attributes) {
        super(context, attributes);
    }

    public void setOnWhite(final boolean onWhite) {
        this.onWhite = onWhite;
    }

    public void setPattern(final DailyPattern pattern) {
        this.pattern = pattern;
        setContentDescription(pattern == null ? "" : message(pattern));
        invalidate();
    }

    @Override
    protected void onDraw(final Canvas canvas) {
        super.onDraw(canvas);
        final float dp = getResources().getDisplayMetrics().density;
        if (pattern != null && pattern.hasEnough()) {
            new DailyPatternChart(dp, isMgdl(), limit("lowValue", "70"), limit("highValue", "170"), onWhite)
                    .draw(canvas, getWidth(), getHeight(), pattern);
            return;
        }
        final TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        paint.setColor(onWhite ? Color.BLACK : Color.WHITE);
        paint.setTextSize(16 * getResources().getDisplayMetrics().scaledDensity);
        final int margin = (int) (24 * dp);
        final String text = pattern == null ? getContext().getString(R.string.daily_patterns_working) : message(pattern);
        final StaticLayout layout = StaticLayout.Builder
                .obtain(text, 0, text.length(), paint, Math.max(1, getWidth() - 2 * margin))
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build();
        canvas.save();
        canvas.translate(margin, Math.max(0, (getHeight() - layout.getHeight()) / 2f));
        layout.draw(canvas);
        canvas.restore();
    }

    private String message(final DailyPattern pattern) {
        return pattern.hasEnough() ? getContext().getString(R.string.daily_patterns)
                : getContext().getString(R.string.daily_patterns_need_days, DailyPattern.DAYS_NEEDED, pattern.days);
    }

    static boolean isMgdl() {
        return "mgdl".equals(Pref.getString("units", "mgdl"));
    }

    /** One of the two limits from the settings, in mg/dL. */
    static double limit(final String key, final String usual) {
        final double value = JoH.tolerantParseDouble(Pref.getString(key, usual), Double.parseDouble(usual));
        return isMgdl() ? value : value * Constants.MMOLL_TO_MGDL;
    }
}

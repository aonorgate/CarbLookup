package com.eveningoutpost.dexdrip.carblookup;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.style.StyleSpan;

/** An A4 page being filled from the top: its headings, tables, notes and text. */
abstract class PdfSheet {

    static final int WIDTH = 595, HEIGHT = 842;
    static final float LEFT = 40, RIGHT = WIDTH - 40, FOOT = HEIGHT - 28;
    static final int INK = 0xff16202c, MUTED = 0xff4d5a68, FAINT = 0xff7b8794, RULE = 0xffd9dfe6,
            BLUE = 0xff123a73, NOTE = 0xfffff5dc;
    static final float TEXT = 9.2f, SMALL = 8.4f;
    static final float ROW = 15.5f;

    final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    Canvas canvas;
    /** How far down the page is filled. */
    float y;
    /** The table being drawn. */
    float rowLeft = LEFT, rowRight = RIGHT;

    void title(final String title, final float size) {
        y = 37;
        put(title, LEFT, y + size * 0.75f, size, INK, true, Paint.Align.LEFT);
        y += size + 7;
        fill.setColor(BLUE);
        canvas.drawRect(LEFT, y, RIGHT, y + 2.25f, fill);
        y += 9;
    }

    void heading(final String heading) {
        heading(heading, LEFT);
    }

    void heading(final String heading, final float left) {
        y += 12;
        put(heading, left, y + 9.5f, 12, INK, true, Paint.Align.LEFT);
        y += 16;
    }

    void label(final float x, final String label, final String value, final boolean missing, final float width) {
        put(label, x, y + 8, SMALL, MUTED, false, Paint.Align.LEFT);
        final TextPaint paint = paint(10.5f, missing ? FAINT : INK, !missing);
        final float wide = paint.measureText(value);
        if (wide > width) paint.setTextSize(paint.getTextSize() * width / wide); // a long name
        canvas.drawText(value, x, y + 21, paint);
    }

    void header(final float[] at, final Paint.Align[] align, final String... cells) {
        for (int i = 0; i < cells.length; i++) put(cells[i], at[i], y + 11, SMALL, MUTED, false, align[i]);
        endRow();
    }

    void row(final float[] at, final Paint.Align[] align, final boolean boldLast, final String... cells) {
        for (int i = 0; i < cells.length; i++) put(cells[i], at[i], y + 11, TEXT, INK, boldLast && i == cells.length - 1, align[i]);
        endRow();
    }

    void endRow() {
        y += ROW;
        fill.setColor(RULE);
        canvas.drawRect(rowLeft, y - 0.7f, rowRight, y, fill);
    }

    void line(final float at, final float left, final int colour) {
        fill.setColor(colour);
        canvas.drawRect(left, at - 0.45f, RIGHT, at + 0.45f, fill);
    }

    void note(final CharSequence words) {
        final StaticLayout layout = layout(words, RIGHT - LEFT - 16, TEXT, INK);
        fill.setColor(NOTE);
        canvas.drawRoundRect(LEFT, y, RIGHT, y + layout.getHeight() + 10, 4, 4, fill);
        draw(layout, LEFT + 8, y + 5);
        y += layout.getHeight() + 10;
    }

    void bullet(final String words) {
        put("•", LEFT + 2, y + 9, TEXT, INK, false, Paint.Align.LEFT);
        final StaticLayout layout = layout(words, RIGHT - LEFT - 12, TEXT, INK);
        draw(layout, LEFT + 12, y);
        y += layout.getHeight() + 1;
    }

    void paragraph(final CharSequence words, final float size, final int colour) {
        y += paragraphAt(words, LEFT, y, RIGHT - LEFT, size, colour);
    }

    float paragraphAt(final CharSequence words, final float x, final float top, final float width, final float size, final int colour) {
        final StaticLayout layout = layout(words, width, size, colour);
        draw(layout, x, top);
        return layout.getHeight();
    }

    void draw(final StaticLayout layout, final float x, final float top) {
        canvas.save();
        canvas.translate(x, top);
        layout.draw(canvas);
        canvas.restore();
    }

    static StaticLayout layout(final CharSequence words, final float width, final float size, final int colour) {
        return new StaticLayout(words, paint(size, colour, false), (int) width, Layout.Alignment.ALIGN_NORMAL, 1.05f, 0, false);
    }

    void put(final String words, final float x, final float baseline, final float size, final int colour, final boolean bold, final Paint.Align align) {
        final TextPaint paint = paint(size, colour, bold);
        paint.setTextAlign(align);
        canvas.drawText(words, x, baseline, paint);
    }

    static TextPaint paint(final float size, final int colour, final boolean bold) {
        final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, bold ? Typeface.BOLD : Typeface.NORMAL));
        paint.setTextSize(size);
        paint.setColor(colour);
        return paint;
    }

    static void bold(final SpannableStringBuilder to, final String words) {
        final int from = to.length();
        to.append(words);
        to.setSpan(new StyleSpan(Typeface.BOLD), from, to.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
}

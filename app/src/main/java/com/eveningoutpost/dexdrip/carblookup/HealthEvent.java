package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.content.Context;
import android.widget.TextView;

import androidx.annotation.StringRes;

import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Exercise, illness or alcohol. It is kept as a note in a fixed wording, e.g. "Exercise: moderate,
 * 45 min", so it shows on the chart, syncs, and is edited, undone and deleted like any other note.
 *
 * How far one moves glucose differs too much between people and days to put a number on. So an event
 * only warns, and keeps the time it affects out of the projected ratios. It must never raise a dose.
 */
public final class HealthEvent {

    public enum Type {
        EXERCISE("Exercise", R.string.health_event_exercise, R.string.health_event_exercise_caution),
        ILLNESS("Illness", R.string.health_event_illness, R.string.health_event_illness_caution),
        ALCOHOL("Alcohol", R.string.health_event_alcohol, R.string.health_event_alcohol_caution);

        /** Starts the note. Never translated or changed, or saved events would no longer be found. */
        final String word;
        @StringRes
        final int name, caution;

        Type(final String word, @StringRes final int name, @StringRes final int caution) {
            this.word = word;
            this.name = name;
            this.caution = caution;
        }
    }

    enum Effort {
        LIGHT(6), MODERATE(12), HARD(24);

        /** Lows are taken to be more likely for this long after it ends. */
        final long afterMs;

        Effort(final int hoursAfter) {
            afterMs = hoursAfter * Constants.HOUR_IN_MS;
        }
    }

    private static final long AFTER_ALCOHOL_MS = 24 * Constants.HOUR_IN_MS;
    static final int MOST_MINUTES = 600, MOST_DAYS = 14, MOST_DRINKS = 30;
    /** The longest any event can matter for, to know how far back to look. */
    private static final long LONGEST_MS = MOST_DAYS * Constants.DAY_IN_MS;

    private static final Pattern NOTE = Pattern.compile(
            "\\b(?:(Exercise): (light|moderate|hard), (\\d{1,3}) min|(Illness): (\\d{1,2}) days?|(Alcohol): (\\d{1,2}) drinks?)\\b",
            Pattern.CASE_INSENSITIVE);

    final Type type;
    final Effort effort; // exercise only
    /** Minutes of exercise, days of illness, or drinks. */
    final int amount;
    final long start;

    private HealthEvent(final Type type, final Effort effort, final int amount, final long start) {
        this.type = type;
        this.effort = effort;
        this.amount = amount;
        this.start = start;
    }

    static HealthEvent exercise(final Effort effort, final int minutes, final long start) {
        return new HealthEvent(Type.EXERCISE, effort, minutes, start);
    }

    static HealthEvent illness(final int days, final long start) {
        return new HealthEvent(Type.ILLNESS, null, days, start);
    }

    static HealthEvent alcohol(final int drinks, final long start) {
        return new HealthEvent(Type.ALCOHOL, null, drinks, start);
    }

    /** Null unless the note has an event in it. */
    static HealthEvent parse(final String note, final long start) {
        if (note == null) return null;
        final Matcher m = NOTE.matcher(note);
        if (!m.find()) return null;
        final HealthEvent event = m.group(1) != null
                ? exercise(Effort.valueOf(m.group(2).toUpperCase(Locale.ROOT)), Integer.parseInt(m.group(3)), start)
                : m.group(4) != null ? illness(Integer.parseInt(m.group(5)), start)
                : alcohol(Integer.parseInt(m.group(7)), start);
        final int most = event.type == Type.EXERCISE ? MOST_MINUTES : event.type == Type.ILLNESS ? MOST_DAYS : MOST_DRINKS;
        return event.amount > 0 && event.amount <= most ? event : null;
    }

    String note() {
        switch (type) {
            case EXERCISE:
                return type.word + ": " + effort.name().toLowerCase(Locale.ROOT) + ", " + amount + " min";
            case ILLNESS:
                return type.word + ": " + amount + (amount == 1 ? " day" : " days");
            default:
                return type.word + ": " + amount + (amount == 1 ? " drink" : " drinks");
        }
    }

    /** When it stops mattering: the after-effects of exercise and alcohol count, with an hour for each drink. */
    long affectsUntil() {
        switch (type) {
            case EXERCISE:
                return start + amount * Constants.MINUTE_IN_MS + effort.afterMs;
            case ILLNESS:
                return start + amount * Constants.DAY_IN_MS;
            default:
                return Math.min(start + amount * Constants.HOUR_IN_MS + AFTER_ALCOHOL_MS, start + LONGEST_MS);
        }
    }

    boolean affects(final long from, final long to) {
        return start < to && affectsUntil() > from;
    }

    static boolean anyAffects(final List<HealthEvent> events, final long from, final long to) {
        for (final HealthEvent event : events) if (event.affects(from, to)) return true;
        return false;
    }

    /** Its own entry, or null if it could not be saved. */
    Treatments save() {
        return Treatments.create_event(note(), start);
    }

    /** The events that affect any of this time, oldest first. */
    static List<HealthEvent> affecting(final long from, final long to) {
        final List<Treatments> notes = new Select().from(Treatments.class)
                .where("timestamp >= ? and timestamp < ?", from - LONGEST_MS, to)
                .where("(notes like '%" + Type.EXERCISE.word + ": %' or notes like '%" + Type.ILLNESS.word
                        + ": %' or notes like '%" + Type.ALCOHOL.word + ": %')")
                .orderBy("timestamp asc").execute();
        final List<HealthEvent> events = new ArrayList<>();
        if (notes == null) return events;
        for (final Treatments note : notes) {
            final HealthEvent event = parse(note.notes, note.timestamp);
            if (event != null && event.affects(from, to)) events.add(event);
        }
        return events;
    }

    /** On a page where a dose is entered. */
    public static void showCautions(final Activity activity, final TextView view) {
        Background.run(() -> {
            final String cautions = cautions(activity, JoH.tsl());
            activity.runOnUiThread(() -> Look.showOrHide(view, cautions));
        });
    }

    /** One line for each kind that matters now, e.g. "Exercise: lows more likely until 18:30", or empty. */
    public static String cautions(final Context context, final long now) {
        final List<HealthEvent> events = affecting(now, now + 1);
        final StringBuilder text = new StringBuilder();
        for (final Type type : Type.values()) {
            long until = 0;
            for (final HealthEvent event : events) if (event.type == type) until = Math.max(until, event.affectsUntil());
            if (until == 0) continue;
            if (text.length() > 0) text.append('\n');
            text.append(context.getString(type.caution, TimeStepper.clock(context, until, now)));
        }
        return text.toString();
    }
}

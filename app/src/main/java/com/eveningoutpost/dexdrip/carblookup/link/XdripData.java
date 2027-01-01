package com.eveningoutpost.dexdrip.carblookup.link;

import android.database.Cursor;

import com.activeandroid.Cache;
import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.WidgetUpdateService;
import com.eveningoutpost.dexdrip.insulin.Insulin;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.insulin.MultipleInsulins;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.InsulinInjection;
import com.eveningoutpost.dexdrip.models.Reminder;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.stats.BgReadingStats;
import com.eveningoutpost.dexdrip.stats.DBSearchUtil;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utilitymodels.UndoRedo;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The one place where Carb Lookup reads and changes what xDrip has recorded. Everything goes in and
 * comes out as plain values, so xDrip's own classes are only used in this package, and a change in
 * them, or a link to xDrip as another app, only has to be dealt with here. {@code LinkTest} checks it.
 *
 * Times are in milliseconds and glucose is in mg/dL. Most of it reads the database, so long periods
 * are not for the main thread.
 */
public final class XdripData {

    // the queries keep only part of the rows when they reach their limit, so it must never be reached
    private static final int QUERY_LIMIT = 10_000;
    /** The same readings as xDrip's own statistics. */
    private static final String COUNTED_READINGS = " FROM BgReadings WHERE timestamp >= ? AND timestamp <= ?"
            + " AND calculated_value > " + DBSearchUtil.CUTOFF + " AND snyced = 0";

    /** The readings of a period, summed up by the database. */
    public static final class GlucoseSummary {
        public final double average, percentInRange;

        private GlucoseSummary(final double average, final double percentInRange) {
            this.average = average;
            this.percentInRange = percentInRange;
        }
    }

    public static final class UpcomingReminder {
        public final String title;
        public final long due;
        /** 0 without a dose. */
        public final double units;

        private UpcomingReminder(final Reminder reminder) {
            title = reminder.getTitle();
            due = reminder.nextAlertTime();
            units = reminder.hasDose() ? reminder.dose_units : 0;
        }
    }

    private XdripData() {
    }

    // Carbs, insulin and notes

    /** Oldest first. */
    public static List<LoggedEntry> entries(final long from, final long to) {
        return LoggedEntry.of(Treatments.latestForGraph(QUERY_LIMIT, from, to));
    }

    /** Null when there is none, or it was deleted. */
    public static LoggedEntry entry(final String uuid) {
        return LoggedEntry.of(Treatments.byuuid(uuid));
    }

    /** Those with any of these texts in their note, oldest first. The texts are not for anything a user typed. */
    public static List<LoggedEntry> entriesNoting(final long from, final long before, final String... texts) {
        final StringBuilder any = new StringBuilder();
        for (final String text : texts) any.append(any.length() == 0 ? "" : " or ").append("notes like '%").append(text).append("%'");
        return LoggedEntry.of(new Select().from(Treatments.class)
                .where("timestamp >= ? and timestamp < ?", from, before)
                .where("(" + any + ")").orderBy("timestamp asc").<Treatments>execute());
    }

    /** With a note, so Nightscout keeps what was eaten. Null if it could not be saved, and for no carbs. */
    public static LoggedEntry logCarbs(final double grams, final long time, final String note) {
        return LoggedEntry.of(Treatments.createWithNote(grams, time, UUID.randomUUID().toString(), note));
    }

    /** The names are only kept while xDrip has separate insulins turned on. Null if it could not be saved. */
    public static LoggedEntry logInsulin(final String[] insulins, final double[] units, final long time) {
        final List<InsulinInjection> injections = hasSeparateInsulins() ? new ArrayList<>() : null;
        double total = 0;
        for (int i = 0; i < units.length; i++) {
            total += units[i];
            if (injections != null) injections.add(new InsulinInjection(InsulinManager.getProfile(insulins[i]), units[i]));
        }
        return LoggedEntry.of(Treatments.create(0, total, injections, time, UUID.randomUUID().toString()));
    }

    /** Always an entry of its own. Null if it could not be saved. */
    public static LoggedEntry logNote(final String note, final long time) {
        return LoggedEntry.of(Treatments.create_event(note, time));
    }

    /** Here, in Nightscout and on followers. */
    public static void delete(final String uuid) {
        Treatments.delete_by_uuid(uuid, true);
    }

    /** Deletes it, and the chart's undo arrow passes it by. */
    public static void deleteForGood(final String uuid) {
        UndoRedo.forgetTreatment(uuid);
        delete(uuid);
    }

    /** From now on, undoing one of them undoes them all. */
    public static void undoTogether(final String... uuids) {
        UndoRedo.groupTreatments(uuids);
    }

    /** False if it had already gone. */
    public static boolean undo(final String uuid) {
        return UndoRedo.undoTreatment(uuid);
    }

    // Insulins

    /** False when xDrip treats all insulin as one kind. */
    public static boolean hasSeparateInsulins() {
        return MultipleInsulins.isEnabled();
    }

    public static boolean knowsInsulin(final String name) {
        return name != null && InsulinManager.getProfile(name) != null;
    }

    /** The one a dose without a name is taken to be, or null. */
    public static String usualInsulin() {
        final Insulin usual = InsulinManager.getBolusProfile();
        return usual != null ? usual.getName() : null;
    }

    // Glucose

    /** As the chart shows them, newest first. */
    public static List<BgReadingStats> chartReadings(final long from, final long to) {
        final List<BgReadingStats> readings = new ArrayList<>();
        final List<BgReading> shown = BgReading.latestForGraph(QUERY_LIMIT, from, to);
        if (shown != null) for (final BgReading reading : shown) readings.add(reading(reading.timestamp, reading.calculated_value));
        return readings;
    }

    /** As the statistics count them, oldest first. */
    public static List<BgReadingStats> countedReadings(final long from, final long to) {
        final List<BgReadingStats> readings = new ArrayList<>();
        try (Cursor cursor = Cache.openDatabase().rawQuery("SELECT timestamp, calculated_value" + COUNTED_READINGS
                + " ORDER BY timestamp", new String[]{"" + from, "" + to})) {
            while (cursor.moveToNext()) readings.add(reading(cursor.getLong(0), cursor.getDouble(1)));
        }
        return readings;
    }

    /** Of the counted readings, or null when there are none. Low and high themselves are in range. */
    public static GlucoseSummary summary(final long from, final long to, final double low, final double high) {
        try (Cursor cursor = Cache.openDatabase().rawQuery("SELECT COUNT(*), AVG(calculated_value), SUM(calculated_value >= "
                + low + " AND calculated_value <= " + high + ")" + COUNTED_READINGS, new String[]{"" + from, "" + to})) {
            if (!cursor.moveToFirst() || cursor.getInt(0) == 0) return null;
            return new GlucoseSummary(cursor.getDouble(1), 100 * cursor.getDouble(2) / cursor.getInt(0));
        }
    }

    private static BgReadingStats reading(final long timestamp, final double mgdl) {
        final BgReadingStats reading = new BgReadingStats();
        reading.timestamp = timestamp;
        reading.calculated_value = mgdl;
        return reading;
    }

    /** When each sensor since then was started. */
    public static long[] sensorStarts(final long since) {
        final List<Sensor> sensors = new Select().from(Sensor.class).where("started_at >= ?", since).execute();
        final long[] starts = new long[sensors.size()];
        for (int i = 0; i < starts.length; i++) starts[i] = sensors.get(i).started_at;
        return starts;
    }

    // Reminders and screens

    /** Null when none is coming up, or reminders are turned off. */
    public static UpcomingReminder nextReminder() {
        if (Pref.getBooleanDefaultFalse(Reminder.REMINDERS_ALL_DISABLED)) return null;
        final Reminder reminder = Reminder.getNextUpcoming();
        return reminder != null ? new UpcomingReminder(reminder) : null;
    }

    public static void refreshCharts() {
        Home.staticRefreshBGCharts();
    }

    public static void refreshWidgets() {
        WidgetUpdateService.staticRefreshWidgets();
    }

    /** Has the widgets redrawn with each reading. */
    public static void keepWidgetsRefreshed() {
        WidgetUpdateService.keepRunning();
    }
}

package com.eveningoutpost.dexdrip.carblookup;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationCompat;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.NotificationChannels;
import com.eveningoutpost.dexdrip.utilitymodels.PersistentStore;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utilitymodels.Unitized;
import com.eveningoutpost.dexdrip.utilitymodels.XdripNotificationCompat;
import com.eveningoutpost.dexdrip.xdrip;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Makes each month's summary on the 1st of the next, or when the phone is next on, and says so once.
 * The last month that was announced is kept in storage, so a restart or a changed clock doesn't
 * bring it back.
 */
public final class MonthlySummaryMaker {

    static final String PREF_ENABLED = "carblookup_monthly_summary";
    static final String STORE_LAST = "carblookup-monthly-summary-last"; // e.g. 2026-12
    static final String FOLDER = "monthly_summary"; // also in provider_paths.xml
    private static final int HOUR = 9;
    private static final int MONTHS_IN_CHART = 12;
    private static final long TRY_AGAIN_MS = 6 * Constants.HOUR_IN_MS;
    private static final String PREFIX = "Monthly summary ", SO_FAR = " so far", PDF = ".pdf";
    private static final String TAG = "MonthlySummary";

    private MonthlySummaryMaker() {
    }

    static boolean isEnabled() {
        return Pref.getBoolean(PREF_ENABLED, xdrip.getAppContext().getResources().getBoolean(R.bool.monthly_summary_on));
    }

    static void setEnabled(final boolean enabled) {
        Pref.setBoolean(PREF_ENABLED, enabled);
        if (enabled) PersistentStore.setString(STORE_LAST, month(JoH.tsl()).minusMonths(1).toString()); // from the next one on
        schedule(JoH.tsl());
    }

    /** Sets the alarm again, as it is lost when the phone restarts. Call when the app starts. */
    public static void resume() {
        schedule(JoH.tsl());
    }

    /** Makes last month's summary if it is time to and it hasn't been made. Not for the main thread. */
    static synchronized void check(final Context context, final long now) {
        if (isEnabled() && now >= due(now)) {
            final YearMonth month = lastAnnounced(now).isBefore(month(now).minusMonths(1)) ? month(now).minusMonths(1) : null;
            try {
                if (month != null) {
                    final File file = make(context, month, now);
                    PersistentStore.setString(STORE_LAST, month.toString());
                    if (file != null) announce(context, file, month);
                }
            } catch (IOException | RuntimeException e) {
                UserError.Log.e(TAG, "Could not make the summary: " + e.getClass().getSimpleName()); // no details in the log
                setAlarm(now + TRY_AGAIN_MS);
                return;
            }
        }
        schedule(now);
    }

    static YearMonth month(final long time) {
        return YearMonth.from(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()));
    }

    /** When the summary of the month before this one is due. */
    private static long due(final long now) {
        return month(now).atDay(1).atTime(HOUR, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    /** On a new phone, or if the clock was wrong when it was kept, last month counts as done. */
    private static YearMonth lastAnnounced(final long now) {
        final YearMonth newest = month(now).minusMonths(1);
        YearMonth last = null;
        try {
            last = YearMonth.parse(PersistentStore.getString(STORE_LAST));
        } catch (DateTimeParseException e) {
            // none yet
        }
        if (last == null || last.isAfter(newest)) {
            last = newest;
            PersistentStore.setString(STORE_LAST, last.toString());
        }
        return last;
    }

    private static void schedule(final long now) {
        final Context context = xdrip.getAppContext();
        if (!isEnabled()) {
            alarms(context).cancel(checkIntent(context));
            return;
        }
        final boolean done = !lastAnnounced(now).isBefore(month(now).minusMonths(1));
        final long due = done ? month(now).plusMonths(1).atDay(1).atTime(HOUR, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() : due(now);
        setAlarm(Math.max(due, now + Constants.MINUTE_IN_MS));
    }

    /** A few minutes late doesn't matter, so this isn't an exact one, which some phones show as an alarm clock. */
    private static void setAlarm(final long time) {
        final Context context = xdrip.getAppContext();
        alarms(context).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, checkIntent(context));
    }

    private static AlarmManager alarms(final Context context) {
        return (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
    }

    private static PendingIntent checkIntent(final Context context) {
        return PendingIntent.getBroadcast(context, Constants.MONTHLY_SUMMARY_CHECK_ID,
                new Intent(context, MonthlySummaryReceiver.class).setAction(MonthlySummaryReceiver.ACTION_CHECK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** The month's PDF, which takes the place of an earlier one, or null without readings. */
    static synchronized File make(final Context context, final YearMonth month, final long now) throws IOException {
        final long start = ClinicReportLoader.start(month), end = Math.min(now, ClinicReportLoader.start(month.plusMonths(1)) - 1);
        final ClinicDetails details = ClinicDetails.load(context, ClinicReportActivity.usualDosesFrom(context));
        if (details.limits() == null) Arrays.fill(details.chosenLimits, 0); // left out of order on the clinic report page
        final MonthlySummary summary = MonthlySummary.from(ClinicReportLoader.load(context, details, end), start, details.agreedRatios,
                ClinicReportLoader.months(details.limits(), month, MONTHS_IN_CHART, end));
        if (summary == null) return null;
        final File folder = folder(context);
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("No folder");
        final File draft = new File(folder, "draft");
        final boolean soFar = end == now;
        final MonthlySummaryPdf pdf = new MonthlySummaryPdf(context, summary, details, name(month), soFar, Unitized.usingMgDl(), TimeZone.getDefault());
        try (FileOutputStream out = new FileOutputStream(draft)) {
            pdf.write(out);
        }
        if (!pdf.fits()) UserError.Log.e(TAG, "The second page is too full");
        final File file = new File(folder, PREFIX + month + (soFar ? SO_FAR : "") + PDF);
        if (!draft.renameTo(file)) throw new IOException("Not renamed");
        if (!soFar) new File(folder, PREFIX + month + SO_FAR + PDF).delete();
        return file;
    }

    private static File folder(final Context context) {
        return new File(context.getFilesDir(), FOLDER);
    }

    /** The newest first. */
    static List<File> all(final Context context) {
        final File[] files = folder(context).listFiles((folder, name) -> name.startsWith(PREFIX) && name.endsWith(PDF));
        final List<File> list = new ArrayList<>(files == null ? Collections.emptyList() : Arrays.asList(files));
        list.sort((a, b) -> b.getName().compareTo(a.getName()));
        return list;
    }

    /** One of ours by its name, or null. */
    static File find(final Context context, final String name) {
        for (final File file : all(context)) if (file.getName().equals(name)) return file;
        return null;
    }

    /** E.g. "December 2026 so far", for the page. */
    static String title(final Context context, final File file) {
        final String name = file.getName().substring(PREFIX.length(), file.getName().length() - PDF.length());
        try {
            return name.endsWith(SO_FAR) ? context.getString(R.string.monthly_summary_so_far, name(YearMonth.parse(name.replace(SO_FAR, ""))))
                    : name(YearMonth.parse(name));
        } catch (DateTimeParseException e) {
            return name;
        }
    }

    private static String name(final YearMonth month) {
        return month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()));
    }

    /** No figures, as it can show on the lock screen. */
    private static void announce(final Context context, final File file, final YearMonth month) {
        final PendingIntent open = PendingIntent.getActivity(context, Constants.MONTHLY_SUMMARY_OPEN_ID,
                MonthlySummariesActivity.open(context, file), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        final PendingIntent download = PendingIntent.getBroadcast(context, Constants.MONTHLY_SUMMARY_DOWNLOAD_ID,
                new Intent(context, MonthlySummaryReceiver.class).setAction(MonthlySummaryReceiver.ACTION_DOWNLOAD)
                        .putExtra(MonthlySummaryReceiver.EXTRA_FILE, file.getName()),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        notify(context, context.getString(R.string.monthly_summary_ready, month.format(DateTimeFormatter.ofPattern("LLLL", Locale.getDefault()))),
                context.getString(R.string.monthly_summary_ready_text), open, builder -> builder
                        .addAction(new NotificationCompat.Action.Builder(0, context.getString(R.string.monthly_summary_open), open)
                                .setAuthenticationRequired(true).build())
                        .addAction(new NotificationCompat.Action.Builder(0, context.getString(R.string.monthly_summary_download), download)
                                .setAuthenticationRequired(true).build()));
    }

    /** From the notification's Download: the notification then says how it went. */
    static void download(final Context context, final String name) {
        final File file = find(context, name);
        boolean saved = false;
        try {
            if (file != null) {
                PdfFile.download(context, file);
                saved = true;
            }
        } catch (IOException | RuntimeException e) {
            UserError.Log.e(TAG, "Could not save to Downloads: " + e.getClass().getSimpleName());
        }
        final PendingIntent page = PendingIntent.getActivity(context, Constants.MONTHLY_SUMMARY_OPEN_ID,
                MonthlySummariesActivity.open(context, saved ? file : null), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        final String result = context.getString(saved ? R.string.monthly_summary_saved : R.string.monthly_summary_not_saved);
        JoH.static_toast_long(result); // the shade closes as Download is tapped
        notify(context, result,
                context.getString(saved ? R.string.monthly_summary_ready_text : R.string.monthly_summary_not_saved_text), page, builder -> {
                });
    }

    private interface More {
        void add(NotificationCompat.Builder builder);
    }

    private static void notify(final Context context, final String title, final String text, final PendingIntent tap, final More more) {
        final NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        final NotificationChannel channel = new NotificationChannel(NotificationChannels.MONTHLY_SUMMARY_CHANNEL,
                context.getString(R.string.monthly_summary), NotificationManager.IMPORTANCE_LOW);
        manager.createNotificationChannel(channel);
        final NotificationCompat.Builder builder = new NotificationCompat.Builder(context, NotificationChannels.MONTHLY_SUMMARY_CHANNEL)
                .setSmallIcon(R.drawable.ic_action_communication_invert_colors_on)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(tap)
                .setAutoCancel(true);
        more.add(builder);
        final Notification notification = XdripNotificationCompat.build(builder);
        manager.notify(Constants.MONTHLY_SUMMARY_NOTIFICATION_ID, notification);
    }
}

package com.eveningoutpost.dexdrip.cloud.backup;

import android.content.ContentResolver;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.DocumentsContract;

import androidx.annotation.VisibleForTesting;
import androidx.documentfile.provider.DocumentFile;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Inevitable;
import com.eveningoutpost.dexdrip.utilitymodels.PersistentStore;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.xdrip;
import com.google.common.io.ByteStreams;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dated backups in a folder the user picked. With an app that shows a network drive in Android's file
 * picker the folder can be on a NAS, and that app holds the password, not xDrip.
 */
public class FolderBackup {

    private static final String TAG = "xDrip-Backup";
    static final int COPIES_KEPT = 14;
    private static final long EVERY = 20 * Constants.HOUR_IN_MS; // so that it stays daily when tried hourly
    private static final long WARN_AFTER = 3 * Constants.DAY_IN_MS;
    private static final Pattern NAME = Pattern.compile("xdrip-backup-.+-(\\d{4}-\\d{2}-\\d{2}-\\d{6}).*\\.xdrip");

    private static final String LAST_GOOD = "backup-folder-last-good";
    private static final String CHOSEN = "backup-folder-chosen";
    /** Name of a copy that was started and not yet found to be good. */
    private static final String UNFINISHED = "backup-folder-unfinished";

    private FolderBackup() {
    }

    static boolean isFolder(final String uri) {
        return uri != null && uri.startsWith(ContentResolver.SCHEME_CONTENT + ":")
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && DocumentsContract.isTreeUri(Uri.parse(uri));
    }

    static void choose(final String uri) {
        Backup.setBackupUri(uri);
        PersistentStore.setLong(CHOSEN, JoH.tsl());
        PersistentStore.setLong(LAST_GOOD, 0);
        PersistentStore.setString(UNFINISHED, "");
    }

    static DocumentFile open(final String uri) {
        return DocumentFile.fromTreeUri(xdrip.getAppContext(), Uri.parse(uri));
    }

    /** Tried every hour, as the folder may only be in reach at home. */
    public static void runIfDue() {
        if (!Pref.getBooleanDefaultFalse(Backup.PREF_AUTO_BACKUP) || !isFolder(Backup.getBackupUri())) return;
        final long now = JoH.tsl();
        if (!isDue(now, PersistentStore.getLong(LAST_GOOD))) return;
        if (!JoH.pratelimit("backup-folder-try", 3600)) return;
        Inevitable.task("backup-to-folder", 1000, () -> {
            final PowerManager.WakeLock wl = JoH.getWakeLock("backup-to-folder", 600_000);
            try {
                if ((Pref.getBoolean(Backup.PREF_AUTO_BACKUP_MOBILE, true) || JoH.isLANConnected())
                        && Backup.doCompleteBackup(new LogStatus())) return;
                if (isWarningDue(JoH.tsl(), PersistentStore.getLong(LAST_GOOD), PersistentStore.getLong(CHOSEN))
                        && JoH.pratelimit("backup-folder-warning", 86400)) {
                    JoH.showNotification(xdrip.gs(R.string.backup_folder_overdue_title), xdrip.gs(R.string.backup_folder_overdue),
                            BackupActivity.getStartIntent(), Constants.BACKUP_OVERDUE_ID, false, false, true);
                }
            } catch (Exception e) {
                UserError.Log.e(TAG, "Backup to folder failed: " + e);
            } finally {
                JoH.releaseWakeLock(wl);
            }
        });
    }

    @VisibleForTesting
    static boolean isDue(final long now, final long lastGood) {
        return now - lastGood >= EVERY || lastGood > now; // the clock may have been put back
    }

    @VisibleForTesting
    static boolean isWarningDue(final long now, final long lastGood, final long chosen) {
        return now - Math.max(lastGood, chosen) >= WARN_AFTER;
    }

    /** Only once the new copy has been read back whole are older ones removed. */
    static synchronized boolean save(final BackupStatus status, final DocumentFile folder, final String... sources) {
        File temp = null;
        try {
            if (folder == null || !folder.canWrite()) throw new IOException(xdrip.gs(R.string.backup_folder_unreachable));
            status.status(xdrip.gs(R.string.creating_local_backup));
            temp = File.createTempFile("backup", ".dat", xdrip.getAppContext().getCacheDir());
            try (OutputStream out = new FileOutputStream(temp)) {
                if (!Backup.compressEncryptFilesToOutputStream(out, sources)) throw new IOException(xdrip.gs(R.string.error_with_local_backup));
            }

            status.status(xdrip.gs(R.string.backup_folder_copying));
            removeUnfinished(folder);
            final DocumentFile copy = folder.createFile("application/octet-stream", newName(JoH.tsl()));
            if (copy == null) throw new IOException(xdrip.gs(R.string.backup_folder_unreachable));
            PersistentStore.setString(UNFINISHED, String.valueOf(copy.getName()));
            final ContentResolver resolver = xdrip.getAppContext().getContentResolver();
            try (InputStream in = new FileInputStream(temp); OutputStream out = resolver.openOutputStream(copy.getUri(), "w")) {
                if (out == null) throw new IOException(xdrip.gs(R.string.backup_folder_unreachable));
                ByteStreams.copy(in, out);
            }
            try (InputStream sent = new FileInputStream(temp); InputStream arrived = resolver.openInputStream(copy.getUri())) {
                if (arrived == null || !MessageDigest.isEqual(digest(sent), digest(arrived))) {
                    throw new IOException(xdrip.gs(R.string.backup_folder_damaged));
                }
            }
            PersistentStore.setString(UNFINISHED, "");
            PersistentStore.setLong(LAST_GOOD, JoH.tsl());
            JoH.cancelNotification(Constants.BACKUP_OVERDUE_ID);
            UserError.Log.uel(TAG, "Backup saved to folder: " + copy.getName());
            removeOldest(folder);
            return true;
        } catch (Exception e) { // apps that provide folders can throw anything
            UserError.Log.e(TAG, "Backup to folder failed: " + e);
            status.status(xdrip.gs(R.string.output_error) + " " + e.getMessage());
            return false;
        } finally {
            if (temp != null) temp.delete();
        }
    }

    /** The latest good backup from any phone, so that a new phone can be restored from it. */
    static DocumentFile newest(final DocumentFile folder) throws IOException {
        final List<DocumentFile> copies = list(folder, "");
        final String unfinished = PersistentStore.getString(UNFINISHED);
        for (final DocumentFile copy : copies) {
            if (copy.length() > 0 && !unfinished.equals(copy.getName())) return copy;
        }
        throw new IOException(xdrip.gs(R.string.backup_folder_empty));
    }

    private static void removeUnfinished(final DocumentFile folder) {
        final String name = PersistentStore.getString(UNFINISHED);
        if (name.isEmpty()) return;
        for (final DocumentFile copy : list(folder, ownPrefix())) {
            if (name.equals(copy.getName())) copy.delete();
        }
        PersistentStore.setString(UNFINISHED, "");
    }

    private static void removeOldest(final DocumentFile folder) {
        try {
            final List<DocumentFile> copies = list(folder, ownPrefix());
            for (int i = COPIES_KEPT; i < copies.size(); i++) {
                copies.get(i).delete();
            }
        } catch (Exception e) {
            UserError.Log.e(TAG, "Could not remove old backups: " + e); // the new one is still good
        }
    }

    /** Newest first. */
    private static List<DocumentFile> list(final DocumentFile folder, final String prefix) {
        final List<DocumentFile> copies = new ArrayList<>();
        for (final DocumentFile file : folder.listFiles()) {
            final String name = file.getName();
            if (name != null && name.startsWith(prefix) && NAME.matcher(name).matches()) copies.add(file);
        }
        Collections.sort(copies, Comparator.comparing((DocumentFile file) -> when(file.getName())).reversed());
        return copies;
    }

    private static String when(final String name) {
        final Matcher matcher = NAME.matcher(name);
        return matcher.matches() ? matcher.group(1) : "";
    }

    static String ownPrefix() {
        return "xdrip-backup-" + String.valueOf(Build.MODEL).replaceAll("[^A-Za-z0-9._-]", "-") + "-";
    }

    static String newName(final long when) {
        return ownPrefix() + new SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(new Date(when)) + ".xdrip";
    }

    private static byte[] digest(final InputStream in) throws IOException {
        try {
            final MessageDigest sha = MessageDigest.getInstance("SHA-256");
            ByteStreams.exhaust(new DigestInputStream(in, sha));
            return sha.digest();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }
}

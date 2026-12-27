package com.eveningoutpost.dexdrip.cloud.backup;


import static android.provider.OpenableColumns.DISPLAY_NAME;
import static android.provider.OpenableColumns.SIZE;
import static com.eveningoutpost.dexdrip.models.JoH.emptyString;
import static com.eveningoutpost.dexdrip.models.JoH.getFieldFromURI;
import static com.eveningoutpost.dexdrip.models.JoH.getLocalBluetoothName;
import static com.eveningoutpost.dexdrip.models.JoH.hexStringToByteArray;
import static com.eveningoutpost.dexdrip.models.JoH.readLine;
import static com.eveningoutpost.dexdrip.utils.SdcardImportExport.PREFERENCES_FILE;
import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;

import android.net.Uri;
import android.os.Build;
import android.util.Pair;

import androidx.annotation.VisibleForTesting;

import com.activeandroid.Configuration;
import com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.utilitymodels.Inevitable;
import com.eveningoutpost.dexdrip.utilitymodels.PersistentStore;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utils.CipherUtils;
import com.eveningoutpost.dexdrip.utils.SdcardImportExport;
import com.eveningoutpost.dexdrip.xdrip;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.NoSuchPaddingException;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import lombok.val;

/**
 * JamOrHam
 * Backup and Restore to Document URI such as google drive file location
 * or using an xDrip managed Google Drive folder
 */


public class Backup {
    private static final String TAG = "xDrip-Backup";
    private static final String PREF_BACKUP_URI = "backup-document-uri";
    public static final String PREF_AUTO_BACKUP = "backup-automatic-enabled";
    public static final String PREF_AUTO_BACKUP_MOBILE = "backup-automatic-mobile";
    private static final String XDRIP_CONTENT_TYPE = "xDripBackup://";
    @VisibleForTesting
    static final String RESTART_TASK = "kill all";
    private static final String PREFERENCES = "com.eveningoutpost.dexdrip_preferences.xml";
    private static final String MAIN_DATABASE = "DexDrip.db";
    private static final String[] dbSuffix = {"-journal", "-shm", "-wal"};

    public static boolean compressEncryptFilesToUri(final BackupStatus status, final String destinationUri, final String... sourcePaths) {
        if (!emptyString(destinationUri)) {
            try {
                if (FolderBackup.isFolder(destinationUri)) {
                    return FolderBackup.save(status, FolderBackup.open(destinationUri), sourcePaths);
                } else if (isXdripManagedUri(destinationUri)) {
                    return compressEncryptFilesXdripStream(status, destinationUri, sourcePaths);
                } else {
                    try (val pfd = xdrip.getAppContext().getContentResolver()
                            .openFileDescriptor(Uri.parse(destinationUri), "w")) {
                        try (val outputStream = new FileOutputStream(pfd.getFileDescriptor())) {
                            return compressEncryptFilesToOutputStream(outputStream, sourcePaths);
                        }
                    }
                }
            } catch (NullPointerException | IOException e) {
                UserError.Log.e(TAG, "Output IO Error " + e);
                status.status(xdrip.gs(R.string.output_error) + " " + e);
            } catch (SecurityException e) {
                UserError.Log.wtf(TAG, "Got weird security error: " + e);
                status.status(xdrip.gs(R.string.security_error) + " " + e);
            }
            return false;
        } else {
            UserError.Log.d(TAG, "No destination specified");
            return false;
        }
    }

    public static boolean compressEncryptFilesToOutputStream(final OutputStream outputStream, final String... sourcePaths) {
        try {
            val metaData = new BackupMetaData();
            metaData.sourceDevice = cleanPhoneName();
            metaData.ob2 = CipherUtils.getRandomHexKey();
            metaData.writeToOutputStream(outputStream);
            try (val cipherOutputStream = new CipherOutputStream(outputStream, getCipher(true, metaData))) {
                try (val gzipOutputStream = new GZIPOutputStream(cipherOutputStream)) {
                    for (val sourcePath : sourcePaths) {
                        pushFileToStreamWithHeader(sourcePath, gzipOutputStream);
                    }
                    gzipOutputStream.flush();
                }
                cipherOutputStream.flush();
            }
            outputStream.flush();
            UserError.Log.d(TAG, "Data written successfully");
            return true;
        } catch (NullPointerException | IOException e) {
            UserError.Log.e(TAG, "Output IO Error " + e);
        } catch (SecurityException e) {
            UserError.Log.wtf(TAG, "Got weird security error: " + e);
        }
        return false;
    }

    private static boolean isXdripManagedUri(final String uri) {
        return uri != null && uri.startsWith(XDRIP_CONTENT_TYPE);
    }

    private static Pair<String, String> getIdNameFromXdripUri(final String uri) {
        if (emptyString(uri)) return null;
        val parts = uri.split("/");
        if (parts.length != 4) {
            UserError.Log.e(TAG, "Invalid parts length: " + parts.length);
            return null;
        }
        return Pair.create(parts[2], parts[3]);
    }

    private static boolean compressEncryptFilesXdripStream(final BackupStatus status, final String uri, final String... sourcePaths) throws IOException {
        val parts = getIdNameFromXdripUri(uri);
        if (parts == null) {
            UserError.Log.e(TAG, "Could not parse: " + uri);
            status.status("Invalid file uri");
            return false;
        }
        val temp = File.createTempFile("backup" + JoH.tsl(), "dat", xdrip.getAppContext().getCacheDir());
        try {
            status.status(xdrip.gs(R.string.creating_local_backup));
            val fos = new FileOutputStream(temp);
            val writeResult = compressEncryptFilesToOutputStream(fos, sourcePaths);
            fos.close();
            if (!writeResult) {
                UserError.Log.e(TAG, "Failed to write backup to temporary file");
                status.status(xdrip.gs(R.string.error_with_local_backup));
                return false;
            }
            val fis = new FileInputStream(temp);
            try {
                status.status(xdrip.gs(R.string.uploading_to_cloud));
                DriveManager.getInstance().saveFromStreamSync(parts.first, parts.second, fis); // TODO catch null
                status.status(xdrip.gs(R.string.upload_successful));
                return true;
            } catch (NullPointerException e) {
                UserError.Log.e(TAG, "Could not create drive service");
                status.status(xdrip.gs(R.string.error_uploading_to_cloud));
            }
        } finally {
            temp.delete();
        }

        return false;
    }

    private static boolean processXdripStream(final String sourceUri, final BackupMetaData metaData) throws IOException {
        try {
            val id = getIdNameFromXdripUri(sourceUri).first;
            val fileMeta = DriveManager.getInstance().getFileInfo(id);
            if (fileMeta == null) {
                UserError.Log.e(TAG, "Cannot get file info for: " + sourceUri);
                return false;
            }
            metaData.displayName = fileMeta.getName();
            metaData.size = fileMeta.getSize();
            try (val is = DriveManager.getInstance().getInputStream(id, metaData)) {
                return restoreBackFromInputStream(is, metaData);
            }
        } catch (NullPointerException e) {
            UserError.Log.e(TAG, "Null pointer from uri " + e);
            e.printStackTrace();
        }
        return false;
    }

    private static BackupMetaData restoreBackFromDefaultUri(final boolean metaOnly) {
        val metaData = new BackupMetaData();
        metaData.getMetaDataOnly = metaOnly;
        metaData.successResult = restoreBackFromUri(getBackupUri(), metaData);
        return metaData;
    }

    public static BackupMetaData restoreBackFromDefaultUri() {
        return restoreBackFromDefaultUri(false); // do full restore
    }

    public static BackupMetaData getBackupMetaDataDefaultUri() {
        return restoreBackFromDefaultUri(true); // get metadata only
    }


    @SuppressWarnings("UnstableApiUsage")
    public static synchronized boolean restoreBackFromUri(final String sourceUri, BackupMetaData metaData) {
        if (metaData == null) {
            metaData = new BackupMetaData();
        }
        if (!emptyString(sourceUri)) {
            try {
                if (isXdripManagedUri(sourceUri)) {
                    return processXdripStream(sourceUri, metaData);
                } else {
                    val sourceURI = FolderBackup.isFolder(sourceUri) ? FolderBackup.newest(FolderBackup.open(sourceUri)).getUri() : Uri.parse(sourceUri);
                    populateMetaDataAsync(metaData, sourceURI);
                    try (val pfd = xdrip.getAppContext().getContentResolver()
                            .openFileDescriptor(sourceURI, "r")) {
                        try (val inputStream = new FileInputStream(pfd.getFileDescriptor())) {
                            return restoreBackFromInputStream(inputStream, metaData);
                        }
                    }
                }
            } catch (SecurityException e) {
                UserError.Log.e(TAG, "Input IO Security Error " + e);
                metaData.exception = e;
                BackupActivity.notifySecurityError();
            } catch (NullPointerException | IOException e) {
                UserError.Log.e(TAG, "Input IO Error " + e);
                metaData.exception = e;
            }
        } else {
            UserError.Log.d(TAG, "No destination specified");
            return false;
        }
        return false;
    }

    public static boolean restoreBackFromInputStream(final InputStream inputStream, final BackupMetaData metaData) throws IOException {
        metaData.populateFromInputStream(inputStream);
        if (metaData.getMetaDataOnly) {
            UserError.Log.d(TAG, "Got metadata which is all that was requested");
            return true;
        }
        if (metaData.looksOkay()) {
            val completedFileList = new ArrayList<String>();
            try (val cipherInputStream = new CipherInputStream(inputStream, getCipher(false, metaData))) {
                try (val gzipInputStream = new GZIPInputStream(cipherInputStream)) {
                    while (pullFileFromStreamWithHeader(gzipInputStream, completedFileList)) {
                        UserError.Log.d(TAG, "More data in stream...");
                    }
                }
            } catch (IOException e) {
                UserError.Log.wtf(TAG, "Backup is damaged or cut short: " + e);
                metaData.exception = e;
                metaData.incomplete = true;
            }
            return putFilesInPlace(completedFileList);
        } else {
            UserError.Log.wtf(TAG, "Unrecognized backup type " + metaData.id);
            return false;
        }
    }

    /** Nothing is replaced unless both the settings and the main database arrived whole. */
    private static boolean putFilesInPlace(final List<String> files) {
        // most important first, so that if it can't be replaced nothing else has been
        final String[] order = {MAIN_DATABASE, CarbLookupDatabase.DATABASE_NAME, PREFERENCES};
        val byName = new HashMap<String, String>();
        for (val file : files) {
            byName.put(new File(file).getName(), file);
        }
        boolean ok = byName.containsKey(MAIN_DATABASE) && byName.containsKey(PREFERENCES);
        boolean changed = false;
        if (!ok) {
            UserError.Log.e(TAG, "Backup lacks the settings or the main database - nothing restored");
        } else {
            for (val name : order) {
                if (!byName.containsKey(name)) continue; // older backups have no Carb Lookup data
                if (!moveFileToFinalDestination(byName.get(name))) {
                    UserError.Log.wtf(TAG, "Could not put in place: " + name);
                    ok = false;
                    break;
                }
                changed = true;
            }
        }
        for (val file : files) {
            new File(file).delete(); // whatever was not moved
        }
        if (changed) {
            Inevitable.task(RESTART_TASK, 1000, SdcardImportExport::hardReset);
        }
        return ok;
    }

    public static void setXdripManagedBackupUri(final String fileId, final String name) {
        if (fileId == null || name == null) {
            UserError.Log.e(TAG, "Cannot set managed backup uri of null");
            return;
        }
        setBackupUri(XDRIP_CONTENT_TYPE + fileId + "/" + name);
    }

    public static void setBackupUri(final String uri) {
        PersistentStore.setString(PREF_BACKUP_URI, uri);
    }

    public static void clearBackupUri() {
        setBackupUri("");
    }

    public static String getBackupUri() {
        return PersistentStore.getString(PREF_BACKUP_URI);
    }

    public static boolean isBackupUriSet() {
        return !emptyString(getBackupUri());
    }

    public static boolean isBackupSuitableForAutomatic() {
        return isBackupUriSet() && (isXdripManagedUri(getBackupUri()) || FolderBackup.isFolder(getBackupUri()));
    }

    public static void doCompleteBackupIfEnabled() {
        if (FolderBackup.isFolder(getBackupUri())) {
            FolderBackup.runIfDue();
            return;
        }
        if (Pref.getBooleanDefaultFalse(PREF_AUTO_BACKUP)
                && isBackupSuitableForAutomatic() && ((Pref.getBoolean(PREF_AUTO_BACKUP_MOBILE, true)) || (JoH.isLANConnected()))) {
            UserError.Log.e(TAG, "Attempting automatic backup");
            val success = doCompleteBackup(new LogStatus());
            if (!success) {
                UserError.Log.e(TAG, "Automatic backup failed");
            }
        }
    }

    public static boolean doCompleteBackup(final BackupStatus status) {
        UserError.Log.d(TAG, "doCompleteBackup() called");
        return compressEncryptFilesToUri(status, getBackupUri(), getPreferencesPath(), getDatabasePath(),
                CarbLookupDatabase.prepareForBackup(xdrip.getAppContext()));
    }

    public static String cleanPhoneName() {
        String btName = getLocalBluetoothName();
        if (btName.equalsIgnoreCase(Build.MODEL)) {
            btName = "";
        } else {
            btName = "-" + btName;
        }
        return (Build.MODEL + btName)
                .replace(" ", "-")
                .replace("/", "-")
                .replace(":", ".");
    }

    public static String getDefaultFileName() {
        return "xdrip-backup-" + cleanPhoneName() + ".xdrip";
    }

    public static String getDefaultFolderName() {
        return "xDrip-Backups";
    }

    private static String getDatabasePath() {
        val databaseName = new Configuration.Builder(xdrip.getAppContext()).create().getDatabaseName();
        return xdrip.getAppContext().getDatabasePath(databaseName).getPath();
    }

    private static String getPreferencesPath() {
        return xdrip.getAppContext().getFilesDir().getParent() + "/" + PREFERENCES_FILE;
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    @VisibleForTesting
    static boolean moveFileToFinalDestination(final String sourcePath) {

        val s = new File(sourcePath);
        UserError.Log.d(TAG, "Processing final destination: " + s.getName());
        switch (s.getName()) {
            case PREFERENCES:
                return moveIt(sourcePath, getPreferencesPath());
            case MAIN_DATABASE:
                return moveDatabase(sourcePath, getDatabasePath());
            case CarbLookupDatabase.DATABASE_NAME:
                val carbDb = xdrip.getAppContext().getDatabasePath(CarbLookupDatabase.DATABASE_NAME);
                carbDb.getParentFile().mkdirs();
                return moveDatabase(sourcePath, carbDb.getPath());
            default:
                UserError.Log.wtf(TAG, "Don't know how to move to destination for: " + s.getName());
                return false;
        }
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    private static boolean moveDatabase(final String sourcePath, final String dbpath) {
        // these can hold recent data of the current database, so keep them if it was not replaced
        if (!moveIt(sourcePath, dbpath)) return false;
        for (val suffix : dbSuffix) {
            new File(dbpath + suffix).delete();
        }
        return true;
    }

    private static boolean robustMove(final File source, final File dest) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                UserError.Log.d(TAG, "Using new move method " + source + " -> " + dest);
                Files.move(source.toPath(), dest.toPath(), ATOMIC_MOVE);
                return true;
            } else {
                val dr = source.renameTo(dest);
                if (!dr) {
                    UserError.Log.e(TAG, "Failed to move: " + source + " to " + dest);
                    return false;
                } else {
                    return true;
                }
            }
        } catch (UnsupportedOperationException | SecurityException | IOException e) {
            UserError.Log.wtf(TAG, "Got exception trying to move files: " + source + " -> " + dest);
        }
        return false;
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    private static boolean moveIt(final String sourcePath, final String destPath) {
        try {
            UserError.Log.d(TAG, "moveIt called " + sourcePath + " -> " + destPath);
            val b = new File(destPath + ".xdripbak");
            b.delete();     // delete any existing backup
            val d = new File(destPath);
            if (d.exists()) {
                if (robustMove(d, b)) {
                    if (!b.exists()) {
                        UserError.Log.e(TAG, "Backup reportedly made but doesn't exist - skipping");
                        return false;
                    }
                } else {
                    UserError.Log.e(TAG, "Failed to make backup file " + b.getName());
                    return false;
                }
            } else {
                UserError.Log.d(TAG, "Not backing up " + d.getName() + " as it doesn't exist");
            }
            val s = new File(sourcePath);
            val sr = robustMove(s, d);
            if (!sr) {
                UserError.Log.e(TAG, "Failed to move " + s.getName() + " to " + d.getName() + " - restoring backup");
                val br = robustMove(b, d);
                if (!br) {
                    UserError.Log.wtf(TAG, "Failed to restore backup before overwrite!");
                }
                return false;
            }

            UserError.Log.d(TAG, "moveIt success");
            return true;
        } catch (SecurityException e) {
            UserError.Log.wtf(TAG, "Move failed due to security exception: " + e);
        }
        return false;
    }

    private static void populateMetaDataAsync(final BackupMetaData metaData, final Uri sourceURI) {
        JoH.runOnUiThread(() -> {
            try {
                metaData.size = Long.parseLong(getFieldFromURI(SIZE, sourceURI));
            } catch (Exception e) {
                UserError.Log.e(TAG, "Could not get size " + e);
            }
            try {
                metaData.displayName = getFieldFromURI(DISPLAY_NAME, sourceURI);
            } catch (Exception e) {
                UserError.Log.e(TAG, "Could not get display name " + e);
            }
        });
    }

    private static void pushFileToStreamWithHeader(final String sourcePath, final OutputStream outputStream) throws IOException {
        val file = new File(sourcePath);
        if (!file.exists()) {
            throw new IOException("Cannot find file to backup: " + file.getName());
        }
        try (val input = new FileInputStream(file)) {
            // Write exactly the size given in the header, even if the file grows meanwhile,
            // or the files after it could not be read back
            long remaining = file.length();
            UserError.Log.d(TAG, "Saving: " + sourcePath + " (" + remaining + ")");

            outputStream.write((file.getName() + "\n").getBytes(StandardCharsets.UTF_8));
            outputStream.write((remaining + "\n").getBytes(StandardCharsets.UTF_8));

            final byte[] buffer = new byte[1024 * 1024];
            while (remaining > 0) {
                val bytes_read = input.read(buffer, 0, (int) Math.min(remaining, buffer.length));
                if (bytes_read == -1) {
                    throw new IOException("File became shorter during backup: " + file.getName());
                }
                outputStream.write(buffer, 0, bytes_read);
                remaining -= bytes_read;
            }
        }
    }

    /** @return false at the end of the backup. Anything damaged or cut short is an exception. */
    private static boolean pullFileFromStreamWithHeader(final InputStream inputStream, final List<String> completedFileList) throws IOException {
        val first = inputStream.read();
        if (first == -1) return false;
        val filename = (char) first + readHeaderLine(inputStream);
        if (!new File(filename).getName().equals(filename)) {
            throw new IOException("Invalid file name in backup");
        }
        final long size;
        try {
            size = Long.parseLong(readHeaderLine(inputStream));
        } catch (NumberFormatException e) {
            throw new IOException("Invalid file size in backup");
        }
        if (size < 0 || size > 1024 * 1024 * 500) {
            throw new IOException("Can't process files > 500MB !");
        }

        UserError.Log.d(TAG, "Found file: " + filename + " size: " + size);

        val outputFile = new File(xdrip.getAppContext().getFilesDir().getAbsolutePath(), filename);
        UserError.Log.d(TAG, "Writing to: " + outputFile.getAbsolutePath());
        boolean complete = false;
        try (val outputStream = new FileOutputStream(outputFile)) {
            final byte[] buffer = new byte[1024 * 1024];
            long remaining = size;
            while (remaining > 0) {
                val bytes_read = inputStream.read(buffer, 0, (int) Math.min(remaining, buffer.length));
                if (bytes_read == -1) {
                    throw new IOException("Backup ends in the middle of " + filename);
                }
                outputStream.write(buffer, 0, bytes_read);
                remaining -= bytes_read;
            }
            complete = true;
        } finally {
            if (!complete) outputFile.delete();
        }
        completedFileList.add(outputFile.getPath());
        return true;
    }

    private static String readHeaderLine(final InputStream inputStream) throws IOException {
        val line = readLine(inputStream);
        if (line == null) throw new IOException("Invalid header in backup");
        return line;
    }

    private static Cipher getCipher(final boolean encrypt, final BackupMetaData metaData) {
        try {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            val randomKey = new SecretKeySpec(hexStringToByteArray(metaData.OB1), "AES");
            cipher.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE, randomKey, new IvParameterSpec(hexStringToByteArray(metaData.ob2)));
            return cipher;
        } catch (InvalidKeyException | InvalidAlgorithmParameterException | NoSuchPaddingException | NoSuchAlgorithmException e) {
            UserError.Log.wtf(TAG, "Error getting cipher: " + e);
            return null;
        }
    }

}




package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import androidx.core.content.FileProvider;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserError;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** A PDF that is kept in the app's private storage, and what can be done with it. */
final class PdfFile {

    private static final String TYPE = "application/pdf", TAG = "PdfFile";

    private PdfFile() {
    }

    /** Writes it whole, and only then takes the place of an earlier one with the same name. */
    static File save(final ReportSheet sheet, final File folder, final String name) throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("No folder");
        final File draft = new File(folder, "draft");
        try (FileOutputStream out = new FileOutputStream(draft)) {
            sheet.write(out);
        }
        if (!sheet.fits()) UserError.Log.e(TAG, "The last page is too full");
        final File file = new File(folder, name);
        if (!draft.renameTo(file)) throw new IOException("Not renamed");
        return file;
    }

    /** The same, but it is then the only one in the folder. */
    static File saveOnly(final ReportSheet sheet, final File folder, final String name) throws IOException {
        final File file = save(sheet, folder, name);
        deleteAll(folder, file);
        return file;
    }

    /** @param except to keep, or null */
    static void deleteAll(final File folder, final File except) {
        final File[] files = folder.listFiles();
        if (files == null) return;
        for (final File file : files) {
            if (!file.equals(except)) file.delete();
        }
    }

    /** The one in a folder that only keeps one, or null. */
    static File only(final File folder) {
        final File[] files = folder.listFiles((parent, name) -> name.endsWith(".pdf"));
        return files == null || files.length == 0 ? null : files[0];
    }

    /** In another app, which may then read this one file. */
    static void open(final Activity activity, final File file, final boolean share) {
        final Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".provider", file);
        final Intent intent = new Intent(share ? Intent.ACTION_SEND : Intent.ACTION_VIEW);
        if (share) {
            intent.setType(TYPE);
            intent.putExtra(Intent.EXTRA_STREAM, uri);
        } else {
            intent.setDataAndType(uri, TYPE);
        }
        intent.setClipData(ClipData.newRawUri("", uri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            activity.startActivity(share ? Intent.createChooser(intent, activity.getString(R.string.clinic_report_share)) : intent);
        } catch (ActivityNotFoundException e) {
            JoH.static_toast_long(activity.getString(R.string.clinic_report_no_viewer));
        }
    }

    /** Copies it to the phone's Downloads folder. False if it could not be. */
    static boolean download(final Context context, final File file) {
        try {
            copyToDownloads(context, file);
            return true;
        } catch (IOException | RuntimeException e) {
            UserError.Log.e(TAG, "Could not save to Downloads: " + e.getClass().getSimpleName()); // no details in the log
            return false;
        }
    }

    /** The same, with a message that says how it went. */
    static void downloadAndSay(final Context context, final File file) {
        JoH.static_toast_long(context.getString(download(context, file) ? R.string.monthly_summary_saved : R.string.monthly_summary_not_saved));
    }

    private static void copyToDownloads(final Context context, final File file) throws IOException {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            final File folder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("No Downloads folder");
            Files.copy(file.toPath(), new File(folder, file.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
            return;
        }
        final ContentResolver resolver = context.getContentResolver();
        final ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, file.getName());
        values.put(MediaStore.MediaColumns.MIME_TYPE, TYPE);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        final Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException("Not accepted");
        try (OutputStream out = resolver.openOutputStream(uri)) {
            if (out == null) throw new IOException("Not opened");
            Files.copy(file.toPath(), out);
        } catch (IOException | RuntimeException e) {
            resolver.delete(uri, null, null); // no half a file
            throw e;
        }
        values.clear();
        values.put(MediaStore.MediaColumns.IS_PENDING, 0);
        resolver.update(uri, values, null, null);
    }
}

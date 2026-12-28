package com.eveningoutpost.dexdrip.carblookup;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.widget.Toast;

import androidx.annotation.StringRes;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.eveningoutpost.dexdrip.R;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

import java.util.function.Consumer;

/** Scanning a food's barcode from a page: asks for the camera, opens the scanner and hands back the code. */
final class FoodScanner {

    private static final int REQUEST_CAMERA_PERMISSION = 1001;

    private final Activity activity;
    private final int prompt;
    private final boolean beep;

    FoodScanner(final Activity activity, @StringRes final int prompt, final boolean beep) {
        this.activity = activity;
        this.prompt = prompt;
        this.beep = beep;
    }

    void scan() {
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(activity, new String[]{Manifest.permission.CAMERA},
                    REQUEST_CAMERA_PERMISSION);
            return;
        }
        open();
    }

    private void open() {
        try {
            new IntentIntegrator(activity)
                    .setDesiredBarcodeFormats(IntentIntegrator.PRODUCT_CODE_TYPES)
                    .setPrompt(activity.getString(prompt))
                    .setCaptureActivity(CarbLookupCaptureActivity.class)
                    .setOrientationLocked(false)
                    .setBeepEnabled(beep)
                    .initiateScan();
        } catch (RuntimeException e) {
            toast(R.string.carblookup_scanner_unavailable);
        }
    }

    /** From the page's onRequestPermissionsResult. */
    void onPermissionResult(final int requestCode, final int[] grantResults) {
        if (requestCode != REQUEST_CAMERA_PERMISSION) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            open();
        } else {
            toast(R.string.without_camera_permission_cannot_scan_barcode);
        }
    }

    /** From the page's onActivityResult: true when the result came from the scanner. */
    boolean onActivityResult(final int requestCode, final int resultCode, final Intent data,
                             final Consumer<String> onCode) {
        final IntentResult scan = IntentIntegrator.parseActivityResult(requestCode, resultCode, data);
        if (scan == null) return false;
        if (scan.getContents() != null) {
            onCode.accept(scan.getContents());
        } else {
            toast(R.string.carblookup_scan_cancelled);
        }
        return true;
    }

    private void toast(@StringRes final int message) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
    }
}

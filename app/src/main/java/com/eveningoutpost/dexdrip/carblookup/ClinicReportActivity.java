package com.eveningoutpost.dexdrip.carblookup;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.utils.DecimalInput;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Unitized;
import com.eveningoutpost.dexdrip.insulin.reminder.ReminderDoseLogger;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Makes the clinic report. Nothing leaves the phone unless the person shares it themselves. */
public class ClinicReportActivity extends AppCompatActivity {

    static final String FOLDER = "clinic_report"; // also in provider_paths.xml
    private static final String PDF = "application/pdf";
    private static final int[] RATIOS = {R.id.clinicBreakfast, R.id.clinicLunch, R.id.clinicDinner, R.id.clinicSnack};

    private static final int[] LIMITS = {R.id.clinicVeryLow, R.id.clinicLow, R.id.clinicHigh, R.id.clinicVeryHigh};

    private EditText name, birth, patientNumber, correction;
    private final EditText[] ratios = new EditText[RATIOS.length];
    private final EditText[] limits = new EditText[LIMITS.length];
    private Button from, create;
    private TextView message;
    private View actions;
    private long dosesFrom;
    private boolean creating;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_clinic_report);
        JoH.fixActionBar(this);
        name = findViewById(R.id.clinicName);
        birth = findViewById(R.id.clinicBirth);
        patientNumber = findViewById(R.id.clinicPatientNumber);
        correction = findViewById(R.id.clinicCorrection);
        for (int m = 0; m < RATIOS.length; m++) ratios[m] = findViewById(RATIOS[m]);
        for (int i = 0; i < LIMITS.length; i++) {
            limits[i] = findViewById(LIMITS[i]);
            limits[i].setHint(Unitized.usingMgDl() ? String.valueOf(Math.round(GlucoseLimits.USUAL.all()[i] * Constants.MMOLL_TO_MGDL))
                    : String.format(Locale.getDefault(), "%.1f", GlucoseLimits.USUAL.all()[i]));
        }
        ((TextView) findViewById(R.id.clinicLimitsHeading)).setText(getString(R.string.clinic_report_limits_heading, Unitized.usingMgDl() ? "mg/dL" : "mmol/L"));
        from = findViewById(R.id.clinicFrom);
        create = findViewById(R.id.clinicCreate);
        message = findViewById(R.id.clinicMessage);
        actions = findViewById(R.id.clinicActions);
        ((TextView) findViewById(R.id.clinicCorrectionUnit)).setText(Unitized.usingMgDl() ? "mg/dL" : "mmol/L");

        birth.setOnFocusChangeListener((v, focused) -> {
            if (focused) birth.setError(null);
            else checkBirth();
        });
        from.setOnClickListener(v -> chooseFrom());
        create.setOnClickListener(v -> create());
        findViewById(R.id.clinicView).setOnClickListener(v -> open(false));
        findViewById(R.id.clinicShare).setOnClickListener(v -> open(true));
        findViewById(R.id.clinicClear).setOnClickListener(v -> askToClear());
        show(ClinicDetails.load(this, usualDosesFrom(this)));
        showLast();
    }

    @Override
    protected void onPause() {
        super.onPause();
        final ClinicDetails details = typed();
        if (details != null) details.save(this);
    }

    private void show(final ClinicDetails details) {
        name.setText(details.name);
        birth.setText(details.birth);
        checkBirth();
        patientNumber.setText(details.patientNumber);
        for (int m = 0; m < ratios.length; m++) ratios[m].setText(number(details.agreedRatios[m]));
        correction.setText(number(details.agreedCorrection * perMmol()));
        for (int i = 0; i < limits.length; i++) limits[i].setText(limit(details.chosenLimits[i]));
        dosesFrom = details.dosesFrom;
        showFrom();
    }

    private static String number(final double value) {
        return value > 0 ? ReminderDoseLogger.formatUnits(value) : "";
    }

    private static double perMmol() {
        return Unitized.usingMgDl() ? Constants.MMOLL_TO_MGDL : 1;
    }

    private static String limit(final double mmol) {
        return Unitized.usingMgDl() ? number(Math.round(mmol * perMmol())) : number(mmol);
    }

    /** Null, with the box marked, if a number can't be used. */
    private ClinicDetails typed() {
        final ClinicDetails details = new ClinicDetails();
        details.name = name.getText().toString().trim();
        details.birth = birth.getText().toString().trim();
        details.patientNumber = patientNumber.getText().toString().trim();
        details.dosesFrom = dosesFrom;
        try {
            for (int m = 0; m < ratios.length; m++) details.agreedRatios[m] = read(ratios[m], 0, 200);
            details.agreedCorrection = read(correction, 0, 400) / perMmol();
            for (int i = 0; i < limits.length; i++) {
                details.chosenLimits[i] = read(limits[i], GlucoseLimits.LEAST * perMmol(), GlucoseLimits.MOST * perMmol()) / perMmol();
            }
        } catch (NumberFormatException e) {
            return null;
        }
        if (details.limits() == null) {
            for (int i = 0; i < limits.length; i++) { // mark what was typed, not a blank box
                if (details.chosenLimits[i] > 0) limits[i].setError(getString(R.string.clinic_report_limits_order));
            }
            return null;
        }
        return details;
    }

    private double read(final EditText box, final double least, final double most) {
        final String text = box.getText().toString().trim();
        box.setError(null);
        if (text.isEmpty()) return 0;
        try {
            final double value = DecimalInput.parse(text);
            if (value <= 0 || value < least || value > most) throw new NumberFormatException("out of range");
            return value;
        } catch (NumberFormatException e) {
            box.setError(getString(R.string.clinic_report_bad_number));
            throw e;
        }
    }

    /** Blank is fine. */
    private boolean checkBirth() {
        final String typed = birth.getText().toString().trim();
        final boolean right = typed.isEmpty() || ClinicDetails.birthDay(typed) != null;
        birth.setError(right ? null : getString(R.string.clinic_report_birth_check));
        return right;
    }

    private void chooseFrom() {
        final Calendar day = Calendar.getInstance();
        if (dosesFrom > 0) day.setTimeInMillis(dosesFrom);
        final DatePickerDialog picker = new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            final Calendar chosen = Calendar.getInstance();
            chosen.clear();
            chosen.set(year, month, dayOfMonth);
            dosesFrom = chosen.getTimeInMillis();
            showFrom();
        }, day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH));
        picker.setButton(DatePickerDialog.BUTTON_NEUTRAL, getString(R.string.clinic_report_from_all), (dialog, which) -> {
            dosesFrom = 0;
            showFrom();
        });
        picker.getDatePicker().setMaxDate(JoH.tsl());
        picker.show();
    }

    private void showFrom() {
        from.setText(dosesFrom == 0 ? getString(R.string.clinic_report_from_all)
                : new SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(new Date(dosesFrom)));
    }

    /** The day set in the resources, or 0. */
    static long usualDosesFrom(final Context context) {
        final String day = context.getString(R.string.clinic_report_doses_from_default);
        if (day.isEmpty()) return 0;
        try {
            return new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(day).getTime();
        } catch (ParseException e) {
            return 0;
        }
    }

    private void create() {
        final ClinicDetails details = typed();
        if (details == null || creating) return;
        if (!checkBirth()) { // a wrong one could be taken for someone else's report
            birth.requestFocus();
            checkBirth(); // taking the focus clears the mark
            return;
        }
        details.save(this);
        creating = true;
        create.setEnabled(false);
        create.setText(R.string.clinic_report_creating);
        message.setText("");
        final Context app = getApplicationContext();
        new Thread(() -> {
            int problem = 0;
            try {
                if (make(app, details, JoH.tsl()) == null) problem = R.string.clinic_report_no_data;
            } catch (IOException | RuntimeException e) {
                UserError.Log.e("ClinicReport", "Could not make the report: " + e.getClass().getSimpleName()); // no details in the log
                problem = R.string.clinic_report_failed;
            }
            final int result = problem;
            runOnUiThread(() -> {
                creating = false;
                create.setEnabled(true);
                create.setText(R.string.clinic_report_create);
                showLast();
                if (result != 0) message.setText(result);
            });
        }, "clinic-report").start();
    }

    /** The new report, which takes the place of the last one, or null without readings. */
    static File make(final Context context, final ClinicDetails details, final long now) throws IOException {
        final ClinicReport report = ClinicReport.from(ClinicReportLoader.load(context, details, now));
        if (report == null) return null;
        final File folder = new File(context.getFilesDir(), FOLDER);
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("No folder");
        final File draft = new File(folder, "draft");
        final ClinicReportPdf pdf = new ClinicReportPdf(context, report, details, Unitized.usingMgDl(), now, TimeZone.getDefault());
        try (FileOutputStream out = new FileOutputStream(draft)) {
            pdf.write(out);
        }
        if (!pdf.fits()) UserError.Log.e("ClinicReport", "The second page is too full");
        deleteReports(context, draft);
        final File file = new File(folder, "Clinic report " + new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(now)) + ".pdf");
        if (!draft.renameTo(file)) throw new IOException("Not renamed");
        return file;
    }

    private static void deleteReports(final Context context, final File except) {
        final File[] files = new File(context.getFilesDir(), FOLDER).listFiles();
        if (files == null) return;
        for (final File file : files) {
            if (!file.equals(except)) file.delete();
        }
    }

    static File last(final Context context) {
        final File[] files = new File(context.getFilesDir(), FOLDER).listFiles((folder, name) -> name.endsWith(".pdf"));
        return files == null || files.length == 0 ? null : files[0];
    }

    private void showLast() {
        final File file = last(this);
        actions.setVisibility(file == null ? View.GONE : View.VISIBLE);
        message.setText(file == null ? "" : getString(R.string.clinic_report_made,
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(file.lastModified()))));
    }

    private void open(final boolean share) {
        final File file = last(this);
        if (file == null) return;
        final Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
        final Intent intent = new Intent(share ? Intent.ACTION_SEND : Intent.ACTION_VIEW);
        if (share) {
            intent.setType(PDF);
            intent.putExtra(Intent.EXTRA_STREAM, uri);
        } else {
            intent.setDataAndType(uri, PDF);
        }
        intent.setClipData(ClipData.newRawUri("", uri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(share ? Intent.createChooser(intent, getString(R.string.clinic_report_share)) : intent);
        } catch (ActivityNotFoundException e) {
            JoH.static_toast_long(getString(R.string.clinic_report_no_viewer));
        }
    }

    private void askToClear() {
        new AlertDialog.Builder(this)
                .setMessage(R.string.clinic_report_clear_question)
                .setPositiveButton(R.string.clinic_report_clear, (dialog, which) -> {
                    ClinicDetails.clear(this);
                    deleteReports(this, null);
                    show(ClinicDetails.load(this, usualDosesFrom(this)));
                    showLast();
                    message.setText(R.string.clinic_report_cleared);
                })
                .setNegativeButton(R.string.carblookup_cancel, null)
                .show();
    }
}

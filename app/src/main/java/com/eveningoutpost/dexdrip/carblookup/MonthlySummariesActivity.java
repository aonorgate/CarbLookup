package com.eveningoutpost.dexdrip.carblookup;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.Switch;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserError;

import java.io.File;
import java.io.IOException;
import java.time.YearMonth;
import java.util.List;

/** The monthly summaries that are kept, and making one now. Nothing leaves the phone unless it is shared. */
public class MonthlySummariesActivity extends AppCompatActivity {

    private static final String EXTRA_OPEN = "open";

    private Button thisMonth, lastMonth;
    private TextView message;
    private ViewGroup list;

    /** The page, which then opens this summary if there is one. */
    static Intent open(final Context context, final File file) {
        final Intent intent = new Intent(context, MonthlySummariesActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return file == null ? intent : intent.putExtra(EXTRA_OPEN, file.getName());
    }

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_monthly_summaries);
        JoH.fixActionBar(this);
        thisMonth = findViewById(R.id.monthlyThis);
        lastMonth = findViewById(R.id.monthlyLast);
        message = findViewById(R.id.monthlyMessage);
        list = findViewById(R.id.monthlyList);
        final Switch enabled = findViewById(R.id.monthlyEnabled);
        enabled.setChecked(MonthlySummaryMaker.isEnabled());
        enabled.setOnCheckedChangeListener((v, checked) -> MonthlySummaryMaker.setEnabled(checked));
        thisMonth.setOnClickListener(v -> make(0));
        lastMonth.setOnClickListener(v -> make(1));
        if (savedInstanceState == null) openAsked(getIntent());
    }

    @Override
    protected void onNewIntent(final Intent intent) {
        super.onNewIntent(intent);
        openAsked(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        showList();
    }

    private void openAsked(final Intent intent) {
        final String name = intent.getStringExtra(EXTRA_OPEN);
        final File file = name == null ? null : MonthlySummaryMaker.find(this, name);
        if (file != null) PdfFile.open(this, file, false);
    }

    private void make(final int monthsAgo) {
        busy(true);
        message.setText(R.string.clinic_report_creating);
        final Context app = getApplicationContext();
        Background.run(() -> {
            String result;
            try {
                final long now = JoH.tsl();
                final YearMonth month = MonthlySummaryMaker.month(now).minusMonths(monthsAgo);
                final File file = MonthlySummaryMaker.make(app, month, now);
                result = file == null ? app.getString(R.string.monthly_summary_no_data)
                        : app.getString(R.string.monthly_summary_made, MonthlySummaryMaker.title(app, file));
            } catch (IOException | RuntimeException e) {
                UserError.Log.e("MonthlySummary", "Could not make the summary: " + e.getClass().getSimpleName()); // no details in the log
                result = app.getString(R.string.monthly_summary_failed);
            }
            final String shown = result;
            runOnUiThread(() -> {
                busy(false);
                message.setText(shown);
                showList();
            });
        });
    }

    private void busy(final boolean busy) {
        thisMonth.setEnabled(!busy);
        lastMonth.setEnabled(!busy);
    }

    private void showList() {
        list.removeAllViews();
        final List<File> files = MonthlySummaryMaker.all(this);
        findViewById(R.id.monthlyNone).setVisibility(files.isEmpty() ? View.VISIBLE : View.GONE);
        for (final File file : files) {
            final View row = getLayoutInflater().inflate(R.layout.monthly_summary_row, list, false);
            final String title = MonthlySummaryMaker.title(this, file);
            ((TextView) row.findViewById(R.id.monthlyName)).setText(title);
            row.findViewById(R.id.monthlyOpen).setOnClickListener(v -> PdfFile.open(this, file, false));
            row.findViewById(R.id.monthlyShare).setOnClickListener(v -> PdfFile.open(this, file, true));
            row.findViewById(R.id.monthlyDownload).setOnClickListener(v -> download(file));
            row.findViewById(R.id.monthlyDelete).setOnClickListener(v -> askToDelete(file, title));
            list.addView(row);
        }
    }

    private void download(final File file) {
        final Context app = getApplicationContext();
        Background.run(() -> {
            boolean saved = false;
            try {
                PdfFile.download(app, file);
                saved = true;
            } catch (IOException | RuntimeException e) {
                UserError.Log.e("MonthlySummary", "Could not save to Downloads: " + e.getClass().getSimpleName());
            }
            JoH.static_toast_long(app.getString(saved ? R.string.monthly_summary_saved : R.string.monthly_summary_not_saved));
        });
    }

    private void askToDelete(final File file, final String title) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.monthly_summary_delete_question, title))
                .setPositiveButton(R.string.monthly_summary_delete, (dialog, which) -> {
                    file.delete();
                    message.setText("");
                    showList();
                })
                .setNegativeButton(R.string.carblookup_cancel, null)
                .show();
    }
}

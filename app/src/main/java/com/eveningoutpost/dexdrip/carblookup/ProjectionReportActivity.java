package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.ProjectionRecord;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Unitized;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Makes the projection report. Only the last one is kept, and nothing leaves the phone unless it is shared. */
public class ProjectionReportActivity extends AppCompatActivity {

    static final String FOLDER = "projection_report"; // also in provider_paths.xml
    private static final int[] BUTTONS = {R.id.projection7, R.id.projection14, R.id.projection30};
    private static final int[] DAYS = {7, 14, 30};

    private TextView message;
    private View actions;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_projection_report);
        JoH.fixActionBar(this);
        message = findViewById(R.id.projectionMessage);
        actions = findViewById(R.id.projectionActions);
        for (int i = 0; i < BUTTONS.length; i++) {
            final int days = DAYS[i];
            final Button button = findViewById(BUTTONS[i]);
            button.setText(getString(R.string.projection_report_days, days));
            button.setOnClickListener(v -> make(days));
        }
        findViewById(R.id.projectionOpen).setOnClickListener(v -> open(false));
        findViewById(R.id.projectionShare).setOnClickListener(v -> open(true));
        findViewById(R.id.projectionDownload).setOnClickListener(v -> download());
        actions.setVisibility(PdfFile.only(folder(this)) == null ? View.GONE : View.VISIBLE);
        showSince();
    }

    /** From when there is something to report on. */
    private void showSince() {
        Background.run(() -> {
            final ProjectionRecord first = ProjectionRecord.first();
            final String since = first == null ? getString(R.string.projection_report_none)
                    : getString(R.string.projection_report_since, ClockTime.day(first.timestamp));
            runOnUiThread(() -> ((TextView) findViewById(R.id.projectionSince)).setText(since));
        });
    }

    private void make(final int days) {
        busy(true);
        message.setText(R.string.clinic_report_creating);
        final Context app = getApplicationContext();
        Background.run(() -> {
            int result;
            boolean made = false;
            try {
                made = make(app, days, JoH.tsl()) != null;
                result = made ? R.string.projection_report_made : R.string.projection_report_none;
            } catch (IOException | RuntimeException e) {
                UserError.Log.e("ProjectionReport", "Could not make the report: " + e.getClass().getSimpleName()); // no details in the log
                result = R.string.clinic_report_failed;
            }
            final int shown = result;
            final boolean open = made;
            runOnUiThread(() -> {
                busy(false);
                message.setText(shown);
                if (!open) return;
                actions.setVisibility(View.VISIBLE);
                if (!isFinishing()) open(false);
            });
        });
    }

    /** The report, which takes the place of the last one, or null without projections or readings. */
    static File make(final Context context, final int days, final long now) throws IOException {
        final List<ProjectionRecord> records = ProjectionRecord.since(now - days * Constants.DAY_IN_MS);
        if (records.isEmpty()) return null;
        final GlucoseLimits limits = limits(records.get(records.size() - 1).lowMark / Constants.MMOLL_TO_MGDL);
        final ClinicReport.Data all = ClinicReportLoader.load(context, ClinicDetails.load(context, 0), now);
        final ClinicReport readings = ClinicReport.from(all.over(days + 1, now, false, limits)); // a day more, as it starts at a midnight
        final ProjectionReport report = ProjectionReport.from(records, readings, all);
        if (report == null) return null;
        return PdfFile.saveOnly(new ProjectionReportPdf(context, report, limits, Unitized.usingMgDl(), TimeZone.getDefault()), folder(context),
                "Projection report " + new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(now)) + ".pdf");
    }

    /** The usual ones, but with the low mark that lows were predicted for. */
    static GlucoseLimits limits(final double lowMark) {
        final GlucoseLimits usual = GlucoseLimits.USUAL;
        final GlucoseLimits limits = GlucoseLimits.of(new double[]{Math.min(usual.veryLow, lowMark - 0.5), lowMark, usual.high, usual.veryHigh});
        return limits == null ? usual : limits;
    }

    private static File folder(final Context context) {
        return new File(context.getFilesDir(), FOLDER);
    }

    private void busy(final boolean busy) {
        for (final int button : BUTTONS) findViewById(button).setEnabled(!busy);
    }

    private void open(final boolean share) {
        final File file = PdfFile.only(folder(this));
        if (file != null) PdfFile.open(this, file, share);
    }

    private void download() {
        final Context app = getApplicationContext();
        final File file = PdfFile.only(folder(this));
        if (file != null) Background.run(() -> PdfFile.downloadAndSay(app, file));
    }
}

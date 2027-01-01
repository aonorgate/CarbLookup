package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;
import static org.junit.Assert.assertThrows;

import android.content.Context;
import android.content.res.Configuration;
import android.widget.EditText;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.InsulinInjection;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utils.SdcardImportExport;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;

public class ClinicReportActivityTest extends RobolectricTestWithConfig {

    private static final String VALID_NHS_NUMBER = "9434765919"; // the NHS's own example of a valid number

    private final long now = JoH.tsl();
    private Context context;

    @Before
    public void clear() {
        MealHistoryFixture.reset();
        context = RuntimeEnvironment.getApplication(); // the one the page uses
        ClinicDetails.clear(context);
    }

    @After
    public void restoreSettings() {
        MealHistoryFixture.restore();
    }

    @Test
    public void nhsNumbers_areChecked() {
        assertThat(ClinicDetails.nhsDigits("943 476 5919")).isEqualTo(VALID_NHS_NUMBER);
        assertThat(ClinicDetails.nhsDigits("943-476-5918")).isNull();
        assertThat(ClinicDetails.nhsDigits("94347659")).isNull();
        assertThat(ClinicDetails.showNhsNumber(VALID_NHS_NUMBER)).isEqualTo("943 476 5919");
        assertThat(ClinicDetails.showNhsNumber(" abc ")).isEqualTo("abc");
    }

    @Test
    public void whatIsTyped_isKeptApartFromTheAppsSettings() {
        final ActivityController<ClinicReportActivity> page = Robolectric.buildActivity(ClinicReportActivity.class).setup();
        final ClinicReportActivity activity = page.get();
        ((EditText) activity.findViewById(R.id.clinicName)).setText(" Test Person ");
        ((EditText) activity.findViewById(R.id.clinicNhsNumber)).setText(VALID_NHS_NUMBER);
        ((EditText) activity.findViewById(R.id.clinicLunch)).setText("9,5");
        page.pause();

        final ClinicDetails saved = ClinicDetails.load(context, 0);
        assertThat(saved.name).isEqualTo("Test Person");
        assertThat(saved.nhsNumber).isEqualTo(VALID_NHS_NUMBER);
        assertThat(saved.agreedRatios[1]).isEqualTo(9.5);
        assertThat(saved.agreedRatios[0]).isEqualTo(0.0);
        assertThat(SdcardImportExport.PREFERENCES_FILE).doesNotContain(ClinicDetails.FILE);
        for (final Object value : androidx.preference.PreferenceManager.getDefaultSharedPreferences(context).getAll().values()) {
            assertThat(String.valueOf(value)).doesNotContain(VALID_NHS_NUMBER);
        }
    }

    @Test
    public void agreedRatios_startBlank_andABadOneIsMarked() {
        final ClinicReportActivity activity = Robolectric.buildActivity(ClinicReportActivity.class).setup().get();
        final EditText lunch = activity.findViewById(R.id.clinicLunch);
        assertThat(lunch.getText().toString()).isEmpty();
        lunch.setText("0");
        activity.findViewById(R.id.clinicCreate).performClick();
        assertThat(lunch.getError()).isNotNull();
        assertThat(((TextView) activity.findViewById(R.id.clinicCreate)).isEnabled()).isTrue();
    }

    @Test
    public void nhsNumberWithAMistake_isMarked() {
        final ClinicReportActivity activity = Robolectric.buildActivity(ClinicReportActivity.class).setup().get();
        final EditText box = activity.findViewById(R.id.clinicNhsNumber);
        box.setText("943 476 5918");
        assertThat(box.getError()).isNotNull();
        box.setText("943 476 5919");
        assertThat(box.getError()).isNull();
    }

    @Test
    public void withoutReadings_thereIsNoReport() throws Exception {
        assertThat(ClinicReportActivity.make(context, new ClinicDetails(), now)).isNull();
        assertThat(ClinicReportActivity.last(context)).isNull();
    }

    @Test
    public void turningThePhone_doesNotRestartThePage() {
        final ActivityController<ClinicReportActivity> page = Robolectric.buildActivity(ClinicReportActivity.class).setup();
        final ClinicReportActivity before = page.get();
        final Configuration turned = new Configuration(before.getResources().getConfiguration());
        turned.orientation = Configuration.ORIENTATION_LANDSCAPE;
        turned.screenWidthDp = before.getResources().getConfiguration().screenHeightDp;
        turned.screenHeightDp = before.getResources().getConfiguration().screenWidthDp;
        page.configurationChange(turned);
        assertThat(page.get()).isSameInstanceAs(before);
    }

    @Test
    public void earlierReport_isKeptUntilTheNewOneIsInPlace() throws Exception {
        final File folder = new File(context.getFilesDir(), "clinic_report");
        final File earlier = new File(folder, "Clinic report 2026-01-01.pdf");
        final File draft = new File(folder, "draft");
        final File report = new File(folder, "Clinic report 2026-01-02.pdf");
        assertThat(folder.mkdirs() && earlier.createNewFile() && draft.createNewFile()).isTrue();

        // a folder with something in it can't be replaced by the new report
        final File inside = new File(report, "x");
        assertThat(inside.mkdirs()).isTrue();
        assertThrows(IOException.class, () -> ClinicReportActivity.putInPlace(context, draft, report));
        assertThat(earlier.isFile()).isTrue();

        assertThat(inside.delete() && report.delete()).isTrue();
        ClinicReportActivity.putInPlace(context, draft, report);
        assertThat(folder.listFiles()).asList().containsExactly(report);
    }

    @Test
    public void loader_splitsInsulins_andUsesTheSavedMealType() {
        final long time = now - 60 * 60_000L;
        final Treatments carbs = Treatments.create(40, 0, time);
        final MealSummary meal = new MealSummary("Late breakfast", 40);
        meal.savedAt = time;
        meal.treatmentUuid = carbs.uuid;
        meal.mealTime = "breakfast";
        new MealRepository(context).saveMeal(meal);
        Treatments.create(0, 20, Arrays.asList(
                new InsulinInjection(InsulinManager.getProfile(MealHistoryFixture.RAPID), 6),
                new InsulinInjection(InsulinManager.getProfile(MealHistoryFixture.LONG_ACTING), 14)), time + 1000, "mixed");
        final BgReading reading = new BgReading();
        reading.timestamp = time;
        reading.calculated_value = 126;
        reading.save();

        final ClinicReport.Data data = ClinicReportLoader.load(context, new ClinicDetails(), now);
        assertThat(data.readings).hasSize(1);
        assertThat(data.carbs).hasSize(1);
        assertThat(data.carbs.get(0).meal).isEqualTo(0);
        assertThat(data.rapid.get(0).units).isEqualTo(6.0);
        assertThat(data.rapid.get(0).name).isEqualTo(MealHistoryFixture.RAPID);
        assertThat(data.basal.get(0).units).isEqualTo(14.0);
        assertThat(data.basal.get(0).name).isEqualTo(MealHistoryFixture.LONG_ACTING);
    }
}

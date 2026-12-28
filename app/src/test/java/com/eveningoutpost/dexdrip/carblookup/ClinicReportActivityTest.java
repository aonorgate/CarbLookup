package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;

import android.content.Context;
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
        ((EditText) activity.findViewById(R.id.clinicBirth)).setText("09/04/1975");
        ((EditText) activity.findViewById(R.id.clinicLunch)).setText("9,5");
        page.pause();

        final ClinicDetails saved = ClinicDetails.load(context, 0);
        assertThat(saved.name).isEqualTo("Test Person");
        assertThat(saved.nhsNumber).isEqualTo(VALID_NHS_NUMBER);
        assertThat(saved.birth).isEqualTo("09/04/1975");
        assertThat(saved.agreedRatios[1]).isEqualTo(9.5);
        assertThat(saved.agreedRatios[0]).isEqualTo(0.0);
        assertThat(SdcardImportExport.PREFERENCES_FILE).doesNotContain(ClinicDetails.FILE);
        for (final Object value : androidx.preference.PreferenceManager.getDefaultSharedPreferences(context).getAll().values()) {
            assertThat(String.valueOf(value)).doesNotContain(VALID_NHS_NUMBER);
            assertThat(String.valueOf(value)).doesNotContain("09/04/1975");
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
    public void datesOfBirth_areChecked() {
        assertThat(ClinicDetails.showBirth("09/04/1975")).isEqualTo("9 April 1975");
        assertThat(ClinicDetails.showBirth(" 9-4-1975 ")).isEqualTo("9 April 1975");
        for (final String wrong : new String[]{"", "31/02/1975", "04/13/1975", "09/04/75", "09/04/2999", "09/04/1875", "April"}) {
            assertThat(ClinicDetails.birthDay(wrong)).isNull();
        }
    }

    @Test
    public void wrongDateOfBirth_isMarked_andStopsTheReport() {
        final ClinicReportActivity activity = Robolectric.buildActivity(ClinicReportActivity.class).setup().get();
        final EditText box = activity.findViewById(R.id.clinicBirth);
        box.setText("31/02/1975");
        activity.findViewById(R.id.clinicCreate).performClick();
        assertThat(box.getError()).isNotNull();
        assertThat(activity.findViewById(R.id.clinicCreate).isEnabled()).isTrue();
    }

    @Test
    public void withoutReadings_thereIsNoReport() throws Exception {
        assertThat(ClinicReportActivity.make(context, new ClinicDetails(), now)).isNull();
        assertThat(ClinicReportActivity.last(context)).isNull();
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

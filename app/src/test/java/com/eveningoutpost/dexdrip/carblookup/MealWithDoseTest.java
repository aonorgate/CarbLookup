package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;
import static org.mockito.Mockito.mock;

import android.content.Intent;

import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.PhoneKeypadInputActivity;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** An insulin dose entered with a meal is a treatment of its own. */
public class MealWithDoseTest extends RobolectricTestWithConfig {

    @Before
    public void setUpDose() {
        Treatments.delete_all();
        InsulinManager.getDefaultInstance();
        Pref.setBoolean("multiple_insulin_types", true);
    }

    private static List<Treatments> allTreatments() {
        return new Select().from(Treatments.class).execute();
    }

    @Test
    public void doseEnteredWithMeal_isItsOwnTreatmentAndSurvivesMealDelete() {
        final long now = JoH.tsl();
        final String insulin = InsulinManager.getProfile(0).getName();
        final MealDose entered = MealDose.fromResult(new Intent()
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_INSULINS, new String[]{insulin})
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_UNITS, new double[]{6}));
        final MealLogService service = new MealLogService(mock(MealRepository.class));
        final MealSummary meal = service.logMeal("Dinner", 45, new ArrayList<>(), null, "dinner", now);
        assertThat(allTreatments()).hasSize(1); // nothing logged for the dose yet

        assertThat(service.logDose(entered, now)).isEqualTo(Treatments.last().uuid);
        assertThat(allTreatments()).hasSize(2);
        Treatments.delete_by_uuid(meal.treatmentUuid, true);

        final Treatments dose = allTreatments().get(0);
        assertThat(allTreatments()).hasSize(1);
        assertThat(dose.insulin).isEqualTo(6.0);
        assertThat(dose.carbs).isEqualTo(0.0);
        assertThat(dose.timestamp).isEqualTo(now + 1000);
        assertThat(dose.getInsulinInjections()).hasSize(1);
        assertThat(dose.getInsulinInjections().get(0).getInsulin()).isEqualTo(insulin);
    }
}

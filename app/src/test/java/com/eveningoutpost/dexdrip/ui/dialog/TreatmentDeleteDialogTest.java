package com.eveningoutpost.dexdrip.ui.dialog;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Looper;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.shadows.ShadowAlertDialog;

/**
 * Tapping a treatment on the chart: Options, then Delete with a confirm step.
 */
public class TreatmentDeleteDialogTest extends RobolectricTestWithConfig {

    private static Treatments carbs(String uuid) {
        return Treatments.create(32.4, 0, JoH.tsl() - 60_000, uuid);
    }

    @Test
    public void describe_namesWhatWasEntered() {
        assertThat(TreatmentDeleteDialog.describe(carbs("del-test-describe"))).isEqualTo("32.4g carbs");
        Treatments.delete_by_uuid("del-test-describe");
    }

    @Test
    public void delete_removesOnlyThatTreatment() {
        carbs("del-test-keep");
        carbs("del-test-gone");

        assertThat(TreatmentDeleteDialog.delete("del-test-gone")).isTrue();
        assertThat(Treatments.byuuid("del-test-gone")).isNull();
        assertThat(Treatments.byuuid("del-test-keep")).isNotNull();
        assertThat(TreatmentDeleteDialog.delete("no-such-uuid")).isFalse();
        Treatments.delete_by_uuid("del-test-keep");
    }

    @Test
    public void confirm_deletesOnlyAfterYes() {
        carbs("del-test-confirm");
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();

        TreatmentDeleteDialog.confirmDelete(activity, "del-test-confirm");
        AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertThat(Treatments.byuuid("del-test-confirm")).isNotNull(); // nothing yet

        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertThat(Treatments.byuuid("del-test-confirm")).isNotNull(); // cancelled

        TreatmentDeleteDialog.confirmDelete(activity, "del-test-confirm");
        dialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertThat(Treatments.byuuid("del-test-confirm")).isNull();
    }
}

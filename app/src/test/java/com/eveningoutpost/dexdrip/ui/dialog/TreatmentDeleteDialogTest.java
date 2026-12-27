package com.eveningoutpost.dexdrip.ui.dialog;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Looper;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;

import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.shadows.ShadowAlertDialog;

import java.util.List;

/**
 * Tapping a treatment on the chart: Options, then Delete with a confirm step.
 */
public class TreatmentDeleteDialogTest extends RobolectricTestWithConfig {

    private static Treatments carbs(String uuid) {
        return Treatments.create(32.4, 0, JoH.tsl() - 60_000, uuid);
    }

    @Before
    public void startEmpty() {
        Treatments.delete_all(); // other test classes leave entries at about "now"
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
    public void overlappingEntries_areAllOffered() {
        final long when = JoH.tsl() - 60_000;
        Treatments.create(45, 0, when, "del-test-meal");
        Treatments.create(0, 6, when + 1000, "del-test-dose");
        Treatments.create(20, 0, when - 3_600_000, "del-test-earlier");
        final Activity activity = Robolectric.buildActivity(Activity.class).setup().get();

        final List<Treatments> together = TreatmentDeleteDialog.overlapping(Treatments.byuuid("del-test-meal"));
        assertThat(together).hasSize(2);
        assertThat(together.get(0).uuid).isEqualTo("del-test-meal");
        assertThat(together.get(1).uuid).isEqualTo("del-test-dose");
        assertThat(TreatmentDeleteDialog.overlapping(Treatments.byuuid("del-test-earlier"))).hasSize(1);

        TreatmentDeleteDialog.show(activity, "del-test-meal");
        final AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertThat(dialog.getListView().getAdapter().getCount()).isEqualTo(2);
        for (String uuid : new String[]{"del-test-meal", "del-test-dose", "del-test-earlier"}) {
            Treatments.delete_by_uuid(uuid);
        }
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

    @Test
    public void changedNote_replacesTheOldOne_andKeepsTheAmounts() {
        final long when = JoH.tsl() - 60_000;
        Treatments.create(45, 0, when, "del-test-note");
        Treatments.create_note("Tost", when, -1, "del-test-note");

        assertThat(Treatments.change_note("del-test-note", "Toast")).isTrue();
        assertThat(Treatments.change_note("del-test-note", "Toast ")).isFalse(); // no change to send

        assertThat(Treatments.byuuid("del-test-note").notes).isEqualTo("Toast");
        assertThat(Treatments.byuuid("del-test-note").carbs).isEqualTo(45.0);
        assertThat(Treatments.change_note("del-test-note", "")).isTrue();
    }

    @Test
    public void onlyNote_cannotBeEmptied() {
        final String uuid = Treatments.create_note("Walk", JoH.tsl() - 60_000).uuid;

        assertThat(Treatments.change_note(uuid, " ")).isFalse();
        assertThat(Treatments.byuuid(uuid).notes).isEqualTo("Walk");
        assertThat(TreatmentDeleteDialog.overlapping(Treatments.byuuid(uuid))).hasSize(1);
    }
}

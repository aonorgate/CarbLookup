package com.eveningoutpost.dexdrip.ui.dialog;

import android.app.Activity;
import android.app.AlertDialog;

import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;

/**
 * Tap a dose or carb entry on the chart, then Options: delete it (with a confirm step) or add a note.
 * Deleting also queues the delete for Nightscout and other followers, as xDrip's own undo does.
 */
public class TreatmentDeleteDialog {

    public static void show(final Activity activity, final String uuid) {
        final Treatments t = Treatments.byuuid(uuid);
        if (t == null) return;
        new AlertDialog.Builder(activity)
                .setTitle(describe(t))
                .setMessage(JoH.dateTimeText(t.timestamp))
                .setPositiveButton(R.string.add_note, (dialog, which) -> {
                    dialog.dismiss();
                    Home.startHomeWithExtra(activity, Home.CREATE_TREATMENT_NOTE, "" + t.timestamp, "-1");
                })
                .setNegativeButton(R.string.delete, (dialog, which) -> {
                    dialog.dismiss();
                    confirmDelete(activity, uuid);
                })
                .setNeutralButton(R.string.cancel, (dialog, which) -> dialog.dismiss())
                .show();
    }

    static void confirmDelete(final Activity activity, final String uuid) {
        final Treatments t = Treatments.byuuid(uuid);
        if (t == null) return;
        new AlertDialog.Builder(activity)
                .setTitle(R.string.confirm_delete)
                .setMessage(activity.getString(R.string.treatment_delete_question, describe(t), JoH.dateTimeText(t.timestamp)))
                .setPositiveButton(R.string.yes_delete, (dialog, which) -> {
                    dialog.dismiss();
                    delete(uuid);
                    JoH.static_toast_short(activity.getString(R.string.deleted));
                })
                .setNegativeButton(R.string.cancel, (dialog, which) -> dialog.dismiss())
                .show();
    }

    /** Removes the treatment here and queues the delete for Nightscout and followers. */
    static boolean delete(final String uuid) {
        if (Treatments.byuuid(uuid) == null) return false;
        Treatments.delete_by_uuid(uuid, true);
        Home.staticRefreshBGChartsOnIdle();
        return true;
    }

    /** "6u Novorapid", "32.4g carbs", or both. */
    static String describe(final Treatments t) {
        final StringBuilder text = new StringBuilder();
        if (t.insulin > 0) {
            text.append(t.hasInsulinInjections() ? t.getInsulinInjectionsShortString().trim()
                    : (JoH.qs(t.insulin, 2) + "u").replace(".0u", "u"));
        }
        if (t.carbs > 0) {
            if (text.length() > 0) text.append(", ");
            text.append((JoH.qs(t.carbs, 1) + "g").replace(".0g", "g")).append(" carbs");
        }
        if (text.length() == 0) text.append(t.getBestShortText());
        return text.toString();
    }
}

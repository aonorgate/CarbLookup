package com.eveningoutpost.dexdrip.ui.dialog;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;

import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;

import java.util.ArrayList;
import java.util.List;

/**
 * Tap a dose or carb entry on the chart, then Options: delete it (with a confirm step), or add or edit a note.
 * Deleting also queues the delete for Nightscout and other followers, as xDrip's own undo does.
 */
public class TreatmentDeleteDialog {

    private static final long OVERLAP_MS = 150_000; // too close to tap apart on the chart

    public static void show(final Activity activity, final String uuid) {
        final Treatments tapped = Treatments.byuuid(uuid);
        if (tapped == null) return;
        final List<Treatments> together = overlapping(tapped);
        if (together.size() < 2) {
            showOptions(activity, tapped);
            return;
        }
        // e.g. a meal and its insulin: they can share one spot on the chart, so ask which is meant
        final String[] names = new String[together.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = JoH.hourMinuteString(together.get(i).timestamp) + "  " + describe(together.get(i));
        }
        new AlertDialog.Builder(activity)
                .setTitle(R.string.treatment_options_which)
                .setItems(names, (dialog, which) -> {
                    dialog.dismiss();
                    showOptions(activity, together.get(which));
                })
                .setNegativeButton(R.string.cancel, (dialog, which) -> dialog.dismiss())
                .show();
    }

    /** The doses and carb entries close enough in time to be drawn on top of each other. */
    static List<Treatments> overlapping(final Treatments tapped) {
        final List<Treatments> found = new ArrayList<>();
        for (final Treatments t : Treatments.latestForGraph(50,
                tapped.timestamp - OVERLAP_MS, tapped.timestamp + OVERLAP_MS)) {
            if (t.insulin > 0 || t.carbs > 0 || hasNote(t)) found.add(t);
        }
        return found;
    }

    private static void showOptions(final Activity activity, final Treatments t) {
        final String uuid = t.uuid;
        new AlertDialog.Builder(activity)
                .setTitle(describe(t))
                .setMessage(JoH.dateTimeText(t.timestamp) + (hasNote(t) && (t.insulin > 0 || t.carbs > 0) ? "\n\n" + t.notes : ""))
                .setPositiveButton(hasNote(t) ? R.string.edit_note : R.string.add_note, (dialog, which) -> {
                    dialog.dismiss();
                    if (hasNote(t)) {
                        editNote(activity, uuid);
                        return;
                    }
                    Home.startHomeWithExtra(activity, Home.CREATE_TREATMENT_NOTE, "" + t.timestamp, "-1");
                })
                .setNegativeButton(R.string.delete, (dialog, which) -> {
                    dialog.dismiss();
                    confirmDelete(activity, uuid);
                })
                .setNeutralButton(R.string.cancel, (dialog, which) -> dialog.dismiss())
                .show();
    }

    private static boolean hasNote(final Treatments t) {
        return t.notes != null && !t.notes.trim().isEmpty();
    }

    static void editNote(final Activity activity, final String uuid) {
        final Treatments t = Treatments.byuuid(uuid);
        if (t == null) return;
        final EditText text = new EditText(activity);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        text.setMaxLines(6);
        text.setText(t.notes);
        text.setSelection(text.length());
        final FrameLayout frame = new FrameLayout(activity);
        final int margin = (int) (20 * activity.getResources().getDisplayMetrics().density);
        frame.setPadding(margin, margin / 2, margin, 0);
        frame.addView(text);
        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.edit_note)
                .setView(frame)
                .setPositiveButton(R.string.save, (d, which) -> {
                    final String wanted = text.getText().toString().trim();
                    if (wanted.isEmpty() && t.insulin == 0 && t.carbs == 0) {
                        JoH.static_toast_long(activity.getString(R.string.note_edit_empty));
                    } else if (Treatments.change_note(uuid, wanted)) {
                        Home.staticRefreshBGChartsOnIdle();
                    }
                })
                .setNegativeButton(R.string.cancel, (d, which) -> d.dismiss())
                .create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.show();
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

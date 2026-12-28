package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.content.Intent;

import com.eveningoutpost.dexdrip.PhoneKeypadInputActivity;
import com.eveningoutpost.dexdrip.insulin.Insulin;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.insulin.MultipleInsulins;
import com.eveningoutpost.dexdrip.insulin.reminder.ReminderDoseLogger;
import com.eveningoutpost.dexdrip.models.InsulinInjection;
import com.eveningoutpost.dexdrip.models.Treatments;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * An insulin dose entered on the meal page. It only lives in memory until the meal is logged:
 * nothing is saved, uploaded or counted as insulin on board before then.
 */
class MealDose {

    private final String[] insulins;
    private final double[] units;

    private MealDose(final String[] insulins, final double[] units) {
        this.insulins = insulins;
        this.units = units;
    }

    /** The standard insulin popup, set to hand the dose back instead of logging it. */
    static Intent popupIntent(final Context context, final MealDose current) {
        final Intent intent = new Intent(context, PhoneKeypadInputActivity.class);
        intent.putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_ONLY, true);
        if (current != null) current.putExtras(intent);
        return intent;
    }

    void putExtras(final Intent intent) {
        intent.putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_INSULINS, insulins);
        intent.putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_UNITS, units);
    }

    /** Null unless the result holds at least one dose above zero. */
    static MealDose fromResult(final Intent data) {
        if (data == null) return null;
        return fromArrays(data.getStringArrayExtra(PhoneKeypadInputActivity.EXTRA_DOSE_INSULINS),
                data.getDoubleArrayExtra(PhoneKeypadInputActivity.EXTRA_DOSE_UNITS));
    }

    /** Null unless there is at least one dose above zero. */
    static MealDose fromArrays(final String[] insulins, final double[] units) {
        if (insulins == null || units == null || insulins.length != units.length || units.length == 0) return null;
        for (final double u : units) {
            if (!(u > 0)) return null;
        }
        return new MealDose(insulins, units);
    }

    /** The dose in a treatment, or null when it has none that could be logged again. */
    static MealDose fromTreatment(final Treatments treatment) {
        List<InsulinInjection> injections = treatment.getInsulinInjections();
        if (injections == null || injections.isEmpty()) {
            injections = Collections.singletonList(new InsulinInjection(InsulinManager.getBolusProfile(), treatment.insulin));
        }
        final String[] insulins = new String[injections.size()];
        final double[] units = new double[injections.size()];
        for (int i = 0; i < units.length; i++) {
            insulins[i] = injections.get(i).getInsulin();
            units[i] = injections.get(i).getUnits();
            if (insulins[i] == null || InsulinManager.getProfile(insulins[i]) == null) return null;
        }
        return fromArrays(insulins, units);
    }

    String[] insulinNames() {
        return insulins.clone();
    }

    double[] unitsPerInsulin() {
        return units.clone();
    }

    double totalUnits() {
        double total = 0;
        for (final double u : units) total += u;
        return total;
    }

    /** One injection per insulin, or null when xDrip isn't tracking separate insulin types. */
    List<InsulinInjection> injections() {
        if (!MultipleInsulins.isEnabled()) return null;
        final List<InsulinInjection> injections = new ArrayList<>();
        for (int i = 0; i < units.length; i++) {
            final Insulin profile = InsulinManager.getProfile(insulins[i]);
            injections.add(new InsulinInjection(profile, units[i]));
        }
        return injections;
    }

    /** e.g. "6 U Novorapid", or "6 U Novorapid + 14 U Semglee". */
    String describe() {
        return describe(true);
    }

    /** e.g. "6 U", or "6 U + 14 U". */
    String describeUnits() {
        return describe(false);
    }

    private String describe(final boolean named) {
        if (!MultipleInsulins.isEnabled()) return amount(totalUnits());
        final StringBuilder text = new StringBuilder();
        for (int i = 0; i < units.length; i++) {
            if (text.length() > 0) text.append(" + ");
            text.append(named ? ReminderDoseLogger.describe(units[i], insulins[i]) : amount(units[i]));
        }
        return text.toString();
    }

    private static String amount(final double units) {
        return ReminderDoseLogger.formatUnits(units) + " U";
    }
}

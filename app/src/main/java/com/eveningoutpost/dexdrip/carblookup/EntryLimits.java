package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

/** Amounts big enough to be a typing mistake, such as 45 units for 4.5. */
public final class EntryLimits {

    static final String PREF_LARGE_DOSE = "carblookup_large_dose_units";
    private static final double DEFAULT_LARGE_DOSE = 20;

    /** Above this the user is asked first. */
    public static final int LARGE_CARBS = MealLogService.LARGE_MEAL_CARBS_G;
    /** Above this nothing is logged. */
    public static final int MAX_CARBS = MealLogService.MAX_MEAL_CARBS_G;

    private EntryLimits() {
    }

    /** Rapid units above this are asked about. Anything unusable in the setting leaves the usual check on. */
    public static double largeDose() {
        final double units = JoH.tolerantParseDouble(Pref.getString(PREF_LARGE_DOSE, ""), 0);
        return units > 0 ? units : DEFAULT_LARGE_DOSE;
    }
}

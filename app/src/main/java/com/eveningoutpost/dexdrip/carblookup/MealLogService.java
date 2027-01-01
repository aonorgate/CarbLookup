package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.link.LoggedEntry;
import com.eveningoutpost.dexdrip.carblookup.link.XdripData;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;

import java.util.List;

class MealLogService {
    // keeps the meal and its dose apart for anything that tells treatments apart by time
    static final long DOSE_OFFSET_MS = 1000;

    private final MealRepository mealRepository;
    private final MealItemFactory mealItemFactory;

    MealLogService(MealRepository mealRepository) {
        this(mealRepository, new MealItemFactory());
    }

    MealLogService(MealRepository mealRepository, MealItemFactory mealItemFactory) {
        this.mealRepository = mealRepository;
        this.mealItemFactory = mealItemFactory;
    }

    /** Above this the user is asked to check the portions before logging. */
    static final int LARGE_MEAL_CARBS_G = 150;
    /** Nothing above this is logged: it is far more likely a typing mistake than a meal. */
    static final int MAX_MEAL_CARBS_G = 400;

    static boolean isTooLarge(double totalCarbs) {
        return totalCarbs > MAX_MEAL_CARBS_G;
    }

    static boolean isLarge(double totalCarbs) {
        return totalCarbs > LARGE_MEAL_CARBS_G;
    }

    MealSummary logMeal(String mealName, double totalCarbs, List<MealItem> items, String notes,
            String mealTime, long timestamp) {
        return logMeal(mealName, null, totalCarbs, false, items, notes, mealTime, timestamp);
    }

    /** @param title typed by the user, or null to leave the title to {@link MealTitle} */
    MealSummary logMeal(String mealName, String title, double totalCarbs, boolean estimated, List<MealItem> items,
            String notes, String mealTime, long timestamp) {
        boolean titled = title != null && !title.trim().isEmpty();
        MealSummary meal = buildMeal(titled ? title.trim() : mealName, totalCarbs, timestamp, items, notes, mealTime);
        meal.estimated = estimated;
        // the nightly report expects the meal type and time first
        return saveLoggedMeal(totalCarbs, timestamp, meal, titled ? mealName + " " + title.trim() : mealName);
    }

    /**
     * Log the insulin entered with a meal. It is a treatment of its own, so deleting the meal
     * never removes the dose, and a mistyped dose can be deleted without losing the carbs.
     *
     * @return the treatment's uuid, or null when it could not be logged
     */
    String logDose(MealDose dose, long mealTimestamp) {
        LoggedEntry logged = dose.log(mealTimestamp + DOSE_OFFSET_MS);
        refreshCharts();
        if (logged != null && logged.rapidUnits() > 0) {
            MissedDoseCheck.doseLogged();
        }
        return logged != null ? logged.uuid : null;
    }

    /** What was logged, e.g. "40 g carbs + 5 U Novorapid". */
    static String describe(Context context, double carbs, MealDose dose) {
        return describe(context, carbs, false, dose);
    }

    static String describe(Context context, double carbs, boolean estimated, MealDose dose) {
        String text = context.getString(R.string.carblookup_quick_log_carbs_format,
                Estimated.mark(estimated) + FavoriteQuickLog.number(carbs));
        return dose == null ? text : context.getString(R.string.carblookup_and_dose_format, text, dose.describe());
    }

    /** The same, short enough for a button, e.g. "~40 g + 5 U". */
    static String amounts(Context context, double carbs, boolean estimated, MealDose dose) {
        String text = context.getString(R.string.carblookup_grams_spaced_format,
                Estimated.mark(estimated) + FavoriteQuickLog.number(carbs));
        return dose == null ? text : context.getString(R.string.carblookup_and_dose_format, text, dose.describeUnits());
    }

    /** Returns null, saving nothing, when the carbs could not be logged as a treatment. */
    private MealSummary saveLoggedMeal(double totalCarbs, long timestamp, MealSummary meal, String nameInNote) {
        if (isTooLarge(totalCarbs) || Double.isNaN(totalCarbs)) {
            return null;
        }
        String uuid = logCarbs(totalCarbs, timestamp,
                MealNote.build(nameInNote, meal.items, meal.estimated, meal.notes));
        if (uuid == null && totalCarbs > 0) {
            return null;
        }
        meal.treatmentUuid = uuid;
        mealRepository.saveMeal(meal);
        MissedDoseCheck.mealLogged(meal, System.currentTimeMillis());
        refreshCharts();
        return meal;
    }

    MealSummary buildMeal(String mealName, double totalCarbs, long timestamp, List<MealItem> items,
            String notes, String mealTime) {
        MealSummary meal = new MealSummary(mealName, totalCarbs);
        meal.savedAt = timestamp;
        meal.notes = notes;
        meal.mealTime = mealTime == null || mealTime.trim().isEmpty() ? MealType.ANY : mealTime;
        meal.items.addAll(mealItemFactory.copyMealItems(items));
        meal.itemCount = meal.items.size();
        return meal;
    }

    /** Returns the entry's uuid, or null when nothing was logged. */
    protected String logCarbs(double carbs, long timestamp, String note) {
        LoggedEntry logged = XdripData.logCarbs(carbs, timestamp, note);
        return logged != null ? logged.uuid : null;
    }

    protected void refreshCharts() {
        XdripData.refreshCharts();
    }
}
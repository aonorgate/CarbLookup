package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;

import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.models.Treatments;

import java.util.List;
import java.util.UUID;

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

    MealSummary logMeal(String mealName, double totalCarbs, List<MealItem> items) {
        long timestamp = System.currentTimeMillis();
        MealSummary meal = buildMeal(mealName, totalCarbs, timestamp, items, null, null);
        return saveLoggedMeal(totalCarbs, timestamp, meal);
    }

    MealSummary logMeal(String mealName, double totalCarbs, List<MealItem> items, String notes) {
        long timestamp = System.currentTimeMillis();
        MealSummary meal = buildMeal(mealName, totalCarbs, timestamp, items, notes, null);
        return saveLoggedMeal(totalCarbs, timestamp, meal);
    }

    MealSummary logMeal(String mealName, double totalCarbs, List<MealItem> items, String notes, String mealTime) {
        long timestamp = System.currentTimeMillis();
        MealSummary meal = buildMeal(mealName, totalCarbs, timestamp, items, notes, mealTime);
        return saveLoggedMeal(totalCarbs, timestamp, meal);
    }

    MealSummary logMeal(String mealName, double totalCarbs, List<MealItem> items, String notes,
            String mealTime, long timestamp) {
        return logMeal(mealName, null, totalCarbs, items, notes, mealTime, timestamp);
    }

    /** @param title typed by the user, or null to leave the title to {@link MealTitle} */
    MealSummary logMeal(String mealName, String title, double totalCarbs, List<MealItem> items, String notes,
            String mealTime, long timestamp) {
        boolean titled = title != null && !title.trim().isEmpty();
        MealSummary meal = buildMeal(titled ? title.trim() : mealName, totalCarbs, timestamp, items, notes, mealTime);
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
        Treatments treatment = createDose(dose, mealTimestamp + DOSE_OFFSET_MS);
        refreshCharts();
        if (treatment != null && RapidDoses.rapidUnits(treatment) > 0) {
            MissedDoseCheck.doseLogged();
        }
        return treatment != null ? treatment.uuid : null;
    }

    /** What was logged, e.g. "40 g carbs + 5 U Novorapid". */
    static String describe(Context context, double carbs, MealDose dose) {
        String text = context.getString(R.string.carblookup_quick_log_carbs_format, FavoriteQuickLog.number(carbs));
        return dose == null ? text : context.getString(R.string.carblookup_and_dose_format, text, dose.describe());
    }

    protected Treatments createDose(MealDose dose, long timestamp) {
        return Treatments.create(0, dose.totalUnits(), dose.injections(), timestamp, UUID.randomUUID().toString());
    }

    private MealSummary saveLoggedMeal(double totalCarbs, long timestamp, MealSummary meal) {
        return saveLoggedMeal(totalCarbs, timestamp, meal, meal.name);
    }

    /** Returns null, saving nothing, when the carbs could not be logged as a treatment. */
    private MealSummary saveLoggedMeal(double totalCarbs, long timestamp, MealSummary meal, String nameInNote) {
        if (isTooLarge(totalCarbs) || Double.isNaN(totalCarbs)) {
            return null;
        }
        Treatments treatment = createTreatment(totalCarbs, timestamp,
                MealNote.build(nameInNote, meal.items, meal.notes));
        if (treatment == null && totalCarbs > 0) {
            return null;
        }
        meal.treatmentUuid = treatment != null ? treatment.uuid : null;
        mealRepository.saveMeal(meal);
        MissedDoseCheck.mealLogged(meal, System.currentTimeMillis());
        refreshCharts();
        return meal;
    }

    MealSummary buildMeal(String mealName, double totalCarbs, long timestamp, List<MealItem> items) {
        return buildMeal(mealName, totalCarbs, timestamp, items, null, null);
    }

    MealSummary buildMeal(String mealName, double totalCarbs, long timestamp, List<MealItem> items, String notes) {
        return buildMeal(mealName, totalCarbs, timestamp, items, notes, null);
    }

    MealSummary buildMeal(String mealName, double totalCarbs, long timestamp, List<MealItem> items,
            String notes, String mealTime) {
        MealSummary meal = new MealSummary(mealName, totalCarbs);
        meal.savedAt = timestamp;
        meal.notes = notes;
        meal.mealTime = mealTime == null || mealTime.trim().isEmpty() ? "any" : mealTime;
        meal.items.addAll(mealItemFactory.copyMealItems(items));
        meal.itemCount = meal.items.size();
        return meal;
    }

    // carbs plus a short meal description, so Nightscout keeps what was eaten
    protected Treatments createTreatment(double carbs, long timestamp, String note) {
        return Treatments.createWithNote(carbs, timestamp, UUID.randomUUID().toString(), note);
    }

    protected void refreshCharts() {
        Home.staticRefreshBGCharts();
    }
}
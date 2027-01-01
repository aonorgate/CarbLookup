package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.link.LoggedEntry;
import com.eveningoutpost.dexdrip.carblookup.link.XdripData;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;

import java.util.ArrayList;
import java.util.List;

/**
 * A logged meal being corrected, with the dose logged with it. Both stay logged until the corrected
 * meal is, and are then taken out. They are not changed in place, because xDrip can add and delete
 * treatments in Nightscout, but sending one again would leave two there.
 */
final class MealEdit {

    private static final long AROUND_MS = 30 * Constants.MINUTE_IN_MS;

    final MealSummary meal;
    /** Null when no dose was logged with the meal. */
    final MealDose dose;
    /** Rapid insulin logged around the meal, but not with it. Always 0 when there is a dose. */
    final double otherUnits;

    private final MealRepository repository;
    private final String doseUuid;

    private MealEdit(final MealRepository repository, final MealSummary meal) {
        this.repository = repository;
        this.meal = meal;
        final LoggedEntry logged = doseLoggedWith(meal);
        dose = logged != null ? MealDose.fromEntry(logged) : null;
        doseUuid = dose != null ? logged.uuid : null;
        otherUnits = dose != null ? 0
                : RapidDoses.total(RapidDoses.between(meal.savedAt - AROUND_MS, meal.savedAt + AROUND_MS));
    }

    /** Null when the meal has gone. */
    static MealEdit of(final MealRepository repository, final long mealId) {
        final MealSummary meal = repository.getMealById(mealId);
        return meal != null ? new MealEdit(repository, meal) : null;
    }

    /** False once the meal has been undone, deleted, or replaced from another page. */
    boolean isStillLogged() {
        return repository.getMealById(meal.id) != null;
    }

    /** @param withDose false to leave the dose, because the corrected one could not be logged */
    void removeOriginal(final boolean withDose) {
        repository.deleteMeal(meal.id);
        UndoLogged.withdraw(meal, doseUuid);
        remove(meal.treatmentUuid);
        if (withDose) remove(doseUuid);
    }

    private static void remove(final String uuid) {
        if (uuid != null && !uuid.isEmpty()) XdripData.deleteForGood(uuid);
    }

    /**
     * A dose logged with a meal is always {@link MealLogService#DOSE_OFFSET_MS} after it. Null when
     * there are two, as either could belong to another meal logged for the same minute.
     */
    private static LoggedEntry doseLoggedWith(final MealSummary meal) {
        final LoggedEntry carbs = XdripData.entry(meal.treatmentUuid);
        if (carbs != null && carbs.insulin > 0) return carbs; // a sync has merged the dose into the meal
        final long expected = meal.savedAt + MealLogService.DOSE_OFFSET_MS;
        final long tolerance = MealLogService.DOSE_OFFSET_MS - 1;
        final List<LoggedEntry> doses = new ArrayList<>();
        for (final LoggedEntry entry : XdripData.entries(expected - tolerance, expected + tolerance)) {
            if (entry.insulin > 0 && entry.carbs == 0) doses.add(entry);
        }
        return doses.size() == 1 ? doses.get(0) : null;
    }
}

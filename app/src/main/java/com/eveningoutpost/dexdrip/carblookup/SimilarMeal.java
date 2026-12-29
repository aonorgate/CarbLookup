package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Unitized;
import com.eveningoutpost.dexdrip.insulin.reminder.ReminderDoseLogger;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * What happened the last time a meal like this one was eaten: its dose, and the glucose after it.
 * It only reports facts. It never works out a ratio or suggests a dose.
 */
final class SimilarMeal {

    private static final long MINUTE = Constants.MINUTE_IN_MS;
    private static final long HOUR = Constants.HOUR_IN_MS;
    static final long HISTORY_MS = 90 * Constants.DAY_IN_MS;
    static final long OUTCOME_MS = 4 * HOUR;
    private static final long DOSE_BEFORE_MS = 30 * MINUTE;
    private static final long DOSE_AFTER_MS = 60 * MINUTE;
    private static final long READING_SLACK_MS = 15 * MINUTE;
    private static final double CARB_TOLERANCE = 0.25;
    private static final double LOW_MGDL = 3.9 * Constants.MMOLL_TO_MGDL;
    private static final int MAX_READINGS = 10_000;

    final MealSummary meal;
    final double units;
    // mg/dL
    double start;
    double peak;
    double end;
    boolean extraDoseLater;
    boolean moreFoodLater;
    boolean wentLow;
    /** Exercise, illness or alcohol that could have changed how it went. */
    List<HealthEvent> events;

    private SimilarMeal(final MealSummary meal, final double units) {
        this.meal = meal;
        this.units = units;
    }

    /**
     * The newest usable meal with the same main food and similar carbs, or failing that the newest
     * of the same meal type with similar carbs. Null when there is none.
     */
    static SimilarMeal find(final MealRepository repository, final List<MealItem> items, final double carbs,
                            final String mealTime, final long now) {
        if (!(carbs > 0)) return null;
        final List<MealSummary> candidates = new ArrayList<>();
        for (final MealSummary meal : repository.getMealsWithItemsSince(now - HISTORY_MS)) { // newest first
            if (now - meal.savedAt > OUTCOME_MS && Math.abs(meal.totalCarbs - carbs) <= carbs * CARB_TOLERANCE) {
                candidates.add(meal);
            }
        }
        final Set<Long> unusable = new HashSet<>();
        final MealItem mainFood = mainFood(items);
        for (final MealSummary meal : candidates) {
            if (!sameFood(mainFood, mainFood(meal.items))) continue;
            final SimilarMeal result = outcome(meal);
            if (result != null) return result;
            unusable.add(meal.id);
        }
        if (mealTime == null || mealTime.equals(MealType.ANY)) return null;
        for (final MealSummary meal : candidates) {
            if (unusable.contains(meal.id) || !mealTime.equals(meal.mealTime)) continue;
            final SimilarMeal result = outcome(meal);
            if (result != null) return result;
        }
        return null;
    }

    /** The item with the most carbs. */
    static MealItem mainFood(final List<MealItem> items) {
        MealItem main = null;
        if (items != null) {
            for (final MealItem item : items) {
                if (main == null || item.carbsForPortion > main.carbsForPortion) main = item;
            }
        }
        return main;
    }

    static boolean sameFood(final MealItem a, final MealItem b) {
        if (a == null || b == null) return false;
        if (hasText(a.barcode) && hasText(b.barcode)) return a.barcode.trim().equals(b.barcode.trim());
        return hasText(a.productName) && hasText(b.productName)
                && a.productName.trim().equalsIgnoreCase(b.productName.trim());
    }

    private static boolean hasText(final String text) {
        return text != null && !text.trim().isEmpty();
    }

    /** Null when the meal's dose or glucose isn't known well enough to be worth showing. */
    private static SimilarMeal outcome(final MealSummary meal) {
        final long ate = meal.savedAt;
        final List<Treatments> treatments = RapidDoses.treatmentsBetween(ate - DOSE_BEFORE_MS, ate + OUTCOME_MS);
        double units = 0;
        boolean extraDose = false;
        for (final RapidDoses.Dose dose : RapidDoses.in(treatments)) {
            if (dose.timestamp > ate + DOSE_AFTER_MS) {
                extraDose = true;
            } else if (dose.fromPenScan) {
                return null; // pen scans often recorded the wrong dose
            } else {
                units += dose.units;
            }
        }
        if (!(units > 0)) return null;

        final SimilarMeal result = new SimilarMeal(meal, units);
        if (!result.readGlucose(BgReading.latestForGraph(MAX_READINGS,
                ate - READING_SLACK_MS, ate + OUTCOME_MS + READING_SLACK_MS))) {
            return null;
        }
        result.extraDoseLater = extraDose;
        result.events = HealthEvent.affecting(ate, ate + OUTCOME_MS);
        for (final Treatments treatment : treatments) {
            if (treatment.carbs > 0 && treatment.timestamp > ate
                    && (treatment.uuid == null || !treatment.uuid.equals(meal.treatmentUuid))) {
                result.moreFoodLater = true;
            }
        }
        return result;
    }

    /** False unless there are readings close to both the start and four hours after it. */
    private boolean readGlucose(final List<BgReading> readings) {
        if (readings == null) return false;
        final BgReading first = nearest(readings, meal.savedAt);
        final BgReading last = nearest(readings, meal.savedAt + OUTCOME_MS);
        if (first == null || last == null) return false;
        start = first.calculated_value;
        end = last.calculated_value;
        peak = Math.max(start, end);
        wentLow = Math.min(start, end) < LOW_MGDL;
        for (final BgReading reading : readings) {
            if (reading.timestamp < meal.savedAt || reading.timestamp > meal.savedAt + OUTCOME_MS) continue;
            peak = Math.max(peak, reading.calculated_value);
            if (reading.calculated_value < LOW_MGDL) wentLow = true;
        }
        return true;
    }

    private static BgReading nearest(final List<BgReading> readings, final long time) {
        BgReading best = null;
        for (final BgReading reading : readings) {
            final long distance = Math.abs(reading.timestamp - time);
            if (distance <= READING_SLACK_MS && (best == null || distance < Math.abs(best.timestamp - time))) {
                best = reading;
            }
        }
        return best;
    }

    /**
     * e.g. "Last similar breakfast (Thu): 30 g, 5 U" and, on the next line,
     * "6.9 → peak 15.1 → 6.2 after 4 h. Extra dose later".
     */
    String describe(final Context context, final long now) {
        // a weekday is only clear within the last week
        final String pattern = now - meal.savedAt < 6 * Constants.DAY_IN_MS ? "EEE" : "d MMM";
        final StringBuilder text = new StringBuilder(context.getString(R.string.carblookup_last_time_format,
                context.getString(MealType.mealName(meal.mealTime)).toLowerCase(Locale.getDefault()),
                new SimpleDateFormat(pattern, Locale.getDefault()).format(new Date(meal.savedAt)),
                FavoriteQuickLog.number(Math.round(meal.totalCarbs)), ReminderDoseLogger.formatUnits(units),
                Unitized.unitized_string_static(start), Unitized.unitized_string_static(peak),
                Unitized.unitized_string_static(end)));
        if (extraDoseLater) text.append(". ").append(context.getString(R.string.carblookup_last_time_extra_dose));
        if (moreFoodLater) text.append(". ").append(context.getString(R.string.carblookup_last_time_more_food));
        if (wentLow) text.append(". ").append(context.getString(R.string.carblookup_last_time_went_low));
        final Set<HealthEvent.Type> named = EnumSet.noneOf(HealthEvent.Type.class);
        for (final HealthEvent event : events) {
            if (named.add(event.type)) {
                text.append(". ").append(context.getString(R.string.health_event_around_then, context.getString(event.type.name)));
            }
        }
        return text.toString();
    }
}

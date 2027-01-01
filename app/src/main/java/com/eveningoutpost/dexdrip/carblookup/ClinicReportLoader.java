package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;

import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.link.LoggedEntry;
import com.eveningoutpost.dexdrip.carblookup.link.XdripData;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;

import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Collects what the phone has recorded for the clinic report. Not for the main thread. */
final class ClinicReportLoader {

    private static final long DAY = 24 * 60 * 60 * 1000L;

    private ClinicReportLoader() {
    }

    static ClinicReport.Data load(final Context context, final ClinicDetails details, final long now) {
        final ClinicReport.Data data = new ClinicReport.Data();
        data.now = now;
        data.mgdlPerMmol = Constants.MMOLL_TO_MGDL;
        data.dosesFrom = details.dosesFrom;
        data.agreedCorrection = details.agreedCorrection;
        data.limits = details.limits();
        final long since = now - (ClinicReport.DAYS + 1) * DAY; // the report itself starts at a midnight

        data.readings = XdripData.countedReadings(since, now);
        data.events = HealthEvent.affecting(since, now);

        final Map<String, MealSummary> meals = new HashMap<>();
        for (final MealSummary meal : new MealRepository(context).getMealsWithItemsSince(since)) {
            if (meal.treatmentUuid != null) meals.put(meal.treatmentUuid, meal);
        }
        for (final LoggedEntry entry : XdripData.entries(since, now)) {
            if (entry.carbs > 0) {
                final MealSummary meal = meals.get(entry.uuid);
                final ClinicReport.Carbs carbs = new ClinicReport.Carbs(entry.timestamp, entry.carbs,
                        meal == null ? -1 : MealType.index(meal.mealTime) - 1, meal == null ? null : mainFood(meal));
                carbs.estimated = meal != null ? meal.estimated : Estimated.in(entry.notes);
                data.carbs.add(carbs);
            }
            addDoses(data, entry);
        }

        data.sensorStarts = XdripData.sensorStarts(since - DAY);
        return data;
    }

    /** Each month's figures up to this moment, oldest first, for at most this many months. */
    static List<MonthlySummary.MonthFigures> months(final GlucoseLimits limits, final YearMonth last, final int most, final long now) {
        final List<MonthlySummary.MonthFigures> months = new ArrayList<>();
        for (int back = most - 1; back >= 0; back--) {
            final long from = start(last.minusMonths(back)), to = Math.min(now, start(last.minusMonths(back - 1)) - 1);
            final XdripData.GlucoseSummary summary = XdripData.summary(from, to,
                    limits.low * Constants.MMOLL_TO_MGDL, limits.high * Constants.MMOLL_TO_MGDL);
            if (summary != null) {
                months.add(new MonthlySummary.MonthFigures(from, summary.average / Constants.MMOLL_TO_MGDL, summary.percentInRange));
            }
        }
        return months;
    }

    static long start(final YearMonth month) {
        return month.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    /** The food with at least half of the carbs, or null. */
    private static String mainFood(final MealSummary meal) {
        for (final MealItem item : meal.items) {
            if (item.productName != null && item.carbsForPortion > 0 && item.carbsForPortion >= meal.totalCarbs / 2) return item.productName.trim();
        }
        return null;
    }

    private static void addDoses(final ClinicReport.Data data, final LoggedEntry entry) {
        final double rapid = entry.rapidUnits();
        String rapidName = null;
        for (final LoggedEntry.Injection injection : entry.injections) {
            if (!injection.basal) {
                rapidName = injection.insulin;
            } else if (injection.units > 0) {
                data.basal.add(new ClinicReport.Dose(entry.timestamp, injection.units, injection.insulin));
            }
        }
        if (rapid > 0) data.rapid.add(new ClinicReport.Dose(entry.timestamp, rapid, rapidName));
    }
}

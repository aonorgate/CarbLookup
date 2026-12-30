package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.database.Cursor;

import com.activeandroid.Cache;
import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.models.InsulinInjection;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.stats.BgReadingStats;
import com.eveningoutpost.dexdrip.stats.DBSearchUtil;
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

        try (Cursor cursor = Cache.openDatabase().rawQuery("SELECT timestamp, calculated_value FROM BgReadings"
                + " WHERE timestamp >= ? AND timestamp <= ? AND calculated_value > " + DBSearchUtil.CUTOFF
                + " AND snyced = 0 ORDER BY timestamp", new String[]{"" + since, "" + now})) {
            while (cursor.moveToNext()) {
                final BgReadingStats reading = new BgReadingStats();
                reading.timestamp = cursor.getLong(0);
                reading.calculated_value = cursor.getDouble(1);
                data.readings.add(reading);
            }
        }

        data.events = HealthEvent.affecting(since, now);

        final Map<String, MealSummary> meals = new HashMap<>();
        for (final MealSummary meal : new MealRepository(context).getMealsWithItemsSince(since)) {
            if (meal.treatmentUuid != null) meals.put(meal.treatmentUuid, meal);
        }
        for (final Treatments treatment : RapidDoses.treatmentsBetween(since, now)) {
            if (treatment.carbs > 0) {
                final MealSummary meal = meals.get(treatment.uuid);
                final ClinicReport.Carbs carbs = new ClinicReport.Carbs(treatment.timestamp, treatment.carbs,
                        meal == null ? -1 : MealType.index(meal.mealTime) - 1, meal == null ? null : mainFood(meal));
                carbs.estimated = meal != null ? meal.estimated : Estimated.in(treatment.notes);
                data.carbs.add(carbs);
            }
            addDoses(data, treatment);
        }

        final List<Sensor> sensors = new Select().from(Sensor.class).where("started_at >= ?", since - DAY).execute();
        data.sensorStarts = new long[sensors.size()];
        for (int i = 0; i < data.sensorStarts.length; i++) data.sensorStarts[i] = sensors.get(i).started_at;
        return data;
    }

    /** Each month's figures up to this moment, oldest first, for at most this many months. */
    static List<MonthlySummary.MonthFigures> months(final GlucoseLimits limits, final YearMonth last, final int most, final long now) {
        final List<MonthlySummary.MonthFigures> months = new ArrayList<>();
        for (int back = most - 1; back >= 0; back--) {
            final long from = start(last.minusMonths(back)), to = Math.min(now, start(last.minusMonths(back - 1)) - 1);
            try (Cursor cursor = Cache.openDatabase().rawQuery("SELECT COUNT(*), AVG(calculated_value), SUM(calculated_value >= "
                    + limits.low * Constants.MMOLL_TO_MGDL + " AND calculated_value <= " + limits.high * Constants.MMOLL_TO_MGDL
                    + ") FROM BgReadings WHERE timestamp >= ? AND timestamp <= ? AND calculated_value > " + DBSearchUtil.CUTOFF
                    + " AND snyced = 0", new String[]{"" + from, "" + to})) {
                if (!cursor.moveToFirst() || cursor.getInt(0) == 0) continue;
                months.add(new MonthlySummary.MonthFigures(from, cursor.getDouble(1) / Constants.MMOLL_TO_MGDL, 100 * cursor.getDouble(2) / cursor.getInt(0)));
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

    private static void addDoses(final ClinicReport.Data data, final Treatments treatment) {
        final double rapid = RapidDoses.rapidUnits(treatment);
        String rapidName = null;
        final List<InsulinInjection> injections = treatment.getInsulinInjections();
        if (injections != null) {
            for (final InsulinInjection injection : injections) {
                if (!RapidDoses.isBasal(injection)) {
                    rapidName = injection.getInsulin();
                } else if (injection.getUnits() > 0) {
                    data.basal.add(new ClinicReport.Dose(treatment.timestamp, injection.getUnits(), injection.getInsulin()));
                }
            }
        }
        if (rapid > 0) data.rapid.add(new ClinicReport.Dose(treatment.timestamp, rapid, rapidName));
    }
}

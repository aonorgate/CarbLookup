package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.database.Cursor;

import com.activeandroid.Cache;
import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.models.InsulinInjection;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.stats.BgReadingStats;
import com.eveningoutpost.dexdrip.stats.DBSearchUtil;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;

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

        final Map<String, Integer> mealTypes = new HashMap<>();
        for (final MealSummary meal : new MealRepository(context).getMealsSince(since)) {
            if (meal.treatmentUuid != null) mealTypes.put(meal.treatmentUuid, MealType.index(meal.mealTime) - 1);
        }
        for (final Treatments treatment : RapidDoses.treatmentsBetween(since, now)) {
            if (treatment.carbs > 0) {
                final Integer type = mealTypes.get(treatment.uuid);
                data.carbs.add(new ClinicReport.Carbs(treatment.timestamp, treatment.carbs, type == null ? -1 : type));
            }
            addDoses(data, treatment);
        }

        final List<Sensor> sensors = new Select().from(Sensor.class).where("started_at >= ?", since - DAY).execute();
        data.sensorStarts = new long[sensors.size()];
        for (int i = 0; i < data.sensorStarts.length; i++) data.sensorStarts[i] = sensors.get(i).started_at;
        return data;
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

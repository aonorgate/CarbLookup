package com.eveningoutpost.dexdrip.carblookup;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.InsulinInjection;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Made-up meals, doses and readings for the tests that look back at earlier meals. */
final class MealHistoryFixture {

    static final long MINUTE = Constants.MINUTE_IN_MS;
    static final long HOUR = Constants.HOUR_IN_MS;
    static final long DAY = Constants.DAY_IN_MS;
    static final String RAPID = "Novorapid";
    static final String LONG_ACTING = "Lantus";

    private MealHistoryFixture() {
    }

    static void reset() {
        Treatments.delete_all();
        new Delete().from(BgReading.class).execute();
        InsulinManager.getDefaultInstance();
        Pref.setBoolean("multiple_insulin_types", true);
        Pref.setString("units", "mmol");
    }

    /** Settings outlive a test class, so put back the ones changed here and in the tests that use this. */
    static void restore() {
        for (final String setting : new String[]{"units", "multiple_insulin_types", "compact_persistent_notification",
                "ongoing_notification_aodchipstyle", MissedDoseCheck.PREF_ENABLED, NotificationButtons.PREF_ENABLED}) {
            Pref.removeItem(setting);
        }
    }

    static MealItem item(final String name, final double carbs) {
        final MealItem item = new MealItem();
        item.productName = name;
        item.carbsPer100g = 50;
        item.portionGrams = carbs * 2;
        item.carbsForPortion = carbs;
        return item;
    }

    static MealSummary meal(final String mealTime, final long at, final MealItem... items) {
        final MealSummary meal = new MealSummary("Test meal", 0);
        meal.savedAt = at;
        meal.mealTime = mealTime;
        for (final MealItem item : items) {
            meal.items.add(item);
            meal.totalCarbs += item.carbsForPortion;
        }
        return meal;
    }

    static Treatments dose(final long at, final double units, final String insulin) {
        final List<InsulinInjection> injections = new ArrayList<>();
        injections.add(new InsulinInjection(InsulinManager.getProfile(insulin), units));
        return Treatments.create(0, units, injections, at, UUID.randomUUID().toString());
    }

    static void reading(final long at, final double mmol) {
        final BgReading reading = new BgReading();
        reading.timestamp = at;
        reading.calculated_value = mmol * Constants.MMOLL_TO_MGDL;
        reading.raw_data = 100;
        reading.uuid = UUID.randomUUID().toString();
        reading.save();
    }

    /** 6.9 at the start, 15.1 at the highest, 6.2 after four hours. */
    static void readingsAfter(final long mealTime) {
        reading(mealTime, 6.9);
        reading(mealTime + 90 * MINUTE, 15.1);
        reading(mealTime + 4 * HOUR, 6.2);
    }
}

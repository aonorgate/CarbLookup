package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.models.InsulinInjection;
import com.eveningoutpost.dexdrip.models.Treatments;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds the rapid insulin in xDrip's treatments. Long acting insulin never counts, including when
 * it was logged in the same treatment as a rapid dose.
 */
final class RapidDoses {

    // the query keeps the oldest rows when it reaches its limit, so this must never be reached
    private static final int QUERY_LIMIT = 10_000;
    /** How treatments read from an insulin pen start their enteredBy. */
    private static final String PEN_SCAN = "xDrip NFC scan";

    static final class Dose {
        final long timestamp;
        final double units;
        final boolean fromPenScan;

        Dose(final long timestamp, final double units, final boolean fromPenScan) {
            this.timestamp = timestamp;
            this.units = units;
            this.fromPenScan = fromPenScan;
        }
    }

    private RapidDoses() {
    }

    /** Oldest first. Reads the database, so not for the main thread. */
    static List<Dose> between(final long start, final long end) {
        return in(treatmentsBetween(start, end));
    }

    static List<Treatments> treatmentsBetween(final long start, final long end) {
        final List<Treatments> treatments = Treatments.latestForGraph(QUERY_LIMIT, start, end);
        return treatments != null ? treatments : new ArrayList<>();
    }

    static List<Dose> in(final List<Treatments> treatments) {
        final List<Dose> doses = new ArrayList<>();
        for (final Treatments treatment : treatments) {
            final double units = rapidUnits(treatment);
            if (units > 0) {
                doses.add(new Dose(treatment.timestamp, units,
                        treatment.enteredBy != null && treatment.enteredBy.startsWith(PEN_SCAN)));
            }
        }
        return doses;
    }

    static double rapidUnits(final Treatments treatment) {
        final List<InsulinInjection> injections = treatment.getInsulinInjections();
        if (injections == null || injections.isEmpty()) {
            return treatment.insulin; // no insulin named: xDrip treats these as rapid too
        }
        double units = 0;
        for (final InsulinInjection injection : injections) {
            if (!isBasal(injection)) units += injection.getUnits();
        }
        return units;
    }

    // isBasal() throws for an insulin xDrip has no profile for; those count as rapid
    private static boolean isBasal(final InsulinInjection injection) {
        final String name = injection.getInsulin();
        return name != null && InsulinManager.getProfile(name) != null && injection.isBasal();
    }

    static double total(final List<Dose> doses) {
        double units = 0;
        for (final Dose dose : doses) units += dose.units;
        return units;
    }

    static String formatUnits(final double units) {
        return new DecimalFormat("0.##").format(units);
    }
}

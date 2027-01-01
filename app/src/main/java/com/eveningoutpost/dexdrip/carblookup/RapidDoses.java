package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.carblookup.link.LoggedEntry;
import com.eveningoutpost.dexdrip.carblookup.link.XdripData;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds the rapid insulin in what xDrip has logged. Long acting insulin never counts, including when
 * it was logged in the same treatment as a rapid dose.
 */
final class RapidDoses {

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
        return in(XdripData.entries(start, end));
    }

    static List<Dose> in(final List<LoggedEntry> entries) {
        final List<Dose> doses = new ArrayList<>();
        for (final LoggedEntry entry : entries) {
            final double units = entry.rapidUnits();
            if (units > 0) doses.add(new Dose(entry.timestamp, units, entry.fromPenScan));
        }
        return doses;
    }

    static double total(final List<Dose> doses) {
        double units = 0;
        for (final Dose dose : doses) units += dose.units;
        return units;
    }
}

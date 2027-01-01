package com.eveningoutpost.dexdrip.carblookup.link;

import com.eveningoutpost.dexdrip.insulin.InsulinManager;
import com.eveningoutpost.dexdrip.models.InsulinInjection;
import com.eveningoutpost.dexdrip.models.Treatments;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A copy of something logged in xDrip: carbs, insulin, a note, or any of them together. */
public final class LoggedEntry {

    /** How entries read from an insulin pen start their enteredBy. */
    private static final String PEN_SCAN = "xDrip NFC scan";

    /** One insulin in a dose. */
    public static final class Injection {
        /** As it was logged, so it may be one xDrip doesn't know. */
        public final String insulin;
        public final double units;
        /** Long acting. An insulin xDrip has no profile for counts as rapid. */
        public final boolean basal;

        private Injection(final InsulinInjection injection) {
            insulin = injection.getInsulin();
            units = injection.getUnits();
            basal = insulin != null && InsulinManager.getProfile(insulin) != null && injection.isBasal();
        }
    }

    public final String uuid;
    public final long timestamp;
    /** Grams. */
    public final double carbs;
    /** Units, of every kind together. */
    public final double insulin;
    /** Empty when no insulin was named. */
    public final List<Injection> injections;
    public final String notes;
    public final boolean fromPenScan;

    private LoggedEntry(final Treatments treatment) {
        uuid = treatment.uuid;
        timestamp = treatment.timestamp;
        carbs = treatment.carbs;
        insulin = treatment.insulin;
        notes = treatment.notes;
        fromPenScan = treatment.enteredBy != null && treatment.enteredBy.startsWith(PEN_SCAN);
        final List<Injection> copies = new ArrayList<>();
        final List<InsulinInjection> named = treatment.getInsulinInjections();
        if (named != null) for (final InsulinInjection injection : named) copies.add(new Injection(injection));
        injections = Collections.unmodifiableList(copies);
    }

    /** Null for null. */
    static LoggedEntry of(final Treatments treatment) {
        return treatment != null ? new LoggedEntry(treatment) : null;
    }

    static List<LoggedEntry> of(final List<Treatments> treatments) {
        final List<LoggedEntry> entries = new ArrayList<>();
        if (treatments != null) for (final Treatments treatment : treatments) entries.add(new LoggedEntry(treatment));
        return entries;
    }

    /** The rapid part of the dose. */
    public double rapidUnits() {
        if (injections.isEmpty()) return insulin; // no insulin named: xDrip treats these as rapid too
        double units = 0;
        for (final Injection injection : injections) if (!injection.basal) units += injection.units;
        return units;
    }
}

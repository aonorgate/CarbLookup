package com.eveningoutpost.dexdrip.stats;

import com.eveningoutpost.dexdrip.insulin.Insulin;
import com.eveningoutpost.dexdrip.models.InsulinInjection;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;

import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeMap;

/** Insulin by type, and carbs, for an average day. Only days with something logged count. */
public class DailyTotals {

    // the query keeps the oldest when it reaches its limit, so this must never be reached
    private static final int QUERY_LIMIT = 50_000;

    public final int days;
    /** Units a day by insulin name. */
    public final Map<String, Double> insulin = new TreeMap<>();
    public final double carbs;

    DailyTotals(final List<Treatments> treatments, final TimeZone zone, final String unnamed) {
        final Set<Integer> daysLogged = new HashSet<>();
        final Calendar calendar = Calendar.getInstance(zone);
        double allCarbs = 0;
        for (final Treatments treatment : treatments) {
            if (treatment.insulin <= 0 && treatment.carbs == 0) continue; // only a note
            calendar.setTimeInMillis(treatment.timestamp);
            daysLogged.add(calendar.get(Calendar.YEAR) * 1000 + calendar.get(Calendar.DAY_OF_YEAR));
            allCarbs += treatment.carbs;
            if (treatment.insulin <= 0) continue;
            double named = 0;
            final List<InsulinInjection> injections = treatment.getInsulinInjections();
            if (injections != null) {
                for (final InsulinInjection injection : injections) {
                    final Insulin known = injection.getProfile();
                    final String name = known != null ? known.getName() : injection.getInsulin();
                    add(name == null ? unnamed : name, injection.getUnits());
                    named += injection.getUnits();
                }
            }
            if (treatment.insulin - named > 0.01) add(unnamed, treatment.insulin - named);
        }
        days = daysLogged.size();
        for (final Map.Entry<String, Double> entry : insulin.entrySet()) {
            entry.setValue(entry.getValue() / days);
        }
        carbs = days == 0 ? 0 : allCarbs / days;
    }

    private void add(final String name, final double units) {
        final Double already = insulin.get(name);
        insulin.put(name, (already == null ? 0 : already) + units);
    }

    /** Whole days only, unless today is all that is asked for, as an unfinished day would lower the average. */
    static DailyTotals between(final long from, final long to, final String unnamed) {
        final long today = DBSearchUtil.getTodayTimestamp();
        final long start = startOfDay(from);
        final long end = start >= today ? to : Math.min(to, today - 1);
        return new DailyTotals(Treatments.latestForGraph(QUERY_LIMIT, start, end), TimeZone.getDefault(), unnamed);
    }

    static long startOfDay(final long when) {
        final Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(when);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    /** One line each, for example "Semglee: 14 u". */
    String lines(final String carbsName) {
        final StringBuilder text = new StringBuilder();
        for (final Map.Entry<String, Double> entry : insulin.entrySet()) {
            text.append(entry.getKey()).append(": ").append(JoH.qs(entry.getValue(), 1)).append(" u\n");
        }
        if (carbs > 0) text.append(carbsName).append(": ").append(JoH.qs(carbs, 0)).append(" g\n");
        return text.toString().trim();
    }
}

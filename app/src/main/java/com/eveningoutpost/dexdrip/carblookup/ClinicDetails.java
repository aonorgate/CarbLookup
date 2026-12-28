package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;

/**
 * What was typed for the clinic report. It has a file of its own so that settings exports, backups
 * and syncing never include it. Never log any of it, and never use the ratios anywhere else.
 */
final class ClinicDetails {

    static final String FILE = "clinic_report_details"; // private to the app

    String name = "", birth = "", nhsNumber = "";
    /** Grams per unit for breakfast to snack, or 0. */
    final double[] agreedRatios = new double[RatioEstimate.MEALS];
    /** mmol/L per unit, or 0. */
    double agreedCorrection;
    /** Meals and doses count from this day, or 0 for all of them. */
    long dosesFrom;

    static ClinicDetails load(final Context context, final long usualDosesFrom) {
        final SharedPreferences saved = file(context);
        final ClinicDetails details = new ClinicDetails();
        details.name = saved.getString("name", "");
        details.birth = saved.getString("birth", "");
        details.nhsNumber = saved.getString("nhs_number", "");
        for (int m = 0; m < details.agreedRatios.length; m++) details.agreedRatios[m] = saved.getFloat("ratio_" + m, 0);
        details.agreedCorrection = saved.getFloat("correction", 0);
        details.dosesFrom = saved.getLong("doses_from", usualDosesFrom);
        return details;
    }

    void save(final Context context) {
        final SharedPreferences.Editor editor = file(context).edit()
                .putString("name", name)
                .putString("birth", birth)
                .putString("nhs_number", nhsNumber)
                .putFloat("correction", (float) agreedCorrection)
                .putLong("doses_from", dosesFrom);
        for (int m = 0; m < agreedRatios.length; m++) editor.putFloat("ratio_" + m, (float) agreedRatios[m]);
        editor.apply();
    }

    static void clear(final Context context) {
        file(context).edit().clear().commit();
    }

    boolean hasAgreedRatio() {
        for (final double ratio : agreedRatios) if (ratio > 0) return true;
        return false;
    }

    private static SharedPreferences file(final Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** Day, month and full year, or null if it can't be a date of birth. */
    static LocalDate birthDay(final String typed) {
        try {
            final LocalDate day = LocalDate.parse(typed.trim().replaceAll("[-. ]", "/"),
                    DateTimeFormatter.ofPattern("d/M/uuuu", Locale.UK).withResolverStyle(ResolverStyle.STRICT));
            final LocalDate today = LocalDate.now();
            return day.isAfter(today) || day.isBefore(today.minusYears(120)) ? null : day;
        } catch (DateTimeException e) {
            return null;
        }
    }

    /** With the month as a word, or as it was typed. */
    static String showBirth(final String typed) {
        final LocalDate day = birthDay(typed);
        return day == null ? typed.trim() : day.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault()));
    }

    /** The ten digits, or null if they can't be an NHS number: the last one checks the others. */
    static String nhsDigits(final String typed) {
        final String digits = typed.replaceAll("[\\s-]", "");
        if (!digits.matches("[0-9]{10}")) return null;
        int sum = 0;
        for (int i = 0; i < 9; i++) sum += (digits.charAt(i) - '0') * (10 - i);
        return (11 - sum % 11) % 11 == digits.charAt(9) - '0' ? digits : null;
    }

    /** In the usual groups of 3, 3 and 4, or as it was typed. */
    static String showNhsNumber(final String typed) {
        final String digits = nhsDigits(typed);
        return digits == null ? typed.trim() : digits.substring(0, 3) + " " + digits.substring(3, 6) + " " + digits.substring(6);
    }
}

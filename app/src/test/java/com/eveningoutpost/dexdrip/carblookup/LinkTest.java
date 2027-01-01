package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Carb Lookup only reaches what xDrip has recorded through its link package. */
public class LinkTest {

    private static final Path CODE = Paths.get("src/main/java/com/eveningoutpost/dexdrip/carblookup");
    private static final Pattern OF_XDRIP = Pattern.compile("com\\.eveningoutpost\\.dexdrip\\.((?:[a-z]+\\.)*[A-Za-z]\\w*)");

    /** Tools, settings and screens of xDrip's, and plain values. None of them gives access to its data. */
    private static final Set<String> ALLOWED = new HashSet<>(Arrays.asList(
            "R", "BuildConfig", "xdrip", "Home", "PhoneKeypadInputActivity",
            "models.JoH", "models.UserError", "ui.ReadingAge",
            "insulin.reminder.ReminderDoseLogger", // for its wording
            "models.ProjectionRecord", // kept for the projection report
            "stats.BgReadingStats", "stats.DailyPattern",
            "utilitymodels.Constants", "utilitymodels.HeaderStats", "utilitymodels.NotificationChannels",
            "utilitymodels.PersistentStore", "utilitymodels.Pref", "utilitymodels.Unitized",
            "utilitymodels.XdripNotificationCompat"));

    @Test
    public void onlyTheLink_usesXdripsData() throws IOException {
        final List<Path> files;
        try (Stream<Path> all = Files.walk(CODE)) {
            files = all.filter(file -> file.toString().endsWith(".java") && !file.startsWith(CODE.resolve("link")))
                    .collect(Collectors.toList());
        }
        assertThat(files.size()).isGreaterThan(50); // or it is looking in the wrong place
        for (final Path file : files) {
            final String code = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            assertWithMessage(file + " uses xDrip's database").that(code).doesNotContain("com.activeandroid");
            final Matcher used = OF_XDRIP.matcher(code);
            while (used.find()) {
                final String name = used.group(1);
                if (name.startsWith("carblookup")) continue;
                assertWithMessage(file + " should use carblookup.link for " + name).that(ALLOWED).contains(name);
            }
        }
    }
}

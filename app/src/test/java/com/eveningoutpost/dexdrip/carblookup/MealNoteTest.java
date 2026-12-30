package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.models.Treatments;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The short meal description saved as the carb treatment's note for Nightscout.
 */
public class MealNoteTest extends RobolectricTestWithConfig {

    private static MealItem item(String name, double grams, double carbs, double gl) {
        MealItem i = new MealItem();
        i.productName = name;
        i.portionGrams = grams;
        i.carbsForPortion = carbs;
        i.glEstimate = gl;
        return i;
    }

    @Test
    public void listsItemsLargestFirst_withGlAndUserNotes() {
        String note = MealNote.build("Breakfast 09:15",
                Arrays.asList(item("Semi-skimmed milk", 150, 7.2, 2), item("Weetabix", 37.5, 25.7, 10)),
                false, "with banana");

        assertThat(note).isEqualTo("Meal: Breakfast 09:15 | Weetabix 38g 25.7C; Semi-skimmed milk 150g 7.2C | GL 12 | with banana");
    }

    @Test
    public void noItemsOrNotes_stillNamesTheMeal() {
        assertThat(MealNote.build("Snack 15:00", Collections.emptyList(), false, null)).isEqualTo("Meal: Snack 15:00");
        assertThat(MealNote.build(null, null, false, "  ")).isEqualTo("Meal: Meal");
    }

    @Test
    public void estimatedCarbs_areSaidBeforeTheUsersNote_andFoundAgain() {
        final String note = MealNote.build("Dinner 19:00", Collections.singletonList(item("Pasta", 0, 60, 0)), true, "at a friend's");
        assertThat(note).isEqualTo("Meal: Dinner 19:00 | Pasta 60C | Estimated | at a friend's");
        assertThat(Estimated.in(note)).isTrue();
        assertThat(Estimated.in(MealNote.build("Snack 15:00", null, true, null))).isTrue();
        assertThat(Estimated.in(MealNote.build("Snack 15:00", null, false, "Estimated by eye"))).isFalse();
        assertThat(Estimated.in("Estimated")).isFalse();
        assertThat(Estimated.in(null)).isFalse();
    }

    @Test
    public void separatorsAndNewlinesInNames_areCleaned() {
        String note = MealNote.build("Lunch", Collections.singletonList(item("Ham; cheese | pickle\nsandwich", 0, 30, 0)), false, "line1\nline2");
        assertThat(note).isEqualTo("Meal: Lunch | Ham cheese pickle sandwich 30C | line1 line2");
    }

    @Test
    public void longMeals_areShortenedWithACount() {
        List<MealItem> items = new ArrayList<>();
        for (int i = 0; i < 30; i++) items.add(item("Ingredient number " + i, 100, 30 - i, 0));

        String note = MealNote.build("Dinner 19:00", items, false, "family roast");

        assertThat(note.length()).isAtMost(MealNote.MAX_LENGTH);
        assertThat(note).startsWith("Meal: Dinner 19:00 | Ingredient number 0 100g 30C");
        assertThat(note).containsMatch("; \\+\\d+ more");
        assertThat(note).endsWith(" | family roast");
    }

    @Test
    public void treatmentIsSavedWithTheNote() {
        long when = 1_800_000_000_000L;
        Treatments t = Treatments.createWithNote(33, when, "meal-note-test-uuid", "Meal: Breakfast | Toast 42g 33C");

        Treatments saved = Treatments.byuuid("meal-note-test-uuid");
        assertThat(saved).isNotNull();
        assertThat(saved.carbs).isEqualTo(33.0);
        assertThat(saved.notes).isEqualTo("Meal: Breakfast | Toast 42g 33C");
        assertThat(saved.timestamp).isEqualTo(when);
        t.delete();
    }
}

package com.eveningoutpost.dexdrip.carblookup;

import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.item;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.meal;
import static com.google.common.truth.Truth.assertThat;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.widget.EditText;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class MealTitleTest extends RobolectricTestWithConfig {

    private static final long AT = 1_800_000_000_000L;

    private Context context;
    private MealRepository repository;

    @Before
    public void openDatabase() {
        context = xdrip.getAppContext();
        CarbLookupDatabase.resetInstanceForTesting();
        repository = new MealRepository(context);
        MealHistoryFixture.reset();
    }

    @After
    public void closeDatabase() {
        CarbLookupDatabase.resetInstanceForTesting();
        MealHistoryFixture.restore();
    }

    private String title(final MealItem... items) {
        return MealTitle.fromFoods(context, Arrays.asList(items));
    }

    @Test
    public void namesUpToThreeFoods_mostCarbsFirst() {
        assertThat(title(item("Weetabix", 26))).isEqualTo("Weetabix");
        assertThat(title(item("Milk", 7), item("Weetabix", 26))).isEqualTo("Weetabix and milk");
        assertThat(title(item("Milk", 7), item("Weetabix", 26), item("Banana", 5)))
                .isEqualTo("Weetabix, milk and banana");
        assertThat(title(item("Pasta", 60), item("Garlic bread", 24), item("Salad", 3), item("Ham", 1), item("Oil", 0)))
                .isEqualTo("Pasta, garlic bread, salad +2 more");
    }

    @Test
    public void aFoodAddedTwiceIsNamedOnce() {
        assertThat(title(item("Toast", 15), item(" toast ", 15), item("Jam", 8))).isEqualTo("Toast and jam");
    }

    @Test
    public void namesWithOtherCapitalsAreLeftAlone() {
        assertThat(title(item("Apple", 20), item("Kit Kat", 13))).isEqualTo("Apple and Kit Kat");
    }

    @Test
    public void brandAndPackSizeAreLeftOut() {
        assertThat(MealTitle.tidy("Toastie  White Bread 800g", "Warburtons")).isEqualTo("Toastie White Bread");
        assertThat(MealTitle.tidy("Warburtons Toastie", "Warburtons, Other")).isEqualTo("Toastie");
        assertThat(MealTitle.tidy("Baked beans - Heinz (415 g)", "Heinz")).isEqualTo("Baked beans");
        assertThat(MealTitle.tidy("Crisps 6 x 25g", null)).isEqualTo("Crisps");
        assertThat(MealTitle.tidy("Weetabix", "Weetabix")).isEqualTo("Weetabix");
        assertThat(MealTitle.tidy("7 Up", null)).isEqualTo("7 Up");
    }

    @Test
    public void longNamesAreCutAtAWord() {
        final String title = title(item("Chicken tikka masala with pilau rice and naan bread", 80),
                item("Strawberry and white chocolate cheesecake slice", 40), item("Sparkling elderflower drink", 20));
        assertThat(title.length()).isAtMost(MealTitle.MAX_LENGTH);
        assertThat(title).startsWith("Chicken tikka");
        assertThat(title).contains(" and sparkling");
        assertThat(title(item("Chicken tikka masala with pilau rice and naan bread, family size", 80)))
                .isEqualTo("Chicken tikka masala with pilau rice and naan bread, family");
    }

    @Test
    public void withoutUsableNamesTheTypeAndTimeStay() {
        assertThat(title()).isNull();
        assertThat(title(item(null, 20), item("  ", 10), item("Manual item", 5))).isNull();
        final MealSummary carbsOnly = meal("snack", AT);
        carbsOnly.name = "Snack 21:10";
        assertThat(MealTitle.of(context, carbsOnly)).isEqualTo("Snack 21:10");
    }

    @Test
    public void olderMealsGetATitle_typedOnesAndRecipesKeepTheirs() {
        final MealSummary older = meal("dinner", AT, item("Pasta", 60), item("Salad", 3));
        for (final String name : new String[]{"Dinner 17:15", "Meal 8:05"}) {
            older.name = name;
            assertThat(MealTitle.of(context, older)).isEqualTo("Pasta and salad");
        }
        for (final String name : new String[]{"Birthday tea", "Train 17:15", "Lasagne (2.0 portions)"}) {
            older.name = name;
            assertThat(MealTitle.of(context, older)).isEqualTo(name);
        }
    }

    @Test
    public void nightscoutNoteStartsWithTypeAndTime_withTheTypedTitleAfterThem() {
        final MealLogService service = new MealLogService(repository);
        final List<MealItem> items = Collections.singletonList(item("Pasta", 60));
        final MealSummary plain = service.logMeal("Dinner 17:15", " ", 60, false, items, null, "dinner", AT);
        final MealSummary titled = service.logMeal("Dinner 17:15", " Leftovers | cold ", 60, false, items, null, "dinner", AT + 1000);

        assertThat(Treatments.byuuid(plain.treatmentUuid).notes).isEqualTo("Meal: Dinner 17:15 | Pasta 120g 60C");
        assertThat(Treatments.byuuid(titled.treatmentUuid).notes)
                .isEqualTo("Meal: Dinner 17:15 Leftovers cold | Pasta 120g 60C");
        assertThat(repository.getMealById(titled.id).name).isEqualTo("Leftovers | cold");
        assertThat(repository.getMealById(plain.id).name).isEqualTo("Dinner 17:15");
    }

    @Test
    public void titleCanBeChangedLater_andClearedAgain_withoutTouchingTheTreatment() {
        final MealSummary meal = new MealLogService(repository).logMeal(MealTitle.clockName(context, "dinner", AT), 63,
                Arrays.asList(item("Pasta", 60), item("Salad", 3)), null, "dinner", AT);
        final String note = Treatments.byuuid(meal.treatmentUuid).notes;
        final MealDetailActivity activity = Robolectric.buildActivity(MealDetailActivity.class,
                new Intent().putExtra(MealDetailActivity.EXTRA_MEAL_ID, meal.id)).setup().get();
        final TextView title = activity.findViewById(R.id.mealDetailNameTextView);
        assertThat(title.getText().toString()).isEqualTo("Pasta and salad");

        changeTitle(title, "Pasta and salad", "", " Date  night ");
        assertThat(title.getText().toString()).isEqualTo("Date night");
        assertThat(repository.getMealById(meal.id).name).isEqualTo("Date night");

        changeTitle(title, "Pasta and salad", "Date night", "");
        assertThat(title.getText().toString()).isEqualTo("Pasta and salad");
        assertThat(repository.getMealById(meal.id).name).isEqualTo(meal.name);
        assertThat(Treatments.byuuid(meal.treatmentUuid).notes).isEqualTo(note);
    }

    private static void changeTitle(final TextView title, final String automatic, final String now, final String typed) {
        title.performClick();
        final AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        final EditText input = dialog.findViewById(R.id.mealTitleEditText);
        assertThat(input.getHint().toString()).isEqualTo(automatic);
        assertThat(input.getText().toString()).isEqualTo(now);
        input.setText(typed);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
    }

    @Test
    public void historyListsTitles_withTheClockTimeBesideTheDate() {
        final MealSummary meal = meal("dinner", System.currentTimeMillis() - 1000, item("Pasta", 60), item("Salad", 3));
        meal.name = MealTitle.clockName(context, "dinner", meal.savedAt);
        repository.saveMeal(meal);
        final MealHistoryActivity activity = Robolectric.buildActivity(MealHistoryActivity.class).setup().get();
        final android.widget.ListView list = activity.findViewById(R.id.mealListView);
        final android.view.View row = list.getAdapter().getView(0, null, list);
        assertThat(((TextView) row.findViewById(R.id.mealNameTextView)).getText().toString()).isEqualTo("Pasta and salad");
        assertThat(((TextView) row.findViewById(R.id.mealDetailTextView)).getText().toString())
                .contains(ClockTime.format(meal.savedAt));
    }
}

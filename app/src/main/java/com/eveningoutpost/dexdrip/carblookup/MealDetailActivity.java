package com.eveningoutpost.dexdrip.carblookup;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;

import java.text.DateFormat;
import java.util.Locale;

public class MealDetailActivity extends AppCompatActivity {

    public static final String EXTRA_MEAL_ID = "MEAL_ID";
    public static final String EXTRA_REUSE_MEAL_ID = "REUSE_MEAL_ID";

    private MealRepository mealRepository;
    private MealSummary meal;
    private TextView nameView;
    private TextView carbsView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_meal_detail);
        JoH.fixActionBar(this);
        setTitle(R.string.carblookup_title_meal_details);

        long mealId = getIntent().getLongExtra(EXTRA_MEAL_ID, 0L);
        if (mealId == 0L) {
            Toast.makeText(this, R.string.carblookup_invalid_meal, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        mealRepository = createMealRepository();
        meal = mealRepository.getMealById(mealId);
        if (meal == null) {
            Toast.makeText(this, R.string.carblookup_meal_not_found, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        nameView = findViewById(R.id.mealDetailNameTextView);
        carbsView = findViewById(R.id.mealDetailCarbsTextView);
        TextView notesView = findViewById(R.id.mealDetailNotesTextView);
        ListView itemListView = findViewById(R.id.mealDetailListView);
        itemListView.setEmptyView(findViewById(R.id.emptyMealDetailTextView));

        showTitle();
        nameView.setOnClickListener(v -> editTitle());
        showDetails();
        carbsView.setOnClickListener(v -> MealType.choose(this, meal.mealTime, this::changeMealType));
        if (meal.notes != null && !meal.notes.trim().isEmpty()) {
            notesView.setText(meal.notes);
            notesView.setVisibility(View.VISIBLE);
        } else {
            notesView.setVisibility(View.GONE);
        }
        itemListView.setAdapter(new MealItemAdapter(this, meal.items));

        ImageButton addToMealButton = findViewById(R.id.addToMealButton);
        addToMealButton.setOnClickListener(v -> reuseMeal());

        ImageButton deleteMealButton = findViewById(R.id.deleteMealButton);
        deleteMealButton.setOnClickListener(v -> confirmDeleteMeal());

        View editMealButton = findViewById(R.id.editMealButton);
        editMealButton.setVisibility(meal.items.isEmpty() ? View.GONE : View.VISIBLE);
        editMealButton.setOnClickListener(v -> {
            startActivity(CarbLookupActivity.editIntent(this, meal.id));
            finish(); // back to Meal History afterwards, as this meal will have been replaced
        });
    }

    protected MealRepository createMealRepository() {
        return new MealRepository(this);
    }

    private void showTitle() {
        nameView.setText(MealTitle.of(this, meal));
    }

    private void showDetails() {
        String when = getString(MealType.mealName(meal.mealTime)) + ", "
                + DateFormat.getDateInstance(DateFormat.MEDIUM).format(meal.savedAt) + " " + ClockTime.format(meal.savedAt);
        carbsView.setText(when + "\n" + String.format(Locale.getDefault(),
                getString(R.string.carblookup_meal_detail_carbs_items_format),
                meal.carbsText(),
                getResources().getQuantityString(R.plurals.carblookup_items, meal.itemCount, meal.itemCount)));
    }

    /** On this phone only, like the title: its time, carbs, treatment and Nightscout note stay as they are. */
    private void changeMealType(String mealType) {
        if (MealTitle.typed(this, meal) == null) { // the name was made from the old type
            meal.name = MealTitle.clockName(this, mealType, meal.savedAt);
        }
        meal.mealTime = mealType;
        mealRepository.changeMealTime(meal.id, mealType, meal.name);
        showTitle();
        showDetails();
    }

    /** Changes the title on this phone only; the note already sent to Nightscout stays as it is. */
    private void editTitle() {
        EditText input = new EditText(this);
        input.setId(R.id.mealTitleEditText);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MealTitle.MAX_LENGTH)});
        input.setText(MealTitle.typed(this, meal));
        String automatic = MealTitle.fromFoods(this, meal.items);
        input.setHint(automatic != null ? automatic : MealTitle.clockName(this, meal.mealTime, meal.savedAt));
        FrameLayout box = new FrameLayout(this);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, 0, pad, 0);
        box.addView(input);
        new AlertDialog.Builder(this)
                .setTitle(R.string.carblookup_edit_title)
                .setView(box)
                .setPositiveButton(R.string.carblookup_save, (dialog, which) -> saveTitle(input.getText().toString()))
                .setNegativeButton(R.string.carblookup_cancel, null)
                .show();
    }

    private void saveTitle(String typed) {
        String title = MealTitle.oneLine(typed);
        // cleared: back to the automatic title
        meal.name = title.isEmpty() ? MealTitle.clockName(this, meal.mealTime, meal.savedAt) : title;
        mealRepository.renameMeal(meal.id, meal.name);
        showTitle();
    }

    private void reuseMeal() {
        if (meal == null || meal.items == null || meal.items.isEmpty()) {
            Toast.makeText(this, R.string.carblookup_no_item_details, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent result = new Intent();
        result.putExtra(EXTRA_REUSE_MEAL_ID, meal.id);
        setResult(RESULT_OK, result);
        finish();
    }

    private void confirmDeleteMeal() {
        if (meal == null) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.carblookup_delete_meal_title)
                .setMessage(getString(R.string.carblookup_delete_meal_message, MealTitle.of(this, meal)))
                .setPositiveButton(R.string.carblookup_context_delete, (dialog, which) -> deleteMeal())
                .setNegativeButton(R.string.carblookup_cancel, null)
                .show();
    }

    private void deleteMeal() {
        if (meal == null) {
            return;
        }
        deleteAssociatedTreatment(meal);
        mealRepository.deleteMeal(meal.id);
        Toast.makeText(this, R.string.carblookup_meal_deleted, Toast.LENGTH_SHORT).show();
        setResult(RESULT_CANCELED);
        finish();
    }

    protected void deleteAssociatedTreatment(MealSummary meal) {
        deleteLinkedTreatment(meal);
    }

    /**
     * Only ever deletes the treatment this meal created. Matching by time instead could remove
     * something else logged at the same moment, such as an insulin dose.
     */
    static void deleteLinkedTreatment(MealSummary meal) {
        if (meal.treatmentUuid != null && !meal.treatmentUuid.isEmpty()) {
            Treatments.delete_by_uuid(meal.treatmentUuid, true);
        }
    }
}
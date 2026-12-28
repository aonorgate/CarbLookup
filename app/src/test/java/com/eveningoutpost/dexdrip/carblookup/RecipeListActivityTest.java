package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;

import android.app.Activity;
import android.widget.EditText;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase;
import com.eveningoutpost.dexdrip.carblookup.db.RecipeRepository;
import com.eveningoutpost.dexdrip.carblookup.model.Recipe;
import com.eveningoutpost.dexdrip.carblookup.model.RecipeItem;
import com.eveningoutpost.dexdrip.carblookup.model.RecipeSummary;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.List;

public class RecipeListActivityTest extends RobolectricTestWithConfig {

    private CarbLookupDatabase database;

    @Before
    public void openDatabase() {
        database = CarbLookupDatabase.createInMemoryInstance(RuntimeEnvironment.getApplication());
        TestRecipeListActivity.repository = new RecipeRepository(database);
    }

    @After
    public void closeDatabase() {
        database.close();
    }

    private static void save(final String name, final String type) {
        final Recipe recipe = new Recipe();
        recipe.name = name;
        recipe.mealTime = type;
        recipe.portionCount = 1;
        final RecipeItem item = new RecipeItem();
        item.productName = "Flour";
        item.itemWeightGrams = 10;
        recipe.items.add(item);
        TestRecipeListActivity.repository.saveRecipe(recipe);
    }

    private static Activity open() {
        return Robolectric.buildActivity(TestRecipeListActivity.class).setup().get();
    }

    private static List<String> rows(final Activity activity, final int type, final int sort, final String search) {
        ((Spinner) activity.findViewById(R.id.mealTimeSpinner)).setSelection(type);
        ((Spinner) activity.findViewById(R.id.sortSpinner)).setSelection(sort);
        ((EditText) activity.findViewById(R.id.searchEditText)).setText(search);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        final ListAdapter adapter = ((ListView) activity.findViewById(R.id.recipeListView)).getAdapter();
        final List<String> rows = new ArrayList<>();
        for (int i = 0; i < adapter.getCount(); i++) {
            final Object row = adapter.getItem(i);
            assertThat(adapter.isEnabled(i)).isEqualTo(row instanceof RecipeSummary);
            assertThat(adapter.getView(i, null, activity.findViewById(R.id.recipeListView))).isNotNull();
            rows.add(row instanceof RecipeSummary ? ((RecipeSummary) row).name : "[" + row + "]");
        }
        return rows;
    }

    @Test
    public void chosenTypeComesFirstThenAnyTime() {
        save("Apple pie", "any");
        save("Porridge", "breakfast");
        save("Bagel", "breakfast");
        save("Fish", "dinner");
        final Activity activity = open();
        final int sorts = ((Spinner) activity.findViewById(R.id.sortSpinner)).getCount();
        for (int sort = 0; sort < sorts; sort++) {
            final List<String> rows = rows(activity, 1, sort, "");
            assertThat(rows.subList(0, 2)).containsExactly("Porridge", "Bagel");
            assertThat(rows.subList(2, 4)).containsExactly("[Any time]", "Apple pie").inOrder();
            assertThat(rows).hasSize(4);
        }
        assertThat(rows(activity, 0, 0, "")).hasSize(4);
        assertThat(rows(activity, 2, 0, "")).containsExactly("[No lunch recipes yet]", "[Any time]", "Apple pie").inOrder();
        assertThat(rows(activity, 1, 0, "p")).containsExactly("Porridge", "[Any time]", "Apple pie").inOrder();
        assertThat(rows(activity, 1, 0, "pie"))
                .containsExactly("[No matching breakfast recipes]", "[Any time]", "Apple pie").inOrder();
        assertThat(rows(activity, 3, 0, "fish")).containsExactly("Fish");
        assertThat(rows(activity, 3, 0, "zzz")).isEmpty();
    }

    @Test
    public void saysWhenThereAreNoneOfAType() {
        save("Fish", "dinner");
        final Activity activity = open();
        assertThat(rows(activity, 1, 0, "")).isEmpty();
        assertThat(((TextView) activity.findViewById(R.id.emptyTextView)).getText().toString())
                .isEqualTo("No breakfast recipes yet");
    }

    public static class TestRecipeListActivity extends RecipeListActivity {
        static RecipeRepository repository;

        @Override
        protected RecipeRepository createRecipeRepository() {
            return repository;
        }
    }
}

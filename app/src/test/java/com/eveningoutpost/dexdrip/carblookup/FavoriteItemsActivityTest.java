package com.eveningoutpost.dexdrip.carblookup;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.ListView;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.db.FavoriteItemRepository;
import com.eveningoutpost.dexdrip.carblookup.model.FavoriteItem;

import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.shadows.ShadowAlertDialog;

import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;

import java.util.Calendar;
import java.util.List;

import java.util.ArrayList;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

public class FavoriteItemsActivityTest extends RobolectricTestWithConfig {

    @Before
    public void resetOverrides() {
        TestFavoriteItemsActivity.favoriteItemRepositoryOverride = null;
        TestFavoriteItemsActivity.mealLogServiceOverride = null;
        TestFavoriteItemsActivity.nowOverride = 0;
    }

    @Test
    public void tappingFavoriteRow_returnsFavoriteForCurrentMeal() {
        FavoriteItemRepository repository = mock(FavoriteItemRepository.class);
        when(repository.getAll()).thenAnswer(invocation -> new ArrayList<>(
                Collections.singletonList(favorite())));
        TestFavoriteItemsActivity.favoriteItemRepositoryOverride = repository;

        Intent intent = new Intent();
        intent.putExtra(FavoriteItemsActivity.EXTRA_PICK_MODE, true);
        TestFavoriteItemsActivity activity = Robolectric.buildActivity(
                        TestFavoriteItemsActivity.class,
                        intent)
                .create()
                .start()
                .resume()
                .get();

        ListView listView = activity.findViewById(R.id.favoritesListView);
        View row = listView.getAdapter().getView(0, null, listView);
        row.performClick();

        Intent result = shadowOf(activity).getResultIntent();
        assertEquals(Activity.RESULT_OK, shadowOf(activity).getResultCode());
        assertNotNull(result);
        assertEquals(7L, result.getLongExtra(FavoriteItemsActivity.EXTRA_FAVORITE_ID, 0L));
        assertEquals("Toast", result.getStringExtra(FavoriteItemsActivity.EXTRA_PRODUCT_NAME));
        assertEquals("Bakery", result.getStringExtra(FavoriteItemsActivity.EXTRA_BRAND));
        assertEquals("12345", result.getStringExtra(FavoriteItemsActivity.EXTRA_BARCODE));
        assertEquals(45.0, result.getDoubleExtra(FavoriteItemsActivity.EXTRA_CARBS_PER_100G, 0.0), 0.01);
        assertEquals(40.0, result.getDoubleExtra(FavoriteItemsActivity.EXTRA_PORTION_GRAMS, 0.0), 0.01);
    }

    private TestFavoriteItemsActivity open(boolean pickMode, FavoriteItemRepository repository, MealLogService log) {
        when(repository.getAll()).thenAnswer(invocation -> new ArrayList<>(Collections.singletonList(favorite())));
        TestFavoriteItemsActivity.favoriteItemRepositoryOverride = repository;
        TestFavoriteItemsActivity.mealLogServiceOverride = log;
        Calendar lunch = Calendar.getInstance();
        lunch.set(2026, Calendar.DECEMBER, 22, 12, 30, 0);
        TestFavoriteItemsActivity.nowOverride = lunch.getTimeInMillis();
        Intent intent = new Intent();
        intent.putExtra(FavoriteItemsActivity.EXTRA_PICK_MODE, pickMode);
        return Robolectric.buildActivity(TestFavoriteItemsActivity.class, intent).create().start().resume().get();
    }

    @Test
    public void quickLogButton_confirmsPortionThenLogsMealAndReturnsToChart() {
        FavoriteItemRepository repository = mock(FavoriteItemRepository.class);
        MealLogService log = acceptingLog();
        TestFavoriteItemsActivity activity = open(false, repository, log);

        ListView listView = activity.findViewById(R.id.favoritesListView);
        View row = listView.getAdapter().getView(0, null, listView);
        View logButton = row.findViewById(R.id.logFavoriteButton);
        assertEquals(View.VISIBLE, logButton.getVisibility());
        logButton.performClick();

        AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotNull(dialog);
        EditText grams = dialog.findViewById(R.id.quickLogGrams);
        assertEquals("40", grams.getText().toString()); // the favourite's usual portion
        grams.setText("60");
        assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(android.os.Looper.getMainLooper()).idle(); // the dialog delivers the click by message

        ArgumentCaptor<List<MealItem>> items = ArgumentCaptor.forClass(List.class);
        verify(log).logMeal(eq("Lunch 12:30"), eq(27.0), items.capture(), isNull(), eq("lunch"),
                eq(TestFavoriteItemsActivity.nowOverride));
        assertEquals(1, items.getValue().size());
        assertEquals("Toast", items.getValue().get(0).productName);
        assertEquals(60.0, items.getValue().get(0).portionGrams, 0.01);
        assertEquals(7L, items.getValue().get(0).favoriteId);
        verify(repository).incrementUseCount(7L);
        assertTrue(activity.isFinishing());
        Intent next = shadowOf(activity).getNextStartedActivity();
        assertEquals(Home.class.getName(), next.getComponent().getClassName());
    }

    @Test
    public void quickLog_needsAPortion() {
        FavoriteItemRepository repository = mock(FavoriteItemRepository.class);
        MealLogService log = mock(MealLogService.class);
        TestFavoriteItemsActivity activity = open(false, repository, log);

        activity.confirmQuickLog(favorite());
        AlertDialog dialog = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        ((EditText) dialog.findViewById(R.id.quickLogGrams)).setText("");
        assertFalse(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());

        activity.quickLog(favorite(), 0);
        verify(log, never()).logMeal(any(), anyDouble(), anyList(), any(), any(), anyLong());
    }

    @Test
    public void openedOnItsOwn_rowTapAsksToLog_notReturnResult() {
        TestFavoriteItemsActivity activity = open(false, mock(FavoriteItemRepository.class), mock(MealLogService.class));
        ListView listView = activity.findViewById(R.id.favoritesListView);
        listView.getAdapter().getView(0, null, listView).performClick();

        assertNotNull(ShadowAlertDialog.getLatestDialog());
        assertFalse(activity.isFinishing());
    }

    @Test
    public void quickLogFromMealPage_goesBackToTheMeal() {
        MealLogService log = acceptingLog();
        TestFavoriteItemsActivity activity = open(true, mock(FavoriteItemRepository.class), log);
        activity.quickLog(favorite(), 40);

        verify(log).logMeal(eq("Lunch 12:30"), eq(18.0), anyList(), isNull(), eq("lunch"), anyLong());
        assertTrue(activity.isFinishing());
        assertEquals(null, shadowOf(activity).getNextStartedActivity());
    }

    @Test
    public void quickLog_refused_staysOpenAndDoesNotCountAsUsed() {
        FavoriteItemRepository repository = mock(FavoriteItemRepository.class);
        // an unstubbed logMeal returns null: the carbs were refused
        TestFavoriteItemsActivity activity = open(false, repository, mock(MealLogService.class));
        activity.quickLog(favorite(), 40);

        verify(repository, never()).incrementUseCount(7L);
        assertFalse(activity.isFinishing());
    }

    @Test
    public void row_showsTheCarbsInTheUsualPortion() {
        FavoriteItem plain = favorite();
        plain.brand = null;
        plain.defaultPortionGrams = 0;
        FavoriteItemAdapter adapter = new FavoriteItemAdapter(
                open(false, mock(FavoriteItemRepository.class), mock(MealLogService.class)),
                java.util.Arrays.asList(favorite(), plain));

        View row = adapter.getView(0, null, null);
        assertEquals("18g carbs in 40g", text(row, R.id.favoriteCarbsTextView));
        assertEquals("Bakery\u00a0· 45.0g carbs per 100g", text(row, R.id.favoriteDetailTextView));

        adapter.getView(1, row, null); // a row being reused
        assertEquals("45.0g carbs per 100g", text(row, R.id.favoriteCarbsTextView));
        assertEquals(View.GONE, row.findViewById(R.id.favoriteDetailTextView).getVisibility());
    }

    private static String text(View row, int id) {
        return ((android.widget.TextView) row.findViewById(id)).getText().toString();
    }

    private MealLogService acceptingLog() {
        MealLogService log = mock(MealLogService.class);
        org.mockito.Mockito.when(log.logMeal(any(), anyDouble(), anyList(), any(), any(), anyLong()))
                .thenReturn(new MealSummary());
        return log;
    }

    private FavoriteItem favorite() {
        FavoriteItem item = new FavoriteItem();
        item.id = 7L;
        item.productName = "Toast";
        item.brand = "Bakery";
        item.barcode = "12345";
        item.carbsPer100g = 45.0;
        item.defaultPortionGrams = 40.0;
        return item;
    }

    public static class TestFavoriteItemsActivity extends FavoriteItemsActivity {
        static FavoriteItemRepository favoriteItemRepositoryOverride;
        static MealLogService mealLogServiceOverride;
        static long nowOverride;

        @Override
        protected MealLogService createMealLogService() {
            return mealLogServiceOverride != null ? mealLogServiceOverride : super.createMealLogService();
        }

        @Override
        protected long getCurrentTimeMillis() {
            return nowOverride > 0 ? nowOverride : super.getCurrentTimeMillis();
        }

        @Override
        protected FavoriteItemRepository createFavoriteItemRepository() {
            return favoriteItemRepositoryOverride != null
                    ? favoriteItemRepositoryOverride : super.createFavoriteItemRepository();
        }
    }
}
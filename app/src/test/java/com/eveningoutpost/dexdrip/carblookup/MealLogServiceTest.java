package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.models.Treatments;

import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

public class MealLogServiceTest extends RobolectricTestWithConfig {

    @Test
    public void logMeal_savesNothingWhenTreatmentIsRefused() {
        MealRepository repository = mock(MealRepository.class);
        TestMealLogService service = new TestMealLogService(repository);
        service.refuseTreatment = true;

        assertNull(service.logMeal("Dinner", 45, new ArrayList<>(), null, "dinner", 1L));

        verify(repository, never()).saveMeal(any());
    }

    @Test
    public void logMeal_savesZeroCarbMealWithoutTreatment() {
        MealRepository repository = mock(MealRepository.class);
        TestMealLogService service = new TestMealLogService(repository);
        service.refuseTreatment = true;

        MealSummary meal = service.logMeal("Eggs", 0, new ArrayList<>(), null, "any", 1L);

        verify(repository).saveMeal(meal);
        assertNull(meal.treatmentUuid);
    }

    @Test
    public void logMeal_savesCopiedItemsNotesAndRefreshes() {
        MealRepository repository = mock(MealRepository.class);
        TestMealLogService service = new TestMealLogService(repository);
        List<MealItem> items = new ArrayList<>();
        MealItem item = new MealItem();
        item.productName = "Toast";
        item.portionGrams = 42.0;
        item.carbsForPortion = 18.5;
        items.add(item);
        long timestamp = 1_800_000_054_000L;

        service.logMeal("Breakfast", 18.5, items, "estimated", "breakfast", timestamp);

        ArgumentCaptor<MealSummary> captor = ArgumentCaptor.forClass(MealSummary.class);
        verify(repository).saveMeal(captor.capture());
        MealSummary saved = captor.getValue();
        assertEquals("Breakfast", saved.name);
        assertEquals(18.5, saved.totalCarbs, 0.01);
        assertEquals(timestamp, saved.savedAt);
        assertEquals("estimated", saved.notes);
        assertEquals("breakfast", saved.mealTime);
        assertEquals(1, saved.itemCount);
        assertEquals("Toast", saved.items.get(0).productName);
        assertNotSame(item, saved.items.get(0));
        assertEquals("test-uuid", saved.treatmentUuid);
        assertEquals(timestamp, service.lastTreatmentTimestamp);
        assertEquals(1, service.refreshCalls);
        assertEquals(1, service.treatmentCalls);
        assertEquals("Meal: Breakfast | Toast 42g 18.5C | estimated", service.lastNote);
    }

    @Test
    public void refusesAMealOverTheLimitAndSavesNothing() {
        MealRepository repository = mock(MealRepository.class);
        TestMealLogService service = new TestMealLogService(repository);

        assertNull(service.logMeal("Typo", MealLogService.MAX_MEAL_CARBS_G + 1, new ArrayList<>(), null, "any", 1L));
        assertNull(service.logMeal("Not a number", Double.NaN, new ArrayList<>(), null, "any", 1L));

        assertEquals(0, service.treatmentCalls);
        verify(repository, never()).saveMeal(any());
    }

    @Test
    public void logsAMealExactlyAtTheLimit() {
        MealRepository repository = mock(MealRepository.class);
        TestMealLogService service = new TestMealLogService(repository);

        assertNotNull(service.logMeal("Big", MealLogService.MAX_MEAL_CARBS_G, new ArrayList<>(), null, "any", 1L));
        assertEquals(1, service.treatmentCalls);
    }

    @Test
    public void largeMealWarningStartsAbove150() {
        assertEquals(false, MealLogService.isLarge(150));
        assertEquals(true, MealLogService.isLarge(150.1));
        assertEquals(false, MealLogService.isTooLarge(400));
        assertEquals(true, MealLogService.isTooLarge(400.1));
    }

    private static class TestMealLogService extends MealLogService {
        boolean refuseTreatment;
        int treatmentCalls;
        int refreshCalls;
        long lastTreatmentTimestamp;
        String lastNote;

        TestMealLogService(MealRepository mealRepository) {
            super(mealRepository);
        }

        @Override
        protected Treatments createTreatment(double carbs, long timestamp, String note) {
            treatmentCalls++;
            lastTreatmentTimestamp = timestamp;
            lastNote = note;
            if (refuseTreatment) {
                return null;
            }
            Treatments treatment = new Treatments();
            treatment.uuid = "test-uuid";
            return treatment;
        }

        @Override
        protected void refreshCharts() {
            refreshCalls++;
        }
    }
}
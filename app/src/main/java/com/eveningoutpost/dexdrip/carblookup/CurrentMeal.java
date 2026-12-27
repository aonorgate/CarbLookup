package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.carblookup.utils.CarbLookupCalculator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

class CurrentMeal {
    private final List<MealItem> items = new ArrayList<>();
    private int editingItemIndex = -1;

    List<MealItem> getItems() {
        return items;
    }

    boolean isEmpty() {
        return items.isEmpty();
    }

    void beginNewItem() {
        editingItemIndex = -1;
    }

    boolean beginEditItem(int position) {
        if (position < 0 || position >= items.size()) {
            return false;
        }
        editingItemIndex = position;
        return true;
    }

    MealItem getItem(int position) {
        if (position < 0 || position >= items.size()) {
            return null;
        }
        return items.get(position);
    }

    boolean addOrUpdate(MealItem item) {
        if (editingItemIndex >= 0 && editingItemIndex < items.size()) {
            items.set(editingItemIndex, item);
            editingItemIndex = -1;
            return true;
        }
        items.add(item);
        return false;
    }

    void add(MealItem item) {
        items.add(item);
    }

    MealItem remove(int position) {
        if (position < 0 || position >= items.size()) {
            return null;
        }
        MealItem removedItem = items.remove(position);
        if (editingItemIndex == position) {
            editingItemIndex = -1;
        } else if (editingItemIndex > position) {
            editingItemIndex--;
        }
        return removedItem;
    }

    void addAll(List<MealItem> newItems) {
        if (newItems != null && !newItems.isEmpty()) {
            items.addAll(newItems);
        }
    }

    /** Whether these foods are all in the meal, in the same portions. */
    boolean contains(List<MealItem> foods) {
        return positionsOf(foods) != null;
    }

    void removeAll(List<MealItem> foods) {
        List<Integer> positions = positionsOf(foods);
        if (positions == null) {
            return;
        }
        positions.sort(Collections.reverseOrder());
        for (int position : positions) {
            remove(position);
        }
    }

    private List<Integer> positionsOf(List<MealItem> foods) {
        List<Integer> positions = new ArrayList<>();
        for (MealItem food : foods) {
            int found = -1;
            for (int i = 0; i < items.size() && found < 0; i++) {
                if (!positions.contains(i) && same(items.get(i), food)) {
                    found = i;
                }
            }
            if (found < 0) {
                return null;
            }
            positions.add(found);
        }
        return positions;
    }

    private static boolean same(MealItem a, MealItem b) {
        return Objects.equals(a.productName, b.productName) && Objects.equals(a.barcode, b.barcode)
                && Math.abs(a.portionGrams - b.portionGrams) < 0.05
                && Math.abs(a.carbsForPortion - b.carbsForPortion) < 0.05;
    }

    void clear() {
        items.clear();
        editingItemIndex = -1;
    }

    int editingItemIndex() {
        return editingItemIndex;
    }

    void restore(List<MealItem> savedItems, int savedEditingItemIndex) {
        items.clear();
        addAll(savedItems);
        editingItemIndex = savedEditingItemIndex < items.size() ? savedEditingItemIndex : -1;
    }

    void cancelEdit() {
        editingItemIndex = -1;
    }

    double totalCarbs() {
        return CarbLookupCalculator.totalMealCarbs(items);
    }
}
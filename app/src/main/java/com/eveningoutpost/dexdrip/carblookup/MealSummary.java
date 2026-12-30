package com.eveningoutpost.dexdrip.carblookup;

import com.eveningoutpost.dexdrip.carblookup.model.MealItem;

import java.util.ArrayList;
import java.util.List;

public class MealSummary {
    public long id;
    public String name;
    public double totalCarbs;
    public long savedAt;
    public String treatmentUuid;
    public String notes;
    public String mealTime = "any";
    /** The carbs were a guess, see {@link Estimated}. */
    public boolean estimated;
    public int itemCount;
    public List<MealItem> items;

    /** e.g. "35.7" or "~35.7". */
    String carbsText() {
        return Estimated.mark(estimated) + FavoriteQuickLog.number(totalCarbs);
    }

    public MealSummary() {
        this.items = new ArrayList<>();
    }

    public MealSummary(String name, double totalCarbs) {
        this.name = name;
        this.totalCarbs = totalCarbs;
        this.savedAt = System.currentTimeMillis();
        this.items = new ArrayList<>();
    }
}

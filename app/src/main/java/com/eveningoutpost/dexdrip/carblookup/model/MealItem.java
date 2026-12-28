package com.eveningoutpost.dexdrip.carblookup.model;

public class MealItem {
    public String productName;
    public String brand;
    public String barcode;
    public double carbsPer100g;
    public double portionGrams;
    public double portionSizeGrams; // one portion; 0 when not known
    public double carbsForPortion;
    public int giEstimate;
    public double glEstimate;
    public long favoriteId;
}
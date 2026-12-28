package com.eveningoutpost.dexdrip.carblookup;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.api.ProductData;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbItem;

import java.util.Collections;
import java.util.List;

/** Products found online, below any common foods that match. Headings, as text, only when there are common foods. */
class FoodSearchResultAdapter extends ArrayAdapter<Object> {
    private List<StandardCarbItem> commonFoods = Collections.emptyList();
    private List<ProductData.Product> products = Collections.emptyList();

    FoodSearchResultAdapter(@NonNull Context context) {
        super(context, 0);
    }

    void setProducts(List<ProductData.Product> found) {
        products = found != null ? found : Collections.emptyList();
        showRows();
    }

    void setCommonFoods(List<StandardCarbItem> found) {
        commonFoods = found != null ? found : Collections.emptyList();
        showRows();
    }

    private void showRows() {
        setNotifyOnChange(false);
        clear();
        if (!commonFoods.isEmpty()) {
            add(getContext().getString(R.string.carblookup_common_foods));
            addAll(commonFoods);
            if (!products.isEmpty()) {
                add(getContext().getString(R.string.carblookup_online_results));
            }
        }
        addAll(products);
        notifyDataSetChanged();
    }

    @Override
    public boolean areAllItemsEnabled() {
        return false;
    }

    @Override
    public boolean isEnabled(int position) {
        return !(getItem(position) instanceof String);
    }

    @Override
    public int getViewTypeCount() {
        return 2;
    }

    @Override
    public int getItemViewType(int position) {
        return isEnabled(position) ? 0 : 1;
    }

    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        if (!isEnabled(position)) {
            TextView heading = (TextView) (convertView != null ? convertView
                    : LayoutInflater.from(getContext()).inflate(R.layout.carblookup_list_heading, parent, false));
            heading.setText((String) getItem(position));
            return heading;
        }
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(getContext()).inflate(R.layout.item_food_search_result, parent, false);
        }
        TextView name = view.findViewById(R.id.foodSearchNameTextView);
        TextView brand = view.findViewById(R.id.foodSearchBrandTextView);
        TextView carbs = view.findViewById(R.id.foodSearchCarbsTextView);

        if (getItem(position) instanceof StandardCarbItem) {
            StandardCarbItem food = (StandardCarbItem) getItem(position);
            name.setText(food.name);
            brand.setText(food.category.label());
            brand.setVisibility(View.VISIBLE);
            carbs.setText(getContext().getString(R.string.carblookup_standard_food_carbs_unit_format,
                    food.carbsPer100PortionUnits(), food.portionUnit));
            return view;
        }
        ProductData.Product product = (ProductData.Product) getItem(position);
        name.setText(displayName(product));
        String brandText = product.brands != null ? product.brands.trim() : "";
        brand.setText(brandText);
        brand.setVisibility(brandText.isEmpty() ? View.GONE : View.VISIBLE);
        if (product.hasCarbs() && product.nutriments.carbohydrates100g > 0.0) {
            carbs.setText(getContext().getString(R.string.carblookup_food_search_carbs_format,
                    product.nutriments.carbohydrates100g));
        } else {
            carbs.setText(R.string.carblookup_food_search_carbs_unknown);
        }
        return view;
    }

    private String displayName(ProductData.Product product) {
        if (product.productName != null && !product.productName.trim().isEmpty()) {
            return product.productName;
        }
        if (product.productNameEn != null && !product.productNameEn.trim().isEmpty()) {
            return product.productNameEn;
        }
        return getContext().getString(R.string.carblookup_manual_item_name);
    }
}

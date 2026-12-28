package com.eveningoutpost.dexdrip.carblookup;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.api.FoodDbSource;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbCategory;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbCategoryAdapter;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbItem;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbItemAdapter;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbRepository;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbSearch;
import com.eveningoutpost.dexdrip.models.JoH;

import java.util.List;

/**
 * Everyday foods in groups, with a search over all of them. Opens the product page for the food
 * picked, and hands what was entered there back to the page that opened this one.
 */
public class CommonFoodsActivity extends AppCompatActivity {

    private static final String STATE_GROUP = "common_foods_group";
    static final int REQUEST_FOOD = 1;
    static final int REQUEST_ONLINE = 2;

    private FoodDbSource source;
    private List<StandardCarbItem> foods;
    private StandardCarbCategory group; // the one open, or null
    private EditText searchBox;
    private View searchRow;
    private View clearButton;
    private ListView list;
    private View noneView;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_common_foods);
        JoH.fixActionBar(this);
        source = createFoodDbSource();
        foods = StandardCarbRepository.forSource(source);
        searchBox = findViewById(R.id.commonFoodsSearch);
        searchRow = findViewById(R.id.commonFoodsSearchRow);
        clearButton = findViewById(R.id.commonFoodsClear);
        list = findViewById(R.id.commonFoodsList);
        noneView = findViewById(R.id.commonFoodsNone);

        clearButton.setOnClickListener(v -> searchBox.setText(""));
        findViewById(R.id.commonFoodsOnline).setOnClickListener(v -> startActivityForResult(
                new Intent(this, FoodSearchActivity.class).putExtra(FoodSearchActivity.EXTRA_QUERY, query()),
                REQUEST_ONLINE));
        list.setOnItemClickListener((parent, view, position, id) -> pick(parent.getItemAtPosition(position)));
        if (savedInstanceState != null && savedInstanceState.getString(STATE_GROUP) != null) {
            group = StandardCarbCategory.valueOf(savedInstanceState.getString(STATE_GROUP));
        }
        show();
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(final CharSequence s, final int start, final int count, final int after) {
            }

            @Override
            public void onTextChanged(final CharSequence s, final int start, final int before, final int count) {
            }

            @Override
            public void afterTextChanged(final Editable s) {
                show();
            }
        });
    }

    protected FoodDbSource createFoodDbSource() {
        return FoodDbSource.current();
    }

    @Override
    protected void onSaveInstanceState(@NonNull final Bundle outState) {
        super.onSaveInstanceState(outState);
        if (group != null) outState.putString(STATE_GROUP, group.name());
    }

    private String query() {
        return searchBox.getText().toString().trim();
    }

    /** One group's foods, what the search finds, or the groups. */
    private void show() {
        final String query = query();
        setTitle(group != null ? group.label() : getString(R.string.carblookup_common_foods));
        searchRow.setVisibility(group == null ? View.VISIBLE : View.GONE);
        clearButton.setVisibility(searchBox.length() > 0 ? View.VISIBLE : View.GONE);
        boolean none = false;
        if (group != null) {
            list.setAdapter(new StandardCarbItemAdapter(this,
                    StandardCarbRepository.forSourceAndCategory(source, group), false));
        } else if (query.isEmpty()) {
            list.setAdapter(new StandardCarbCategoryAdapter(this,
                    StandardCarbRepository.categoriesForSource(source), source));
        } else {
            final List<StandardCarbItem> found = StandardCarbSearch.find(foods, query);
            none = found.isEmpty();
            list.setAdapter(new StandardCarbItemAdapter(this, found, true));
            ((TextView) findViewById(R.id.commonFoodsNoneText)).setText(
                    getString(R.string.carblookup_common_foods_none_format, query));
            ((Button) findViewById(R.id.commonFoodsOnline)).setText(
                    getString(R.string.carblookup_search_online_format, query));
        }
        noneView.setVisibility(none ? View.VISIBLE : View.GONE);
        list.setVisibility(none ? View.GONE : View.VISIBLE);
    }

    private void pick(final Object row) {
        if (row instanceof StandardCarbCategory) {
            hideKeyboard();
            group = (StandardCarbCategory) row;
            show();
        } else if (row instanceof StandardCarbItem) {
            hideKeyboard();
            startActivityForResult(ProductDetailContract.forStandardCarbItem(this, (StandardCarbItem) row), REQUEST_FOOD);
        }
    }

    private void hideKeyboard() {
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(searchBox.getWindowToken(), 0);
    }

    /** From a group to the groups, from a search to the groups, and then out. */
    @Override
    public void onBackPressed() {
        if (group != null) {
            group = null;
            show();
        } else if (searchBox.length() > 0) {
            searchBox.setText("");
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onActivityResult(final int requestCode, final int resultCode, final Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return; // back to where they were looking
        if (requestCode == REQUEST_FOOD) {
            setResult(RESULT_OK, data);
            finish();
        } else if (requestCode == REQUEST_ONLINE) {
            final String barcode = data.getStringExtra(FoodSearchActivity.EXTRA_BARCODE);
            if (barcode != null && !barcode.trim().isEmpty()) {
                startActivityForResult(ProductDetailContract.forBarcode(this, barcode), REQUEST_FOOD);
            }
        }
    }
}

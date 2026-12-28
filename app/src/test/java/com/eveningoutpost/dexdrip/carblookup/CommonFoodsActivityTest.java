package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.api.FoodDbSource;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbCategory;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbItem;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbRepository;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbSearch;

import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowActivity;

import java.util.List;

public class CommonFoodsActivityTest extends RobolectricTestWithConfig {

    private static ListView list(final Activity activity) {
        return activity.findViewById(R.id.commonFoodsList);
    }

    private static void search(final Activity activity, final String text) {
        ((EditText) activity.findViewById(R.id.commonFoodsSearch)).setText(text);
    }

    private static String rowText(final Activity activity, final int row, final int id) {
        return ((TextView) list(activity).getAdapter().getView(row, null, list(activity)).findViewById(id)).getText().toString();
    }

    private static void tap(final Activity activity, final Object wanted) {
        for (int i = 0; i < list(activity).getAdapter().getCount(); i++) {
            final Object row = list(activity).getAdapter().getItem(i);
            if (row == wanted || row instanceof StandardCarbItem && ((StandardCarbItem) row).name.equals(wanted)) {
                shadowOf(list(activity)).performItemClick(i);
                return;
            }
        }
        throw new AssertionError("not listed: " + wanted);
    }

    private static List<StandardCarbItem> find(final String text) {
        return StandardCarbSearch.find(StandardCarbRepository.forSource(FoodDbSource.US), text);
    }

    @Test
    public void groupThenFoodThenItsPortionGoesBackToTheOpener() {
        final TestCommonFoodsActivity activity = Robolectric.buildActivity(TestCommonFoodsActivity.class).setup().get();
        assertThat(rowText(activity, 0, R.id.standardFoodCategoryNameTextView)).isEqualTo("Starches, grains & breads");
        assertThat(rowText(activity, 0, R.id.standardFoodCategoryCountTextView)).isEqualTo("20 items");
        tap(activity, StandardCarbCategory.DAIRY);
        assertThat(activity.getTitle().toString()).isEqualTo("Dairy & alternatives");
        tap(activity, "2% milk");
        final ShadowActivity.IntentForResult product = shadowOf(activity).getNextStartedActivityForResult();
        assertThat(product.intent.getStringExtra(ProductDetailActivity.EXTRA_PORTION_UNIT)).isEqualTo("ml");
        assertThat(product.intent.getDoubleExtra(ProductDetailActivity.EXTRA_PORTION_SIZE_GRAMS, 0))
                .isEqualTo(product.intent.getDoubleExtra(ProductDetailActivity.EXTRA_PORTION_GRAMS, -1));

        activity.onActivityResult(product.requestCode, Activity.RESULT_CANCELED, null);
        assertThat(activity.isFinishing()).isFalse();
        final Intent data = new Intent().putExtra("chosen", true);
        activity.onActivityResult(product.requestCode, Activity.RESULT_OK, data);
        assertThat(activity.isFinishing()).isTrue();
        assertThat(shadowOf(activity).getResultIntent()).isSameInstanceAs(data);
    }

    @Test
    public void searchShowsGroupAndPortionsAndBackKeepsIt() {
        final ActivityController<TestCommonFoodsActivity> first = Robolectric.buildActivity(TestCommonFoodsActivity.class).setup();
        search(first.get(), "2% mi");
        final Bundle state = new Bundle();
        first.saveInstanceState(state).pause().stop().destroy();
        final TestCommonFoodsActivity activity = Robolectric.buildActivity(TestCommonFoodsActivity.class).setup(state).get();
        assertThat(rowText(activity, 0, R.id.standardFoodNameTextView)).isEqualTo("2% milk");
        assertThat(rowText(activity, 0, R.id.standardFoodGroupTextView)).isEqualTo("Dairy & alternatives");
        assertThat(rowText(activity, 0, R.id.standardFoodCarbsTextView)).isEqualTo("4.8g carbs per 100ml");
        assertThat(rowText(activity, 0, R.id.standardFoodPortionsTextView).replace('\u00a0', ' '))
                .isEqualTo("Small 100ml · Medium 200ml · Large 300ml");
        activity.onBackPressed();
        assertThat(list(activity).getAdapter().getItem(0)).isInstanceOf(StandardCarbCategory.class);
        activity.onBackPressed();
        assertThat(activity.isFinishing()).isTrue();
    }

    @Test
    public void nothingFoundOffersTheOnlineSearch() {
        final TestCommonFoodsActivity activity = Robolectric.buildActivity(TestCommonFoodsActivity.class).setup().get();
        search(activity, " zzz bar ");
        assertThat(activity.findViewById(R.id.commonFoodsNone).getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(list(activity).getVisibility()).isEqualTo(View.GONE);
        activity.findViewById(R.id.commonFoodsOnline).performClick();
        final ShadowActivity.IntentForResult online = shadowOf(activity).getNextStartedActivityForResult();
        assertThat(online.intent.getStringExtra(FoodSearchActivity.EXTRA_QUERY)).isEqualTo("zzz bar");
        activity.onActivityResult(online.requestCode, Activity.RESULT_OK,
                new Intent().putExtra(FoodSearchActivity.EXTRA_BARCODE, "5000"));
        assertThat(shadowOf(activity).getNextStartedActivityForResult().intent
                .getStringExtra(ProductDetailActivity.EXTRA_BARCODE)).isEqualTo("5000");
        search(activity, "rice");
        assertThat(activity.findViewById(R.id.commonFoodsNone).getVisibility()).isEqualTo(View.GONE);
    }

    @Test
    public void searchMatchesPartsWordsAccentsAndGroups() {
        assertThat(find("  ").size()).isEqualTo(0);
        assertThat(find("RICE").get(0).name).startsWith("Rice");
        assertThat(find("cooked rice")).isNotEmpty(); // any order
        assertThat(find("ric\u00e9 cook").size()).isEqualTo(find("rice cook").size());
        assertThat(find("ilk")).isNotEmpty(); // part of a word
        final long dairy = StandardCarbRepository.forSource(FoodDbSource.US).stream()
                .filter(food -> food.category == StandardCarbCategory.DAIRY).count();
        assertThat(find("dairy alternatives").stream()
                .filter(food -> food.category == StandardCarbCategory.DAIRY).count()).isEqualTo(dairy);
        assertThat(find("rice zzz")).isEmpty();
    }

    public static class TestCommonFoodsActivity extends CommonFoodsActivity {
        @Override
        protected FoodDbSource createFoodDbSource() {
            return FoodDbSource.US;
        }
    }
}

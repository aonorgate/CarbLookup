package com.eveningoutpost.dexdrip.carblookup;

import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.DAY;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.MINUTE;
import static com.eveningoutpost.dexdrip.carblookup.MealHistoryFixture.RAPID;
import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.PhoneKeypadInputActivity;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.carblookup.api.FoodDbSource;
import com.eveningoutpost.dexdrip.carblookup.db.CarbLookupDatabase;
import com.eveningoutpost.dexdrip.carblookup.db.MealRepository;
import com.eveningoutpost.dexdrip.carblookup.model.MealItem;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbItem;
import com.eveningoutpost.dexdrip.carblookup.standard.StandardCarbRepository;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowToast;

import java.util.List;

public class SnackLogActivityTest extends RobolectricTestWithConfig {

    private final long now = JoH.tsl();
    private CarbLookupDatabase database;

    @Before
    public void setUpHistory() {
        MealHistoryFixture.reset();
        ShadowAlertDialog.reset();
        database = CarbLookupDatabase.createInMemoryInstance(RuntimeEnvironment.getApplication());
        TestSnackLogActivity.repository = new MealRepository(database);
        for (int day = 1; day <= 2; day++) {
            TestSnackLogActivity.repository.saveMeal(MealHistoryFixture.meal("snack", now - day * DAY,
                    MealHistoryFixture.item("Biscuit", 10)));
        }
    }

    @After
    public void closeDatabase() {
        MealHistoryFixture.restore();
        database.close();
    }

    private static ActivityController<TestSnackLogActivity> controller() {
        return Robolectric.buildActivity(TestSnackLogActivity.class, SnackLogActivity.intent(xdrip.getAppContext()));
    }

    private static TestSnackLogActivity open() {
        return controller().setup().get();
    }

    private static View choice(final Activity activity) {
        return ((ViewGroup) activity.findViewById(R.id.snackEarlier)).getChildAt(1); // under its heading
    }

    private static void pickBiscuit(final Activity activity) {
        choice(activity).findViewById(R.id.snackCardHeading).performClick();
    }

    private static Button log(final Activity activity) {
        return activity.findViewById(R.id.snackLogButton);
    }

    private static List<Treatments> treatments() {
        return new Select().from(Treatments.class).orderBy("timestamp asc").execute();
    }

    private MealSummary lastSnack() {
        final MealSummary snack = TestSnackLogActivity.repository.getMealsWithItemsSince(0).get(0);
        assertThat(snack.mealTime).isEqualTo("snack");
        return snack;
    }

    @Test
    public void earlierSnackLogsInTwoTapsAndOnlyOnce() {
        final TestSnackLogActivity activity = open();
        assertThat(log(activity).isEnabled()).isFalse();
        assertThat(log(activity).getText().toString()).isEqualTo("Choose a snack");
        pickBiscuit(activity);
        assertThat(log(activity).getText().toString()).isEqualTo("Log 10 g");
        assertThat(treatments()).isEmpty();

        log(activity).performClick();
        log(activity).performClick();

        assertThat(treatments()).hasSize(1);
        assertThat(treatments().get(0).carbs).isEqualTo(10.0);
        assertThat(treatments().get(0).insulin).isEqualTo(0.0);
        assertThat(TestSnackLogActivity.repository.getAllMeals()).hasSize(3);
        assertThat(lastSnack().items.get(0).productName).isEqualTo("Biscuit");
        assertThat(activity.isFinishing()).isTrue();
        assertThat(shadowOf(activity).getNextStartedActivity()).isNull(); // not the xDrip chart
    }

    @Test
    public void portionCanBeChanged() {
        final TestSnackLogActivity activity = open();
        pickBiscuit(activity);
        final EditText amount = activity.findViewById(R.id.snackItemAmount);
        assertThat(amount.getText().toString()).isEqualTo("20");
        amount.setText("");
        assertThat(log(activity).isEnabled()).isFalse();
        amount.setText("30");
        assertThat(log(activity).getText().toString()).isEqualTo("Log 15 g");
        log(activity).performClick();
        assertThat(lastSnack().items.get(0).portionGrams).isEqualTo(30.0);
        assertThat(lastSnack().totalCarbs).isEqualTo(15.0);
    }

    @Test
    public void secondTapTakesTheSnackOffAgain() {
        final TestSnackLogActivity activity = open();
        pickBiscuit(activity);
        pickBiscuit(activity);
        assertThat(((ViewGroup) choice(activity).findViewById(R.id.snackCardItems)).getChildCount()).isEqualTo(0);
        assertThat(choice(activity).isSelected()).isFalse();
        assertThat(log(activity).isEnabled()).isFalse();
    }

    @Test
    public void carbsAloneNeedNoFood() {
        final TestSnackLogActivity activity = open();
        ((EditText) activity.findViewById(R.id.snackCarbsEditText)).setText("12.5");
        TimeButtonFixture.step(activity, R.id.timeStepperBackHour);
        log(activity).performClick();
        final AlertDialog question = ShadowAlertDialog.getLatestAlertDialog(); // yesterday, just after midnight
        if (question != null) question.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertThat(lastSnack().totalCarbs).isEqualTo(12.5);
        assertThat(lastSnack().items).isEmpty();
        assertThat(Math.abs(treatments().get(0).timestamp - (now - 60 * MINUTE))).isLessThan(MINUTE);
    }

    @Test
    public void typedCarbsAddToAChosenSnack() {
        final TestSnackLogActivity activity = open();
        pickBiscuit(activity);
        ((EditText) activity.findViewById(R.id.snackCarbsEditText)).setText("5");
        assertThat(log(activity).getText().toString()).isEqualTo("Log 15 g");
        log(activity).performClick();
        double itemCarbs = 0;
        for (final MealItem item : lastSnack().items) itemCarbs += item.carbsForPortion;
        assertThat(itemCarbs).isEqualTo(15.0);
        assertThat(lastSnack().totalCarbs).isEqualTo(15.0);
    }

    @Test
    public void insulinIsOptionalAndItsOwnTreatment() {
        MealHistoryFixture.dose(now - 5 * MINUTE, 4, RAPID);
        final TestSnackLogActivity activity = open();
        final TextView already = activity.findViewById(R.id.alreadyLoggedTextView);
        assertThat(already.getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(already.getText().toString()).startsWith("Already logged: 4 U at ");
        pickBiscuit(activity);
        activity.findViewById(R.id.snackInsulinButton).performClick();
        final Intent popup = shadowOf(activity).getNextStartedActivityForResult().intent;
        assertThat(popup.hasExtra(PhoneKeypadInputActivity.EXTRA_DOSE_UNITS)).isFalse();
        shadowOf(activity).receiveResult(popup, Activity.RESULT_OK, new Intent()
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_INSULINS, new String[]{RAPID})
                .putExtra(PhoneKeypadInputActivity.EXTRA_DOSE_UNITS, new double[]{2}));
        assertThat(((Button) activity.findViewById(R.id.snackInsulinButton)).getText().toString()).isEqualTo("2 U " + RAPID);
        log(activity).performClick();
        assertThat(treatments()).hasSize(3);
        assertThat(treatments().get(1).carbs).isEqualTo(10.0);
        assertThat(treatments().get(2).insulin).isEqualTo(2.0);
    }

    @Test
    public void sameSizeChecksAsTheMealPage() {
        final TestSnackLogActivity activity = open();
        final EditText carbs = activity.findViewById(R.id.snackCarbsEditText);
        carbs.setText("401");
        log(activity).performClick();
        assertThat(treatments()).isEmpty();
        carbs.setText("160");
        log(activity).performClick();
        assertThat(treatments()).isEmpty();
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertThat(treatments()).hasSize(1);
    }

    @Test
    public void survivesRotation() {
        final ActivityController<TestSnackLogActivity> first = controller().setup();
        pickBiscuit(first.get());
        ((EditText) first.get().findViewById(R.id.snackItemAmount)).setText("40");
        final Bundle state = new Bundle();
        first.saveInstanceState(state);
        final TestSnackLogActivity activity = controller().setup(state).get();
        assertThat(((EditText) activity.findViewById(R.id.snackItemAmount)).getText().toString()).isEqualTo("40");
        assertThat(log(activity).getText().toString()).isEqualTo("Log 20 g");
        assertThat(choice(activity).isSelected()).isTrue();
    }

    @Test
    public void estimatedCarbsAreMarkedOnTheButtonInTheMealAndInTheNote() {
        final ActivityController<TestSnackLogActivity> first = controller().setup();
        pickBiscuit(first.get());
        first.get().findViewById(R.id.estimatedButton).performClick();
        assertThat(log(first.get()).getText().toString()).isEqualTo("Log ~10 g");
        final Bundle state = new Bundle();
        first.saveInstanceState(state);
        final TestSnackLogActivity activity = controller().setup(state).get();
        assertThat(log(activity).getText().toString()).isEqualTo("Log ~10 g");
        log(activity).performClick();
        assertThat(lastSnack().estimated).isTrue();
        assertThat(treatments().get(0).carbs).isEqualTo(10.0); // in full
        assertThat(Estimated.in(treatments().get(0).notes)).isTrue();
    }

    @Test
    public void changingTheAmountShowsOnItsCard() {
        final MealItem biscuit = MealHistoryFixture.item("Biscuit", 10);
        biscuit.portionSizeGrams = biscuit.portionGrams;
        TestSnackLogActivity.repository.saveMeal(MealHistoryFixture.meal("snack", now - 1000, biscuit));
        final TestSnackLogActivity activity = open();
        pickBiscuit(activity);
        activity.findViewById(R.id.portionPlusButton).performClick();
        assertThat(((TextView) choice(activity).findViewById(R.id.snackCardCarbs)).getText().toString()).isEqualTo("15 g");
        assertThat(log(activity).getText().toString()).isEqualTo("Log 15 g");
    }

    @Test
    public void otherAmountOpensAndIsTakenOffAgain() {
        final TestSnackLogActivity activity = open();
        assertThat(activity.findViewById(R.id.snackOtherCard).getVisibility()).isEqualTo(View.GONE);
        activity.findViewById(R.id.snackOtherButton).performClick();
        assertThat(activity.findViewById(R.id.snackOtherCard).getVisibility()).isEqualTo(View.VISIBLE);
        ((EditText) activity.findViewById(R.id.snackCarbsEditText)).setText("12");
        assertThat(log(activity).getText().toString()).isEqualTo("Log 12 g");
        activity.findViewById(R.id.snackOtherRemove).performClick();
        assertThat(activity.findViewById(R.id.snackOtherCard).getVisibility()).isEqualTo(View.GONE);
        assertThat(log(activity).isEnabled()).isFalse();
    }

    @Test
    public void cancelInTheTimeBoxPutsTheTimeBack() {
        final TestSnackLogActivity activity = open();
        final AlertDialog box = TimeButtonFixture.open(activity);
        box.findViewById(R.id.timeStepperBackHour).performClick();
        assertThat(((TextView) activity.findViewById(R.id.windowTimeButton)).getText().toString()).isNotEqualTo("Now");
        TimeButtonFixture.close(box, AlertDialog.BUTTON_NEGATIVE);
        assertThat(((TextView) activity.findViewById(R.id.windowTimeButton)).getText().toString()).isEqualTo("Now");
        TimeButtonFixture.step(activity, R.id.timeStepperBack); // and it opens again
        assertThat(((TextView) activity.findViewById(R.id.windowTimeButton)).getText().toString()).isNotEqualTo("Now");
    }

    private static Intent food(final String name, final double grams, final double size) {
        final Intent data = new Intent();
        ProductDetailContract.putProductResult(data, name, null, "123", 50, grams, grams / 2);
        if (size > 0) data.putExtra(ProductDetailActivity.EXTRA_PORTION_SIZE_GRAMS, size);
        return data;
    }

    private static ViewGroup rows(final Activity activity) {
        return activity.findViewById(R.id.snackAdded);
    }

    @Test
    public void searchedFoodJoinsTheSnackAndIsOnlyLoggedByLog() {
        final TestSnackLogActivity activity = open();
        activity.findViewById(R.id.snackSearchButton).performClick();
        final ShadowActivity.IntentForResult search = shadowOf(activity).getNextStartedActivityForResult();
        assertThat(search.intent.getComponent().getClassName()).isEqualTo(FoodSearchActivity.class.getName());
        activity.onActivityResult(search.requestCode, Activity.RESULT_OK,
                new Intent().putExtra(FoodSearchActivity.EXTRA_BARCODE, "123"));
        final ShadowActivity.IntentForResult product = shadowOf(activity).getNextStartedActivityForResult();
        assertThat(product.intent.getStringExtra(ProductDetailActivity.EXTRA_BARCODE)).isEqualTo("123");
        assertThat(product.intent.getBooleanExtra(ProductDetailActivity.EXTRA_FOR_SNACK, false)).isTrue();

        activity.onActivityResult(product.requestCode, Activity.RESULT_CANCELED, null);
        assertThat(rows(activity).getChildCount()).isEqualTo(0);
        activity.onActivityResult(product.requestCode, Activity.RESULT_OK, food("Crisps", 25, 25));
        assertThat(treatments()).isEmpty();
        assertThat(log(activity).getText().toString()).isEqualTo("Log 12.5 g");
        ((EditText) activity.findViewById(R.id.portionNumberEditText)).setText("2");
        assertThat(((EditText) activity.findViewById(R.id.snackItemAmount)).getText().toString()).isEqualTo("50");
        log(activity).performClick();
        assertThat(treatments()).hasSize(1);
        assertThat(treatments().get(0).carbs).isEqualTo(25.0);
        assertThat(lastSnack().items.get(0).portionSizeGrams).isEqualTo(25.0);
        assertThat(lastSnack().items.get(0).portionGrams).isEqualTo(50.0);
    }

    @Test
    public void commonFoodFromSearchOpensItsPortionPage() {
        final TestSnackLogActivity activity = open();
        activity.findViewById(R.id.snackSearchButton).performClick();
        final ShadowActivity.IntentForResult search = shadowOf(activity).getNextStartedActivityForResult();
        assertThat(search.intent.getBooleanExtra(FoodSearchActivity.EXTRA_WITH_COMMON_FOODS, false)).isTrue();
        final StandardCarbItem food = StandardCarbRepository.forSource(FoodDbSource.current()).get(0);
        activity.onActivityResult(search.requestCode, Activity.RESULT_OK,
                new Intent().putExtra(FoodSearchActivity.EXTRA_COMMON_FOOD, food.name));
        final Intent page = shadowOf(activity).getNextStartedActivityForResult().intent;
        assertThat(page.getStringExtra(ProductDetailActivity.EXTRA_PRODUCT_NAME)).isEqualTo(food.name);
        assertThat(page.getBooleanExtra(ProductDetailActivity.EXTRA_STANDARD_CARB_ITEM, false)).isTrue();
        assertThat(page.getBooleanExtra(ProductDetailActivity.EXTRA_FOR_SNACK, false)).isTrue();
    }

    @Test
    public void sameFoodTwiceIsTwoCardsBesideAnEarlierSnackAndTypedCarbs() {
        final ActivityController<TestSnackLogActivity> first = controller().setup();
        pickBiscuit(first.get());
        first.get().onActivityResult(3, Activity.RESULT_OK, food("Crisps", 20, 0));
        first.get().onActivityResult(3, Activity.RESULT_OK, food("Crisps", 20, 0));
        ((EditText) rows(first.get()).getChildAt(1).findViewById(R.id.snackItemAmount)).setText("40");
        ((EditText) first.get().findViewById(R.id.snackCarbsEditText)).setText("5");
        assertThat(choice(first.get()).findViewById(R.id.snackCardRemove).getVisibility()).isEqualTo(View.GONE);

        // away in the camera, and the app is closed to free memory
        final Bundle state = new Bundle();
        first.saveInstanceState(state).pause().stop().destroy();
        final TestSnackLogActivity activity = controller().setup(state).get();
        assertThat(rows(activity).getChildCount()).isEqualTo(2);
        assertThat(choice(activity).isSelected()).isTrue();
        assertThat(log(activity).getText().toString()).isEqualTo("Log 45 g");
        rows(activity).getChildAt(0).findViewById(R.id.snackCardRemove).performClick();
        assertThat(rows(activity).getChildCount()).isEqualTo(1);
        assertThat(log(activity).getText().toString()).isEqualTo("Log 35 g");
        log(activity).performClick();
        assertThat(treatments()).hasSize(1);
        assertThat(treatments().get(0).carbs).isEqualTo(35.0);
    }

    @Test
    public void scanAsksForTheCameraAndSaysWhenItIsRefused() {
        final TestSnackLogActivity activity = open();
        activity.findViewById(R.id.snackScanButton).performClick();
        final ShadowActivity.PermissionsRequest asked = shadowOf(activity).getLastRequestedPermission();
        shadowOf(activity).clearNextStartedActivities(); // the system's own question
        assertThat(asked.requestedPermissions).asList().containsExactly(android.Manifest.permission.CAMERA);
        activity.onRequestPermissionsResult(asked.requestCode, asked.requestedPermissions,
                new int[]{android.content.pm.PackageManager.PERMISSION_DENIED});
        assertThat(ShadowToast.getTextOfLatestToast())
                .isEqualTo(activity.getString(R.string.without_camera_permission_cannot_scan_barcode));
        assertThat(shadowOf(activity).getNextStartedActivity()).isNull();

        activity.onRequestPermissionsResult(asked.requestCode, asked.requestedPermissions,
                new int[]{android.content.pm.PackageManager.PERMISSION_GRANTED});
        final ShadowActivity.IntentForResult scanner = shadowOf(activity).getNextStartedActivityForResult();
        activity.onActivityResult(scanner.requestCode, Activity.RESULT_CANCELED, null);
        assertThat(ShadowToast.getTextOfLatestToast()).isEqualTo(activity.getString(R.string.carblookup_scan_cancelled));
        activity.onActivityResult(scanner.requestCode, Activity.RESULT_OK, new Intent().putExtra("SCAN_RESULT", "5000"));
        assertThat(shadowOf(activity).getNextStartedActivityForResult().intent
                .getStringExtra(ProductDetailActivity.EXTRA_BARCODE)).isEqualTo("5000");
    }

    public static class TestSnackLogActivity extends SnackLogActivity {
        static MealRepository repository;

        @Override
        protected MealRepository createMealRepository() {
            return repository;
        }
    }
}

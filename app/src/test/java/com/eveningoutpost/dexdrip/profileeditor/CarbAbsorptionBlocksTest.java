package com.eveningoutpost.dexdrip.profileeditor;

import static com.google.common.truth.Truth.assertThat;

import android.preference.PreferenceManager;
import android.view.View;
import android.widget.EditText;

import androidx.recyclerview.widget.RecyclerView;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.Profile;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utils.settings.SettingsScreenDriver;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

/** A carb absorption rate for each time block, falling back to the all-day setting. */
public class CarbAbsorptionBlocksTest extends RobolectricTestWithConfig {

    private static final String SAVED = "saved_profile_list_json", WORKING = "saved_profile_list_json_working";

    @Before
    public void setUpProfile() {
        xdrip.setContextAlways(RuntimeEnvironment.application);
        Pref.setString("units", "mmol");
        Pref.setString("profile_carb_absorption_default", "35");
        // as saved before blocks had a rate
        save("[{\"start_min\":0,\"end_min\":1319,\"carb_ratio\":12.0,\"sensitivity\":3.0,\"absorption_rate\":0.0},"
                + "{\"start_min\":1320,\"end_min\":1439,\"carb_ratio\":14.0,\"sensitivity\":4.0}]");
    }

    @After
    public void clearProfile() {
        save("");
    }

    private static void save(final String profile) {
        Pref.setString(SAVED, profile);
        Pref.setString(WORKING, "");
        Profile.reloadPreferences();
    }

    private static long at(final int hour) {
        final Calendar time = Calendar.getInstance();
        time.set(Calendar.HOUR_OF_DAY, hour);
        time.set(Calendar.MINUTE, 30);
        return time.getTimeInMillis();
    }

    @Test
    public void olderProfile_usesTheAllDayRate_throughout() {
        assertThat(Profile.getCarbAbsorptionRate(at(12))).isEqualTo(35.0);
        assertThat(Profile.getCarbAbsorptionRate(at(22))).isEqualTo(35.0);
        assertThat(ProfileEditor.minMaxAbsorption(ProfileEditor.loadData(false), 35)).isEqualTo("35");
    }

    @Test
    public void aBlockWithItsOwnRate_usesItOnlyThen() {
        save("[{\"start_min\":360,\"end_min\":1319,\"carb_ratio\":12.0,\"sensitivity\":3.0},"
                + "{\"start_min\":1320,\"end_min\":359,\"carb_ratio\":14.0,\"sensitivity\":4.0,\"absorption_rate\":20.0}]");

        assertThat(Profile.getCarbAbsorptionRate(at(12))).isEqualTo(35.0);
        assertThat(Profile.getCarbAbsorptionRate(at(22))).isEqualTo(20.0);
        assertThat(Profile.getCarbAbsorptionRate(at(3))).isEqualTo(20.0); // past midnight
        assertThat(ProfileEditor.minMaxAbsorption(ProfileEditor.loadData(false), 35)).isEqualTo("20 - 35");
    }

    @Test
    public void convertingUnits_leavesTheRate() {
        save("[{\"start_min\":0,\"end_min\":1439,\"carb_ratio\":12.0,\"sensitivity\":3.0,\"absorption_rate\":20.0}]");

        ProfileEditor.convertData(18.0182);
        ProfileEditor.convertData(1 / 18.0182);

        assertThat(ProfileEditor.loadData(false).get(0).absorption_rate).isEqualTo(20.0);
    }

    @Test
    public void aapsImport_keepsTheRatesSetHere() {
        final ProfileItem day = new ProfileItem(0, 1319, 12, 3), night = new ProfileItem(1320, 1439, 12, 3, 20);
        final ProfileItem noon = new ProfileItem(720, 721, 9, 2), late = new ProfileItem(1400, 1401, 9, 2);

        ImportAapsProfile.keepAbsorptionRates(Collections.singletonList(noon), Arrays.asList(day, night));
        ImportAapsProfile.keepAbsorptionRates(Collections.singletonList(late), Arrays.asList(day, night));

        assertThat(noon.absorption_rate).isEqualTo(0.0);
        assertThat(late.absorption_rate).isEqualTo(20.0);
    }

    private static EditText field(final ProfileEditor editor, final int row, final int id) {
        final RecyclerView list = editor.findViewById(R.id.profile_recycler_view);
        list.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY));
        list.layout(0, 0, 1080, 2400);
        return list.findViewHolderForAdapterPosition(row).itemView.findViewById(id);
    }

    private static void type(final EditText field, final String text) {
        assertThat(field.requestFocus()).isTrue();
        field.setText(text);
    }

    @Test
    public void typedValues_areSaved_withoutPressingDone() {
        final ActivityController<ProfileEditor> page = Robolectric.buildActivity(ProfileEditor.class).setup();
        ShadowLooper.idleMainLooper();
        final ProfileEditor editor = page.get();
        final EditText rate = field(editor, 1, R.id.profileAbsorptionText);
        assertThat(rate.getText().toString()).isEmpty();
        assertThat(rate.getHint().toString()).isEqualTo("35");

        type(rate, "20");
        type(field(editor, 0, R.id.profileCarbsText), "11");
        type(field(editor, 0, R.id.profileSensText), ""); // left blank: not a value
        assertThat(editor.findViewById(R.id.profileSaveBtn).getVisibility()).isEqualTo(View.VISIBLE);
        editor.profileSaveButton(null);

        final List<ProfileItem> saved = ProfileEditor.loadData(false);
        assertThat(Pref.getString(WORKING, "")).isEmpty();
        assertThat(saved.get(0).carb_ratio).isEqualTo(11.0);
        assertThat(saved.get(0).sensitivity).isEqualTo(3.0);
        assertThat(saved.get(0).absorption_rate).isEqualTo(0.0);
        assertThat(saved.get(1).carb_ratio).isEqualTo(14.0);
        assertThat(saved.get(1).absorption_rate).isEqualTo(20.0);
    }

    @Test
    public void typedValues_areKeptAsUnsaved_whenThePageIsLeft_andUndone() {
        final ActivityController<ProfileEditor> page = Robolectric.buildActivity(ProfileEditor.class).setup();
        ShadowLooper.idleMainLooper();
        type(field(page.get(), 0, R.id.profileAbsorptionText), "20");

        page.pause();
        assertThat(Pref.getString(WORKING, "")).contains("\"absorption_rate\":20.0");
        assertThat(Pref.getString(SAVED, "")).doesNotContain("20.0");

        page.resume();
        page.get().profileUndoButton(null);
        page.pause();
        assertThat(Pref.getString(WORKING, "")).doesNotContain("\"absorption_rate\":20.0");
    }

    @Test
    public void settings_showTheLowestAndHighestRate() {
        // the driver opens Settings with what is in the app's own store
        PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.application).edit()
                .putString("profile_carb_absorption_default", "35")
                .putString(SAVED, "[{\"start_min\":0,\"end_min\":1319,\"carb_ratio\":12.0,\"sensitivity\":3.0},"
                        + "{\"start_min\":1320,\"end_min\":1439,\"carb_ratio\":14.0,\"sensitivity\":4.0,\"absorption_rate\":20.0}]")
                .commit();

        assertThat(SettingsScreenDriver.open(null).titleOf("profile_carb_absorption_default")).contains("(20 - 35g per hour)");
    }
}

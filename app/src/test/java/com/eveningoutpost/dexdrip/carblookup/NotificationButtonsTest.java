package com.eveningoutpost.dexdrip.carblookup;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Notification;
import android.content.Intent;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.utilitymodels.BgGraphBuilder;
import com.eveningoutpost.dexdrip.utilitymodels.Notifications;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class NotificationButtonsTest extends RobolectricTestWithConfig {

    private static final String COMPACT = "compact_persistent_notification";

    @Before
    public void clear() {
        MealHistoryFixture.reset();
        Pref.setBoolean(NotificationButtons.PREF_ENABLED, true);
    }

    @After
    public void resetLayout() {
        MealHistoryFixture.restore();
        Pref.setBoolean("ongoing_notification_aodchipstyle", false);
    }

    private static Notification ongoing() {
        return new Notifications().createOngoingNotification(new BgGraphBuilder(xdrip.getAppContext()), xdrip.getAppContext());
    }

    private static void assertButtons(final Notification notification) {
        assertThat(notification.actions).hasLength(3);
        final String[] labels = {"Dose", "Snack", "Meal"};
        final Class<?>[] screens = {DoseLogActivity.class, SnackLogActivity.class, CarbLookupActivity.class};
        final Set<Integer> requestCodes = new HashSet<>();
        for (int i = 0; i < 3; i++) {
            assertThat(notification.actions[i].title.toString()).isEqualTo(labels[i]);
            final Intent intent = shadowOf(notification.actions[i].actionIntent).getSavedIntent();
            assertThat(intent.getComponent().getClassName()).isEqualTo(screens[i].getName());
            assertThat(shadowOf(notification.actions[i].actionIntent).isImmutable()).isTrue();
            requestCodes.add(shadowOf(notification.actions[i].actionIntent).getRequestCode());
        }
        assertThat(requestCodes).hasSize(3);
    }

    @Test
    public void shownWithAndWithoutReadingsAndInEachStyle() {
        assertButtons(ongoing());
        MealHistoryFixture.reading(JoH.tsl() - 5 * MealHistoryFixture.MINUTE, 6);
        MealHistoryFixture.reading(JoH.tsl(), 6.2);
        assertButtons(ongoing());
        Pref.setBoolean(COMPACT, true);
        assertButtons(ongoing());
        Pref.setBoolean(COMPACT, false);
        Pref.setBoolean("ongoing_notification_aodchipstyle", true);
        assertButtons(ongoing());
    }

    @Test
    public void settingRemovesThem() {
        Pref.setBoolean(NotificationButtons.PREF_ENABLED, false);
        assertThat(ongoing().actions).isNull();
    }

    @Test
    public void mealReturnsToTheOpenMealPage() {
        final int flags = NotificationButtons.mealIntent(xdrip.getAppContext()).getFlags();
        assertThat(flags & Intent.FLAG_ACTIVITY_SINGLE_TOP).isNotEqualTo(0);
        assertThat(flags & Intent.FLAG_ACTIVITY_CLEAR_TOP).isNotEqualTo(0);
    }
}

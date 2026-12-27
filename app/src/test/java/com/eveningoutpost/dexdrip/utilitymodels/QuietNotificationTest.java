package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertThat;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Test;

public class QuietNotificationTest extends RobolectricTestWithConfig {

    private final Context context = xdrip.getAppContext();

    @After
    public void clear() {
        Pref.removeItem(QuietNotification.PREF_GLUCOSE_VIEW);
    }

    @Test
    public void glucoseIsShown_unlessTurnedOff() {
        assertThat(QuietNotification.isOn()).isFalse();
        assertThat(ongoing().getChannelId()).isNotEqualTo(NotificationChannels.QUIET_ONGOING_CHANNEL);
    }

    @Test
    public void turnedOff_onlyAQuietLineIsLeft() {
        Pref.setBoolean(QuietNotification.PREF_GLUCOSE_VIEW, false);
        final Notification quiet = ongoing();

        assertThat(quiet.getChannelId()).isEqualTo(NotificationChannels.QUIET_ONGOING_CHANNEL);
        assertThat(quiet.extras.getCharSequence(Notification.EXTRA_TITLE).toString()).isEqualTo("xDrip is running");
        assertThat(quiet.extras.getCharSequence(Notification.EXTRA_TEXT)).isNull();
        assertThat(quiet.actions).isNull();
        assertThat(quiet.contentView).isNull();
        assertThat(quiet.bigContentView).isNull();
        assertThat(quiet.visibility).isEqualTo(Notification.VISIBILITY_SECRET);
        assertThat(quiet.flags & Notification.FLAG_ONGOING_EVENT).isNotEqualTo(0);
    }

    @Test
    public void quietChannel_isSilent_andSurvivesTheChannelCleanUp() {
        Pref.setBoolean(QuietNotification.PREF_GLUCOSE_VIEW, false);
        ongoing();
        NotificationChannels.setupAllChannels();

        final android.app.NotificationChannel channel = context.getSystemService(NotificationManager.class)
                .getNotificationChannel(NotificationChannels.QUIET_ONGOING_CHANNEL);
        assertThat(channel).isNotNull();
        assertThat(channel.getImportance()).isEqualTo(NotificationManager.IMPORTANCE_LOW);
        assertThat(channel.getSound()).isNull();
        assertThat(channel.shouldVibrate()).isFalse();
    }

    private Notification ongoing() {
        return new Notifications().createOngoingNotification(new BgGraphBuilder(context), context);
    }
}

package com.eveningoutpost.dexdrip.alert;

import static com.eveningoutpost.dexdrip.models.JoH.cancelNotification;
import static com.eveningoutpost.dexdrip.models.JoH.showNotification;
import static com.eveningoutpost.dexdrip.utilitymodels.Constants.XDRIP_UPDATE_NOTIFICATION_ID;

import android.app.PendingIntent;
import android.content.Intent;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utilitymodels.UpdateActivity;
import com.eveningoutpost.dexdrip.xdrip;

import lombok.val;

/**
 * JamOrHam
 * <p>
 * Update available alert. Triggers when an update has been flagged as available
 */

public class UpdateAvailable extends BaseAlert {

    private static final String TAG = UpdateAvailable.class.getSimpleName();

    public static final String XDRIP_UPDATE_NOTIFICATION_PENDING = "xdrip-update-notification-pending";
    public static final String XDRIP_UPDATE_RATELIMIT = "xdrip-update-notification-ratelimit";

    public UpdateAvailable() {
        super("Update Available", When.ChargeChange, When.ScreenOn);
    }

    @Override
    public boolean activate() {
        val context = xdrip.getAppContext();
        val notificationId = XDRIP_UPDATE_NOTIFICATION_ID;
        cancelNotification(notificationId);

        val intent = new Intent(context, UpdateActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        val pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        val channel = Pref.getString("update_channel", "beta"); // get the current update channel
        showNotification(xdrip.gs(R.string.xdrip_update), xdrip.gs(R.string.a_new_version_on_channel_1_s_is_available, channel), pendingIntent, notificationId, null, true, true, null, null, null, false);
        UserError.Log.uel(TAG, "A new version is available");
        return true;
    }

    @Override
    public boolean isMet() {
        return false; // never prompt for official builds, even if one was flagged before
    }

}

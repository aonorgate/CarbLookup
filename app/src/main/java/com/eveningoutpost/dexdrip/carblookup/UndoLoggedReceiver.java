package com.eveningoutpost.dexdrip.carblookup;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.carblookup.link.XdripData;

/** The Undo button on the notification that says what was logged. */
public class UndoLoggedReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(final Context context, final Intent intent) {
        final boolean removed = UndoLogged.undo(context, intent);
        XdripData.refreshCharts();
        Toast.makeText(context, removed
                ? context.getString(R.string.carblookup_undone_format, intent.getStringExtra(UndoLogged.EXTRA_WHAT))
                : context.getString(R.string.carblookup_already_undone), Toast.LENGTH_LONG).show();
    }
}

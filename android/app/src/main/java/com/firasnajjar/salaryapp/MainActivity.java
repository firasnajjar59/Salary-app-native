package com.firasnajjar.salaryapp;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        registerPlugin(SalaryNativePlugin.class);
        super.onCreate(savedInstanceState);
        handleIncomingActionIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingActionIntent(intent);
    }

    private void handleIncomingActionIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getStringExtra(SalaryNotificationHelper.EXTRA_ACTION);
        if (action == null || action.isEmpty()) return;
        String shiftId = intent.getStringExtra(SalaryNotificationHelper.EXTRA_SHIFT_ID);
        String tripId = intent.getStringExtra(SalaryNotificationHelper.EXTRA_TRIP_ID);
        int notifId = intent.getIntExtra(SalaryNotificationHelper.EXTRA_NOTIF_ID, 0);

        if (notifId > 0) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                try { nm.cancel(notifId); } catch (Exception ignored) {}
            }
        }
        if ("start-trip".equals(action)) {
            SalaryNotificationHelper.cancelAllPreTripNotifications(this);
        }

        // Only queue to SharedPreferences on cold start when JS listener isn't active yet
        boolean delivered = SalaryNativePlugin.dispatchActionToJs(action, shiftId, tripId);
        if (!delivered) {
            SalaryStateStore.savePendingAction(this, action, shiftId, tripId);
        }

        intent.removeExtra(SalaryNotificationHelper.EXTRA_ACTION);
        intent.removeExtra(SalaryNotificationHelper.EXTRA_SHIFT_ID);
        intent.removeExtra(SalaryNotificationHelper.EXTRA_TRIP_ID);
        intent.removeExtra(SalaryNotificationHelper.EXTRA_NOTIF_ID);
    }
}

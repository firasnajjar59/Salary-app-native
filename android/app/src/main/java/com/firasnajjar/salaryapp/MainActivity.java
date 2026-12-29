package com.firasnajjar.salaryapp;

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

        // Save for cold start consumption and also notify immediately if WebView is already warm
        SalaryStateStore.savePendingAction(this, action, shiftId, tripId);
        SalaryNativePlugin.dispatchActionToJs(action, shiftId, tripId);

        // Clear extras so configuration changes don't re-trigger the action
        intent.removeExtra(SalaryNotificationHelper.EXTRA_ACTION);
        intent.removeExtra(SalaryNotificationHelper.EXTRA_SHIFT_ID);
        intent.removeExtra(SalaryNotificationHelper.EXTRA_TRIP_ID);
    }
}

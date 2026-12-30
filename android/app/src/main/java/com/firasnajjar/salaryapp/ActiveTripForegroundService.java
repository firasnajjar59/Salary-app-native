package com.firasnajjar.salaryapp;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.content.ContextCompat;

import org.json.JSONObject;

public class ActiveTripForegroundService extends Service {
    public static final String ACTION_SYNC = "com.firasnajjar.salaryapp.ACTIVE_TRIP_SYNC";
    public static final String ACTION_STOP = "com.firasnajjar.salaryapp.ACTIVE_TRIP_STOP";

    public static boolean shouldRunForState(JSONObject state) {
        if (state == null) return false;
        boolean enabled = state.optBoolean("activeTripNotifEnabled", true);
        if (!enabled) return false;
        if (state.optJSONObject("activeTrip") != null) return true;
        // Also run cleanly during live shift breaks when a next planned trip is upcoming!
        return state.optBoolean("shiftLiveNow", false) && state.optJSONObject("nextTrip") != null;
    }

    public static void syncWithState(Context ctx, JSONObject state) {
        if (ctx == null) return;
        if (shouldRunForState(state)) {
            Intent intent = new Intent(ctx, ActiveTripForegroundService.class);
            intent.setAction(ACTION_SYNC);
            try {
                ContextCompat.startForegroundService(ctx, intent);
            } catch (Exception ignored) {}
        } else {
            Intent intent = new Intent(ctx, ActiveTripForegroundService.class);
            intent.setAction(ACTION_STOP);
            try {
                ctx.stopService(intent);
            } catch (Exception ignored) {}
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_SYNC;
        if (ACTION_STOP.equals(action)) {
            stopForegroundCompat();
            stopSelf();
            return START_NOT_STICKY;
        }

        JSONObject state = SalaryStateStore.loadLiveState(this);
        if (!shouldRunForState(state)) {
            stopForegroundCompat();
            stopSelf();
            return START_NOT_STICKY;
        }

        Notification notification = SalaryNotificationHelper.buildActiveTripNotification(this, state);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                SalaryNotificationHelper.ACTIVE_TRIP_NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            );
        } else {
            startForeground(SalaryNotificationHelper.ACTIVE_TRIP_NOTIF_ID, notification);
        }
        return START_STICKY;
    }

    private void stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true);
            }
        } catch (Exception ignored) {}
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}

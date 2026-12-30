package com.firasnajjar.salaryapp;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import org.json.JSONArray;
import org.json.JSONObject;

public class TripAlarmReceiver extends BroadcastReceiver {
    public static final String ACTION_FIRE_ALARM = "com.firasnajjar.salaryapp.FIRE_TRIP_ALARM";
    public static final String ACTION_RESTORE_ACTIVE_TRIP = "com.firasnajjar.salaryapp.RESTORE_ACTIVE_TRIP";
    public static final String EXTRA_ALARM_ID = "alarm_id";
    public static final String EXTRA_KIND = "alarm_kind";
    public static final String EXTRA_TITLE = "alarm_title";
    public static final String EXTRA_BODY = "alarm_body";
    public static final String EXTRA_SHIFT_ID = "alarm_shift_id";
    public static final String EXTRA_TRIP_ID = "alarm_trip_id";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (ctx == null || intent == null) return;
        String action = intent.getAction();

        if (ACTION_RESTORE_ACTIVE_TRIP.equals(action)) {
            JSONObject liveState = SalaryStateStore.loadLiveState(ctx);
            if (ActiveTripForegroundService.shouldRunForState(liveState)) {
                ActiveTripForegroundService.syncWithState(ctx, liveState);
            }
            return;
        }

        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
            || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
            || "android.intent.action.QUICKBOOT_POWERON".equals(action)) {
            rescheduleStoredAlarms(ctx);
            JSONObject liveState = SalaryStateStore.loadLiveState(ctx);
            ActiveTripForegroundService.syncWithState(ctx, liveState);
            LiveShiftWidgetProvider.updateAllWidgets(ctx);
            MahberetTileWidgetProvider.updateAllWidgets(ctx);
            return;
        }

        if (!ACTION_FIRE_ALARM.equals(action)) return;

        String alarmId = intent.getStringExtra(EXTRA_ALARM_ID);
        String kind = intent.getStringExtra(EXTRA_KIND);
        String title = intent.getStringExtra(EXTRA_TITLE);
        String body = intent.getStringExtra(EXTRA_BODY);
        String shiftId = intent.getStringExtra(EXTRA_SHIFT_ID);
        String tripId = intent.getStringExtra(EXTRA_TRIP_ID);

        // If this pre-trip alarm is for a trip that's ALREADY active, skip firing!
        if ("pre-trip".equals(kind)) {
            JSONObject live = SalaryStateStore.loadLiveState(ctx);
            JSONObject active = live.optJSONObject("activeTrip");
            if (active != null && tripId != null && tripId.equals(active.optString("id", ""))) {
                return;
            }
        }

        if (title == null || title.isEmpty()) title = "תזכורת · מחברת";
        if (body == null) body = "";

        SalaryNotificationHelper.ensureChannels(ctx);
        int notifId = 5000 + Math.abs((alarmId != null ? alarmId : title).hashCode() % 40000);

        PendingIntent openPi = SalaryNotificationHelper.createAppActionIntent(
            ctx, "open-today", shiftId, tripId, notifId, notifId
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(ctx, SalaryNotificationHelper.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_notebook)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openPi)
            .setGroup(SalaryNotificationHelper.GROUP_REMINDERS)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC);

        if ("pre-trip".equals(kind) && shiftId != null && !shiftId.isEmpty() && tripId != null && !tripId.isEmpty()) {
            SalaryStateStore.recordPreTripNotifId(ctx, notifId);
            PendingIntent startPi = SalaryNotificationHelper.createWidgetBgActionIntent(
                ctx, "bg-start-trip", shiftId, tripId, "", notifId + 1, notifId
            );
            PendingIntent editPi = SalaryNotificationHelper.createQuickTrainDialogIntent(
                ctx, shiftId, tripId, "", "", body.isEmpty() ? title : body, notifId + 2
            );
            builder.addAction(0, "▶ הפעלת סיבוב", startPi);
            builder.addAction(0, "🚆 רכבת / RB", editPi);
        }

        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try {
                nm.notify(notifId, builder.build());
            } catch (SecurityException ignored) {}
        }
    }

    public static void scheduleAlarms(Context ctx, JSONArray newAlarms) {
        if (ctx == null) return;
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;

        JSONArray oldAlarms = SalaryStateStore.loadAlarms(ctx);
        for (int i = 0; i < oldAlarms.length(); i++) {
            JSONObject old = oldAlarms.optJSONObject(i);
            if (old == null) continue;
            String oldId = old.optString("id", "");
            if (oldId.isEmpty()) continue;
            PendingIntent pi = buildAlarmPendingIntent(ctx, old, PendingIntent.FLAG_NO_CREATE);
            if (pi != null) {
                am.cancel(pi);
                pi.cancel();
            }
        }

        SalaryStateStore.saveAlarms(ctx, newAlarms != null ? newAlarms : new JSONArray());
        if (newAlarms == null) return;

        long now = System.currentTimeMillis();
        for (int i = 0; i < newAlarms.length(); i++) {
            JSONObject item = newAlarms.optJSONObject(i);
            if (item == null) continue;
            long fireAt = item.optLong("fireAtMs", 0L);
            if (fireAt <= now + 3000L) continue;
            PendingIntent pi = buildAlarmPendingIntent(ctx, item, PendingIntent.FLAG_UPDATE_CURRENT);
            if (pi == null) continue;

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (am.canScheduleExactAlarms()) {
                        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, pi);
                    } else {
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, pi);
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, pi);
                } else {
                    am.setExact(AlarmManager.RTC_WAKEUP, fireAt, pi);
                }
            } catch (SecurityException e) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, pi);
                    } else {
                        am.set(AlarmManager.RTC_WAKEUP, fireAt, pi);
                    }
                } catch (Exception ignored) {}
            }
        }
    }

    public static void rescheduleStoredAlarms(Context ctx) {
        JSONArray stored = SalaryStateStore.loadAlarms(ctx);
        scheduleAlarms(ctx, stored);
    }

    private static PendingIntent buildAlarmPendingIntent(Context ctx, JSONObject item, int baseFlag) {
        String id = item.optString("id", "");
        if (id.isEmpty()) return null;
        Intent intent = new Intent(ctx, TripAlarmReceiver.class);
        intent.setAction(ACTION_FIRE_ALARM);
        intent.putExtra(EXTRA_ALARM_ID, id);
        intent.putExtra(EXTRA_KIND, item.optString("kind", ""));
        intent.putExtra(EXTRA_TITLE, item.optString("title", ""));
        intent.putExtra(EXTRA_BODY, item.optString("body", ""));
        intent.putExtra(EXTRA_SHIFT_ID, item.optString("shiftId", ""));
        intent.putExtra(EXTRA_TRIP_ID, item.optString("tripId", ""));
        int reqCode = 60000 + Math.abs(id.hashCode() % 30000);
        int flags = baseFlag;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(ctx, reqCode, intent, flags);
    }
}

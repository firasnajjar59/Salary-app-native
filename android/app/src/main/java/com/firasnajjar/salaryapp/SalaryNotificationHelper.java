package com.firasnajjar.salaryapp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import org.json.JSONObject;

public final class SalaryNotificationHelper {
    public static final String CHANNEL_ACTIVE_TRIP = "salary_active_trip_v1";
    public static final String CHANNEL_REMINDERS = "salary_reminders_v1";
    public static final int ACTIVE_TRIP_NOTIF_ID = 4101;

    public static final String EXTRA_ACTION = "salary_action";
    public static final String EXTRA_SHIFT_ID = "salary_shift_id";
    public static final String EXTRA_TRIP_ID = "salary_trip_id";

    private SalaryNotificationHelper() {}

    public static void ensureChannels(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        NotificationChannel activeChannel = new NotificationChannel(
            CHANNEL_ACTIVE_TRIP,
            "סיבוב פעיל",
            NotificationManager.IMPORTANCE_DEFAULT
        );
        activeChannel.setDescription("התראה קבועה ונעולה בזמן סיבוב פעיל עם טיימר וכפתורי פעולה");
        activeChannel.setSound(null, null);
        activeChannel.enableVibration(false);
        activeChannel.setShowBadge(false);
        activeChannel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(activeChannel);

        NotificationChannel reminderChannel = new NotificationChannel(
            CHANNEL_REMINDERS,
            "תזכורות משמרות וסיבובים",
            NotificationManager.IMPORTANCE_HIGH
        );
        reminderChannel.setDescription("התראות לפני תחילת משמרת ו־10 דקות לפני סיבוב");
        reminderChannel.enableVibration(true);
        reminderChannel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(reminderChannel);
    }

    public static PendingIntent createAppActionIntent(Context ctx, String action, String shiftId, String tripId, int requestCode) {
        Intent intent = new Intent(ctx, MainActivity.class);
        intent.setAction("com.firasnajjar.salaryapp.ACTION_" + action + "_" + requestCode);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.putExtra(EXTRA_ACTION, action);
        intent.putExtra(EXTRA_SHIFT_ID, shiftId != null ? shiftId : "");
        intent.putExtra(EXTRA_TRIP_ID, tripId != null ? tripId : "");
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(ctx, requestCode, intent, flags);
    }

    public static Notification buildActiveTripNotification(Context ctx, JSONObject state) {
        ensureChannels(ctx);

        String shiftId = state.optString("shiftId", "");
        JSONObject active = state.optJSONObject("activeTrip");
        String tripId = active != null ? active.optString("id", "") : "";
        boolean isEmpty = active != null && active.optBoolean("isEmpty", false);
        String startTime = active != null ? active.optString("startTime", "") : "";
        String plannedEnd = active != null ? active.optString("plannedEnd", "") : "";
        String route = active != null ? active.optString("route", "") : "";
        String rb = active != null ? active.optString("rb", "") : "";
        String trainNumber = active != null ? active.optString("trainNumber", "") : "";
        long startEpochMs = active != null ? active.optLong("startEpochMs", 0L) : 0L;

        String title = (isEmpty ? "נסיעה ריקה פעילה" : "סיבוב פעיל")
            + (startTime.isEmpty() ? "" : " · התחיל " + startTime);

        StringBuilder sb = new StringBuilder();
        if (!route.isEmpty()) sb.append(route);
        if (!plannedEnd.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("עד ").append(plannedEnd);
        }
        if (!rb.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(rb);
        }
        if (!trainNumber.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("רכבת ").append(trainNumber);
        }
        String body = sb.length() > 0 ? sb.toString() : "הסיבוב פעיל — לחץ לסיום או לעדכון מספר רכבת";

        PendingIntent openPi = createAppActionIntent(ctx, "open-today", shiftId, tripId, 4100);
        PendingIntent finishPi = createAppActionIntent(ctx, "finish-trip", shiftId, tripId, 4102);
        PendingIntent editPi = createAppActionIntent(ctx, "edit-trip", shiftId, tripId, 4103);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(ctx, CHANNEL_ACTIVE_TRIP)
            .setSmallIcon(R.drawable.ic_stat_notebook)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openPi)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "⏹ סיום סיבוב", finishPi)
            .addAction(0, "🚆 מס׳ רכבת / עריכה", editPi);

        if (startEpochMs > 0) {
            builder.setWhen(startEpochMs).setShowWhen(true).setUsesChronometer(true);
        }

        return builder.build();
    }
}

package com.firasnajjar.salaryapp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import androidx.core.app.NotificationCompat;

import org.json.JSONObject;

import java.util.Set;

public final class SalaryNotificationHelper {
    public static final String CHANNEL_ACTIVE_TRIP = "salary_active_trip_v2";
    public static final String CHANNEL_REMINDERS = "salary_reminders_v1";
    public static final int ACTIVE_TRIP_NOTIF_ID = 4101;

    public static final String GROUP_ACTIVE_TRIP = "salary_active_trip_solo";
    public static final String GROUP_REMINDERS = "salary_reminders_group";

    public static final String EXTRA_ACTION = "salary_action";
    public static final String EXTRA_SHIFT_ID = "salary_shift_id";
    public static final String EXTRA_TRIP_ID = "salary_trip_id";
    public static final String EXTRA_NOTIF_ID = "salary_notif_id";

    private SalaryNotificationHelper() {}

    public static void ensureChannels(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        NotificationChannel activeChannel = new NotificationChannel(
            CHANNEL_ACTIVE_TRIP,
            "סיבוב פעיל (ווידג׳ט)",
            NotificationManager.IMPORTANCE_HIGH
        );
        activeChannel.setDescription("ווידג׳ט התראה קבוע בזמן סיבוב פעיל עם טיימר וכפתורי פעולה גלויים תמיד");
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
        return createAppActionIntent(ctx, action, shiftId, tripId, requestCode, 0);
    }

    public static PendingIntent createAppActionIntent(Context ctx, String action, String shiftId, String tripId, int requestCode, int cancelNotifId) {
        Intent intent = new Intent(ctx, MainActivity.class);
        intent.setAction("com.firasnajjar.salaryapp.ACTION_" + action + "_" + requestCode);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.putExtra(EXTRA_ACTION, action);
        intent.putExtra(EXTRA_SHIFT_ID, shiftId != null ? shiftId : "");
        intent.putExtra(EXTRA_TRIP_ID, tripId != null ? tripId : "");
        if (cancelNotifId > 0) {
            intent.putExtra(EXTRA_NOTIF_ID, cancelNotifId);
        }
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(ctx, requestCode, intent, flags);
    }

    public static void cancelAllPreTripNotifications(Context ctx) {
        if (ctx == null) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Set<Integer> ids = SalaryStateStore.consumePreTripNotifIds(ctx);
        for (Integer id : ids) {
            try { nm.cancel(id); } catch (Exception ignored) {}
        }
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

        String title = (isEmpty ? "● נסיעה ריקה" : "● סיבוב פעיל")
            + (startTime.isEmpty() ? "" : " · " + startTime);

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

        // Delete intent: restores active-trip notification automatically if swiped away on Android 14+
        Intent restoreIntent = new Intent(ctx, TripAlarmReceiver.class);
        restoreIntent.setAction(TripAlarmReceiver.ACTION_RESTORE_ACTIVE_TRIP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) piFlags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent deletePi = PendingIntent.getBroadcast(ctx, 4199, restoreIntent, piFlags);

        long chronoBase = startEpochMs > 0
            ? (SystemClock.elapsedRealtime() - Math.max(0L, System.currentTimeMillis() - startEpochMs))
            : SystemClock.elapsedRealtime();

        String editBtnCompact = trainNumber.isEmpty() ? "🚆 מס׳ רכבת" : ("🚆 רכבת " + trainNumber);
        String editBtnBig = trainNumber.isEmpty() ? "🚆 מס׳ רכבת / עריכה" : ("🚆 רכבת " + trainNumber + " · עריכה");

        // Compact custom view: buttons + live timer ALWAYS visible even without expanding!
        RemoteViews compactView = new RemoteViews(ctx.getPackageName(), R.layout.notif_active_trip_compact);
        compactView.setTextViewText(R.id.notifTitle, title + (plannedEnd.isEmpty() ? "" : " (עד " + plannedEnd + ")"));
        compactView.setChronometer(R.id.notifChrono, chronoBase, null, true);
        compactView.setOnClickPendingIntent(R.id.notifFinishBtn, finishPi);
        compactView.setOnClickPendingIntent(R.id.notifEditBtn, editPi);
        compactView.setTextViewText(R.id.notifEditBtn, editBtnCompact);

        // Expanded custom view: full route + timer + large touch buttons
        RemoteViews expandedView = new RemoteViews(ctx.getPackageName(), R.layout.notif_active_trip_expanded);
        expandedView.setTextViewText(R.id.notifTitle, title);
        expandedView.setTextViewText(R.id.notifBody, body);
        expandedView.setViewVisibility(R.id.notifBody, body.isEmpty() ? View.GONE : View.VISIBLE);
        expandedView.setChronometer(R.id.notifChrono, chronoBase, null, true);
        expandedView.setOnClickPendingIntent(R.id.notifFinishBtn, finishPi);
        expandedView.setOnClickPendingIntent(R.id.notifEditBtn, editPi);
        expandedView.setTextViewText(R.id.notifEditBtn, editBtnBig);

        return new NotificationCompat.Builder(ctx, CHANNEL_ACTIVE_TRIP)
            .setSmallIcon(R.drawable.ic_stat_notebook)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(compactView)
            .setCustomBigContentView(expandedView)
            .setContentIntent(openPi)
            .setDeleteIntent(deletePi)
            .setGroup(GROUP_ACTIVE_TRIP)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_SUMMARY)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build();
    }
}

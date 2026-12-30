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
    public static final String CHANNEL_DISPATCHER = "salary_dispatcher_v1";
    public static final int ACTIVE_TRIP_NOTIF_ID = 4101;

    public static final String GROUP_ACTIVE_TRIP = "salary_active_trip_solo";
    public static final String GROUP_REMINDERS = "salary_reminders_group";

    public static final String EXTRA_ACTION = "salary_action";
    public static final String EXTRA_SHIFT_ID = "salary_shift_id";
    public static final String EXTRA_TRIP_ID = "salary_trip_id";
    public static final String EXTRA_NOTIF_ID = "salary_notif_id";
    public static final String EXTRA_DISPATCHER_TEXT = "salary_dispatcher_text";
    public static final String EXTRA_DISPATCHER_SENDER = "salary_dispatcher_sender";
    public static final String EXTRA_DISPATCHER_NOTIF_ID = "salary_dispatcher_notif_id";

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

        NotificationChannel dispatcherChannel = new NotificationChannel(
            CHANNEL_DISPATCHER,
            "הודעות סדרן (וואטסאפ)",
            NotificationManager.IMPORTANCE_HIGH
        );
        dispatcherChannel.setDescription("הצעה מהירה להוספת משמרת כאשר מתקבלת הודעת סדרן בוואטסאפ");
        dispatcherChannel.enableVibration(true);
        dispatcherChannel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(dispatcherChannel);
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

    public static PendingIntent createWidgetBgActionIntent(
        Context ctx,
        String bgAction,
        String shiftId,
        String tripId,
        String value,
        int requestCode,
        int cancelNotifId
    ) {
        Intent intent = new Intent(ctx, LiveShiftWidgetProvider.class);
        intent.setAction(LiveShiftWidgetProvider.ACTION_WIDGET_BG);
        intent.putExtra(LiveShiftWidgetProvider.EXTRA_BG_ACTION, bgAction != null ? bgAction : "");
        intent.putExtra(EXTRA_SHIFT_ID, shiftId != null ? shiftId : "");
        intent.putExtra(EXTRA_TRIP_ID, tripId != null ? tripId : "");
        intent.putExtra(LiveShiftWidgetProvider.EXTRA_BG_VALUE, value != null ? value : "");
        if (cancelNotifId > 0) {
            intent.putExtra(EXTRA_NOTIF_ID, cancelNotifId);
        }
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(ctx, requestCode, intent, flags);
    }

    public static PendingIntent createQuickTrainDialogIntent(
        Context ctx,
        String shiftId,
        String tripId,
        String currentTrain,
        String tripLabel,
        int requestCode
    ) {
        Intent intent = new Intent(ctx, WidgetQuickInputActivity.class);
        intent.setAction("com.firasnajjar.salaryapp.QUICK_TRAIN_" + requestCode);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        intent.putExtra(EXTRA_SHIFT_ID, shiftId != null ? shiftId : "");
        intent.putExtra(EXTRA_TRIP_ID, tripId != null ? tripId : "");
        intent.putExtra(WidgetQuickInputActivity.EXTRA_CURRENT_TRAIN, currentTrain != null ? currentTrain : "");
        intent.putExtra(WidgetQuickInputActivity.EXTRA_TRIP_LABEL, tripLabel != null ? tripLabel : "");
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
        // Background finish — ends trip cleanly WITHOUT forcing the app open!
        PendingIntent finishPi = createWidgetBgActionIntent(ctx, "bg-finish-trip", shiftId, tripId, "", 4102, 0);
        // Floating train-number mini-dialog — quick entry without launching full app!
        PendingIntent editPi = createQuickTrainDialogIntent(ctx, shiftId, tripId, trainNumber, route.isEmpty() ? title : route, 4103);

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

    public static void postDispatcherImportNotification(Context ctx, String sender, String text) {
        if (ctx == null || text == null || text.trim().isEmpty()) return;
        ensureChannels(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        int notifId = 5200 + (int) (Math.abs(text.hashCode()) % 400);
        Intent intent = new Intent(ctx, MainActivity.class);
        intent.setAction("com.firasnajjar.salaryapp.DISPATCHER_IMPORT_" + notifId);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.putExtra(EXTRA_DISPATCHER_TEXT, text);
        intent.putExtra(EXTRA_DISPATCHER_SENDER, sender != null ? sender : "");
        intent.putExtra(EXTRA_DISPATCHER_NOTIF_ID, notifId);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent openPi = PendingIntent.getActivity(ctx, notifId, intent, flags);

        String cleanPreview = text.replace("*", "").replaceAll("\\s+", " ").trim();
        if (cleanPreview.length() > 140) cleanPreview = cleanPreview.substring(0, 140) + "…";
        String title = (sender != null && !sender.trim().isEmpty())
            ? ("📅 משמרת מהסדרן (" + sender.trim() + ")")
            : "📅 משמרת חדשה מהסדרן";

        Notification notif = new NotificationCompat.Builder(ctx, CHANNEL_DISPATCHER)
            .setSmallIcon(R.drawable.ic_stat_notebook)
            .setContentTitle(title)
            .setContentText(cleanPreview)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(text.replace("*", "").trim()))
            .setContentIntent(openPi)
            .addAction(R.drawable.ic_stat_notebook, "➕ פתח לאישור במחברת", openPi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build();

        try {
            nm.notify(notifId, notif);
        } catch (SecurityException ignored) {}
    }
}

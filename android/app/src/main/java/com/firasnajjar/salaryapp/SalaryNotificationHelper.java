package com.firasnajjar.salaryapp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;

import androidx.core.app.NotificationCompat;

import org.json.JSONObject;

import java.util.Set;

public final class SalaryNotificationHelper {
    public static final String CHANNEL_ACTIVE_TRIP = "salary_active_trip_v3";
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
            "משמרת פעילה (Live Update)",
            NotificationManager.IMPORTANCE_DEFAULT
        );
        activeChannel.setDescription("התראה חיה ונקייה במהלך המשמרת — טיימר סיבוב פעיל, ספירה לאחור בהפסקה וכפתורי שליטה מהירה");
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
        String currentRb,
        String tripLabel,
        int requestCode
    ) {
        Intent intent = new Intent(ctx, WidgetQuickInputActivity.class);
        intent.setAction("com.firasnajjar.salaryapp.QUICK_TRAIN_" + requestCode);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        intent.putExtra(EXTRA_SHIFT_ID, shiftId != null ? shiftId : "");
        intent.putExtra(EXTRA_TRIP_ID, tripId != null ? tripId : "");
        intent.putExtra(WidgetQuickInputActivity.EXTRA_CURRENT_TRAIN, currentTrain != null ? currentTrain : "");
        intent.putExtra(WidgetQuickInputActivity.EXTRA_CURRENT_RB, currentRb != null ? currentRb : "");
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

    /**
     * Native Material You + Android 16 Live Update notification for an active shift:
     * - During an active trip: live count-up chronometer + progress bar + [⏹ סיום סיבוב] [🚆 רכבת / RB] [📝 דוח]
     * - During a break before next trip: live countdown chronometer + next trip details + [▶ התחל סיבוב] [🚆 רכבת / RB]
     */
    public static Notification buildActiveTripNotification(Context ctx, JSONObject state) {
        ensureChannels(ctx);

        String shiftId = state.optString("shiftId", "");
        String shiftLabel = state.optString("shiftLabel", "");
        int completed = state.optInt("completedTrips", 0);
        int total = state.optInt("totalTrips", 0);
        JSONObject active = state.optJSONObject("activeTrip");
        JSONObject next = state.optJSONObject("nextTrip");

        String subText = "משמרת פעילה";
        if (!shiftLabel.isEmpty()) {
            subText = "משמרת פעילה · " + shiftLabel;
        }

        // Delete intent restores ongoing live notification automatically if dismissed on Android 14+
        Intent restoreIntent = new Intent(ctx, TripAlarmReceiver.class);
        restoreIntent.setAction(TripAlarmReceiver.ACTION_RESTORE_ACTIVE_TRIP);
        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) piFlags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent deletePi = PendingIntent.getBroadcast(ctx, 4199, restoreIntent, piFlags);

        PendingIntent openPi = createAppActionIntent(ctx, "open-today", shiftId, active != null ? active.optString("id", "") : "", 4100);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(ctx, CHANNEL_ACTIVE_TRIP)
            .setSmallIcon(R.drawable.ic_stat_notebook)
            .setSubText(subText)
            .setContentIntent(openPi)
            .setDeleteIntent(deletePi)
            .setGroup(GROUP_ACTIVE_TRIP)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE);

        // Request Android 16 Live Updates promotion (works gracefully on API 36+, safely ignored on older Android)
        Bundle liveExtras = new Bundle();
        liveExtras.putBoolean("android.requestPromotedOngoing", true);
        String shortChip = "משמרת";

        long now = System.currentTimeMillis();

        if (active != null) {
            String tripId = active.optString("id", "");
            boolean isEmpty = active.optBoolean("isEmpty", false);
            String startTime = active.optString("startTime", "");
            String plannedEnd = active.optString("plannedEnd", "");
            String route = active.optString("route", "");
            String rb = active.optString("rb", "");
            String trainNumber = active.optString("trainNumber", "");
            long startEpochMs = active.optLong("startEpochMs", now);
            long plannedEndEpochMs = active.optLong("plannedEndEpochMs", 0L);

            String title = !route.isEmpty()
                ? ((isEmpty ? "נסיעה ריקה · " : "● סיבוב פעיל · ") + route)
                : (isEmpty ? "● נסיעה ריקה" : "● סיבוב פעיל");

            StringBuilder line1 = new StringBuilder();
            if (!startTime.isEmpty()) line1.append("התחיל ").append(startTime);
            if (!plannedEnd.isEmpty()) {
                if (line1.length() > 0) line1.append(" · ");
                line1.append("עד ").append(plannedEnd);
            }
            if (!rb.isEmpty()) {
                if (line1.length() > 0) line1.append(" · ");
                line1.append(rb);
            }
            if (!trainNumber.isEmpty()) {
                if (line1.length() > 0) line1.append(" · ");
                line1.append("רכבת ").append(trainNumber);
            }
            String compactBody = line1.length() > 0 ? line1.toString() : "סיבוב פעיל במחברת";

            StringBuilder bigBody = new StringBuilder(compactBody);
            if (next != null) {
                String nStart = next.optString("plannedStart", "");
                String nRb = next.optString("rb", "");
                String nRoute = next.optString("route", "");
                bigBody.append("\nהנסיעה הבאה: ");
                if (!nStart.isEmpty()) bigBody.append(nStart);
                if (!nRb.isEmpty()) bigBody.append(" · ").append(nRb);
                if (!nRoute.isEmpty()) bigBody.append(" · ").append(nRoute);
            }

            builder.setContentTitle(title)
                .setContentText(compactBody)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(bigBody.toString()))
                .setShowWhen(true)
                .setWhen(startEpochMs > 0 ? startEpochMs : now)
                .setUsesChronometer(true);

            if (plannedEndEpochMs > startEpochMs && startEpochMs > 0) {
                int totalSec = (int) Math.max(60L, (plannedEndEpochMs - startEpochMs) / 1000L);
                int elapsedSec = (int) Math.max(0L, Math.min(totalSec, (now - startEpochMs) / 1000L));
                builder.setProgress(totalSec, elapsedSec, false);
            } else if (total > 0) {
                builder.setProgress(total, Math.min(total, completed), false);
            }

            shortChip = !rb.isEmpty() ? rb : (!startTime.isEmpty() ? startTime : "פעיל");

            PendingIntent finishPi = createWidgetBgActionIntent(ctx, "bg-finish-trip", shiftId, tripId, "", 4102, 0);
            PendingIntent trainPi = createQuickTrainDialogIntent(ctx, shiftId, tripId, trainNumber, rb, title, 4103);
            PendingIntent reportPi = createAppActionIntent(ctx, "open-report", shiftId, tripId, 4104);

            String trainLabel = !trainNumber.isEmpty() ? ("🚆 " + trainNumber) : "🚆 רכבת / RB";
            builder.addAction(0, "⏹ סיום סיבוב", finishPi)
                .addAction(0, trainLabel, trainPi)
                .addAction(0, "📝 דוח", reportPi);

        } else if (next != null) {
            String tripId = next.optString("id", "");
            String plannedStart = next.optString("plannedStart", "");
            String plannedEnd = next.optString("plannedEnd", "");
            String route = next.optString("route", "");
            String startPoint = next.optString("startPoint", "");
            String rb = next.optString("rb", "");
            String trainNumber = next.optString("trainNumber", "");
            long nextStartMs = next.optLong("plannedStartEpochMs", 0L);

            String title = !startPoint.isEmpty() ? ("הפסקה ב" + startPoint) : "הפסקה במשמרת";
            StringBuilder line = new StringBuilder("הנסיעה הבאה: ");
            if (!plannedStart.isEmpty()) line.append(plannedStart);
            if (!plannedEnd.isEmpty()) line.append("–").append(plannedEnd);
            if (!rb.isEmpty()) line.append(" · ").append(rb);
            if (!trainNumber.isEmpty()) line.append(" · רכבת ").append(trainNumber);
            String compactBody = line.toString();

            StringBuilder bigBody = new StringBuilder(compactBody);
            if (!route.isEmpty()) bigBody.append("\n").append(route);
            if (total > 0) bigBody.append(" · בוצעו ").append(completed).append(" מתוך ").append(total);

            builder.setContentTitle(title)
                .setContentText(compactBody)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(bigBody.toString()));

            if (nextStartMs > now) {
                builder.setShowWhen(true)
                    .setWhen(nextStartMs)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true);
            } else {
                builder.setShowWhen(false);
            }

            if (total > 0) {
                builder.setProgress(total, Math.min(total, completed), false);
            }

            shortChip = !plannedStart.isEmpty() ? ("הבא " + plannedStart) : "הפסקה";

            PendingIntent startPi = createWidgetBgActionIntent(ctx, "bg-start-trip", shiftId, tripId, "", 4105, 0);
            PendingIntent trainPi = createQuickTrainDialogIntent(
                ctx, shiftId, tripId, trainNumber, rb, !route.isEmpty() ? route : title, 4106
            );

            String trainLabel = !trainNumber.isEmpty() ? ("🚆 " + trainNumber) : "🚆 רכבת / RB";
            builder.addAction(0, "▶ הפעלת סיבוב", startPi)
                .addAction(0, trainLabel, trainPi);
        }

        if (shortChip != null && !shortChip.isEmpty()) {
            liveExtras.putString("android.shortCriticalText", shortChip);
        }
        builder.addExtras(liveExtras);

        Notification notif = builder.build();
        // Best-effort Android 16 shortCriticalText reflection if running on API 36+
        try {
            if (Build.VERSION.SDK_INT >= 36 && notif.extras != null) {
                notif.extras.putBoolean("android.requestPromotedOngoing", true);
                notif.extras.putCharSequence("android.shortCriticalText", shortChip);
            }
        } catch (Throwable ignored) {}
        return notif;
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

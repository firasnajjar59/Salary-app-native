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

    /**
     * Shortens verbose Jerusalem Light Rail station names for instant glanceability on widgets & notifications.
     */
    public static String shortStation(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty()) return "";
        s = s.replace("בית החולים הדסה עין כרם", "הדסה");
        s = s.replace("בית החולים הדסה", "הדסה");
        s = s.replace("בי״ח הדסה", "הדסה");
        s = s.replace("הדסה עין כרם", "הדסה");
        s = s.replace("נווה יעקב צפון", "נווה יעקב");
        s = s.replace("גבעת המיבתר", "ג. המבתר");
        s = s.replace("גבעת המבתר", "ג. המבתר");
        s = s.replace("דיפו נווה יעקב", "דיפו נווה");
        s = s.replace("הר הרצל", "הר הרצל");
        return s;
    }

    public static String shortRoute(String route) {
        if (route == null) return "";
        String r = route.trim();
        if (r.isEmpty()) return "";
        String[] parts = r.split("\\s*←\\s*");
        if (parts.length == 2) {
            return shortStation(parts[0]) + " ← " + shortStation(parts[1]);
        }
        return shortStation(r);
    }

    public static String ltr(String s) {
        if (s == null || s.isEmpty()) return "";
        return "\u2066" + s + "\u2069";
    }

    public static String ltrTimeRange(String a, String b) {
        if ((a == null || a.isEmpty()) && (b == null || b.isEmpty())) return "";
        if (a == null || a.isEmpty()) return ltr(b);
        if (b == null || b.isEmpty()) return ltr(a);
        return "\u2066" + a + "–" + b + "\u2069";
    }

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
     * Clean, glanceable Material You + Android 16 Live Update notification.
     * Concise typography (shortened station names, LTR-isolated time ranges, crisp short button labels)
     * so nothing wraps awkwardly or truncates on Pixel lock screen & notification shade.
     */
    public static Notification buildActiveTripNotification(Context ctx, JSONObject state) {
        ensureChannels(ctx);

        String shiftId = state.optString("shiftId", "");
        String shiftLabel = state.optString("shiftLabel", "");
        int completed = state.optInt("completedTrips", 0);
        int total = state.optInt("totalTrips", 0);
        JSONObject active = state.optJSONObject("activeTrip");
        JSONObject next = state.optJSONObject("nextTrip");

        // Compact subText: "DD65 · 3/5" instead of long verbose string
        String ddShort = shiftLabel.contains("·") ? shiftLabel.substring(0, shiftLabel.indexOf("·")).trim() : shiftLabel;
        StringBuilder sub = new StringBuilder();
        if (!ddShort.isEmpty()) sub.append(ddShort);
        if (total > 0) {
            if (sub.length() > 0) sub.append(" · ");
            sub.append(ltr(completed + "/" + total));
        }
        String subText = sub.length() > 0 ? sub.toString() : "משמרת פעילה";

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

        Bundle liveExtras = new Bundle();
        liveExtras.putBoolean("android.requestPromotedOngoing", true);
        String shortChip = "משמרת";

        long now = System.currentTimeMillis();

        if (active != null) {
            String tripId = active.optString("id", "");
            boolean isEmpty = active.optBoolean("isEmpty", false);
            String startTime = active.optString("startTime", "");
            String plannedEnd = active.optString("plannedEnd", "");
            String route = shortRoute(active.optString("route", ""));
            String rb = active.optString("rb", "");
            String trainNumber = active.optString("trainNumber", "");
            long startEpochMs = active.optLong("startEpochMs", now);
            long plannedEndEpochMs = active.optLong("plannedEndEpochMs", 0L);

            // Clean, punchy title — Android displays live chronometer right beside it!
            String title = !route.isEmpty()
                ? (isEmpty ? ("ריקה · " + route) : route)
                : (isEmpty ? "נסיעה ריקה" : "סיבוב פעיל");

            // Line 1: Scannable key facts only (time range · RB · train)
            StringBuilder line1 = new StringBuilder();
            String range = ltrTimeRange(startTime, plannedEnd);
            if (!range.isEmpty()) line1.append(range);
            if (!rb.isEmpty()) {
                if (line1.length() > 0) line1.append(" · ");
                line1.append(ltr(rb));
            }
            if (!trainNumber.isEmpty()) {
                if (line1.length() > 0) line1.append(" · ");
                line1.append("🚆 ").append(ltr(trainNumber));
            }
            String compactBody = line1.length() > 0 ? line1.toString() : "סיבוב פעיל";

            // Line 2 (only if next trip exists): ultra-concise
            StringBuilder bigBody = new StringBuilder(compactBody);
            if (next != null) {
                String nStart = next.optString("plannedStart", "");
                String nRb = next.optString("rb", "");
                if (!nStart.isEmpty() || !nRb.isEmpty()) {
                    bigBody.append("\nהבא: ");
                    if (!nStart.isEmpty()) bigBody.append(ltr(nStart));
                    if (!nRb.isEmpty()) {
                        if (!nStart.isEmpty()) bigBody.append(" · ");
                        bigBody.append(ltr(nRb));
                    }
                }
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

            // Short, crisp button labels that NEVER truncate on 3-button layout!
            String trainLabel = !trainNumber.isEmpty() ? ("🚆 " + ltr(trainNumber)) : "🚆 רכבת/RB";
            builder.addAction(0, "⏹ סיום", finishPi)
                .addAction(0, trainLabel, trainPi)
                .addAction(0, "📝 דוח", reportPi);

        } else if (next != null) {
            String tripId = next.optString("id", "");
            String plannedStart = next.optString("plannedStart", "");
            String plannedEnd = next.optString("plannedEnd", "");
            String route = shortRoute(next.optString("route", ""));
            String startPoint = shortStation(next.optString("startPoint", ""));
            String rb = next.optString("rb", "");
            String trainNumber = next.optString("trainNumber", "");
            long nextStartMs = next.optLong("plannedStartEpochMs", 0L);

            // Clean, punchy title — Android puts live countdown right beside it!
            String title = !startPoint.isEmpty() ? ("הפסקה · " + startPoint) : "הפסקה";

            // Line 1: Next departure time · RB · Train (clean LTR!)
            StringBuilder line1 = new StringBuilder();
            String range = ltrTimeRange(plannedStart, plannedEnd);
            if (!range.isEmpty()) line1.append(range);
            if (!rb.isEmpty()) {
                if (line1.length() > 0) line1.append(" · ");
                line1.append(ltr(rb));
            }
            if (!trainNumber.isEmpty()) {
                if (line1.length() > 0) line1.append(" · ");
                line1.append("🚆 ").append(ltr(trainNumber));
            }
            String compactBody = line1.length() > 0 ? line1.toString() : "מוכן לסיבוב הבא";

            // Line 2: Short route only
            String bigBody = !route.isEmpty() ? (compactBody + "\n" + route) : compactBody;

            builder.setContentTitle(title)
                .setContentText(compactBody)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(bigBody));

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

            shortChip = !plannedStart.isEmpty() ? plannedStart : "הפסקה";

            PendingIntent startPi = createWidgetBgActionIntent(ctx, "bg-start-trip", shiftId, tripId, "", 4105, 0);
            PendingIntent trainPi = createQuickTrainDialogIntent(
                ctx, shiftId, tripId, trainNumber, rb, !route.isEmpty() ? route : title, 4106
            );

            String trainLabel = !trainNumber.isEmpty() ? ("🚆 " + ltr(trainNumber)) : "🚆 רכבת/RB";
            builder.addAction(0, "▶ התחל סיבוב", startPi)
                .addAction(0, trainLabel, trainPi);
        }

        if (shortChip != null && !shortChip.isEmpty()) {
            liveExtras.putString("android.shortCriticalText", shortChip);
        }
        builder.addExtras(liveExtras);

        Notification notif = builder.build();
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

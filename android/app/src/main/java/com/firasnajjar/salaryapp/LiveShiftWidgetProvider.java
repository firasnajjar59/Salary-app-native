package com.firasnajjar.salaryapp;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import androidx.core.content.ContextCompat;

import org.json.JSONObject;

public class LiveShiftWidgetProvider extends AppWidgetProvider {
    public static final String ACTION_WIDGET_BG = "com.firasnajjar.salaryapp.WIDGET_BG_ACTION";
    public static final String EXTRA_BG_ACTION = "widget_bg_action";
    public static final String EXTRA_BG_VALUE = "widget_bg_value";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context != null && intent != null && ACTION_WIDGET_BG.equals(intent.getAction())) {
            int cancelNotifId = intent.getIntExtra(SalaryNotificationHelper.EXTRA_NOTIF_ID, 0);
            if (cancelNotifId > 0) {
                NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) {
                    try { nm.cancel(cancelNotifId); } catch (Exception ignored) {}
                }
            }
            String bgAction = intent.getStringExtra(EXTRA_BG_ACTION);
            String shiftId = intent.getStringExtra(SalaryNotificationHelper.EXTRA_SHIFT_ID);
            String tripId = intent.getStringExtra(SalaryNotificationHelper.EXTRA_TRIP_ID);
            String value = intent.getStringExtra(EXTRA_BG_VALUE);
            SalaryStateStore.applyBackgroundAction(context, bgAction, shiftId, tripId, value);
            return;
        }
        super.onReceive(context, intent);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        if (appWidgetIds == null) return;
        for (int appWidgetId : appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId);
        }
    }

    public static void updateAllWidgets(Context context) {
        if (context == null) return;
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            ComponentName cn = new ComponentName(context, LiveShiftWidgetProvider.class);
            int[] ids = mgr.getAppWidgetIds(cn);
            if (ids != null && ids.length > 0) {
                for (int id : ids) {
                    updateWidget(context, mgr, id);
                }
            }
        } catch (Exception ignored) {}
    }

    private static void updateWidget(Context ctx, AppWidgetManager mgr, int widgetId) {
        JSONObject state = SalaryStateStore.loadLiveState(ctx);
        RemoteViews views = new RemoteViews(ctx.getPackageName(), R.layout.widget_live_shift);

        boolean hasShift = state.optBoolean("hasShift", false);
        String shiftId = state.optString("shiftId", "");
        String shiftLabel = state.optString("shiftLabel", "אין משמרת היום");
        int completed = state.optInt("completedTrips", 0);
        int total = state.optInt("totalTrips", 0);
        String extraLoopType = state.optString("extraLoopType", "none");
        String nightLineType = state.optString("nightLineType", "none");
        JSONObject active = state.optJSONObject("activeTrip");
        JSONObject next = state.optJSONObject("nextTrip");

        views.setTextViewText(R.id.widgetShiftTitle, hasShift ? shiftLabel : "מחברת · משמרת חי");
        views.setTextViewText(R.id.widgetTripsProgress, total > 0 ? (completed + "/" + total) : "");
        views.setViewVisibility(R.id.widgetTripsProgress, total > 0 ? View.VISIBLE : View.GONE);

        // ONLY header & info text open Mahberet; all buttons execute silently in background!
        PendingIntent openAppPi = SalaryNotificationHelper.createAppActionIntent(ctx, "open-today", shiftId, "", 7100 + widgetId);
        views.setOnClickPendingIntent(R.id.widgetHeaderRow, openAppPi);
        views.setOnClickPendingIntent(R.id.widgetInfoArea, openAppPi);

        int secTextColor = ContextCompat.getColor(ctx, R.color.widget_btn_sec_text);

        if (active != null) {
            String tripId = active.optString("id", "");
            String startTime = active.optString("startTime", "");
            String plannedEnd = active.optString("plannedEnd", "");
            String route = active.optString("route", "");
            String rb = active.optString("rb", "");
            String trainNo = active.optString("trainNumber", "");
            long startEpochMs = active.optLong("startEpochMs", 0L);

            views.setTextViewText(R.id.widgetStatusBadge, "● סיבוב פעיל");
            views.setInt(R.id.widgetStatusBadge, "setBackgroundResource", R.drawable.widget_badge_active);
            views.setTextColor(R.id.widgetStatusBadge, 0xFFFFFFFF);

            if (startEpochMs > 0) {
                long elapsedSinceStart = Math.max(0L, System.currentTimeMillis() - startEpochMs);
                long base = SystemClock.elapsedRealtime() - elapsedSinceStart;
                views.setChronometer(R.id.widgetChronometer, base, null, true);
                views.setViewVisibility(R.id.widgetChronometer, View.VISIBLE);
            } else {
                views.setViewVisibility(R.id.widgetChronometer, View.GONE);
            }

            String primaryLine = !route.isEmpty() ? route : ("התחיל ב־" + startTime);
            views.setTextViewText(R.id.widgetRouteText, primaryLine);

            StringBuilder meta = new StringBuilder();
            if (!startTime.isEmpty()) meta.append("התחיל ").append(startTime);
            if (!plannedEnd.isEmpty()) {
                if (meta.length() > 0) meta.append(" · ");
                meta.append("עד ").append(plannedEnd);
            }
            if (!rb.isEmpty()) {
                if (meta.length() > 0) meta.append(" · ");
                meta.append(rb);
            }
            if (!trainNo.isEmpty()) {
                if (meta.length() > 0) meta.append(" · ");
                meta.append("רכבת ").append(trainNo);
            }
            views.setTextViewText(R.id.widgetMetaText, meta.toString());
            views.setViewVisibility(R.id.widgetMetaText, meta.length() > 0 ? View.VISIBLE : View.GONE);

            // Next-up subtle preview while driving an active trip
            if (next != null) {
                String nStart = next.optString("plannedStart", "");
                String nRoute = next.optString("route", "");
                StringBuilder nextLine = new StringBuilder("הבא בתור: ");
                if (!nStart.isEmpty()) nextLine.append(nStart);
                if (!nRoute.isEmpty()) {
                    if (!nStart.isEmpty()) nextLine.append(" · ");
                    nextLine.append(nRoute);
                }
                views.setTextViewText(R.id.widgetNextUpText, nextLine.toString());
                views.setViewVisibility(R.id.widgetNextUpText, View.VISIBLE);
            } else {
                views.setViewVisibility(R.id.widgetNextUpText, View.GONE);
            }

            // Primary action: Finish active trip IN BACKGROUND (no app launch!)
            views.setTextViewText(R.id.widgetPrimaryBtn, "⏹ סיום סיבוב");
            views.setInt(R.id.widgetPrimaryBtn, "setBackgroundResource", R.drawable.widget_btn_danger);
            PendingIntent finishPi = SalaryNotificationHelper.createWidgetBgActionIntent(
                ctx, "bg-finish-trip", shiftId, tripId, "", 7200 + widgetId, 0
            );
            views.setOnClickPendingIntent(R.id.widgetPrimaryBtn, finishPi);

            // Secondary action: Floating mini-dialog for train number (no full app launch!)
            views.setViewVisibility(R.id.widgetSecondaryBtn, View.VISIBLE);
            views.setTextViewText(R.id.widgetSecondaryBtn, trainNo.isEmpty() ? "🚆 מס׳ רכבת" : ("🚆 רכבת " + trainNo));
            PendingIntent trainPi = SalaryNotificationHelper.createQuickTrainDialogIntent(
                ctx, shiftId, tripId, trainNo, primaryLine, 7300 + widgetId
            );
            views.setOnClickPendingIntent(R.id.widgetSecondaryBtn, trainPi);

        } else if (next != null) {
            String tripId = next.optString("id", "");
            String plannedStart = next.optString("plannedStart", "");
            String plannedEnd = next.optString("plannedEnd", "");
            String route = next.optString("route", "");
            String rb = next.optString("rb", "");
            String trainNo = next.optString("trainNumber", "");

            views.setTextViewText(R.id.widgetStatusBadge, plannedStart.isEmpty() ? "סיבוב הבא" : ("הבא · " + plannedStart));
            views.setInt(R.id.widgetStatusBadge, "setBackgroundResource", R.drawable.widget_badge_next);
            views.setTextColor(R.id.widgetStatusBadge, 0xFFFFFFFF);
            views.setViewVisibility(R.id.widgetChronometer, View.GONE);
            views.setViewVisibility(R.id.widgetNextUpText, View.GONE);

            String primaryLine = !route.isEmpty() ? route : "סיבוב מתוכנן מוכן להתחלה";
            views.setTextViewText(R.id.widgetRouteText, primaryLine);

            StringBuilder meta = new StringBuilder();
            if (!plannedStart.isEmpty() && !plannedEnd.isEmpty()) {
                meta.append("\u2066").append(plannedStart).append("–").append(plannedEnd).append("\u2069");
            }
            if (!rb.isEmpty()) {
                if (meta.length() > 0) meta.append(" · ");
                meta.append(rb);
            }
            if (!trainNo.isEmpty()) {
                if (meta.length() > 0) meta.append(" · ");
                meta.append("רכבת ").append(trainNo);
            }
            views.setTextViewText(R.id.widgetMetaText, meta.toString());
            views.setViewVisibility(R.id.widgetMetaText, meta.length() > 0 ? View.VISIBLE : View.GONE);

            // Primary action: Start planned trip IN BACKGROUND (no app launch!)
            views.setTextViewText(R.id.widgetPrimaryBtn, "▶ התחל סיבוב");
            views.setInt(R.id.widgetPrimaryBtn, "setBackgroundResource", R.drawable.widget_btn_primary);
            PendingIntent startPi = SalaryNotificationHelper.createWidgetBgActionIntent(
                ctx, "bg-start-trip", shiftId, tripId, "", 7400 + widgetId, 0
            );
            views.setOnClickPendingIntent(R.id.widgetPrimaryBtn, startPi);

            // Secondary action: Floating mini-dialog for train number (no full app launch!)
            views.setViewVisibility(R.id.widgetSecondaryBtn, View.VISIBLE);
            views.setTextViewText(R.id.widgetSecondaryBtn, trainNo.isEmpty() ? "🚆 מס׳ רכבת" : ("🚆 רכבת " + trainNo));
            PendingIntent trainPi = SalaryNotificationHelper.createQuickTrainDialogIntent(
                ctx, shiftId, tripId, trainNo, primaryLine, 7500 + widgetId
            );
            views.setOnClickPendingIntent(R.id.widgetSecondaryBtn, trainPi);

        } else {
            views.setTextViewText(R.id.widgetStatusBadge, hasShift ? "משמרת היום" : "אין משמרת");
            views.setInt(R.id.widgetStatusBadge, "setBackgroundResource", R.drawable.widget_badge_idle);
            views.setTextColor(R.id.widgetStatusBadge, ContextCompat.getColor(ctx, R.color.widget_badge_idle_text));
            views.setViewVisibility(R.id.widgetChronometer, View.GONE);
            views.setViewVisibility(R.id.widgetNextUpText, View.GONE);

            if (hasShift) {
                views.setTextViewText(R.id.widgetRouteText, total > 0 ? "כל הסיבובים הושלמו ✓" : "משמרת פעילה · ללא סיבוב מתוכנן");
                views.setTextViewText(R.id.widgetMetaText, "אפשר להתחיל סיבוב חופשי או לסמן תוספות למטה");
                views.setViewVisibility(R.id.widgetMetaText, View.VISIBLE);

                // Start a free unscheduled trip right in the background!
                views.setTextViewText(R.id.widgetPrimaryBtn, "▶ סיבוב חופשי");
                views.setInt(R.id.widgetPrimaryBtn, "setBackgroundResource", R.drawable.widget_btn_primary);
                PendingIntent freeTripPi = SalaryNotificationHelper.createWidgetBgActionIntent(
                    ctx, "bg-start-free-trip", shiftId, "", "", 7600 + widgetId, 0
                );
                views.setOnClickPendingIntent(R.id.widgetPrimaryBtn, freeTripPi);

                views.setViewVisibility(R.id.widgetSecondaryBtn, View.VISIBLE);
                views.setTextViewText(R.id.widgetSecondaryBtn, "📋 פתח משמרת");
                views.setOnClickPendingIntent(R.id.widgetSecondaryBtn, openAppPi);
            } else {
                views.setTextViewText(R.id.widgetRouteText, "לא הוזנה משמרת להיום");
                views.setTextViewText(R.id.widgetMetaText, "הקש לפתיחת מחברת והוספת משמרת");
                views.setViewVisibility(R.id.widgetMetaText, View.VISIBLE);

                views.setTextViewText(R.id.widgetPrimaryBtn, "📋 פתח מחברת");
                views.setInt(R.id.widgetPrimaryBtn, "setBackgroundResource", R.drawable.widget_btn_primary);
                views.setOnClickPendingIntent(R.id.widgetPrimaryBtn, openAppPi);
                views.setViewVisibility(R.id.widgetSecondaryBtn, View.GONE);
            }
        }

        // Quick Shift Extras Row (Half Loop / Full Loop / Night Line — 100% background toggles!)
        if (hasShift) {
            views.setViewVisibility(R.id.widgetExtrasRow, View.VISIBLE);

            boolean isHalf = "half".equals(extraLoopType);
            boolean isFull = "full".equals(extraLoopType);
            views.setTextViewText(R.id.widgetChipHalfLoop, isHalf ? "✓ חצי סיבוב" : "חצי סיבוב");
            views.setInt(R.id.widgetChipHalfLoop, "setBackgroundResource", isHalf ? R.drawable.widget_chip_on : R.drawable.widget_chip_off);
            views.setTextColor(R.id.widgetChipHalfLoop, isHalf ? 0xFFFFFFFF : secTextColor);
            views.setOnClickPendingIntent(
                R.id.widgetChipHalfLoop,
                SalaryNotificationHelper.createWidgetBgActionIntent(ctx, "bg-toggle-extra-loop", shiftId, "", "half", 7700 + widgetId, 0)
            );

            views.setTextViewText(R.id.widgetChipFullLoop, isFull ? "✓ סיבוב מלא" : "סיבוב מלא");
            views.setInt(R.id.widgetChipFullLoop, "setBackgroundResource", isFull ? R.drawable.widget_chip_on : R.drawable.widget_chip_off);
            views.setTextColor(R.id.widgetChipFullLoop, isFull ? 0xFFFFFFFF : secTextColor);
            views.setOnClickPendingIntent(
                R.id.widgetChipFullLoop,
                SalaryNotificationHelper.createWidgetBgActionIntent(ctx, "bg-toggle-extra-loop", shiftId, "", "full", 7800 + widgetId, 0)
            );

            boolean hasNight = "to2".equals(nightLineType) || "to3".equals(nightLineType) || "over3".equals(nightLineType);
            String nightLabel = "🌙 לילה";
            if ("to2".equals(nightLineType)) nightLabel = "✓ עד 02:00";
            else if ("to3".equals(nightLineType)) nightLabel = "✓ עד 03:00";
            else if ("over3".equals(nightLineType)) nightLabel = "✓ מעל 03:00";

            views.setTextViewText(R.id.widgetChipNightLine, nightLabel);
            views.setInt(R.id.widgetChipNightLine, "setBackgroundResource", hasNight ? R.drawable.widget_chip_night_on : R.drawable.widget_chip_off);
            views.setTextColor(R.id.widgetChipNightLine, hasNight ? 0xFFFFFFFF : secTextColor);
            views.setOnClickPendingIntent(
                R.id.widgetChipNightLine,
                SalaryNotificationHelper.createWidgetBgActionIntent(ctx, "bg-cycle-night-line", shiftId, "", "", 7900 + widgetId, 0)
            );
        } else {
            views.setViewVisibility(R.id.widgetExtrasRow, View.GONE);
        }

        mgr.updateAppWidget(widgetId, views);
    }
}

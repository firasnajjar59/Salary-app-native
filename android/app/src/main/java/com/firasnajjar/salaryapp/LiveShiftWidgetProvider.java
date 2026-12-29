package com.firasnajjar.salaryapp;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

public class LiveShiftWidgetProvider extends AppWidgetProvider {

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
        JSONObject active = state.optJSONObject("activeTrip");
        JSONObject next = state.optJSONObject("nextTrip");

        views.setTextViewText(R.id.widgetShiftTitle, hasShift ? shiftLabel : "מחברת · משמרת חי");
        views.setTextViewText(R.id.widgetTripsProgress, total > 0 ? (completed + "/" + total + " סיבובים") : "");
        views.setViewVisibility(R.id.widgetTripsProgress, total > 0 ? View.VISIBLE : View.GONE);

        PendingIntent openRoot = SalaryNotificationHelper.createAppActionIntent(ctx, "open-today", shiftId, "", 7100 + widgetId);
        views.setOnClickPendingIntent(R.id.widgetRoot, openRoot);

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

            // Primary action: Finish active trip
            views.setTextViewText(R.id.widgetPrimaryBtn, "⏹ סיום סיבוב");
            views.setInt(R.id.widgetPrimaryBtn, "setBackgroundResource", R.drawable.widget_btn_danger);
            PendingIntent finishPi = SalaryNotificationHelper.createAppActionIntent(ctx, "finish-trip", shiftId, tripId, 7200 + widgetId);
            views.setOnClickPendingIntent(R.id.widgetPrimaryBtn, finishPi);

            // Secondary action: Edit trip / Train number
            views.setViewVisibility(R.id.widgetSecondaryBtn, View.VISIBLE);
            views.setTextViewText(R.id.widgetSecondaryBtn, trainNo.isEmpty() ? "🚆 מס׳ רכבת" : ("🚆 רכבת " + trainNo));
            PendingIntent editPi = SalaryNotificationHelper.createAppActionIntent(ctx, "edit-trip", shiftId, tripId, 7300 + widgetId);
            views.setOnClickPendingIntent(R.id.widgetSecondaryBtn, editPi);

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

            views.setTextViewText(R.id.widgetRouteText, !route.isEmpty() ? route : "סיבוב מתוכנן מוכן להתחלה");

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

            // Primary action: Start planned trip
            views.setTextViewText(R.id.widgetPrimaryBtn, "▶ התחל סיבוב");
            views.setInt(R.id.widgetPrimaryBtn, "setBackgroundResource", R.drawable.widget_btn_primary);
            PendingIntent startPi = SalaryNotificationHelper.createAppActionIntent(ctx, "start-trip", shiftId, tripId, 7400 + widgetId);
            views.setOnClickPendingIntent(R.id.widgetPrimaryBtn, startPi);

            // Secondary action: Edit trip / Train number
            views.setViewVisibility(R.id.widgetSecondaryBtn, View.VISIBLE);
            views.setTextViewText(R.id.widgetSecondaryBtn, "🚆 מס׳ רכבת");
            PendingIntent editPi = SalaryNotificationHelper.createAppActionIntent(ctx, "edit-trip", shiftId, tripId, 7500 + widgetId);
            views.setOnClickPendingIntent(R.id.widgetSecondaryBtn, editPi);

        } else {
            views.setTextViewText(R.id.widgetStatusBadge, hasShift ? "משמרת היום" : "אין משמרת");
            views.setInt(R.id.widgetStatusBadge, "setBackgroundResource", R.drawable.widget_badge_idle);
            views.setTextColor(R.id.widgetStatusBadge, androidx.core.content.ContextCompat.getColor(ctx, R.color.widget_badge_idle_text));
            views.setViewVisibility(R.id.widgetChronometer, View.GONE);

            if (hasShift) {
                views.setTextViewText(R.id.widgetRouteText, total > 0 ? "כל הסיבובים הושלמו ✓" : "אין סיבובים מתוכננים");
                views.setTextViewText(R.id.widgetMetaText, "הקש להוספת סיבוב או לעריכת המשמרת");
                views.setViewVisibility(R.id.widgetMetaText, View.VISIBLE);

                views.setTextViewText(R.id.widgetPrimaryBtn, "＋ פתח משמרת");
                views.setInt(R.id.widgetPrimaryBtn, "setBackgroundResource", R.drawable.widget_btn_primary);
                views.setOnClickPendingIntent(R.id.widgetPrimaryBtn, openRoot);

                views.setViewVisibility(R.id.widgetSecondaryBtn, View.VISIBLE);
                views.setTextViewText(R.id.widgetSecondaryBtn, "🚆 סיבוב חדש");
                PendingIntent addTripPi = SalaryNotificationHelper.createAppActionIntent(ctx, "edit-trip", shiftId, "", 7600 + widgetId);
                views.setOnClickPendingIntent(R.id.widgetSecondaryBtn, addTripPi);
            } else {
                views.setTextViewText(R.id.widgetRouteText, "לא הוזנה משמרת להיום");
                views.setTextViewText(R.id.widgetMetaText, "פתח את מחברת להוספת משמרת");
                views.setViewVisibility(R.id.widgetMetaText, View.VISIBLE);

                views.setTextViewText(R.id.widgetPrimaryBtn, "📋 פתח מחברת");
                views.setInt(R.id.widgetPrimaryBtn, "setBackgroundResource", R.drawable.widget_btn_primary);
                views.setOnClickPendingIntent(R.id.widgetPrimaryBtn, openRoot);
                views.setViewVisibility(R.id.widgetSecondaryBtn, View.GONE);
            }
        }

        mgr.updateAppWidget(widgetId, views);
    }
}

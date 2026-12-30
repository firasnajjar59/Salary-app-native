package com.firasnajjar.salaryapp;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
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

    private static void bindRbAndTrainPills(RemoteViews views, String rb, String trainNo) {
        if (rb != null && !rb.isEmpty()) {
            views.setTextViewText(R.id.widgetRbPill, SalaryNotificationHelper.ltr(rb));
            views.setViewVisibility(R.id.widgetRbPill, View.VISIBLE);
        } else {
            views.setViewVisibility(R.id.widgetRbPill, View.GONE);
        }
        if (trainNo != null && !trainNo.isEmpty()) {
            views.setTextViewText(R.id.widgetTrainPill, "🚆 " + SalaryNotificationHelper.ltr(trainNo));
            views.setViewVisibility(R.id.widgetTrainPill, View.VISIBLE);
        } else {
            views.setViewVisibility(R.id.widgetTrainPill, View.GONE);
        }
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
        if (total > 0) {
            views.setTextViewText(R.id.widgetTripsProgress, SalaryNotificationHelper.ltr(completed + "/" + total));
            views.setViewVisibility(R.id.widgetTripsProgress, View.VISIBLE);
        } else {
            views.setViewVisibility(R.id.widgetTripsProgress, View.GONE);
        }

        // ONLY header & info area open Mahberet; all action buttons stay in background!
        PendingIntent openAppPi = SalaryNotificationHelper.createAppActionIntent(ctx, "open-today", shiftId, "", 7100 + widgetId);
        views.setOnClickPendingIntent(R.id.widgetHeaderRow, openAppPi);
        views.setOnClickPendingIntent(R.id.widgetInfoArea, openAppPi);

        // Reset dynamic visibility
        views.setViewVisibility(R.id.widgetHeroTime, View.GONE);
        views.setViewVisibility(R.id.widgetChronometer, View.GONE);
        views.setViewVisibility(R.id.widgetStatusBadge, View.GONE);
        views.setViewVisibility(R.id.widgetCountdownPill, View.GONE);
        views.setViewVisibility(R.id.widgetRbPill, View.GONE);
        views.setViewVisibility(R.id.widgetTrainPill, View.GONE);
        views.setViewVisibility(R.id.widgetEndTimeText, View.GONE);

        String activeTripId = "";
        long now = System.currentTimeMillis();

        if (active != null) {
            String tripId = active.optString("id", "");
            activeTripId = tripId;
            String startTime = active.optString("startTime", "");
            String plannedEnd = active.optString("plannedEnd", "");
            String route = SalaryNotificationHelper.shortRoute(active.optString("route", ""));
            String rb = active.optString("rb", "");
            String trainNo = active.optString("trainNumber", "");
            long startEpochMs = active.optLong("startEpochMs", 0L);

            if (startEpochMs > 0) {
                long base = SystemClock.elapsedRealtime() - Math.max(0L, now - startEpochMs);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    views.setChronometerCountDown(R.id.widgetChronometer, false);
                }
                views.setChronometer(R.id.widgetChronometer, base, null, true);
                views.setViewVisibility(R.id.widgetChronometer, View.VISIBLE);
            } else {
                views.setTextViewText(R.id.widgetHeroTime, !startTime.isEmpty() ? SalaryNotificationHelper.ltr(startTime) : "פעיל");
                views.setViewVisibility(R.id.widgetHeroTime, View.VISIBLE);
            }

            views.setTextViewText(R.id.widgetStatusBadge, "● פעיל");
            views.setInt(R.id.widgetStatusBadge, "setBackgroundResource", R.drawable.widget_badge_active);
            views.setTextColor(R.id.widgetStatusBadge, 0xFFFFFFFF);
            views.setViewVisibility(R.id.widgetStatusBadge, View.VISIBLE);

            bindRbAndTrainPills(views, rb, trainNo);

            String primaryRoute = !route.isEmpty() ? route : ("התחיל " + SalaryNotificationHelper.ltr(startTime));
            views.setTextViewText(R.id.widgetRouteText, primaryRoute);
            if (!plannedEnd.isEmpty()) {
                views.setTextViewText(R.id.widgetEndTimeText, "עד " + SalaryNotificationHelper.ltr(plannedEnd));
                views.setViewVisibility(R.id.widgetEndTimeText, View.VISIBLE);
            }

            // Primary action: Finish active trip IN BACKGROUND
            views.setTextViewText(R.id.widgetPrimaryBtn, "⏹ סיום סיבוב");
            views.setInt(R.id.widgetPrimaryBtn, "setBackgroundResource", R.drawable.widget_btn_danger);
            PendingIntent finishPi = SalaryNotificationHelper.createWidgetBgActionIntent(
                ctx, "bg-finish-trip", shiftId, tripId, "", 7200 + widgetId, 0
            );
            views.setOnClickPendingIntent(R.id.widgetPrimaryBtn, finishPi);

            // Secondary action: Floating Train + RB dialog
            views.setViewVisibility(R.id.widgetSecondaryBtn, View.VISIBLE);
            views.setTextViewText(R.id.widgetSecondaryBtn, "🚆 רכבת / RB");
            PendingIntent trainPi = SalaryNotificationHelper.createQuickTrainDialogIntent(
                ctx, shiftId, tripId, trainNo, rb, primaryRoute, 7300 + widgetId
            );
            views.setOnClickPendingIntent(R.id.widgetSecondaryBtn, trainPi);

        } else if (next != null) {
            String tripId = next.optString("id", "");
            String plannedStart = next.optString("plannedStart", "");
            String plannedEnd = next.optString("plannedEnd", "");
            String route = SalaryNotificationHelper.shortRoute(next.optString("route", ""));
            String rb = next.optString("rb", "");
            String trainNo = next.optString("trainNumber", "");
            long nextStartMs = next.optLong("plannedStartEpochMs", 0L);

            // BIG Hero departure time (instant scan!)
            views.setTextViewText(R.id.widgetHeroTime, !plannedStart.isEmpty() ? SalaryNotificationHelper.ltr(plannedStart) : "הבא");
            views.setViewVisibility(R.id.widgetHeroTime, View.VISIBLE);

            // Live countdown pill right beside the departure time (or static "הבא" pill if past)
            if (nextStartMs > now && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                long base = SystemClock.elapsedRealtime() + (nextStartMs - now);
                views.setChronometerCountDown(R.id.widgetCountdownPill, true);
                views.setChronometer(R.id.widgetCountdownPill, base, null, true);
                views.setViewVisibility(R.id.widgetCountdownPill, View.VISIBLE);
            } else {
                views.setTextViewText(R.id.widgetStatusBadge, "הבא");
                views.setInt(R.id.widgetStatusBadge, "setBackgroundResource", R.drawable.widget_badge_next);
                views.setTextColor(R.id.widgetStatusBadge, 0xFFFFFFFF);
                views.setViewVisibility(R.id.widgetStatusBadge, View.VISIBLE);
            }

            bindRbAndTrainPills(views, rb, trainNo);

            String primaryRoute = !route.isEmpty() ? route : "סיבוב מוכן להתחלה";
            views.setTextViewText(R.id.widgetRouteText, primaryRoute);
            if (!plannedEnd.isEmpty()) {
                views.setTextViewText(R.id.widgetEndTimeText, "עד " + SalaryNotificationHelper.ltr(plannedEnd));
                views.setViewVisibility(R.id.widgetEndTimeText, View.VISIBLE);
            }

            // Primary action: Start planned trip IN BACKGROUND
            views.setTextViewText(R.id.widgetPrimaryBtn, "▶ התחל סיבוב");
            views.setInt(R.id.widgetPrimaryBtn, "setBackgroundResource", R.drawable.widget_btn_primary);
            PendingIntent startPi = SalaryNotificationHelper.createWidgetBgActionIntent(
                ctx, "bg-start-trip", shiftId, tripId, "", 7400 + widgetId, 0
            );
            views.setOnClickPendingIntent(R.id.widgetPrimaryBtn, startPi);

            // Secondary action: Floating Train + RB dialog
            views.setViewVisibility(R.id.widgetSecondaryBtn, View.VISIBLE);
            views.setTextViewText(R.id.widgetSecondaryBtn, "🚆 רכבת / RB");
            PendingIntent trainPi = SalaryNotificationHelper.createQuickTrainDialogIntent(
                ctx, shiftId, tripId, trainNo, rb, primaryRoute, 7500 + widgetId
            );
            views.setOnClickPendingIntent(R.id.widgetSecondaryBtn, trainPi);

        } else {
            views.setTextViewText(R.id.widgetStatusBadge, hasShift ? "משמרת היום" : "יום חופשי");
            views.setInt(R.id.widgetStatusBadge, "setBackgroundResource", R.drawable.widget_badge_idle);
            views.setTextColor(R.id.widgetStatusBadge, ContextCompat.getColor(ctx, R.color.widget_badge_idle_text));
            views.setViewVisibility(R.id.widgetStatusBadge, View.VISIBLE);

            if (hasShift) {
                views.setTextViewText(R.id.widgetRouteText, total > 0 ? "כל הסיבובים הושלמו ✓" : "ללא סיבובים מתוכננים");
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
                views.setTextViewText(R.id.widgetPrimaryBtn, "📋 פתח מחברת");
                views.setInt(R.id.widgetPrimaryBtn, "setBackgroundResource", R.drawable.widget_btn_primary);
                views.setOnClickPendingIntent(R.id.widgetPrimaryBtn, openAppPi);
                views.setViewVisibility(R.id.widgetSecondaryBtn, View.GONE);
            }
        }

        // Bottom row: Quick Report & Approval (auto-linked to active trip!)
        if (hasShift) {
            views.setViewVisibility(R.id.widgetTripDocsRow, View.VISIBLE);
            boolean linkedToActive = !activeTripId.isEmpty();
            views.setTextViewText(R.id.widgetReportBtn, linkedToActive ? "📝 דוח לסיבוב" : "📝 דוח");
            views.setTextViewText(R.id.widgetApprovalBtn, linkedToActive ? "✅ אישור לסיבוב" : "✅ אישור / שינוי");

            PendingIntent reportPi = SalaryNotificationHelper.createAppActionIntent(
                ctx, "open-report", shiftId, activeTripId, 7700 + widgetId
            );
            PendingIntent approvalPi = SalaryNotificationHelper.createAppActionIntent(
                ctx, "open-approval", shiftId, activeTripId, 7800 + widgetId
            );
            views.setOnClickPendingIntent(R.id.widgetReportBtn, reportPi);
            views.setOnClickPendingIntent(R.id.widgetApprovalBtn, approvalPi);
        } else {
            views.setViewVisibility(R.id.widgetTripDocsRow, View.GONE);
        }

        mgr.updateAppWidget(widgetId, views);
    }
}

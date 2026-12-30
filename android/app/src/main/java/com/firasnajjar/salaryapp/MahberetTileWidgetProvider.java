package com.firasnajjar.salaryapp;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import androidx.core.content.ContextCompat;

import org.json.JSONObject;

/**
 * Second home screen widget: sleek Material You 2x2 configurable metric tile.
 * Users can place multiple instances on their home screen and pick what each tile shows:
 *   1. monthly_salary  — שכר מצטבר החודש + שעות עבודה
 *   2. next_shift      — המשמרת הבאה (DD, שעות, יום וקו)
 *   3. today_trips     — המשמרת היום (X מתוך Y סיבובים שבוצעו)
 *   4. next_trip       — הנסיעה הבאה (טיימר ספירה לאחור חי + RB ומסלול)
 */
public class MahberetTileWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        if (appWidgetIds == null) return;
        for (int id : appWidgetIds) {
            updateWidget(context, appWidgetManager, id);
        }
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        if (context == null || appWidgetIds == null) return;
        for (int id : appWidgetIds) {
            SalaryStateStore.removeTileWidgetMode(context, id);
        }
    }

    public static void updateSingleWidget(Context context, int widgetId) {
        if (context == null || widgetId <= 0) return;
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            updateWidget(context, mgr, widgetId);
        } catch (Exception ignored) {}
    }

    public static void updateAllWidgets(Context context) {
        if (context == null) return;
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            ComponentName cn = new ComponentName(context, MahberetTileWidgetProvider.class);
            int[] ids = mgr.getAppWidgetIds(cn);
            if (ids != null && ids.length > 0) {
                for (int id : ids) {
                    updateWidget(context, mgr, id);
                }
            }
        } catch (Exception ignored) {}
    }

    private static void updateWidget(Context ctx, AppWidgetManager mgr, int widgetId) {
        String mode = SalaryStateStore.getTileWidgetMode(ctx, widgetId);
        JSONObject state = SalaryStateStore.loadLiveState(ctx);
        JSONObject tileStats = state.optJSONObject("tileStats");
        if (tileStats == null) tileStats = new JSONObject();

        RemoteViews views = new RemoteViews(ctx.getPackageName(), R.layout.widget_summary_tile);

        // Reset optional views
        views.setViewVisibility(R.id.tileBigValue, View.VISIBLE);
        views.setViewVisibility(R.id.tileBigChrono, View.GONE);
        views.setViewVisibility(R.id.tileMidLine, View.GONE);
        views.setViewVisibility(R.id.tileProgress, View.GONE);
        views.setViewVisibility(R.id.tileDivider, View.GONE);

        String shiftId = state.optString("shiftId", "");
        String tapAction = "open-today";

        if ("next_shift".equals(mode)) {
            tapAction = "open-shifts";
            views.setInt(R.id.tileRoot, "setBackgroundResource", R.drawable.widget_tile_bg_next_shift);
            views.setTextColor(R.id.tileLabel, ContextCompat.getColor(ctx, R.color.tile_next_shift_label));
            views.setTextViewText(R.id.tileLabel, "המשמרת הבאה");

            String dd = tileStats.optString("nextShiftDd", "");
            String times = tileStats.optString("nextShiftTimes", "");
            String sub = tileStats.optString("nextShiftSub", "");

            if (!dd.isEmpty() || !times.isEmpty()) {
                views.setTextViewText(R.id.tileBigValue, !dd.isEmpty() ? dd : "משמרת");
                if (!times.isEmpty()) {
                    views.setTextViewText(R.id.tileMidLine, times);
                    views.setViewVisibility(R.id.tileMidLine, View.VISIBLE);
                }
                views.setViewVisibility(R.id.tileDivider, View.VISIBLE);
                views.setTextViewText(R.id.tileFooter, !sub.isEmpty() ? sub : "מתוכננת במחברת");
            } else {
                views.setTextViewText(R.id.tileBigValue, "—");
                views.setViewVisibility(R.id.tileDivider, View.VISIBLE);
                views.setTextViewText(R.id.tileFooter, "אין משמרת עתידית");
            }

        } else if ("today_trips".equals(mode)) {
            tapAction = "open-today";
            views.setInt(R.id.tileRoot, "setBackgroundResource", R.drawable.widget_tile_bg_today);
            views.setTextColor(R.id.tileLabel, ContextCompat.getColor(ctx, R.color.tile_today_label));
            views.setTextViewText(R.id.tileLabel, "המשמרת היום");

            boolean hasShift = state.optBoolean("hasShift", false);
            int completed = state.optInt("completedTrips", 0);
            int total = state.optInt("totalTrips", 0);

            if (hasShift && total > 0) {
                views.setTextViewText(R.id.tileBigValue, completed + " מתוך " + total);
                int pct = Math.max(0, Math.min(100, (int) Math.round((completed * 100.0) / total)));
                views.setProgressBar(R.id.tileProgress, 100, pct, false);
                views.setViewVisibility(R.id.tileProgress, View.VISIBLE);
                views.setTextViewText(R.id.tileFooter, "סיבובים שבוצעו");
            } else if (hasShift) {
                views.setTextViewText(R.id.tileBigValue, "משמרת חי");
                views.setTextViewText(R.id.tileFooter, state.optString("shiftLabel", "ללא סיבובים מתוכננים"));
            } else {
                views.setTextViewText(R.id.tileBigValue, "יום חופשי");
                views.setTextViewText(R.id.tileFooter, "אין משמרת להיום");
            }

        } else if ("next_trip".equals(mode)) {
            tapAction = "open-today";
            views.setInt(R.id.tileRoot, "setBackgroundResource", R.drawable.widget_tile_bg_next_trip);
            views.setTextColor(R.id.tileLabel, ContextCompat.getColor(ctx, R.color.tile_next_trip_label));

            JSONObject active = state.optJSONObject("activeTrip");
            JSONObject next = state.optJSONObject("nextTrip");
            long now = System.currentTimeMillis();

            if (active != null) {
                views.setTextViewText(R.id.tileLabel, "● סיבוב פעיל");
                long startEpoch = active.optLong("startEpochMs", 0L);
                if (startEpoch > 0L) {
                    long base = SystemClock.elapsedRealtime() - Math.max(0L, now - startEpoch);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        views.setChronometerCountDown(R.id.tileBigChrono, false);
                    }
                    views.setChronometer(R.id.tileBigChrono, base, null, true);
                    views.setViewVisibility(R.id.tileBigValue, View.GONE);
                    views.setViewVisibility(R.id.tileBigChrono, View.VISIBLE);
                } else {
                    views.setTextViewText(R.id.tileBigValue, active.optString("startTime", "פעיל"));
                }
                String rb = active.optString("rb", "");
                String end = active.optString("plannedEnd", "");
                String mid = (!rb.isEmpty() && !end.isEmpty())
                    ? (SalaryNotificationHelper.ltr(rb) + " · עד " + SalaryNotificationHelper.ltr(end))
                    : (!rb.isEmpty() ? SalaryNotificationHelper.ltr(rb) : (!end.isEmpty() ? ("עד " + SalaryNotificationHelper.ltr(end)) : ""));
                if (!mid.isEmpty()) {
                    views.setTextViewText(R.id.tileMidLine, mid);
                    views.setViewVisibility(R.id.tileMidLine, View.VISIBLE);
                }
                String shortR = SalaryNotificationHelper.shortRoute(active.optString("route", ""));
                views.setTextViewText(R.id.tileFooter, !shortR.isEmpty() ? shortR : "סיבוב בתנועה");
            } else if (next != null) {
                views.setTextViewText(R.id.tileLabel, "הנסיעה הבאה");
                String pStart = next.optString("plannedStart", "");
                long nextEpoch = next.optLong("plannedStartEpochMs", 0L);
                if (nextEpoch > now && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    long base = SystemClock.elapsedRealtime() + (nextEpoch - now);
                    views.setChronometerCountDown(R.id.tileBigChrono, true);
                    views.setChronometer(R.id.tileBigChrono, base, null, true);
                    views.setViewVisibility(R.id.tileBigValue, View.GONE);
                    views.setViewVisibility(R.id.tileBigChrono, View.VISIBLE);
                } else {
                    views.setTextViewText(R.id.tileBigValue, !pStart.isEmpty() ? SalaryNotificationHelper.ltr(pStart) : "מוכן");
                }
                String rb = next.optString("rb", "");
                String mid = (!rb.isEmpty() && !pStart.isEmpty())
                    ? (SalaryNotificationHelper.ltr(rb) + " · " + SalaryNotificationHelper.ltr(pStart))
                    : (!rb.isEmpty() ? SalaryNotificationHelper.ltr(rb) : SalaryNotificationHelper.ltr(pStart));
                if (!mid.isEmpty()) {
                    views.setTextViewText(R.id.tileMidLine, mid);
                    views.setViewVisibility(R.id.tileMidLine, View.VISIBLE);
                }
                String shortR = SalaryNotificationHelper.shortRoute(next.optString("route", ""));
                views.setTextViewText(R.id.tileFooter, !shortR.isEmpty() ? shortR : "סיבוב מתוכנן");
            } else {
                views.setTextViewText(R.id.tileLabel, "הנסיעה הבאה");
                views.setTextViewText(R.id.tileBigValue, "—");
                views.setTextViewText(R.id.tileFooter, "אין נסיעה מתוכננת");
            }

        } else {
            // Default: monthly_salary
            tapAction = "open-summary";
            views.setInt(R.id.tileRoot, "setBackgroundResource", R.drawable.widget_tile_bg_salary);
            views.setTextColor(R.id.tileLabel, ContextCompat.getColor(ctx, R.color.tile_salary_label));
            String monthTitle = tileStats.optString("monthlyTitle", "שכר מצטבר החודש");
            views.setTextViewText(R.id.tileLabel, monthTitle);

            String netText = tileStats.optString("monthlyNetText", "₪0");
            String hoursText = tileStats.optString("monthlyHoursText", "0 שעות עבודה");
            int pct = Math.max(0, Math.min(100, tileStats.optInt("monthlyProgressPct", 0)));

            views.setTextViewText(R.id.tileBigValue, netText);
            views.setProgressBar(R.id.tileProgress, 100, pct, false);
            views.setViewVisibility(R.id.tileProgress, View.VISIBLE);
            views.setTextViewText(R.id.tileFooter, hoursText);
        }

        PendingIntent openPi = SalaryNotificationHelper.createAppActionIntent(ctx, tapAction, shiftId, "", 8200 + widgetId);
        views.setOnClickPendingIntent(R.id.tileRoot, openPi);

        mgr.updateAppWidget(widgetId, views);
    }
}

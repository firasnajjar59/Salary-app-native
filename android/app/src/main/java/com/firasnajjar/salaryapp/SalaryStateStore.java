package com.firasnajjar.salaryapp;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

public final class SalaryStateStore {
    private static final String PREFS_NAME = "salary_native_store_v1";
    private static final String KEY_LIVE_STATE = "live_state_json";
    private static final String KEY_ALARMS = "scheduled_alarms_json";
    private static final String KEY_PENDING_ACTION = "pending_action_json";

    private SalaryStateStore() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static void saveLiveState(Context ctx, JSONObject state) {
        if (state == null) return;
        prefs(ctx).edit().putString(KEY_LIVE_STATE, state.toString()).apply();
    }

    public static JSONObject loadLiveState(Context ctx) {
        String raw = prefs(ctx).getString(KEY_LIVE_STATE, null);
        if (raw == null || raw.isEmpty()) return new JSONObject();
        try {
            return new JSONObject(raw);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static void saveAlarms(Context ctx, JSONArray alarms) {
        prefs(ctx).edit().putString(KEY_ALARMS, alarms != null ? alarms.toString() : "[]").apply();
    }

    public static JSONArray loadAlarms(Context ctx) {
        String raw = prefs(ctx).getString(KEY_ALARMS, "[]");
        try {
            return new JSONArray(raw != null ? raw : "[]");
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public static void savePendingAction(Context ctx, String action, String shiftId, String tripId) {
        if (action == null || action.isEmpty()) return;
        try {
            JSONObject obj = new JSONObject();
            obj.put("action", action);
            obj.put("shiftId", shiftId != null ? shiftId : "");
            obj.put("tripId", tripId != null ? tripId : "");
            obj.put("ts", System.currentTimeMillis());
            prefs(ctx).edit().putString(KEY_PENDING_ACTION, obj.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static JSONObject consumePendingAction(Context ctx) {
        SharedPreferences p = prefs(ctx);
        String raw = p.getString(KEY_PENDING_ACTION, null);
        if (raw == null || raw.isEmpty()) return null;
        p.edit().remove(KEY_PENDING_ACTION).apply();
        try {
            JSONObject obj = new JSONObject(raw);
            long ts = obj.optLong("ts", 0);
            if (ts > 0 && (System.currentTimeMillis() - ts) > 120_000L) {
                return null;
            }
            return obj;
        } catch (Exception e) {
            return null;
        }
    }
}

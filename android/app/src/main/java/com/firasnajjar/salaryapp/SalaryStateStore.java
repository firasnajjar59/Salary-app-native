package com.firasnajjar.salaryapp;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

public final class SalaryStateStore {
    private static final String PREFS_NAME = "salary_native_store_v1";
    private static final String KEY_LIVE_STATE = "live_state_json";
    private static final String KEY_ALARMS = "scheduled_alarms_json";
    private static final String KEY_PENDING_ACTION = "pending_action_json";
    private static final String KEY_PRE_TRIP_NOTIF_IDS = "pre_trip_notif_ids";
    private static final String KEY_PENDING_SHARE = "pending_share_json";
    private static final String KEY_DISPATCHER_LISTENER_ENABLED = "dispatcher_listener_enabled";
    private static final String KEY_DISPATCHER_SENDER_FILTER = "dispatcher_sender_filter";
    private static final String KEY_PENDING_DISPATCHER_MSG = "pending_dispatcher_msg_json";
    private static final String KEY_DISPATCHER_SEEN_HASHES = "dispatcher_seen_hashes_json";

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

    public static void savePendingShare(Context ctx, String filePath, String name, String mimeType, String text) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("filePath", filePath != null ? filePath : "");
            obj.put("name", name != null ? name : "");
            obj.put("mimeType", mimeType != null ? mimeType : "");
            obj.put("text", text != null ? text : "");
            obj.put("ts", System.currentTimeMillis());
            prefs(ctx).edit().putString(KEY_PENDING_SHARE, obj.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static JSONObject consumePendingShare(Context ctx) {
        SharedPreferences p = prefs(ctx);
        String raw = p.getString(KEY_PENDING_SHARE, null);
        if (raw == null || raw.isEmpty()) return null;
        p.edit().remove(KEY_PENDING_SHARE).apply();
        try {
            JSONObject obj = new JSONObject(raw);
            long ts = obj.optLong("ts", 0);
            if (ts > 0 && (System.currentTimeMillis() - ts) > 300_000L) {
                return null;
            }
            return obj;
        } catch (Exception e) {
            return null;
        }
    }

    public static void setDispatcherListenerConfig(Context ctx, boolean enabled, String senderFilter) {
        prefs(ctx).edit()
            .putBoolean(KEY_DISPATCHER_LISTENER_ENABLED, enabled)
            .putString(KEY_DISPATCHER_SENDER_FILTER, senderFilter != null ? senderFilter.trim() : "")
            .apply();
    }

    public static boolean isDispatcherListenerEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_DISPATCHER_LISTENER_ENABLED, true);
    }

    public static String getDispatcherSenderFilter(Context ctx) {
        String s = prefs(ctx).getString(KEY_DISPATCHER_SENDER_FILTER, "");
        return s != null ? s.trim() : "";
    }

    public static void savePendingDispatcherMessage(Context ctx, String text, String sender) {
        if (text == null || text.trim().isEmpty()) return;
        try {
            JSONObject obj = new JSONObject();
            obj.put("text", text);
            obj.put("sender", sender != null ? sender : "");
            obj.put("ts", System.currentTimeMillis());
            prefs(ctx).edit().putString(KEY_PENDING_DISPATCHER_MSG, obj.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static JSONObject consumePendingDispatcherMessage(Context ctx) {
        SharedPreferences p = prefs(ctx);
        String raw = p.getString(KEY_PENDING_DISPATCHER_MSG, null);
        if (raw == null || raw.isEmpty()) return null;
        p.edit().remove(KEY_PENDING_DISPATCHER_MSG).apply();
        try {
            JSONObject obj = new JSONObject(raw);
            long ts = obj.optLong("ts", 0L);
            if (ts > 0L && (System.currentTimeMillis() - ts) > 24L * 60L * 60L * 1000L) {
                return null;
            }
            return obj;
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean hasSeenDispatcherHash(Context ctx, String hash) {
        if (hash == null || hash.isEmpty()) return false;
        try {
            String raw = prefs(ctx).getString(KEY_DISPATCHER_SEEN_HASHES, "{}");
            JSONObject map = new JSONObject(raw != null ? raw : "{}");
            long ts = map.optLong(hash, 0L);
            return ts > 0L && (System.currentTimeMillis() - ts) < 12L * 60L * 60L * 1000L;
        } catch (Exception e) {
            return false;
        }
    }

    public static void markDispatcherHashSeen(Context ctx, String hash) {
        if (hash == null || hash.isEmpty()) return;
        try {
            SharedPreferences p = prefs(ctx);
            String raw = p.getString(KEY_DISPATCHER_SEEN_HASHES, "{}");
            JSONObject oldMap = new JSONObject(raw != null ? raw : "{}");
            JSONObject cleaned = new JSONObject();
            long now = System.currentTimeMillis();
            long cutoff = now - (12L * 60L * 60L * 1000L);
            JSONArray keys = oldMap.names();
            if (keys != null) {
                for (int i = 0; i < keys.length(); i++) {
                    String k = keys.optString(i, "");
                    long ts = oldMap.optLong(k, 0L);
                    if (!k.isEmpty() && ts >= cutoff) {
                        cleaned.put(k, ts);
                    }
                }
            }
            cleaned.put(hash, now);
            p.edit().putString(KEY_DISPATCHER_SEEN_HASHES, cleaned.toString()).apply();
        } catch (Exception ignored) {}
    }

    public static void recordPreTripNotifId(Context ctx, int notifId) {
        SharedPreferences p = prefs(ctx);
        Set<String> cur = new HashSet<>(p.getStringSet(KEY_PRE_TRIP_NOTIF_IDS, new HashSet<>()));
        cur.add(String.valueOf(notifId));
        p.edit().putStringSet(KEY_PRE_TRIP_NOTIF_IDS, cur).apply();
    }

    public static Set<Integer> consumePreTripNotifIds(Context ctx) {
        SharedPreferences p = prefs(ctx);
        Set<String> raw = p.getStringSet(KEY_PRE_TRIP_NOTIF_IDS, null);
        Set<Integer> out = new HashSet<>();
        if (raw != null) {
            for (String s : raw) {
                try { out.add(Integer.parseInt(s)); } catch (Exception ignored) {}
            }
            p.edit().remove(KEY_PRE_TRIP_NOTIF_IDS).apply();
        }
        return out;
    }
}

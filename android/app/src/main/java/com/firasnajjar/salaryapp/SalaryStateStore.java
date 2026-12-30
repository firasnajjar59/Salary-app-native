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
    private static final String KEY_WIDGET_MUTATIONS = "widget_mutations_json";
    private static final Object MUTATION_LOCK = new Object();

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

    public static void enqueueWidgetMutation(Context ctx, JSONObject mut) {
        if (ctx == null || mut == null) return;
        synchronized (MUTATION_LOCK) {
            try {
                SharedPreferences p = prefs(ctx);
                String raw = p.getString(KEY_WIDGET_MUTATIONS, "[]");
                JSONArray arr = new JSONArray(raw != null ? raw : "[]");
                long now = System.currentTimeMillis();
                long cutoff = now - (7L * 24L * 60L * 60L * 1000L);
                JSONArray cleaned = new JSONArray();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.optJSONObject(i);
                    if (item != null && item.optLong("ts", now) >= cutoff) {
                        cleaned.put(item);
                    }
                }
                if (!mut.has("ts")) mut.put("ts", now);
                if (!mut.has("id")) mut.put("id", "wm_" + now + "_" + cleaned.length());
                cleaned.put(mut);
                while (cleaned.length() > 100) {
                    JSONArray trimmed = new JSONArray();
                    for (int i = 1; i < cleaned.length(); i++) trimmed.put(cleaned.opt(i));
                    cleaned = trimmed;
                }
                p.edit().putString(KEY_WIDGET_MUTATIONS, cleaned.toString()).apply();
            } catch (Exception ignored) {}
        }
    }

    public static boolean hasPendingWidgetMutations(Context ctx) {
        if (ctx == null) return false;
        synchronized (MUTATION_LOCK) {
            try {
                String raw = prefs(ctx).getString(KEY_WIDGET_MUTATIONS, "[]");
                JSONArray arr = new JSONArray(raw != null ? raw : "[]");
                return arr.length() > 0;
            } catch (Exception e) {
                return false;
            }
        }
    }

    public static JSONArray consumeWidgetMutations(Context ctx) {
        if (ctx == null) return new JSONArray();
        synchronized (MUTATION_LOCK) {
            try {
                SharedPreferences p = prefs(ctx);
                String raw = p.getString(KEY_WIDGET_MUTATIONS, "[]");
                p.edit().remove(KEY_WIDGET_MUTATIONS).apply();
                return new JSONArray(raw != null ? raw : "[]");
            } catch (Exception e) {
                return new JSONArray();
            }
        }
    }

    private static String currentLocalHm() {
        java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US);
        return fmt.format(new java.util.Date());
    }

    /**
     * Executes a live shift widget/notification action 100% in the background without opening MainActivity.
     * Mutates local native liveState immediately, queues a durable mutation for JS localStorage sync,
     * refreshes the active-trip notification + all home screen widgets, and fires gentle haptic feedback.
     */
    public static boolean applyBackgroundAction(Context ctx, String bgAction, String reqShiftId, String reqTripId, String value) {
        if (ctx == null || bgAction == null || bgAction.isEmpty()) return false;
        JSONObject state = loadLiveState(ctx);
        if (!state.optBoolean("hasShift", false)) return false;

        String shiftId = state.optString("shiftId", "");
        if (shiftId.isEmpty() && reqShiftId != null) shiftId = reqShiftId;
        if (shiftId.isEmpty()) return false;

        long nowMs = System.currentTimeMillis();
        String nowHm = currentLocalHm();
        boolean changed = false;

        try {
            if ("bg-start-trip".equals(bgAction) || "bg-start-free-trip".equals(bgAction)) {
                JSONObject existingActive = state.optJSONObject("activeTrip");
                if (existingActive != null) {
                    // Already running a trip — refresh widget/notification without clobbering or popping alerts
                    ActiveTripForegroundService.syncWithState(ctx, state);
                    LiveShiftWidgetProvider.updateAllWidgets(ctx);
                    return false;
                }

                JSONArray upcoming = state.optJSONArray("upcomingTrips");
                if (upcoming == null) upcoming = new JSONArray();
                JSONObject chosen = null;
                int chosenIdx = -1;

                if ("bg-start-trip".equals(bgAction)) {
                    if (reqTripId != null && !reqTripId.isEmpty()) {
                        for (int i = 0; i < upcoming.length(); i++) {
                            JSONObject u = upcoming.optJSONObject(i);
                            if (u != null && reqTripId.equals(u.optString("id", ""))) {
                                chosen = u;
                                chosenIdx = i;
                                break;
                            }
                        }
                    }
                    if (chosen == null && upcoming.length() > 0) {
                        chosen = upcoming.optJSONObject(0);
                        chosenIdx = 0;
                    }
                    if (chosen == null) {
                        JSONObject nextFallback = state.optJSONObject("nextTrip");
                        if (nextFallback != null) chosen = nextFallback;
                    }
                }

                boolean isFree = (chosen == null);
                String resolvedTripId;
                JSONObject activeObj;
                if (!isFree) {
                    resolvedTripId = chosen.optString("id", "");
                    activeObj = new JSONObject(chosen.toString());
                    activeObj.put("startTime", nowHm);
                    activeObj.put("startEpochMs", nowMs);

                    JSONArray remaining = new JSONArray();
                    for (int i = 0; i < upcoming.length(); i++) {
                        if (i == chosenIdx) continue;
                        JSONObject u = upcoming.optJSONObject(i);
                        if (u != null && !resolvedTripId.equals(u.optString("id", ""))) {
                            remaining.put(u);
                        }
                    }
                    state.put("upcomingTrips", remaining);
                    state.put("nextTrip", remaining.length() > 0 ? remaining.optJSONObject(0) : JSONObject.NULL);
                } else {
                    resolvedTripId = "wt_" + nowMs;
                    activeObj = new JSONObject();
                    activeObj.put("id", resolvedTripId);
                    activeObj.put("startTime", nowHm);
                    activeObj.put("startEpochMs", nowMs);
                    activeObj.put("plannedStart", "");
                    activeObj.put("plannedEnd", "");
                    activeObj.put("route", "סיבוב חופשי");
                    activeObj.put("rb", "");
                    activeObj.put("trainNumber", "");
                    activeObj.put("isEmpty", false);
                    state.put("totalTrips", state.optInt("totalTrips", 0) + 1);
                }

                state.put("activeTrip", activeObj);
                saveLiveState(ctx, state);

                JSONObject mut = new JSONObject();
                mut.put("type", "start-trip");
                mut.put("shiftId", shiftId);
                mut.put("tripId", resolvedTripId);
                mut.put("timeHm", nowHm);
                mut.put("epochMs", nowMs);
                mut.put("isFree", isFree);
                enqueueWidgetMutation(ctx, mut);

                SalaryNotificationHelper.cancelAllPreTripNotifications(ctx);
                changed = true;

            } else if ("bg-finish-trip".equals(bgAction)) {
                JSONObject active = state.optJSONObject("activeTrip");
                if (active == null) {
                    ActiveTripForegroundService.syncWithState(ctx, state);
                    LiveShiftWidgetProvider.updateAllWidgets(ctx);
                    return false;
                }
                String resolvedTripId = active.optString("id", reqTripId != null ? reqTripId : "");
                state.put("activeTrip", JSONObject.NULL);
                state.put("completedTrips", state.optInt("completedTrips", 0) + 1);

                JSONArray upcoming = state.optJSONArray("upcomingTrips");
                if (upcoming != null && upcoming.length() > 0) {
                    state.put("nextTrip", upcoming.optJSONObject(0));
                } else {
                    state.put("nextTrip", JSONObject.NULL);
                }
                saveLiveState(ctx, state);

                JSONObject mut = new JSONObject();
                mut.put("type", "finish-trip");
                mut.put("shiftId", shiftId);
                mut.put("tripId", resolvedTripId);
                mut.put("timeHm", nowHm);
                mut.put("epochMs", nowMs);
                enqueueWidgetMutation(ctx, mut);
                changed = true;

            } else if ("bg-set-train".equals(bgAction) || "bg-set-trip-meta".equals(bgAction)) {
                String trainNo = "";
                String rbVal = null; // null = keep existing when using legacy bg-set-train
                if ("bg-set-trip-meta".equals(bgAction) && value != null && value.trim().startsWith("{")) {
                    JSONObject payload = new JSONObject(value);
                    trainNo = payload.optString("trainNumber", "").trim();
                    rbVal = payload.optString("rb", "").trim();
                } else {
                    trainNo = value != null ? value.trim() : "";
                }

                String resolvedTripId = reqTripId != null ? reqTripId : "";
                JSONObject active = state.optJSONObject("activeTrip");
                JSONObject next = state.optJSONObject("nextTrip");

                if (active != null && (resolvedTripId.isEmpty() || resolvedTripId.equals(active.optString("id", "")))) {
                    resolvedTripId = active.optString("id", resolvedTripId);
                    active.put("trainNumber", trainNo);
                    if (rbVal != null) active.put("rb", rbVal);
                    state.put("activeTrip", active);
                } else if (next != null && (resolvedTripId.isEmpty() || resolvedTripId.equals(next.optString("id", "")))) {
                    resolvedTripId = next.optString("id", resolvedTripId);
                    next.put("trainNumber", trainNo);
                    if (rbVal != null) next.put("rb", rbVal);
                    state.put("nextTrip", next);
                }

                JSONArray upcoming = state.optJSONArray("upcomingTrips");
                if (upcoming != null && !resolvedTripId.isEmpty()) {
                    for (int i = 0; i < upcoming.length(); i++) {
                        JSONObject u = upcoming.optJSONObject(i);
                        if (u != null && resolvedTripId.equals(u.optString("id", ""))) {
                            u.put("trainNumber", trainNo);
                            if (rbVal != null) u.put("rb", rbVal);
                        }
                    }
                    state.put("upcomingTrips", upcoming);
                }

                if (!resolvedTripId.isEmpty()) {
                    saveLiveState(ctx, state);
                    JSONObject mut = new JSONObject();
                    mut.put("type", rbVal != null ? "set-trip-meta" : "set-train-number");
                    mut.put("shiftId", shiftId);
                    mut.put("tripId", resolvedTripId);
                    mut.put("trainNumber", trainNo);
                    if (rbVal != null) mut.put("rb", rbVal);
                    enqueueWidgetMutation(ctx, mut);
                    changed = true;
                }

            } else if ("bg-toggle-extra-loop".equals(bgAction)) {
                String target = ("half".equals(value) || "full".equals(value)) ? value : "full";
                String cur = state.optString("extraLoopType", "none");
                String nextVal = target.equals(cur) ? "none" : target;
                state.put("extraLoopType", nextVal);
                saveLiveState(ctx, state);

                JSONObject mut = new JSONObject();
                mut.put("type", "set-extra-loop");
                mut.put("shiftId", shiftId);
                mut.put("value", nextVal);
                enqueueWidgetMutation(ctx, mut);
                changed = true;

            } else if ("bg-cycle-night-line".equals(bgAction)) {
                String cur = state.optString("nightLineType", "none");
                String nextVal;
                if ("none".equals(cur) || cur.isEmpty()) nextVal = "to2";
                else if ("to2".equals(cur)) nextVal = "to3";
                else if ("to3".equals(cur)) nextVal = "over3";
                else nextVal = "none";
                state.put("nightLineType", nextVal);
                saveLiveState(ctx, state);

                JSONObject mut = new JSONObject();
                mut.put("type", "set-night-line");
                mut.put("shiftId", shiftId);
                mut.put("value", nextVal);
                enqueueWidgetMutation(ctx, mut);
                changed = true;
            }
        } catch (Exception ignored) {}

        if (changed) {
            ActiveTripForegroundService.syncWithState(ctx, state);
            LiveShiftWidgetProvider.updateAllWidgets(ctx);
            MahberetTileWidgetProvider.updateAllWidgets(ctx);
            SalaryNativePlugin.triggerQuickWidgetHaptic(ctx);
            SalaryNativePlugin.notifyWidgetMutationAvailable();
        }
        return changed;
    }

    public static void setTileWidgetMode(Context ctx, int widgetId, String mode) {
        if (ctx == null || widgetId <= 0) return;
        String safe = (mode != null && !mode.trim().isEmpty()) ? mode.trim() : "monthly_salary";
        prefs(ctx).edit().putString("tile_widget_mode_" + widgetId, safe).apply();
    }

    public static String getTileWidgetMode(Context ctx, int widgetId) {
        if (ctx == null || widgetId <= 0) return "monthly_salary";
        String m = prefs(ctx).getString("tile_widget_mode_" + widgetId, "monthly_salary");
        return (m != null && !m.trim().isEmpty()) ? m.trim() : "monthly_salary";
    }

    public static void removeTileWidgetMode(Context ctx, int widgetId) {
        if (ctx == null || widgetId <= 0) return;
        prefs(ctx).edit().remove("tile_widget_mode_" + widgetId).apply();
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

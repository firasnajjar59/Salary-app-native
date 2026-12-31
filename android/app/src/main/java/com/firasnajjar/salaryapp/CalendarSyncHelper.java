package com.firasnajjar.salaryapp;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * Direct Android CalendarContract sync engine for Mahberet shifts.
 *
 * - Upserts events cleanly by stable syncKey (shift ID / split part ID) with zero duplicates.
 * - Never touches non-Mahberet events (strictly scoped to tracked event IDs or [mahberet:<key>] marker).
 * - Always creates events with HAS_ALARM = 0 (no calendar reminders/notifications).
 */
public final class CalendarSyncHelper {
    private static final String PREFS_NAME = "mahberet_calendar_sync_v1";
    private static final String KEY_MAP_PREFIX = "map_cal_";
    private static final String TAG_PREFIX = "[מחברת:";
    private static final String TAG_SUFFIX = "]";

    private CalendarSyncHelper() {}

    public static boolean hasCalendarPermissions(Context ctx) {
        if (ctx == null) return false;
        boolean readOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR)
            == PackageManager.PERMISSION_GRANTED;
        boolean writeOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_CALENDAR)
            == PackageManager.PERMISSION_GRANTED;
        return readOk && writeOk;
    }

    public static JSONArray listWritableCalendars(Context ctx) throws Exception {
        JSONArray result = new JSONArray();
        if (!hasCalendarPermissions(ctx)) return result;

        String[] projection = new String[] {
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.VISIBLE
        };

        String selection = CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL + " >= ?";
        String[] selectionArgs = new String[] {
            String.valueOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR)
        };

        List<JSONObject> rows = new ArrayList<>();
        ContentResolver cr = ctx.getContentResolver();
        try (Cursor cur = cr.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )) {
            if (cur != null) {
                while (cur.moveToNext()) {
                    long id = cur.getLong(0);
                    String displayName = safeStr(cur.getString(1));
                    String accountName = safeStr(cur.getString(2));
                    String accountType = safeStr(cur.getString(3));
                    int color = cur.isNull(4) ? 0xFF1A56DB : cur.getInt(4);
                    int accessLevel = cur.getInt(5);
                    boolean isPrimary = cur.getInt(6) == 1;
                    boolean visible = cur.isNull(7) || cur.getInt(7) == 1;

                    if (displayName.isEmpty()) {
                        displayName = !accountName.isEmpty() ? accountName : ("יומן #" + id);
                    }

                    JSONObject obj = new JSONObject();
                    obj.put("id", String.valueOf(id));
                    obj.put("displayName", displayName);
                    obj.put("accountName", accountName);
                    obj.put("accountType", accountType);
                    obj.put("color", String.format("#%06X", (0xFFFFFF & color)));
                    obj.put("accessLevel", accessLevel);
                    obj.put("isPrimary", isPrimary);
                    obj.put("visible", visible);
                    rows.add(obj);
                }
            }
        }

        Collections.sort(rows, (a, b) -> {
            int prioA = calendarPriority(a);
            int prioB = calendarPriority(b);
            if (prioA != prioB) return Integer.compare(prioB, prioA);
            return safeStr(a.optString("displayName")).compareToIgnoreCase(safeStr(b.optString("displayName")));
        });

        for (JSONObject r : rows) {
            result.put(r);
        }
        return result;
    }

    private static int calendarPriority(JSONObject c) {
        int score = 0;
        if (c.optBoolean("visible", true)) score += 100;
        if (c.optBoolean("isPrimary", false)) score += 50;
        String acctType = safeStr(c.optString("accountType"));
        if ("com.google".equalsIgnoreCase(acctType)) score += 30;
        if (c.optInt("accessLevel", 0) >= CalendarContract.Calendars.CAL_ACCESS_OWNER) score += 10;
        return score;
    }

    public static JSONObject syncEvents(
        Context ctx,
        long calendarId,
        JSONArray events,
        boolean pruneMissing,
        boolean forceUpdate
    ) throws Exception {
        JSONObject summary = new JSONObject();
        if (!hasCalendarPermissions(ctx)) {
            summary.put("ok", false);
            summary.put("error", "permission_denied");
            return summary;
        }
        if (calendarId <= 0L) {
            summary.put("ok", false);
            summary.put("error", "invalid_calendar_id");
            return summary;
        }

        ContentResolver cr = ctx.getContentResolver();
        JSONObject mapObj = loadCalendarMap(ctx, calendarId);
        // Build index of existing Mahberet-tagged events in this calendar (protects against cache clear / duplicates)
        Map<String, List<Long>> taggedIndex = queryTaggedEvents(cr, calendarId);

        String tzId = TimeZone.getDefault().getID();
        Set<String> activeKeys = new HashSet<>();
        int created = 0;
        int updated = 0;
        int unchanged = 0;
        int deleted = 0;
        int failed = 0;

        int total = events != null ? events.length() : 0;
        for (int i = 0; i < total; i++) {
            JSONObject ev = events.optJSONObject(i);
            if (ev == null) continue;
            String syncKey = safeStr(ev.optString("syncKey"));
            String title = safeStr(ev.optString("title"));
            String location = safeStr(ev.optString("location"));
            String rawDesc = safeStr(ev.optString("description"));
            long startMs = ev.optLong("startMs", 0L);
            long endMs = ev.optLong("endMs", 0L);

            if (syncKey.isEmpty() || title.isEmpty() || startMs <= 0L || endMs <= startMs) {
                failed++;
                continue;
            }
            activeKeys.add(syncKey);

            String fullDesc = appendMarker(rawDesc, syncKey);
            String fp = fingerprint(title, location, fullDesc, startMs, endMs, tzId);

            JSONObject tracked = mapObj.optJSONObject(syncKey);
            long eventId = tracked != null ? tracked.optLong("eventId", 0L) : 0L;
            String prevFp = tracked != null ? safeStr(tracked.optString("fp")) : "";

            List<Long> foundByTag = taggedIndex.get(syncKey);
            if (eventId <= 0L && foundByTag != null && !foundByTag.isEmpty()) {
                eventId = foundByTag.get(0);
            }

            // Deduplicate if multiple events carry the exact same Mahberet syncKey
            if (foundByTag != null && foundByTag.size() > 1) {
                for (Long dupId : foundByTag) {
                    if (dupId != null && dupId > 0L && dupId != eventId) {
                        if (deleteEventById(cr, dupId)) deleted++;
                    }
                }
            }

            boolean exists = eventId > 0L && eventExistsInCalendar(cr, eventId, calendarId);
            if (exists && !forceUpdate && fp.equals(prevFp)) {
                unchanged++;
                continue;
            }

            ContentValues values = new ContentValues();
            values.put(CalendarContract.Events.CALENDAR_ID, calendarId);
            values.put(CalendarContract.Events.TITLE, title);
            values.put(CalendarContract.Events.DESCRIPTION, fullDesc);
            values.put(CalendarContract.Events.EVENT_LOCATION, location);
            values.put(CalendarContract.Events.DTSTART, startMs);
            values.put(CalendarContract.Events.DTEND, endMs);
            values.put(CalendarContract.Events.ALL_DAY, 0);
            values.put(CalendarContract.Events.EVENT_TIMEZONE, tzId);
            values.put(CalendarContract.Events.HAS_ALARM, 0);
            values.put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY);

            try {
                if (exists) {
                    Uri updateUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId);
                    int rows = cr.update(updateUri, values, null, null);
                    if (rows > 0) {
                        clearEventReminders(cr, eventId);
                        JSONObject rec = new JSONObject();
                        rec.put("eventId", eventId);
                        rec.put("fp", fp);
                        mapObj.put(syncKey, rec);
                        updated++;
                    } else {
                        long insertedId = insertEvent(cr, values);
                        if (insertedId > 0L) {
                            clearEventReminders(cr, insertedId);
                            JSONObject rec = new JSONObject();
                            rec.put("eventId", insertedId);
                            rec.put("fp", fp);
                            mapObj.put(syncKey, rec);
                            created++;
                        } else {
                            failed++;
                        }
                    }
                } else {
                    long insertedId = insertEvent(cr, values);
                    if (insertedId > 0L) {
                        clearEventReminders(cr, insertedId);
                        JSONObject rec = new JSONObject();
                        rec.put("eventId", insertedId);
                        rec.put("fp", fp);
                        mapObj.put(syncKey, rec);
                        created++;
                    } else {
                        failed++;
                    }
                }
            } catch (Exception e) {
                failed++;
            }
        }

        if (pruneMissing) {
            // 1. Delete tracked events that are no longer in activeKeys
            List<String> keysToRemove = new ArrayList<>();
            JSONArray trackedNames = mapObj.names();
            if (trackedNames != null) {
                for (int i = 0; i < trackedNames.length(); i++) {
                    String k = trackedNames.optString(i, "");
                    if (k.isEmpty() || activeKeys.contains(k)) continue;
                    JSONObject rec = mapObj.optJSONObject(k);
                    long evId = rec != null ? rec.optLong("eventId", 0L) : 0L;
                    if (evId > 0L && deleteEventById(cr, evId)) {
                        deleted++;
                    }
                    keysToRemove.add(k);
                }
            }
            for (String k : keysToRemove) {
                mapObj.remove(k);
            }

            // 2. Also delete any orphaned Mahberet-tagged events in this calendar not in activeKeys
            for (Map.Entry<String, List<Long>> entry : taggedIndex.entrySet()) {
                String k = entry.getKey();
                if (activeKeys.contains(k)) continue;
                for (Long evId : entry.getValue()) {
                    if (evId != null && evId > 0L && deleteEventById(cr, evId)) {
                        deleted++;
                    }
                }
            }
        }

        saveCalendarMap(ctx, calendarId, mapObj);

        summary.put("ok", true);
        summary.put("calendarId", String.valueOf(calendarId));
        summary.put("total", activeKeys.size());
        summary.put("created", created);
        summary.put("updated", updated);
        summary.put("unchanged", unchanged);
        summary.put("deleted", deleted);
        summary.put("failed", failed);
        return summary;
    }

    public static JSONObject clearAllEvents(Context ctx, long calendarId) throws Exception {
        JSONObject summary = new JSONObject();
        if (!hasCalendarPermissions(ctx)) {
            summary.put("ok", false);
            summary.put("error", "permission_denied");
            return summary;
        }
        if (calendarId <= 0L) {
            summary.put("ok", false);
            summary.put("error", "invalid_calendar_id");
            return summary;
        }

        ContentResolver cr = ctx.getContentResolver();
        JSONObject mapObj = loadCalendarMap(ctx, calendarId);
        Map<String, List<Long>> taggedIndex = queryTaggedEvents(cr, calendarId);
        Set<Long> toDelete = new HashSet<>();

        JSONArray trackedNames = mapObj.names();
        if (trackedNames != null) {
            for (int i = 0; i < trackedNames.length(); i++) {
                String k = trackedNames.optString(i, "");
                JSONObject rec = mapObj.optJSONObject(k);
                long evId = rec != null ? rec.optLong("eventId", 0L) : 0L;
                if (evId > 0L) toDelete.add(evId);
            }
        }
        for (List<Long> ids : taggedIndex.values()) {
            for (Long id : ids) {
                if (id != null && id > 0L) toDelete.add(id);
            }
        }

        int deleted = 0;
        for (Long id : toDelete) {
            if (deleteEventById(cr, id)) deleted++;
        }
        clearCalendarMap(ctx, calendarId);

        summary.put("ok", true);
        summary.put("deleted", deleted);
        return summary;
    }

    public static void forgetCalendarMap(Context ctx, long calendarId) {
        if (ctx == null || calendarId <= 0L) return;
        clearCalendarMap(ctx, calendarId);
    }

    private static long insertEvent(ContentResolver cr, ContentValues values) {
        Uri uri = cr.insert(CalendarContract.Events.CONTENT_URI, values);
        if (uri == null) return 0L;
        try {
            return ContentUris.parseId(uri);
        } catch (Exception e) {
            return 0L;
        }
    }

    private static boolean deleteEventById(ContentResolver cr, long eventId) {
        if (eventId <= 0L) return false;
        try {
            Uri uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId);
            return cr.delete(uri, null, null) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static void clearEventReminders(ContentResolver cr, long eventId) {
        if (eventId <= 0L) return;
        try {
            cr.delete(
                CalendarContract.Reminders.CONTENT_URI,
                CalendarContract.Reminders.EVENT_ID + " = ?",
                new String[] { String.valueOf(eventId) }
            );
        } catch (Exception ignored) {}
    }

    private static boolean eventExistsInCalendar(ContentResolver cr, long eventId, long calendarId) {
        if (eventId <= 0L) return false;
        String[] projection = new String[] {
            CalendarContract.Events._ID,
            CalendarContract.Events.DELETED
        };
        String selection = CalendarContract.Events._ID + " = ? AND "
            + CalendarContract.Events.CALENDAR_ID + " = ?";
        String[] args = new String[] { String.valueOf(eventId), String.valueOf(calendarId) };
        try (Cursor cur = cr.query(CalendarContract.Events.CONTENT_URI, projection, selection, args, null)) {
            if (cur != null && cur.moveToFirst()) {
                int del = cur.isNull(1) ? 0 : cur.getInt(1);
                return del == 0;
            }
        } catch (Exception ignored) {}
        return false;
    }

    private static Map<String, List<Long>> queryTaggedEvents(ContentResolver cr, long calendarId) {
        Map<String, List<Long>> index = new HashMap<>();
        String[] projection = new String[] {
            CalendarContract.Events._ID,
            CalendarContract.Events.DESCRIPTION,
            CalendarContract.Events.DELETED
        };
        String selection = CalendarContract.Events.CALENDAR_ID + " = ? AND "
            + CalendarContract.Events.DESCRIPTION + " LIKE ?";
        String[] args = new String[] {
            String.valueOf(calendarId),
            "%" + TAG_PREFIX + "%"
        };
        try (Cursor cur = cr.query(CalendarContract.Events.CONTENT_URI, projection, selection, args, null)) {
            if (cur != null) {
                while (cur.moveToNext()) {
                    int del = cur.isNull(2) ? 0 : cur.getInt(2);
                    if (del != 0) continue;
                    long id = cur.getLong(0);
                    String desc = safeStr(cur.getString(1));
                    String key = extractSyncKey(desc);
                    if (key.isEmpty()) continue;
                    List<Long> list = index.get(key);
                    if (list == null) {
                        list = new ArrayList<>();
                        index.put(key, list);
                    }
                    list.add(id);
                }
            }
        } catch (Exception ignored) {}
        return index;
    }

    private static String appendMarker(String rawDesc, String syncKey) {
        String base = safeStr(rawDesc).trim();
        String marker = TAG_PREFIX + syncKey + TAG_SUFFIX;
        if (base.isEmpty()) return marker;
        return base + "\n\n" + marker;
    }

    private static String extractSyncKey(String desc) {
        if (desc == null || desc.isEmpty()) return "";
        int start = desc.lastIndexOf(TAG_PREFIX);
        if (start < 0) return "";
        int from = start + TAG_PREFIX.length();
        int end = desc.indexOf(TAG_SUFFIX, from);
        if (end <= from) return "";
        return desc.substring(from, end).trim();
    }

    private static String fingerprint(
        String title,
        String location,
        String desc,
        long startMs,
        long endMs,
        String tzId
    ) {
        return title + "|" + location + "|" + desc + "|" + startMs + "|" + endMs + "|" + tzId;
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static JSONObject loadCalendarMap(Context ctx, long calendarId) {
        String raw = prefs(ctx).getString(KEY_MAP_PREFIX + calendarId, "{}");
        try {
            return new JSONObject(raw != null ? raw : "{}");
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static void saveCalendarMap(Context ctx, long calendarId, JSONObject mapObj) {
        prefs(ctx).edit().putString(KEY_MAP_PREFIX + calendarId, mapObj.toString()).apply();
    }

    private static void clearCalendarMap(Context ctx, long calendarId) {
        prefs(ctx).edit().remove(KEY_MAP_PREFIX + calendarId).apply();
    }

    private static String safeStr(String s) {
        return s == null ? "" : s;
    }
}

package com.firasnajjar.salaryapp;

import android.Manifest;
import android.content.Context;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.View;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import org.json.JSONArray;
import org.json.JSONObject;

@CapacitorPlugin(
    name = "SalaryNative",
    permissions = {
        @Permission(
            alias = "notifications",
            strings = { Manifest.permission.POST_NOTIFICATIONS }
        )
    }
)
public class SalaryNativePlugin extends Plugin {
    private static volatile SalaryNativePlugin activeInstance;

    @Override
    public void load() {
        super.load();
        activeInstance = this;
        SalaryNotificationHelper.ensureChannels(getContext());
    }

    @Override
    protected void handleOnDestroy() {
        if (activeInstance == this) activeInstance = null;
        super.handleOnDestroy();
    }

    public static void dispatchActionToJs(String action, String shiftId, String tripId) {
        SalaryNativePlugin inst = activeInstance;
        if (inst == null || action == null || action.isEmpty()) return;
        JSObject data = new JSObject();
        data.put("action", action);
        data.put("shiftId", shiftId != null ? shiftId : "");
        data.put("tripId", tripId != null ? tripId : "");
        inst.notifyListeners("nativeAction", data, true);
    }

    @PluginMethod
    public void requestPermissions(PluginCall call) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissionForAlias("notifications", call, "notificationsPermCallback");
        } else {
            JSObject ret = new JSObject();
            ret.put("granted", true);
            call.resolve(ret);
        }
    }

    @PermissionCallback
    private void notificationsPermCallback(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("granted", true);
        call.resolve(ret);
    }

    @PluginMethod
    public void haptic(PluginCall call) {
        String kind = call.getString("kind", "tap");
        if (getActivity() == null) {
            call.resolve();
            return;
        }
        getActivity().runOnUiThread(() -> {
            try {
                View target = getBridge() != null && getBridge().getWebView() != null
                    ? getBridge().getWebView()
                    : getActivity().getWindow().getDecorView();
                if (target != null) {
                    int feedback;
                    if ("tick".equals(kind)) {
                        feedback = HapticFeedbackConstants.CLOCK_TICK;
                    } else if ("success".equals(kind)) {
                        feedback = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                            ? HapticFeedbackConstants.CONFIRM
                            : HapticFeedbackConstants.KEYBOARD_TAP;
                    } else if ("warn".equals(kind) || "delete".equals(kind)) {
                        feedback = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                            ? HapticFeedbackConstants.REJECT
                            : HapticFeedbackConstants.LONG_PRESS;
                    } else {
                        feedback = HapticFeedbackConstants.KEYBOARD_TAP;
                    }
                    target.performHapticFeedback(feedback);
                }
            } catch (Exception ignored) {}
        });
        call.resolve();
    }

    @PluginMethod
    public void syncLiveState(PluginCall call) {
        Context ctx = getContext();
        JSONObject state = call.getData();
        SalaryStateStore.saveLiveState(ctx, state);
        ActiveTripForegroundService.syncWithState(ctx, state);
        LiveShiftWidgetProvider.updateAllWidgets(ctx);
        call.resolve();
    }

    @PluginMethod
    public void syncAlarms(PluginCall call) {
        Context ctx = getContext();
        JSArray arr = call.getArray("alarms");
        JSONArray alarms = arr != null ? arr : new JSONArray();
        TripAlarmReceiver.scheduleAlarms(ctx, alarms);
        call.resolve();
    }

    @PluginMethod
    public void consumePendingAction(PluginCall call) {
        JSONObject pending = SalaryStateStore.consumePendingAction(getContext());
        JSObject ret = new JSObject();
        if (pending != null) {
            ret.put("action", pending.optString("action", ""));
            ret.put("shiftId", pending.optString("shiftId", ""));
            ret.put("tripId", pending.optString("tripId", ""));
        }
        call.resolve(ret);
    }
}

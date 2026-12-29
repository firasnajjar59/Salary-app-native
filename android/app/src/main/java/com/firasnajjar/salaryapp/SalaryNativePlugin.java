package com.firasnajjar.salaryapp;

import android.Manifest;
import android.content.Context;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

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

import java.util.concurrent.Executor;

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
    private WebView activePrintWebView;

    private static final int BIOMETRIC_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_WEAK
            | BiometricManager.Authenticators.DEVICE_CREDENTIAL;

    @Override
    public void load() {
        super.load();
        activeInstance = this;
        SalaryNotificationHelper.ensureChannels(getContext());
    }

    @Override
    protected void handleOnDestroy() {
        if (activeInstance == this) activeInstance = null;
        activePrintWebView = null;
        super.handleOnDestroy();
    }

    /**
     * Dispatches action directly to JS if listener is active.
     * Returns true when delivered immediately so MainActivity doesn't also queue a duplicate pending action.
     */
    public static boolean dispatchActionToJs(String action, String shiftId, String tripId) {
        SalaryNativePlugin inst = activeInstance;
        if (inst == null || action == null || action.isEmpty()) return false;
        if (!inst.hasListeners("nativeAction")) return false;
        JSObject data = new JSObject();
        data.put("action", action);
        data.put("shiftId", shiftId != null ? shiftId : "");
        data.put("tripId", tripId != null ? tripId : "");
        inst.notifyListeners("nativeAction", data, false);
        return true;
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
    public void biometricCheck(PluginCall call) {
        Context ctx = getContext();
        boolean available = false;
        try {
            BiometricManager bm = BiometricManager.from(ctx);
            int res = bm.canAuthenticate(BIOMETRIC_AUTHENTICATORS);
            available = (res == BiometricManager.BIOMETRIC_SUCCESS);
        } catch (Exception ignored) {}
        JSObject ret = new JSObject();
        ret.put("available", available);
        call.resolve(ret);
    }

    @PluginMethod
    public void biometricAuthenticate(PluginCall call) {
        String title = call.getString("title", "פתיחת מחברת");
        String subtitle = call.getString("subtitle", "אמת זהות באמצעות טביעת אצבע, זיהוי פנים או קוד מכשיר");
        if (!(getActivity() instanceof FragmentActivity)) {
            JSObject ret = new JSObject();
            ret.put("ok", false);
            ret.put("reason", "no_activity");
            call.resolve(ret);
            return;
        }
        FragmentActivity activity = (FragmentActivity) getActivity();
        activity.runOnUiThread(() -> {
            try {
                Executor executor = ContextCompat.getMainExecutor(activity);
                BiometricPrompt prompt = new BiometricPrompt(activity, executor, new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                        JSObject ret = new JSObject();
                        ret.put("ok", true);
                        call.resolve(ret);
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                        JSObject ret = new JSObject();
                        ret.put("ok", false);
                        ret.put("code", errorCode);
                        ret.put("reason", errString != null ? errString.toString() : "error");
                        call.resolve(ret);
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        // BiometricPrompt keeps the sheet open for retry automatically
                    }
                });

                BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title != null && !title.isEmpty() ? title : "פתיחת מחברת")
                    .setSubtitle(subtitle != null ? subtitle : "")
                    .setAllowedAuthenticators(BIOMETRIC_AUTHENTICATORS)
                    .build();
                prompt.authenticate(info);
            } catch (Exception e) {
                JSObject ret = new JSObject();
                ret.put("ok", false);
                ret.put("reason", e.getMessage() != null ? e.getMessage() : "exception");
                call.resolve(ret);
            }
        });
    }

    @PluginMethod
    public void haptic(PluginCall call) {
        String kind = call.getString("kind", "tap");
        int strength = Math.max(1, Math.min(10, call.getInt("strength", 3)));
        if (getActivity() == null) {
            call.resolve();
            return;
        }
        getActivity().runOnUiThread(() -> {
            try {
                Vibrator vibrator = getSystemVibrator(getContext());
                if (vibrator != null && vibrator.hasVibrator()
                    && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    && vibrator.hasAmplitudeControl()) {
                    // True hardware amplitude scaling (1..10 -> 24..255)
                    int baseAmp = Math.max(20, Math.min(255, (int) Math.round(14 + strength * 24.1)));
                    long baseMs = Math.max(6L, Math.min(24L, 5L + Math.round(strength * 1.6)));

                    if ("tick".equals(kind)) {
                        int amp = Math.max(18, (int) Math.round(baseAmp * 0.72));
                        long ms = Math.max(5L, baseMs - 2L);
                        vibrator.vibrate(VibrationEffect.createOneShot(ms, amp));
                    } else if ("success".equals(kind)) {
                        long[] timings = new long[]{0L, baseMs, 34L, Math.min(26L, baseMs + 2L)};
                        int[] amps = new int[]{0, Math.max(20, (int) Math.round(baseAmp * 0.85)), 0, baseAmp};
                        vibrator.vibrate(VibrationEffect.createWaveform(timings, amps, -1));
                    } else if ("warn".equals(kind) || "delete".equals(kind)) {
                        long[] timings = new long[]{0L, Math.min(28L, baseMs + 4L), 38L, Math.min(28L, baseMs + 4L)};
                        int[] amps = new int[]{0, baseAmp, 0, baseAmp};
                        vibrator.vibrate(VibrationEffect.createWaveform(timings, amps, -1));
                    } else {
                        vibrator.vibrate(VibrationEffect.createOneShot(baseMs, baseAmp));
                    }
                    return;
                }

                // Fallback when device lacks amplitude control
                View target = getBridge() != null && getBridge().getWebView() != null
                    ? getBridge().getWebView()
                    : getActivity().getWindow().getDecorView();
                if (target != null) {
                    int feedback;
                    if (strength <= 3 || "tick".equals(kind)) {
                        feedback = HapticFeedbackConstants.CLOCK_TICK;
                    } else if ("success".equals(kind) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        feedback = HapticFeedbackConstants.CONFIRM;
                    } else if (("warn".equals(kind) || "delete".equals(kind)) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        feedback = HapticFeedbackConstants.REJECT;
                    } else if (strength >= 8) {
                        feedback = HapticFeedbackConstants.LONG_PRESS;
                    } else {
                        feedback = HapticFeedbackConstants.KEYBOARD_TAP;
                    }
                    target.performHapticFeedback(feedback);
                }
            } catch (Exception ignored) {}
        });
        call.resolve();
    }

    private static Vibrator getSystemVibrator(Context ctx) {
        if (ctx == null) return null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            VibratorManager vm = (VibratorManager) ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            return vm != null ? vm.getDefaultVibrator() : null;
        }
        return (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
    }

    @PluginMethod
    public void printHtml(PluginCall call) {
        String html = call.getString("html", "");
        String title = call.getString("title", "מחברת — דוח PDF");
        if (html == null || html.isEmpty() || getActivity() == null) {
            call.reject("Missing HTML content");
            return;
        }
        getActivity().runOnUiThread(() -> {
            try {
                WebView webView = new WebView(getActivity());
                webView.getSettings().setJavaScriptEnabled(false);
                webView.getSettings().setBuiltInZoomControls(false);
                webView.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                        return false;
                    }

                    @Override
                    public void onPageFinished(WebView view, String url) {
                        try {
                            PrintManager pm = (PrintManager) getActivity().getSystemService(Context.PRINT_SERVICE);
                            if (pm != null) {
                                String jobName = (title != null && !title.trim().isEmpty()) ? title.trim() : "מחברת";
                                PrintDocumentAdapter adapter = view.createPrintDocumentAdapter(jobName);
                                PrintAttributes attrs = new PrintAttributes.Builder()
                                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                                    .build();
                                pm.print(jobName, adapter, attrs);
                            }
                        } catch (Exception ignored) {}
                    }
                });
                activePrintWebView = webView;
                webView.loadDataWithBaseURL("https://localhost/", html, "text/html", "UTF-8", null);
                call.resolve();
            } catch (Exception e) {
                call.reject("Print failed: " + e.getMessage());
            }
        });
    }

    @PluginMethod
    public void syncLiveState(PluginCall call) {
        Context ctx = getContext();
        JSONObject state = call.getData();
        SalaryStateStore.saveLiveState(ctx, state);
        if (state != null && state.optJSONObject("activeTrip") != null) {
            SalaryNotificationHelper.cancelAllPreTripNotifications(ctx);
        }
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

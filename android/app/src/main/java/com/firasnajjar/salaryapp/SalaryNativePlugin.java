package com.firasnajjar.salaryapp;

import android.Manifest;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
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

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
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

    private long getLocalVersionCode(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return pi.getLongVersionCode();
            }
            return pi.versionCode;
        } catch (Exception e) {
            return 0L;
        }
    }

    private String getLocalVersionName(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName != null ? pi.versionName : "";
        } catch (Exception e) {
            return "";
        }
    }

    private HttpURLConnection openConnectionFollowRedirects(String rawUrl) throws Exception {
        String current = rawUrl;
        for (int i = 0; i < 6; i++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "Mahberet-Android-Updater");
            conn.setRequestProperty("Cache-Control", "no-cache");
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                || code == HttpURLConnection.HTTP_MOVED_TEMP
                || code == HttpURLConnection.HTTP_SEE_OTHER
                || code == 307
                || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) throw new Exception("Empty redirect");
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            return conn;
        }
        throw new Exception("Too many redirects");
    }

    @PluginMethod
    public void getAppVersion(PluginCall call) {
        Context ctx = getContext();
        JSObject ret = new JSObject();
        ret.put("versionCode", getLocalVersionCode(ctx));
        ret.put("versionName", getLocalVersionName(ctx));
        call.resolve(ret);
    }

    @PluginMethod
    public void checkForUpdate(PluginCall call) {
        Context ctx = getContext();
        String baseUrl = call.getString(
            "manifestUrl",
            "https://github.com/firasnajjar59/Salary-app-native/releases/download/latest-android/android-release.json"
        );
        long localCode = getLocalVersionCode(ctx);
        String localName = getLocalVersionName(ctx);

        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                String sep = baseUrl.contains("?") ? "&" : "?";
                conn = openConnectionFollowRedirects(baseUrl + sep + "t=" + System.currentTimeMillis());
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    JSObject ret = new JSObject();
                    ret.put("hasUpdate", false);
                    ret.put("localVersionCode", localCode);
                    ret.put("localVersionName", localName);
                    ret.put("error", "HTTP " + code);
                    call.resolve(ret);
                    return;
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (InputStream in = new BufferedInputStream(conn.getInputStream())) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                }
                String body = new String(out.toByteArray(), StandardCharsets.UTF_8);
                JSONObject json = new JSONObject(body);
                long remoteCode = json.optLong("versionCode", 0L);
                String remoteName = json.optString("versionName", "");
                String apkUrl = json.optString(
                    "apkUrl",
                    "https://github.com/firasnajjar59/Salary-app-native/releases/download/latest-android/Mahberet-Android.apk"
                );
                String notes = json.optString("notes", "");
                String updatedAt = json.optString("updatedAt", "");

                JSObject ret = new JSObject();
                ret.put("hasUpdate", remoteCode > localCode);
                ret.put("localVersionCode", localCode);
                ret.put("localVersionName", localName);
                ret.put("remoteVersionCode", remoteCode);
                ret.put("remoteVersionName", remoteName);
                ret.put("apkUrl", apkUrl);
                ret.put("notes", notes);
                ret.put("updatedAt", updatedAt);
                call.resolve(ret);
            } catch (Exception e) {
                JSObject ret = new JSObject();
                ret.put("hasUpdate", false);
                ret.put("localVersionCode", localCode);
                ret.put("localVersionName", localName);
                ret.put("error", e.getMessage() != null ? e.getMessage() : "network_error");
                call.resolve(ret);
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    @PluginMethod
    public void downloadAndInstallApk(PluginCall call) {
        Context ctx = getContext();
        String apkUrl = call.getString(
            "url",
            "https://github.com/firasnajjar59/Salary-app-native/releases/download/latest-android/Mahberet-Android.apk"
        );
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.getPackageManager().canRequestPackageInstalls()) {
            try {
                Intent settingsIntent = new Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + ctx.getPackageName())
                );
                settingsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(settingsIntent);
            } catch (Exception ignored) {}
            JSObject ret = new JSObject();
            ret.put("started", false);
            ret.put("needsInstallPermission", true);
            call.resolve(ret);
            return;
        }

        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                File dir = new File(ctx.getCacheDir(), "updates");
                if (!dir.exists()) dir.mkdirs();
                File apkFile = new File(dir, "Mahberet-Android.apk");
                if (apkFile.exists()) apkFile.delete();

                String sep = apkUrl.contains("?") ? "&" : "?";
                conn = openConnectionFollowRedirects(apkUrl + sep + "t=" + System.currentTimeMillis());
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    throw new Exception("HTTP " + code);
                }
                long total = conn.getContentLengthLong();
                long downloaded = 0L;
                int lastPct = -1;

                try (InputStream in = new BufferedInputStream(conn.getInputStream());
                     FileOutputStream fos = new FileOutputStream(apkFile)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        fos.write(buf, 0, n);
                        downloaded += n;
                        int pct = total > 0 ? (int) Math.min(100L, (downloaded * 100L) / total) : -1;
                        if (pct >= 0 && pct - lastPct >= 2) {
                            lastPct = pct;
                            JSObject prog = new JSObject();
                            prog.put("percent", pct);
                            prog.put("downloaded", downloaded);
                            prog.put("total", total);
                            notifyListeners("apkDownloadProgress", prog);
                        }
                    }
                    fos.flush();
                }

                if (apkFile.length() < 100_000L) {
                    throw new Exception("Downloaded APK is too small");
                }

                JSObject doneProg = new JSObject();
                doneProg.put("percent", 100);
                doneProg.put("downloaded", apkFile.length());
                doneProg.put("total", apkFile.length());
                notifyListeners("apkDownloadProgress", doneProg);

                Uri apkUri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", apkFile);
                Intent installIntent = new Intent(Intent.ACTION_VIEW);
                installIntent.setDataAndType(apkUri, "application/vnd.android.package-archive");
                installIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(installIntent);

                JSObject ret = new JSObject();
                ret.put("started", true);
                call.resolve(ret);
            } catch (Exception e) {
                JSObject ret = new JSObject();
                ret.put("started", false);
                ret.put("error", e.getMessage() != null ? e.getMessage() : "download_failed");
                call.resolve(ret);
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    @PluginMethod
    public void saveAndShareFile(PluginCall call) {
        Context ctx = getContext();
        String rawName = call.getString("filename", "salary-app-backup.json");
        String content = call.getString("content", "");
        String mimeType = call.getString("mimeType", "application/json");
        boolean share = Boolean.TRUE.equals(call.getBoolean("share", true));
        boolean saveToDownloads = Boolean.TRUE.equals(call.getBoolean("saveToDownloads", true));
        if (content == null || content.isEmpty()) {
            call.reject("Missing file content");
            return;
        }
        String safeName = rawName != null
            ? rawName.replaceAll("[^a-zA-Z0-9._\\-\\u0590-\\u05FF]", "_")
            : "export.txt";
        if (safeName.isEmpty()) safeName = "export.txt";

        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        boolean savedDownloads = false;

        if (saveToDownloads && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, safeName);
                values.put(MediaStore.Downloads.MIME_TYPE, mimeType != null ? mimeType : "application/octet-stream");
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri itemUri = ctx.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (itemUri != null) {
                    try (OutputStream os = ctx.getContentResolver().openOutputStream(itemUri)) {
                        if (os != null) {
                            os.write(bytes);
                            os.flush();
                            savedDownloads = true;
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        try {
            File dir = new File(ctx.getCacheDir(), "exports");
            if (!dir.exists()) dir.mkdirs();
            File outFile = new File(dir, safeName);
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                fos.write(bytes);
                fos.flush();
            }

            if (share && getActivity() != null) {
                Uri fileUri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", outFile);
                Intent sendIntent = new Intent(Intent.ACTION_SEND);
                sendIntent.setType(mimeType != null ? mimeType : "*/*");
                sendIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
                sendIntent.putExtra(Intent.EXTRA_SUBJECT, safeName);
                sendIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                Intent chooser = Intent.createChooser(sendIntent, "שמירה / שיתוף קובץ");
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(chooser);
            }

            JSObject ret = new JSObject();
            ret.put("ok", true);
            ret.put("savedToDownloads", savedDownloads);
            ret.put("filename", safeName);
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Save/share failed: " + e.getMessage());
        }
    }
}

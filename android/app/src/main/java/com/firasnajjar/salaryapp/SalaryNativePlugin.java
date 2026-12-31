package com.firasnajjar.salaryapp;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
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
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.pdf.PdfDocument;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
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
import org.json.JSONTokener;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import androidx.browser.customtabs.CustomTabsIntent;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

@CapacitorPlugin(
    name = "SalaryNative",
    permissions = {
        @Permission(
            alias = "notifications",
            strings = { Manifest.permission.POST_NOTIFICATIONS }
        ),
        @Permission(
            alias = "calendar",
            strings = {
                Manifest.permission.READ_CALENDAR,
                Manifest.permission.WRITE_CALENDAR
            }
        )
    }
)
public class SalaryNativePlugin extends Plugin {
    private static volatile SalaryNativePlugin activeInstance;
    private static final ExecutorService CALENDAR_EXECUTOR = Executors.newSingleThreadExecutor();
    private WebView activePrintWebView;

    private static final String GOOGLE_ANDROID_CLIENT_ID =
        "671607022405-r1e5rkecb2srnmp3fhupmd6b9s4metal.apps.googleusercontent.com";
    private static final String GOOGLE_REDIRECT_SCHEME =
        "com.googleusercontent.apps.671607022405-r1e5rkecb2srnmp3fhupmd6b9s4metal";
    private static final String GOOGLE_REDIRECT_URI = GOOGLE_REDIRECT_SCHEME + ":/oauth2redirect";
    private static final String GOOGLE_AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String PREFS_OAUTH = "salary_native_google_oauth";

    private static final String OTA_BASE_URL = "https://firasnajjar59.github.io/Salary-app/";
    private static final String PREFS_OTA = "salary_native_web_ota_v1";
    private static final List<String> DEFAULT_OTA_FILES = Arrays.asList(
        "version.json",
        "index.html",
        "manifest.json",
        "privacy.html",
        "css/app.css",
        "css/m3-expressive.css",
        "js/app.js",
        "js/native-bridge.js",
        "js/calendar-sync.js",
        "js/roster-import.js",
        "js/company-compare.js",
        "js/dispatcher-import.js",
        "js/push.js"
    );

    private static final Object OAUTH_LOCK = new Object();
    private static volatile PluginCall pendingOAuthCall = null;
    private static volatile boolean oauthRedirectReceived = false;
    private static volatile long oauthLaunchedAt = 0L;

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

    public static void notifySharedFileAvailable() {
        SalaryNativePlugin inst = activeInstance;
        if (inst == null) return;
        inst.notifyListeners("salarySharedFile", new JSObject());
    }

    public static void notifyDispatcherMessageAvailable() {
        SalaryNativePlugin inst = activeInstance;
        if (inst == null) return;
        inst.notifyListeners("dispatcherMessageReceived", new JSObject());
    }

    public static void notifyHostWindowFocused() {
        SalaryNativePlugin inst = activeInstance;
        if (inst == null) return;
        inst.notifyListeners("hostWindowFocused", new JSObject());
    }

    public static void notifyWidgetMutationAvailable() {
        SalaryNativePlugin inst = activeInstance;
        if (inst == null) return;
        inst.notifyListeners("widgetMutationAvailable", new JSObject());
    }

    public static void triggerQuickWidgetHaptic(Context ctx) {
        if (ctx == null) return;
        try {
            Vibrator vib;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                vib = vm != null ? vm.getDefaultVibrator() : null;
            } else {
                vib = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            }
            if (vib == null || !vib.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK));
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(14L, 55));
            } else {
                vib.vibrate(14L);
            }
        } catch (Exception ignored) {}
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

    private static String prepareHtmlForA4Pdf(String rawHtml, int cssPageW) {
        String cleaned = rawHtml
            .replaceAll("(?is)<script[^>]*>.*?</script>", "")
            .replaceAll("(?is)<meta\\s+[^>]*name\\s*=\\s*['\"]?viewport['\"]?[^>]*>", "");
        String inject =
            "<meta name=\"viewport\" content=\"width=" + cssPageW + "\">"
            + "<style id=\"mahberet-pdf-a4-fix\">"
            + "html,body{width:" + cssPageW + "px!important;max-width:" + cssPageW + "px!important;"
            + "margin:0!important;padding:0!important;background:#ffffff!important;"
            + "-webkit-text-size-adjust:100%!important;text-size-adjust:100%!important;"
            + "-webkit-print-color-adjust:exact!important;print-color-adjust:exact!important;}"
            + ".no-print,.print-bar,.toolbar,.actions,.footer-note,button{display:none!important;}"
            + "</style>";
        if (Pattern.compile("(?i)<head[^>]*>").matcher(cleaned).find()) {
            return cleaned.replaceFirst("(?i)(<head[^>]*>)", "$1" + java.util.regex.Matcher.quoteReplacement(inject));
        }
        return "<!doctype html><html><head><meta charset=\"utf-8\">" + inject + "</head><body>" + cleaned + "</body></html>";
    }

    private static JSONObject parseEvalJson(String raw) {
        if (raw == null || raw.isEmpty() || "null".equals(raw)) return null;
        try {
            Object tok = new JSONTokener(raw).nextValue();
            if (tok instanceof JSONObject) return (JSONObject) tok;
            if (tok instanceof String) {
                String inner = ((String) tok).trim();
                if (inner.startsWith("{")) return new JSONObject(inner);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private void finalizeWebViewPdf(
        WebView view,
        Context ctx,
        PluginCall call,
        Runnable cleanup,
        String fileName,
        String action,
        int pdfWidthPt,
        int pdfHeightPt,
        int marginPt,
        int targetPhysW,
        int pagePhysH,
        int totalPhysH,
        int numPages,
        float drawScale
    ) {
        try {
            ViewGroup.LayoutParams lp = view.getLayoutParams();
            if (lp != null) {
                lp.width = targetPhysW;
                lp.height = totalPhysH;
                view.setLayoutParams(lp);
            }
            if ((long) targetPhysW * (long) totalPhysH > 12_000_000L) {
                view.setLayerType(View.LAYER_TYPE_NONE, null);
            } else {
                view.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
            }
            int wSpec = View.MeasureSpec.makeMeasureSpec(targetPhysW, View.MeasureSpec.EXACTLY);
            int hSpec = View.MeasureSpec.makeMeasureSpec(totalPhysH, View.MeasureSpec.EXACTLY);
            view.measure(wSpec, hSpec);
            view.layout(0, 0, targetPhysW, totalPhysH);
        } catch (Throwable ignored) {}

        view.postDelayed(() -> {
            PdfDocument pdfDoc = null;
            try {
                pdfDoc = new PdfDocument();
                for (int p = 0; p < numPages; p++) {
                    PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pdfWidthPt, pdfHeightPt, p + 1).create();
                    PdfDocument.Page page = pdfDoc.startPage(pageInfo);
                    Canvas canvas = page.getCanvas();
                    canvas.drawColor(Color.WHITE);
                    canvas.save();
                    canvas.clipRect(marginPt, marginPt, pdfWidthPt - marginPt, pdfHeightPt - marginPt);
                    canvas.translate(marginPt, marginPt);
                    canvas.scale(drawScale, drawScale);
                    canvas.translate(0f, -(p * (float) pagePhysH));
                    view.draw(canvas);
                    canvas.restore();
                    pdfDoc.finishPage(page);
                }

                File dir = new File(ctx.getCacheDir(), "exports");
                if (!dir.exists()) dir.mkdirs();
                File pdfFile = new File(dir, fileName);
                if (pdfFile.exists()) pdfFile.delete();

                try (FileOutputStream fos = new FileOutputStream(pdfFile)) {
                    pdfDoc.writeTo(fos);
                    fos.flush();
                }
                pdfDoc.close();
                pdfDoc = null;
                cleanup.run();

                boolean savedDownloads = false;
                if ("save".equals(action) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        ContentValues values = new ContentValues();
                        values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                        values.put(MediaStore.Downloads.MIME_TYPE, "application/pdf");
                        values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                        Uri itemUri = ctx.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                        if (itemUri != null) {
                            try (InputStream in = new BufferedInputStream(new FileInputStream(pdfFile));
                                 OutputStream os = ctx.getContentResolver().openOutputStream(itemUri)) {
                                if (os != null) {
                                    byte[] buf = new byte[16384];
                                    int n;
                                    while ((n = in.read(buf)) != -1) os.write(buf, 0, n);
                                    os.flush();
                                    savedDownloads = true;
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                }

                Uri pdfUri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".fileprovider", pdfFile);
                if ("share".equals(action)) {
                    Intent sendIntent = new Intent(Intent.ACTION_SEND);
                    sendIntent.setType("application/pdf");
                    sendIntent.putExtra(Intent.EXTRA_STREAM, pdfUri);
                    sendIntent.putExtra(Intent.EXTRA_SUBJECT, fileName);
                    sendIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    Intent chooser = Intent.createChooser(sendIntent, "שיתוף קובץ PDF");
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(chooser);
                } else if ("view".equals(action)) {
                    Intent viewIntent = new Intent(Intent.ACTION_VIEW);
                    viewIntent.setDataAndType(pdfUri, "application/pdf");
                    viewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                    try {
                        ctx.startActivity(viewIntent);
                    } catch (Throwable noViewer) {
                        Intent sendIntent = new Intent(Intent.ACTION_SEND);
                        sendIntent.setType("application/pdf");
                        sendIntent.putExtra(Intent.EXTRA_STREAM, pdfUri);
                        sendIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        Intent chooser = Intent.createChooser(sendIntent, "פתיחה / שיתוף PDF");
                        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        ctx.startActivity(chooser);
                    }
                }

                JSObject ret = new JSObject();
                ret.put("ok", true);
                ret.put("filename", fileName);
                ret.put("pages", numPages);
                ret.put("savedToDownloads", savedDownloads);
                call.resolve(ret);
            } catch (Throwable err) {
                if (pdfDoc != null) {
                    try { pdfDoc.close(); } catch (Throwable ignored) {}
                }
                cleanup.run();
                JSObject ret = new JSObject();
                ret.put("ok", false);
                ret.put("error", err.getMessage() != null ? err.getMessage() : err.getClass().getSimpleName());
                call.resolve(ret);
            }
        }, 220L);
    }

    @SuppressWarnings("deprecation")
    @PluginMethod
    public void exportPdfFromHtml(PluginCall call) {
        String html = call.getString("html", "");
        String rawTitle = call.getString("title", "mahberet-report");
        String action = call.getString("action", "view");
        if (html == null || html.isEmpty() || getActivity() == null) {
            JSObject ret = new JSObject();
            ret.put("ok", false);
            ret.put("error", "Missing HTML content");
            call.resolve(ret);
            return;
        }
        String baseName = rawTitle != null
            ? rawTitle.trim().replaceAll("[^a-zA-Z0-9._\\-\\u0590-\\u05FF ]", "_").replaceAll("\\s+", "_")
            : "mahberet-report";
        if (baseName.isEmpty()) baseName = "mahberet-report";
        final String fileName = baseName.toLowerCase().endsWith(".pdf") ? baseName : (baseName + ".pdf");

        final boolean isLandscape = Pattern
            .compile("@page[^}]*landscape", Pattern.CASE_INSENSITIVE | Pattern.DOTALL)
            .matcher(html)
            .find();
        final int pdfWidthPt = isLandscape ? 842 : 595;    // A4 points (72 DPI)
        final int pdfHeightPt = isLandscape ? 595 : 842;
        final int marginPt = isLandscape ? 24 : 28;        // ~8.5-10mm clean A4 margins
        final int printableWPt = pdfWidthPt - (marginPt * 2);
        final int printableHPt = pdfHeightPt - (marginPt * 2);
        final int cssPageW = Math.round(printableWPt * 96f / 72f); // 719px portrait / 1059px landscape
        final int cssPageH = Math.round(printableHPt * 96f / 72f); // 1048px portrait / 729px landscape
        final String preparedHtml = prepareHtmlForA4Pdf(html, cssPageW);
        final Context ctx = getContext();

        getActivity().runOnUiThread(() -> {
            final ViewGroup root = getActivity().findViewById(android.R.id.content);
            WebView tmpWebView = null;
            try {
                final WebView webView = new WebView(getActivity());
                tmpWebView = webView;
                webView.setBackgroundColor(Color.WHITE);
                webView.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
                webView.setAlpha(0f);
                webView.setTranslationX(-10000f);

                WebSettings ws = webView.getSettings();
                ws.setJavaScriptEnabled(true);
                ws.setUseWideViewPort(true);
                ws.setLoadWithOverviewMode(true);
                ws.setSupportZoom(false);
                ws.setBuiltInZoomControls(false);
                ws.setTextZoom(100);
                // 100% initial scale = 1.0 physical px per CSS px (ignores DisplayMetrics.density)
                webView.setInitialScale(100);

                if (root != null) {
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(cssPageW, cssPageH);
                    root.addView(webView, lp);
                }
                int wSpec = View.MeasureSpec.makeMeasureSpec(cssPageW, View.MeasureSpec.EXACTLY);
                int hSpec = View.MeasureSpec.makeMeasureSpec(cssPageH, View.MeasureSpec.EXACTLY);
                webView.measure(wSpec, hSpec);
                webView.layout(0, 0, cssPageW, cssPageH);

                final Runnable cleanup = () -> {
                    try {
                        if (root != null) root.removeView(webView);
                    } catch (Throwable ignored) {}
                    try {
                        webView.destroy();
                    } catch (Throwable ignored) {}
                };

                final String measureJs =
                    "(function(){"
                    + "var vv=window.visualViewport?window.visualViewport.width:0;"
                    + "var iw=window.innerWidth||0;"
                    + "var cw=document.documentElement?document.documentElement.clientWidth:0;"
                    + "var sw=Math.max(document.body?document.body.scrollWidth:0,document.documentElement?document.documentElement.scrollWidth:0);"
                    + "var sh=Math.max(document.body?document.body.scrollHeight:0,document.documentElement?document.documentElement.scrollHeight:0);"
                    + "var b=document.body?document.body.getBoundingClientRect():null;"
                    + "var bh=b?Math.ceil(b.bottom):sh;"
                    + "var visW=(vv>50)?vv:((iw>50)?iw:cw);"
                    + "return JSON.stringify({visW:visW,cw:cw,sw:sw,sh:Math.max(sh,bh),dpr:window.devicePixelRatio||1});"
                    + "})()";

                webView.setWebViewClient(new WebViewClient() {
                    private boolean started = false;

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                        return false;
                    }

                    @Override
                    public void onPageFinished(WebView view, String url) {
                        if (started) return;
                        started = true;
                        view.postDelayed(() -> {
                            try {
                                view.evaluateJavascript(measureJs, val -> {
                                    try {
                                        JSONObject m = parseEvalJson(val);
                                        double visW = m != null ? m.optDouble("visW", cssPageW) : cssPageW;
                                        double sw = m != null ? m.optDouble("sw", cssPageW) : cssPageW;
                                        double sh = m != null ? m.optDouble("sh", cssPageH) : cssPageH;

                                        int actualViewPhysW = view.getWidth() > 0 ? view.getWidth() : cssPageW;
                                        float measuredRatio = (visW > 50.0)
                                            ? (float) (actualViewPhysW / visW)
                                            : 1.0f;
                                        final float pxPerCssPx = Math.max(0.5f, Math.min(6.0f, measuredRatio));

                                        final float contentCssW = (float) Math.max(
                                            cssPageW,
                                            Math.min(Math.round(cssPageW * 1.25f), Math.ceil(sw))
                                        );
                                        final int targetPhysW = Math.max(cssPageW, Math.round(contentCssW * pxPerCssPx));

                                        final Runnable proceedWithHeight = new Runnable() {
                                            private void finishWithCssHeight(double finalSh) {
                                                float pageCssH = contentCssW * ((float) printableHPt / (float) printableWPt);
                                                float totalCssH = Math.max(pageCssH, (float) Math.ceil(finalSh));
                                                int numPages;
                                                float drawScale;
                                                if (totalCssH <= pageCssH * 1.05f) {
                                                    // Slightly over 1 page (<=5%) -> fit cleanly on 1 A4 page
                                                    numPages = 1;
                                                    drawScale = Math.min(
                                                        (float) printableWPt / (float) targetPhysW,
                                                        (float) printableHPt / (totalCssH * pxPerCssPx)
                                                    );
                                                } else {
                                                    numPages = Math.max(1, Math.min(25, (int) Math.ceil((totalCssH - 8f) / pageCssH)));
                                                    drawScale = (float) printableWPt / (float) targetPhysW;
                                                }
                                                int pagePhysH = Math.max(1, Math.round(pageCssH * pxPerCssPx));
                                                int totalPhysH = Math.max(
                                                    pagePhysH,
                                                    Math.min(24000, Math.round((totalCssH + 16f) * pxPerCssPx))
                                                );
                                                finalizeWebViewPdf(
                                                    view, ctx, call, cleanup, fileName, action,
                                                    pdfWidthPt, pdfHeightPt, marginPt,
                                                    targetPhysW, pagePhysH, totalPhysH, numPages, drawScale
                                                );
                                            }

                                            @Override
                                            public void run() {
                                                if (targetPhysW > cssPageW + 16) {
                                                    // WebView kept density zoom -> widen physical viewport so CSS lays out at full A4 width
                                                    int wideH = Math.max(cssPageH, Math.round(cssPageH * pxPerCssPx));
                                                    try {
                                                        ViewGroup.LayoutParams lp2 = view.getLayoutParams();
                                                        if (lp2 != null) {
                                                            lp2.width = targetPhysW;
                                                            lp2.height = wideH;
                                                            view.setLayoutParams(lp2);
                                                        }
                                                        int w2 = View.MeasureSpec.makeMeasureSpec(targetPhysW, View.MeasureSpec.EXACTLY);
                                                        int h2 = View.MeasureSpec.makeMeasureSpec(wideH, View.MeasureSpec.EXACTLY);
                                                        view.measure(w2, h2);
                                                        view.layout(0, 0, targetPhysW, wideH);
                                                    } catch (Throwable ignored) {}
                                                    view.postDelayed(() -> view.evaluateJavascript(measureJs, val2 -> {
                                                        JSONObject m2 = parseEvalJson(val2);
                                                        double sh2 = m2 != null ? m2.optDouble("sh", sh) : sh;
                                                        finishWithCssHeight(sh2);
                                                    }), 220L);
                                                } else {
                                                    finishWithCssHeight(sh);
                                                }
                                            }
                                        };
                                        proceedWithHeight.run();
                                    } catch (Throwable err) {
                                        cleanup.run();
                                        JSObject ret = new JSObject();
                                        ret.put("ok", false);
                                        ret.put("error", err.getMessage() != null ? err.getMessage() : err.getClass().getSimpleName());
                                        call.resolve(ret);
                                    }
                                });
                            } catch (Throwable err) {
                                cleanup.run();
                                JSObject ret = new JSObject();
                                ret.put("ok", false);
                                ret.put("error", err.getMessage() != null ? err.getMessage() : err.getClass().getSimpleName());
                                call.resolve(ret);
                            }
                        }, 280L);
                    }
                });

                webView.loadDataWithBaseURL("https://localhost/", preparedHtml, "text/html", "UTF-8", null);
            } catch (Throwable e) {
                if (tmpWebView != null) {
                    try {
                        if (root != null) root.removeView(tmpWebView);
                        tmpWebView.destroy();
                    } catch (Throwable ignored) {}
                }
                JSObject ret = new JSObject();
                ret.put("ok", false);
                ret.put("error", e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
                call.resolve(ret);
            }
        });
    }

    @PluginMethod
    public void syncLiveState(PluginCall call) {
        Context ctx = getContext();
        // Never overwrite native liveState with stale JS data while unconsumed widget mutations are pending!
        if (SalaryStateStore.hasPendingWidgetMutations(ctx)) {
            call.resolve();
            return;
        }
        JSONObject state = call.getData();
        SalaryStateStore.saveLiveState(ctx, state);
        if (state != null && state.optJSONObject("activeTrip") != null) {
            SalaryNotificationHelper.cancelAllPreTripNotifications(ctx);
        }
        ActiveTripForegroundService.syncWithState(ctx, state);
        LiveShiftWidgetProvider.updateAllWidgets(ctx);
        MahberetTileWidgetProvider.updateAllWidgets(ctx);
        call.resolve();
    }

    @PluginMethod
    public void consumeWidgetMutations(PluginCall call) {
        JSONArray muts = SalaryStateStore.consumeWidgetMutations(getContext());
        JSObject ret = new JSObject();
        JSArray jsArr = new JSArray();
        if (muts != null) {
            for (int i = 0; i < muts.length(); i++) {
                JSONObject obj = muts.optJSONObject(i);
                if (obj != null) jsArr.put(obj);
            }
        }
        ret.put("mutations", jsArr);
        call.resolve(ret);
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

    @PluginMethod
    public void consumePendingShare(PluginCall call) {
        Context ctx = getContext();
        JSONObject pending = SalaryStateStore.consumePendingShare(ctx);
        if (pending == null) {
            JSObject ret = new JSObject();
            ret.put("hasShare", false);
            call.resolve(ret);
            return;
        }
        new Thread(() -> {
            String filePath = pending.optString("filePath", "");
            String name = pending.optString("name", "");
            String mimeType = pending.optString("mimeType", "");
            String text = pending.optString("text", "");
            String base64 = "";

            if (!filePath.isEmpty()) {
                File f = new File(filePath);
                if (f.exists() && f.isFile()) {
                    try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                        base64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
                    } catch (Exception ignored) {
                    } finally {
                        try { f.delete(); } catch (Exception ignored) {}
                    }
                }
            }

            JSObject ret = new JSObject();
            ret.put("hasShare", !base64.isEmpty() || !text.isEmpty());
            ret.put("name", name);
            ret.put("mimeType", mimeType);
            ret.put("base64", base64);
            ret.put("text", text);
            call.resolve(ret);
        }).start();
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

    public static boolean isGoogleOAuthRedirectUri(Uri uri) {
        return uri != null && GOOGLE_REDIRECT_SCHEME.equalsIgnoreCase(uri.getScheme());
    }

    private static SharedPreferences getOAuthPrefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_OAUTH, Context.MODE_PRIVATE);
    }

    private static String randomBase64Url(int numBytes) {
        byte[] bytes = new byte[numBytes];
        new SecureRandom().nextBytes(bytes);
        return Base64.encodeToString(bytes, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private static String sha256Base64Url(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(input.getBytes(StandardCharsets.US_ASCII));
        return Base64.encodeToString(digest, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private static String urlEnc(String s) throws Exception {
        return URLEncoder.encode(s != null ? s : "", "UTF-8");
    }

    private static JSONObject postTokenRequest(String formBody) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(GOOGLE_TOKEN_URL).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            byte[] payload = formBody.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
                os.flush();
            }
            int code = conn.getResponseCode();
            InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (stream != null) {
                try (InputStream in = new BufferedInputStream(stream)) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                }
            }
            String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
            JSONObject obj = text.trim().startsWith("{") ? new JSONObject(text) : new JSONObject();
            obj.put("_httpStatus", code);
            return obj;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void resolvePendingOAuth(JSObject result) {
        PluginCall callToResolve;
        synchronized (OAUTH_LOCK) {
            callToResolve = pendingOAuthCall;
            pendingOAuthCall = null;
            oauthRedirectReceived = false;
            oauthLaunchedAt = 0L;
        }
        if (callToResolve != null) {
            callToResolve.resolve(result);
        }
    }

    public static void onHostActivityResumed() {
        final long launched;
        synchronized (OAUTH_LOCK) {
            if (pendingOAuthCall == null || oauthRedirectReceived) return;
            launched = oauthLaunchedAt;
        }
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            PluginCall stale = null;
            synchronized (OAUTH_LOCK) {
                if (pendingOAuthCall != null
                    && !oauthRedirectReceived
                    && oauthLaunchedAt == launched
                    && (System.currentTimeMillis() - launched) > 650L) {
                    stale = pendingOAuthCall;
                    pendingOAuthCall = null;
                    oauthLaunchedAt = 0L;
                }
            }
            if (stale != null) {
                JSObject ret = new JSObject();
                ret.put("ok", false);
                ret.put("cancelled", true);
                ret.put("reason", "cancelled");
                stale.resolve(ret);
            }
        }, 700L);
    }

    public static void handleOAuthRedirect(Context ctx, Uri uri) {
        if (!isGoogleOAuthRedirectUri(uri)) return;
        synchronized (OAUTH_LOCK) {
            oauthRedirectReceived = true;
        }

        String error = uri.getQueryParameter("error");
        if (error != null && !error.isEmpty()) {
            JSObject ret = new JSObject();
            ret.put("ok", false);
            ret.put("cancelled", "access_denied".equals(error));
            ret.put("reason", error);
            resolvePendingOAuth(ret);
            return;
        }

        String code = uri.getQueryParameter("code");
        String state = uri.getQueryParameter("state");
        SharedPreferences prefs = getOAuthPrefs(ctx);
        String expectedState = prefs.getString("pending_state", "");
        String codeVerifier = prefs.getString("pending_verifier", "");
        prefs.edit().remove("pending_state").remove("pending_verifier").apply();

        if (code == null || code.isEmpty() || codeVerifier.isEmpty()
            || (!expectedState.isEmpty() && !expectedState.equals(state))) {
            JSObject ret = new JSObject();
            ret.put("ok", false);
            ret.put("reason", "invalid_oauth_state");
            resolvePendingOAuth(ret);
            return;
        }

        final Context appCtx = ctx.getApplicationContext();
        new Thread(() -> {
            try {
                String form = "client_id=" + urlEnc(GOOGLE_ANDROID_CLIENT_ID)
                    + "&code=" + urlEnc(code)
                    + "&code_verifier=" + urlEnc(codeVerifier)
                    + "&redirect_uri=" + urlEnc(GOOGLE_REDIRECT_URI)
                    + "&grant_type=authorization_code";
                JSONObject res = postTokenRequest(form);
                int status = res.optInt("_httpStatus", 0);
                String accessToken = res.optString("access_token", "");
                if (status >= 200 && status < 300 && !accessToken.isEmpty()) {
                    long expiresIn = res.optLong("expires_in", 3600L);
                    String refreshToken = res.optString("refresh_token", "");
                    SharedPreferences.Editor ed = getOAuthPrefs(appCtx).edit();
                    ed.putString("access_token", accessToken);
                    ed.putLong("expires_at", System.currentTimeMillis() + expiresIn * 1000L);
                    if (!refreshToken.isEmpty()) {
                        ed.putString("refresh_token", refreshToken);
                    }
                    ed.apply();

                    JSObject ret = new JSObject();
                    ret.put("ok", true);
                    ret.put("accessToken", accessToken);
                    ret.put("expiresIn", expiresIn);
                    resolvePendingOAuth(ret);
                } else {
                    String errMsg = res.optString("error_description", res.optString("error", "token_exchange_failed"));
                    JSObject ret = new JSObject();
                    ret.put("ok", false);
                    ret.put("reason", errMsg);
                    resolvePendingOAuth(ret);
                }
            } catch (Exception e) {
                JSObject ret = new JSObject();
                ret.put("ok", false);
                ret.put("reason", e.getMessage() != null ? e.getMessage() : "network_error");
                resolvePendingOAuth(ret);
            }
        }).start();
    }

    @PluginMethod
    public void googleDriveClearToken(PluginCall call) {
        boolean full = Boolean.TRUE.equals(call.getBoolean("full", false));
        SharedPreferences.Editor ed = getOAuthPrefs(getContext()).edit();
        ed.remove("access_token").remove("expires_at");
        if (full) {
            ed.remove("refresh_token");
        }
        ed.apply();
        call.resolve();
    }

    @PluginMethod
    public void googleDriveAuth(PluginCall call) {
        Context ctx = getContext();
        boolean interactive = Boolean.TRUE.equals(call.getBoolean("interactive", true));
        boolean forceConsent = Boolean.TRUE.equals(call.getBoolean("forceConsent", false));
        String scope = call.getString("scope", "https://www.googleapis.com/auth/drive.appdata");

        SharedPreferences prefs = getOAuthPrefs(ctx);
        String cachedAccess = prefs.getString("access_token", "");
        long expiresAt = prefs.getLong("expires_at", 0L);
        String refreshToken = prefs.getString("refresh_token", "");

        if (!forceConsent && !cachedAccess.isEmpty() && System.currentTimeMillis() < (expiresAt - 60_000L)) {
            long remSec = Math.max(60L, (expiresAt - System.currentTimeMillis()) / 1000L);
            JSObject ret = new JSObject();
            ret.put("ok", true);
            ret.put("accessToken", cachedAccess);
            ret.put("expiresIn", remSec);
            call.resolve(ret);
            return;
        }

        if (!forceConsent && !refreshToken.isEmpty()) {
            final Context appCtx = ctx.getApplicationContext();
            new Thread(() -> {
                try {
                    String form = "client_id=" + urlEnc(GOOGLE_ANDROID_CLIENT_ID)
                        + "&refresh_token=" + urlEnc(refreshToken)
                        + "&grant_type=refresh_token";
                    JSONObject res = postTokenRequest(form);
                    int status = res.optInt("_httpStatus", 0);
                    String newAccess = res.optString("access_token", "");
                    if (status >= 200 && status < 300 && !newAccess.isEmpty()) {
                        long expiresIn = res.optLong("expires_in", 3600L);
                        String newRefresh = res.optString("refresh_token", "");
                        SharedPreferences.Editor ed = getOAuthPrefs(appCtx).edit();
                        ed.putString("access_token", newAccess);
                        ed.putLong("expires_at", System.currentTimeMillis() + expiresIn * 1000L);
                        if (!newRefresh.isEmpty()) {
                            ed.putString("refresh_token", newRefresh);
                        }
                        ed.apply();

                        JSObject ret = new JSObject();
                        ret.put("ok", true);
                        ret.put("accessToken", newAccess);
                        ret.put("expiresIn", expiresIn);
                        call.resolve(ret);
                        return;
                    }
                    // Refresh token revoked or invalid — clear it
                    getOAuthPrefs(appCtx).edit().remove("access_token").remove("expires_at").remove("refresh_token").apply();
                } catch (Exception ignored) {
                    if (!interactive) {
                        JSObject ret = new JSObject();
                        ret.put("ok", false);
                        ret.put("reason", "network_error");
                        call.resolve(ret);
                        return;
                    }
                }

                if (!interactive) {
                    JSObject ret = new JSObject();
                    ret.put("ok", false);
                    ret.put("reason", "interaction_required");
                    call.resolve(ret);
                    return;
                }
                launchInteractiveGoogleOAuth(call, scope, true);
            }).start();
            return;
        }

        if (!interactive) {
            JSObject ret = new JSObject();
            ret.put("ok", false);
            ret.put("reason", "interaction_required");
            call.resolve(ret);
            return;
        }

        launchInteractiveGoogleOAuth(call, scope, forceConsent || refreshToken.isEmpty());
    }

    private void launchInteractiveGoogleOAuth(PluginCall call, String scope, boolean requestConsent) {
        if (getActivity() == null) {
            JSObject ret = new JSObject();
            ret.put("ok", false);
            ret.put("reason", "no_activity");
            call.resolve(ret);
            return;
        }

        getActivity().runOnUiThread(() -> {
            try {
                String codeVerifier = randomBase64Url(48);
                String codeChallenge = sha256Base64Url(codeVerifier);
                String state = randomBase64Url(24);

                getOAuthPrefs(getContext()).edit()
                    .putString("pending_verifier", codeVerifier)
                    .putString("pending_state", state)
                    .apply();

                synchronized (OAUTH_LOCK) {
                    if (pendingOAuthCall != null && pendingOAuthCall != call) {
                        JSObject prev = new JSObject();
                        prev.put("ok", false);
                        prev.put("cancelled", true);
                        prev.put("reason", "superseded");
                        pendingOAuthCall.resolve(prev);
                    }
                    pendingOAuthCall = call;
                    oauthRedirectReceived = false;
                    oauthLaunchedAt = System.currentTimeMillis();
                }

                Uri.Builder builder = Uri.parse(GOOGLE_AUTH_URL).buildUpon()
                    .appendQueryParameter("client_id", GOOGLE_ANDROID_CLIENT_ID)
                    .appendQueryParameter("redirect_uri", GOOGLE_REDIRECT_URI)
                    .appendQueryParameter("response_type", "code")
                    .appendQueryParameter("scope", scope != null && !scope.isEmpty()
                        ? scope : "https://www.googleapis.com/auth/drive.appdata")
                    .appendQueryParameter("code_challenge", codeChallenge)
                    .appendQueryParameter("code_challenge_method", "S256")
                    .appendQueryParameter("state", state)
                    .appendQueryParameter("access_type", "offline");
                if (requestConsent) {
                    builder.appendQueryParameter("prompt", "consent");
                }
                Uri authUri = builder.build();

                try {
                    CustomTabsIntent customTabsIntent = new CustomTabsIntent.Builder()
                        .setShowTitle(true)
                        .build();
                    customTabsIntent.launchUrl(getActivity(), authUri);
                } catch (Exception fallbackEx) {
                    Intent browserIntent = new Intent(Intent.ACTION_VIEW, authUri);
                    browserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    getActivity().startActivity(browserIntent);
                }
            } catch (Exception e) {
                JSObject ret = new JSObject();
                ret.put("ok", false);
                ret.put("reason", e.getMessage() != null ? e.getMessage() : "oauth_launch_failed");
                resolvePendingOAuth(ret);
            }
        });
    }

    // ==================== Native Web OTA (Live Web Update) ====================

    private static SharedPreferences getOtaPrefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS_OTA, Context.MODE_PRIVATE);
    }

    private static void clearCapacitorServerPath(Context ctx) {
        try {
            ctx.getApplicationContext()
                .getSharedPreferences(com.getcapacitor.plugin.WebView.WEBVIEW_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(com.getcapacitor.plugin.WebView.CAP_SERVER_PATH)
                .apply();
        } catch (Exception ignored) {}
    }

    private static void persistCapacitorServerPath(Context ctx, String dirPath) {
        ctx.getApplicationContext()
            .getSharedPreferences(com.getcapacitor.plugin.WebView.WEBVIEW_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(com.getcapacitor.plugin.WebView.CAP_SERVER_PATH, dirPath)
            .apply();
    }

    public static void verifyOrRollbackOtaBeforeBoot(Context ctx) {
        try {
            SharedPreferences otaPrefs = getOtaPrefs(ctx);
            SharedPreferences capPrefs = ctx.getApplicationContext()
                .getSharedPreferences(com.getcapacitor.plugin.WebView.WEBVIEW_PREFS_NAME, Context.MODE_PRIVATE);
            String serverPath = capPrefs.getString(com.getcapacitor.plugin.WebView.CAP_SERVER_PATH, null);
            if (serverPath == null || serverPath.isEmpty()) return;

            File dir = new File(serverPath);
            File idx = new File(dir, "index.html");
            if (!dir.exists() || !idx.exists() || idx.length() < 1000L) {
                clearCapacitorServerPath(ctx);
                otaPrefs.edit().putBoolean("ota_unconfirmed", false).putInt("ota_boot_attempts", 0).apply();
                return;
            }

            if (otaPrefs.getBoolean("ota_unconfirmed", false)) {
                int attempts = otaPrefs.getInt("ota_boot_attempts", 0);
                if (attempts >= 1) {
                    // Previous boot into this OTA failed to confirm — roll back safely to built-in APK assets
                    clearCapacitorServerPath(ctx);
                    otaPrefs.edit()
                        .putBoolean("ota_unconfirmed", false)
                        .putInt("ota_boot_attempts", 0)
                        .remove("ota_version")
                        .remove("ota_display_version")
                        .apply();
                } else {
                    otaPrefs.edit().putInt("ota_boot_attempts", attempts + 1).apply();
                }
            }
        } catch (Exception ignored) {}
    }

    private static void deleteRecursive(File target) {
        if (target == null || !target.exists()) return;
        if (target.isDirectory()) {
            File[] children = target.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        try { target.delete(); } catch (Exception ignored) {}
    }

    private static void copyAssetTree(AssetManager am, String assetPath, File destDir) throws Exception {
        String[] entries = am.list(assetPath);
        if (entries == null || entries.length == 0) {
            // Leaf file
            File parent = destDir.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            try (InputStream in = am.open(assetPath);
                 FileOutputStream fos = new FileOutputStream(destDir)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) fos.write(buf, 0, n);
                fos.flush();
            }
            return;
        }
        if (!destDir.exists()) destDir.mkdirs();
        for (String name : entries) {
            String childAsset = assetPath.isEmpty() ? name : (assetPath + "/" + name);
            File childDest = new File(destDir, name);
            copyAssetTree(am, childAsset, childDest);
        }
    }

    private String readTextUrl(String rawUrl) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = openConnectionFollowRedirects(rawUrl);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = new BufferedInputStream(conn.getInputStream())) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private long downloadUrlToFile(String rawUrl, File destFile) throws Exception {
        HttpURLConnection conn = null;
        try {
            File parent = destFile.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            conn = openConnectionFollowRedirects(rawUrl);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
            long total = 0L;
            try (InputStream in = new BufferedInputStream(conn.getInputStream());
                 FileOutputStream fos = new FileOutputStream(destFile)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) {
                    fos.write(buf, 0, n);
                    total += n;
                }
                fos.flush();
            }
            return total;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String sanitizeRelativePath(String raw) {
        if (raw == null) return "";
        String clean = raw.trim().replace('\\', '/');
        while (clean.startsWith("./")) clean = clean.substring(2);
        while (clean.startsWith("/")) clean = clean.substring(1);
        if (clean.isEmpty() || clean.contains("..")) return "";
        return clean;
    }

    @PluginMethod
    public void confirmWebOtaBoot(PluginCall call) {
        getOtaPrefs(getContext()).edit()
            .putBoolean("ota_unconfirmed", false)
            .putInt("ota_boot_attempts", 0)
            .apply();
        call.resolve();
    }

    @PluginMethod
    public void resetWebOta(PluginCall call) {
        Context ctx = getContext();
        clearCapacitorServerPath(ctx);
        getOtaPrefs(ctx).edit()
            .putBoolean("ota_unconfirmed", false)
            .putInt("ota_boot_attempts", 0)
            .remove("ota_version")
            .remove("ota_display_version")
            .apply();
        deleteRecursive(new File(ctx.getFilesDir(), "ota"));
        if (getBridge() != null) {
            getBridge().setServerAssetPath(com.getcapacitor.Bridge.DEFAULT_WEB_ASSET_DIR);
        }
        JSObject ret = new JSObject();
        ret.put("ok", true);
        call.resolve(ret);
    }

    @PluginMethod
    public void checkWebOtaUpdate(PluginCall call) {
        int currentWebVersion = call.getInt("currentWebVersion", 0);
        String baseUrl = call.getString("baseUrl", OTA_BASE_URL);
        if (baseUrl == null || baseUrl.isEmpty()) baseUrl = OTA_BASE_URL;
        if (!baseUrl.endsWith("/")) baseUrl += "/";
        final String resolvedBase = baseUrl;

        new Thread(() -> {
            try {
                String body = readTextUrl(resolvedBase + "version.json?t=" + System.currentTimeMillis());
                JSONObject json = new JSONObject(body);
                int remoteVersion = json.optInt("version", 0);
                String displayVersion = json.optString("displayVersion", String.valueOf(remoteVersion));
                JSONArray filesArr = json.optJSONArray("otaFiles");

                JSObject ret = new JSObject();
                ret.put("hasUpdate", remoteVersion > currentWebVersion && remoteVersion > 0);
                ret.put("localWebVersion", currentWebVersion);
                ret.put("remoteWebVersion", remoteVersion);
                ret.put("remoteDisplayVersion", displayVersion);
                ret.put("baseUrl", resolvedBase);
                if (filesArr != null) {
                    ret.put("otaFiles", new JSArray(filesArr.toString()));
                }
                call.resolve(ret);
            } catch (Exception e) {
                JSObject ret = new JSObject();
                ret.put("hasUpdate", false);
                ret.put("localWebVersion", currentWebVersion);
                ret.put("error", e.getMessage() != null ? e.getMessage() : "network_error");
                call.resolve(ret);
            }
        }).start();
    }

    @PluginMethod
    public void applyWebOtaUpdate(PluginCall call) {
        Context ctx = getContext();
        int targetVersion = call.getInt("remoteWebVersion", 0);
        String displayVersion = call.getString("remoteDisplayVersion", String.valueOf(targetVersion));
        String baseUrl = call.getString("baseUrl", OTA_BASE_URL);
        if (baseUrl == null || baseUrl.isEmpty()) baseUrl = OTA_BASE_URL;
        if (!baseUrl.endsWith("/")) baseUrl += "/";
        final String resolvedBase = baseUrl;

        List<String> files = new ArrayList<>();
        JSArray reqFiles = call.getArray("otaFiles");
        if (reqFiles != null && reqFiles.length() > 0) {
            for (int i = 0; i < reqFiles.length(); i++) {
                String rel = sanitizeRelativePath(reqFiles.optString(i, ""));
                if (!rel.isEmpty() && !files.contains(rel)) files.add(rel);
            }
        }
        if (files.isEmpty()) {
            files.addAll(DEFAULT_OTA_FILES);
        }

        new Thread(() -> {
            File otaRoot = new File(ctx.getFilesDir(), "ota");
            File stagingDir = new File(otaRoot, "staging_" + System.currentTimeMillis());
            try {
                if (!otaRoot.exists()) otaRoot.mkdirs();

                // 1. Seed staging directory with all built-in APK assets (vendor PDF.js, icons, dd.json, etc.)
                JSObject initProg = new JSObject();
                initProg.put("percent", 10);
                initProg.put("stage", "prepare");
                notifyListeners("otaDownloadProgress", initProg);
                copyAssetTree(ctx.getAssets(), com.getcapacitor.Bridge.DEFAULT_WEB_ASSET_DIR, stagingDir);

                // 2. Download live updated web files from GitHub Pages
                long bust = System.currentTimeMillis();
                int totalFiles = files.size();
                for (int i = 0; i < totalFiles; i++) {
                    String rel = files.get(i);
                    File dest = new File(stagingDir, rel);
                    String fileUrl = resolvedBase + rel + "?v=" + targetVersion + "&t=" + bust;
                    long sz = downloadUrlToFile(fileUrl, dest);
                    if (sz <= 0L) throw new Exception("Empty file: " + rel);

                    int pct = 15 + (int) Math.round(((i + 1.0) / totalFiles) * 75.0);
                    JSObject prog = new JSObject();
                    prog.put("percent", Math.min(92, pct));
                    prog.put("file", rel);
                    notifyListeners("otaDownloadProgress", prog);
                }

                // 3. Validate critical files before activating
                File indexFile = new File(stagingDir, "index.html");
                File appJs = new File(stagingDir, "js/app.js");
                File bridgeJs = new File(stagingDir, "js/native-bridge.js");
                if (!indexFile.exists() || indexFile.length() < 2000L
                    || !appJs.exists() || appJs.length() < 5000L
                    || !bridgeJs.exists() || bridgeJs.length() < 1000L) {
                    throw new Exception("OTA validation failed: missing core files");
                }

                // 4. Atomic swap to versioned OTA directory
                File finalDir = new File(otaRoot, "v_" + targetVersion + "_" + System.currentTimeMillis());
                if (!stagingDir.renameTo(finalDir)) {
                    throw new Exception("Failed to activate OTA directory");
                }

                // Clean up older OTA directories
                File[] existing = otaRoot.listFiles();
                if (existing != null) {
                    for (File child : existing) {
                        if (!child.equals(finalDir)) deleteRecursive(child);
                    }
                }

                // 5. Persist for Capacitor Bridge & mark unconfirmed for self-healing boot guard
                getOtaPrefs(ctx).edit()
                    .putInt("ota_version", targetVersion)
                    .putString("ota_display_version", displayVersion != null ? displayVersion : "")
                    .putBoolean("ota_unconfirmed", true)
                    .putInt("ota_boot_attempts", 0)
                    .apply();
                persistCapacitorServerPath(ctx, finalDir.getAbsolutePath());

                JSObject doneProg = new JSObject();
                doneProg.put("percent", 100);
                doneProg.put("stage", "reloading");
                notifyListeners("otaDownloadProgress", doneProg);

                JSObject ret = new JSObject();
                ret.put("ok", true);
                ret.put("version", targetVersion);
                ret.put("displayVersion", displayVersion);
                call.resolve(ret);

                // Reload WebView on the new OTA directory (same https://localhost origin — zero data loss!)
                if (getBridge() != null) {
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        try {
                            getBridge().setServerBasePath(finalDir.getAbsolutePath());
                        } catch (Exception ignored) {}
                    }, 180L);
                }
            } catch (Exception e) {
                deleteRecursive(stagingDir);
                JSObject ret = new JSObject();
                ret.put("ok", false);
                ret.put("error", e.getMessage() != null ? e.getMessage() : "ota_failed");
                call.resolve(ret);
            }
        }).start();
    }

    // ==================== Dispatcher Clipboard & Notification Listener ====================

    private static boolean isNotificationListenerGranted(Context ctx) {
        if (ctx == null) return false;
        try {
            String enabledListeners = Settings.Secure.getString(
                ctx.getContentResolver(),
                "enabled_notification_listeners"
            );
            if (enabledListeners == null || enabledListeners.trim().isEmpty()) return false;
            ComponentName target = new ComponentName(ctx, DispatcherNotificationListenerService.class);
            String full = target.flattenToString();
            String shortName = target.flattenToShortString();
            String[] parts = enabledListeners.split(":");
            for (String p : parts) {
                if (p == null) continue;
                String trimmed = p.trim();
                if (trimmed.equals(full) || trimmed.equals(shortName)) {
                    return true;
                }
                ComponentName cn = ComponentName.unflattenFromString(trimmed);
                if (cn != null && cn.equals(target)) {
                    return true;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    @PluginMethod
    public void readClipboardText(PluginCall call) {
        Context ctx = getContext();
        new Handler(Looper.getMainLooper()).post(() -> {
            String text = "";
            try {
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip()) {
                    ClipData clip = cm.getPrimaryClip();
                    if (clip != null && clip.getItemCount() > 0) {
                        CharSequence cs = clip.getItemAt(0).coerceToText(ctx);
                        if (cs != null) text = cs.toString();
                    }
                }
            } catch (Exception ignored) {}
            JSObject ret = new JSObject();
            ret.put("text", text);
            call.resolve(ret);
        });
    }

    @PluginMethod
    public void getNotificationListenerStatus(PluginCall call) {
        Context ctx = getContext();
        JSObject ret = new JSObject();
        ret.put("granted", isNotificationListenerGranted(ctx));
        ret.put("enabled", SalaryStateStore.isDispatcherListenerEnabled(ctx));
        ret.put("senderFilter", SalaryStateStore.getDispatcherSenderFilter(ctx));
        call.resolve(ret);
    }

    @PluginMethod
    public void openNotificationListenerSettings(PluginCall call) {
        try {
            Intent intent = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            JSObject ret = new JSObject();
            ret.put("ok", true);
            call.resolve(ret);
        } catch (Exception e) {
            JSObject ret = new JSObject();
            ret.put("ok", false);
            ret.put("error", e.getMessage() != null ? e.getMessage() : "open_settings_failed");
            call.resolve(ret);
        }
    }

    @PluginMethod
    public void setDispatcherListenerConfig(PluginCall call) {
        Context ctx = getContext();
        boolean enabled = call.getBoolean("enabled", SalaryStateStore.isDispatcherListenerEnabled(ctx));
        String senderFilter = call.getString("senderFilter", SalaryStateStore.getDispatcherSenderFilter(ctx));
        SalaryStateStore.setDispatcherListenerConfig(ctx, enabled, senderFilter);
        JSObject ret = new JSObject();
        ret.put("ok", true);
        ret.put("granted", isNotificationListenerGranted(ctx));
        ret.put("enabled", SalaryStateStore.isDispatcherListenerEnabled(ctx));
        ret.put("senderFilter", SalaryStateStore.getDispatcherSenderFilter(ctx));
        call.resolve(ret);
    }

    @PluginMethod
    public void consumePendingDispatcherMessage(PluginCall call) {
        JSONObject pending = SalaryStateStore.consumePendingDispatcherMessage(getContext());
        JSObject ret = new JSObject();
        if (pending == null) {
            ret.put("hasMessage", false);
            call.resolve(ret);
            return;
        }
        ret.put("hasMessage", true);
        ret.put("text", pending.optString("text", ""));
        ret.put("sender", pending.optString("sender", ""));
        call.resolve(ret);
    }

    // ==================== Direct Android Calendar Sync ====================

    @PluginMethod
    public void calendarStatus(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("supported", true);
        ret.put("granted", CalendarSyncHelper.hasCalendarPermissions(getContext()));
        call.resolve(ret);
    }

    @PluginMethod
    public void calendarRequestPermission(PluginCall call) {
        if (CalendarSyncHelper.hasCalendarPermissions(getContext())) {
            JSObject ret = new JSObject();
            ret.put("supported", true);
            ret.put("granted", true);
            call.resolve(ret);
            return;
        }
        requestPermissionForAlias("calendar", call, "calendarPermCallback");
    }

    @PermissionCallback
    private void calendarPermCallback(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("supported", true);
        ret.put("granted", CalendarSyncHelper.hasCalendarPermissions(getContext()));
        call.resolve(ret);
    }

    @PluginMethod
    public void calendarListCalendars(PluginCall call) {
        final Context appCtx = getContext().getApplicationContext();
        CALENDAR_EXECUTOR.execute(() -> {
            try {
                if (!CalendarSyncHelper.hasCalendarPermissions(appCtx)) {
                    JSObject ret = new JSObject();
                    ret.put("ok", false);
                    ret.put("granted", false);
                    ret.put("calendars", new JSArray());
                    call.resolve(ret);
                    return;
                }
                JSONArray list = CalendarSyncHelper.listWritableCalendars(appCtx);
                JSObject ret = new JSObject();
                ret.put("ok", true);
                ret.put("granted", true);
                ret.put("calendars", new JSArray(list.toString()));
                call.resolve(ret);
            } catch (Exception e) {
                JSObject ret = new JSObject();
                ret.put("ok", false);
                ret.put("error", e.getMessage() != null ? e.getMessage() : "calendar_list_failed");
                ret.put("calendars", new JSArray());
                call.resolve(ret);
            }
        });
    }

    @PluginMethod
    public void calendarSyncEvents(PluginCall call) {
        final Context appCtx = getContext().getApplicationContext();
        final String calIdStr = call.getString("calendarId", "");
        final JSArray jsEvents = call.getArray("events");
        final boolean pruneMissing = Boolean.TRUE.equals(call.getBoolean("pruneMissing", true));
        final boolean forceUpdate = Boolean.TRUE.equals(call.getBoolean("forceUpdate", false));

        long parsedCalId = 0L;
        try {
            parsedCalId = Long.parseLong(calIdStr != null ? calIdStr.trim() : "");
        } catch (Exception ignored) {}
        final long calendarId = parsedCalId;
        final String eventsJson = jsEvents != null ? jsEvents.toString() : "[]";

        CALENDAR_EXECUTOR.execute(() -> {
            try {
                JSONArray eventsArr = new JSONArray(eventsJson);
                JSONObject res = CalendarSyncHelper.syncEvents(
                    appCtx,
                    calendarId,
                    eventsArr,
                    pruneMissing,
                    forceUpdate
                );
                call.resolve(new JSObject(res.toString()));
            } catch (Exception e) {
                JSObject ret = new JSObject();
                ret.put("ok", false);
                ret.put("error", e.getMessage() != null ? e.getMessage() : "calendar_sync_failed");
                call.resolve(ret);
            }
        });
    }

    @PluginMethod
    public void calendarClearAll(PluginCall call) {
        final Context appCtx = getContext().getApplicationContext();
        final String calIdStr = call.getString("calendarId", "");
        long parsedCalId = 0L;
        try {
            parsedCalId = Long.parseLong(calIdStr != null ? calIdStr.trim() : "");
        } catch (Exception ignored) {}
        final long calendarId = parsedCalId;

        CALENDAR_EXECUTOR.execute(() -> {
            try {
                JSONObject res = CalendarSyncHelper.clearAllEvents(appCtx, calendarId);
                call.resolve(new JSObject(res.toString()));
            } catch (Exception e) {
                JSObject ret = new JSObject();
                ret.put("ok", false);
                ret.put("error", e.getMessage() != null ? e.getMessage() : "calendar_clear_failed");
                call.resolve(ret);
            }
        });
    }

    @PluginMethod
    public void calendarForgetMapping(PluginCall call) {
        final Context appCtx = getContext().getApplicationContext();
        final String calIdStr = call.getString("calendarId", "");
        long parsedCalId = 0L;
        try {
            parsedCalId = Long.parseLong(calIdStr != null ? calIdStr.trim() : "");
        } catch (Exception ignored) {}
        final long calendarId = parsedCalId;

        CALENDAR_EXECUTOR.execute(() -> {
            CalendarSyncHelper.forgetCalendarMap(appCtx, calendarId);
            JSObject ret = new JSObject();
            ret.put("ok", true);
            call.resolve(ret);
        });
    }
}

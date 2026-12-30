package com.firasnajjar.salaryapp;

import android.app.NotificationManager;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.webkit.WebView;

import com.getcapacitor.BridgeActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class MainActivity extends BridgeActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        try { WebView.enableSlowWholeDocumentDraw(); } catch (Throwable ignored) {}
        SalaryNativePlugin.verifyOrRollbackOtaBeforeBoot(this);
        registerPlugin(SalaryNativePlugin.class);
        super.onCreate(savedInstanceState);
        handleIncomingOAuthIntent(getIntent());
        handleIncomingShareIntent(getIntent());
        handleIncomingActionIntent(getIntent());
        handleIncomingDispatcherIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingOAuthIntent(intent);
        handleIncomingShareIntent(intent);
        handleIncomingActionIntent(intent);
        handleIncomingDispatcherIntent(intent);
    }

    @Override
    public void onResume() {
        super.onResume();
        SalaryNativePlugin.onHostActivityResumed();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            SalaryNativePlugin.notifyHostWindowFocused();
        }
    }

    private void handleIncomingDispatcherIntent(Intent intent) {
        if (intent == null) return;
        String text = intent.getStringExtra(SalaryNotificationHelper.EXTRA_DISPATCHER_TEXT);
        if (text == null || text.trim().isEmpty()) return;
        String sender = intent.getStringExtra(SalaryNotificationHelper.EXTRA_DISPATCHER_SENDER);
        int notifId = intent.getIntExtra(SalaryNotificationHelper.EXTRA_DISPATCHER_NOTIF_ID, 0);
        if (notifId > 0) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                try { nm.cancel(notifId); } catch (Exception ignored) {}
            }
        }
        SalaryStateStore.savePendingDispatcherMessage(this, text, sender != null ? sender : "");
        SalaryNativePlugin.notifyDispatcherMessageAvailable();

        intent.removeExtra(SalaryNotificationHelper.EXTRA_DISPATCHER_TEXT);
        intent.removeExtra(SalaryNotificationHelper.EXTRA_DISPATCHER_SENDER);
        intent.removeExtra(SalaryNotificationHelper.EXTRA_DISPATCHER_NOTIF_ID);
    }

    private void handleIncomingOAuthIntent(Intent intent) {
        if (intent == null) return;
        Uri data = intent.getData();
        if (data != null && SalaryNativePlugin.isGoogleOAuthRedirectUri(data)) {
            SalaryNativePlugin.handleOAuthRedirect(this, data);
            intent.setData(null);
        }
    }

    private String queryDisplayName(Uri uri) {
        if (uri == null) return "";
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, new String[]{ OpenableColumns.DISPLAY_NAME }, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String n = cursor.getString(idx);
                    if (n != null && !n.trim().isEmpty()) return n.trim();
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) {
                try { cursor.close(); } catch (Exception ignored) {}
            }
        }
        String last = uri.getLastPathSegment();
        return last != null ? last : "";
    }

    private void handleIncomingShareIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;

        Uri streamUri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        if (streamUri == null && intent.getClipData() != null && intent.getClipData().getItemCount() > 0) {
            ClipData.Item item = intent.getClipData().getItemAt(0);
            if (item != null) streamUri = item.getUri();
        }
        String sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
        String intentType = intent.getType() != null ? intent.getType() : "";

        if (streamUri != null) {
            try {
                String resolvedMime = getContentResolver().getType(streamUri);
                String mimeType = (resolvedMime != null && !resolvedMime.isEmpty()) ? resolvedMime : intentType;
                String name = queryDisplayName(streamUri);
                if (name.isEmpty()) {
                    if (mimeType.contains("pdf")) name = "shared-document.pdf";
                    else if (mimeType.contains("json")) name = "shared-data.json";
                    else if (mimeType.startsWith("image/")) name = "shared-image.png";
                    else name = "shared-file";
                }
                if ((mimeType.isEmpty() || "application/octet-stream".equals(mimeType)) && name.toLowerCase().endsWith(".pdf")) {
                    mimeType = "application/pdf";
                } else if ((mimeType.isEmpty() || "application/octet-stream".equals(mimeType)) && name.toLowerCase().endsWith(".json")) {
                    mimeType = "application/json";
                }

                File shareDir = new File(getCacheDir(), "shared");
                if (!shareDir.exists()) shareDir.mkdirs();
                File outFile = new File(shareDir, "incoming_" + System.currentTimeMillis());

                long copied = 0L;
                final long maxBytes = 25L * 1024L * 1024L;
                try (InputStream in = getContentResolver().openInputStream(streamUri);
                     FileOutputStream fos = new FileOutputStream(outFile)) {
                    if (in != null) {
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = in.read(buf)) != -1) {
                            copied += n;
                            if (copied > maxBytes) throw new Exception("File too large");
                            fos.write(buf, 0, n);
                        }
                        fos.flush();
                    }
                }

                if (copied > 0L) {
                    SalaryStateStore.savePendingShare(this, outFile.getAbsolutePath(), name, mimeType, sharedText != null ? sharedText : "");
                    SalaryNativePlugin.notifySharedFileAvailable();
                } else {
                    outFile.delete();
                }
            } catch (Exception ignored) {}
        } else if (sharedText != null && !sharedText.trim().isEmpty()) {
            SalaryStateStore.savePendingShare(this, "", "טקסט משותף", "text/plain", sharedText);
            SalaryNativePlugin.notifySharedFileAvailable();
        }

        intent.setAction(null);
        intent.removeExtra(Intent.EXTRA_STREAM);
        intent.removeExtra(Intent.EXTRA_TEXT);
    }

    private void handleIncomingActionIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getStringExtra(SalaryNotificationHelper.EXTRA_ACTION);
        if (action == null || action.isEmpty()) return;
        String shiftId = intent.getStringExtra(SalaryNotificationHelper.EXTRA_SHIFT_ID);
        String tripId = intent.getStringExtra(SalaryNotificationHelper.EXTRA_TRIP_ID);
        int notifId = intent.getIntExtra(SalaryNotificationHelper.EXTRA_NOTIF_ID, 0);

        if (notifId > 0) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                try { nm.cancel(notifId); } catch (Exception ignored) {}
            }
        }
        if ("start-trip".equals(action)) {
            SalaryNotificationHelper.cancelAllPreTripNotifications(this);
        }

        // Only queue to SharedPreferences on cold start when JS listener isn't active yet
        boolean delivered = SalaryNativePlugin.dispatchActionToJs(action, shiftId, tripId);
        if (!delivered) {
            SalaryStateStore.savePendingAction(this, action, shiftId, tripId);
        }

        intent.removeExtra(SalaryNotificationHelper.EXTRA_ACTION);
        intent.removeExtra(SalaryNotificationHelper.EXTRA_SHIFT_ID);
        intent.removeExtra(SalaryNotificationHelper.EXTRA_TRIP_ID);
        intent.removeExtra(SalaryNotificationHelper.EXTRA_NOTIF_ID);
    }
}

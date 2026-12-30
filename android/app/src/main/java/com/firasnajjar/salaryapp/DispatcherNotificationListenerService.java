package com.firasnajjar.salaryapp;

import android.app.Notification;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Pattern;

/**
 * Local-only opt-in NotificationListenerService for WhatsApp dispatcher messages.
 * Runs strictly on-device, inspects ONLY com.whatsapp / com.whatsapp.w4b notifications,
 * never stores or transmits unrelated messages, and posts a quick Mahberet tap-to-import notification.
 */
public class DispatcherNotificationListenerService extends NotificationListenerService {
    private static final String PKG_WHATSAPP = "com.whatsapp";
    private static final String PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b";

    private static final Pattern TIME_PATTERN = Pattern.compile(
        "(?:בשעה\\s*\\d{1,2}:\\d{2}|\\b\\d{1,2}:\\d{2}\\b)"
    );
    private static final Pattern SHIFT_WORD_PATTERN = Pattern.compile(
        "(?:התייצבות|איסוף|סיום|תורן|סידור|משמרת)"
    );
    private static final Pattern DAY_OR_DATE_PATTERN = Pattern.compile(
        "(?:מוצ[\"״']?ש|מוצש|יום\\s+(?:ראשון|שני|שלישי|רביעי|חמישי|שישי|שבת)|יום\\s+[א-ז]'?|מחר|היום|\\b\\d{1,2}[./]\\d{1,2}\\b)"
    );

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        String pkg = sbn.getPackageName();
        if (!PKG_WHATSAPP.equals(pkg) && !PKG_WHATSAPP_BUSINESS.equals(pkg)) return;

        Notification notif = sbn.getNotification();
        if (notif == null) return;
        if ((notif.flags & Notification.FLAG_ONGOING_EVENT) != 0) return;
        if ((notif.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;

        if (!SalaryStateStore.isDispatcherListenerEnabled(this)) return;

        Bundle extras = notif.extras;
        if (extras == null) return;

        String title = charSeqToString(extras.getCharSequence(Notification.EXTRA_TITLE));
        String convTitle = charSeqToString(extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
        String sender = !convTitle.isEmpty() ? convTitle : title;

        // Optional sender filter (comma / newline / semicolon separated contact keywords)
        String senderFilter = SalaryStateStore.getDispatcherSenderFilter(this);
        if (!senderFilter.isEmpty() && !matchesSenderFilter(senderFilter, sender, title)) {
            return;
        }

        String text = extractWhatsAppMessageText(extras);
        if (text.isEmpty() || !looksLikeDispatcherMessage(text)) return;

        String hash = sha256(normalizeForHash(text));
        if (hash.isEmpty() || SalaryStateStore.hasSeenDispatcherHash(this, hash)) return;

        SalaryStateStore.markDispatcherHashSeen(this, hash);
        SalaryNotificationHelper.postDispatcherImportNotification(this, sender, text);
    }

    private static String extractWhatsAppMessageText(Bundle extras) {
        // 1. Android MessagingStyle array (take the latest incoming message bundle)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                Parcelable[] msgs = extras.getParcelableArray(Notification.EXTRA_MESSAGES);
                if (msgs != null && msgs.length > 0) {
                    Parcelable last = msgs[msgs.length - 1];
                    if (last instanceof Bundle) {
                        String msgText = charSeqToString(((Bundle) last).getCharSequence("text"));
                        if (!msgText.isEmpty()) return msgText;
                    }
                }
            } catch (Exception ignored) {}
        }

        // 2. Expanded big text (multi-line WhatsApp message)
        String bigText = charSeqToString(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (!bigText.isEmpty()) return bigText;

        // 3. Standard single-line text
        String plainText = charSeqToString(extras.getCharSequence(Notification.EXTRA_TEXT));
        if (!plainText.isEmpty()) return plainText;

        // 4. Text lines fallback
        try {
            CharSequence[] lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (lines != null && lines.length > 0) {
                CharSequence lastLine = lines[lines.length - 1];
                if (lastLine != null) return lastLine.toString().trim();
            }
        } catch (Exception ignored) {}

        return "";
    }

    private static boolean matchesSenderFilter(String filterRaw, String sender, String title) {
        String hay = ((sender != null ? sender : "") + " " + (title != null ? title : "")).toLowerCase();
        String[] parts = filterRaw.split("[,;\\n]+");
        boolean hasAnyToken = false;
        for (String p : parts) {
            String token = p != null ? p.trim().toLowerCase() : "";
            if (token.isEmpty()) continue;
            hasAnyToken = true;
            if (hay.contains(token)) return true;
        }
        return !hasAnyToken;
    }

    static boolean looksLikeDispatcherMessage(String raw) {
        if (raw == null) return false;
        String text = raw.trim();
        if (text.length() < 12 || text.length() > 3500) return false;
        if (!TIME_PATTERN.matcher(text).find()) return false;
        if (!SHIFT_WORD_PATTERN.matcher(text).find()) return false;
        if (DAY_OR_DATE_PATTERN.matcher(text).find()) return true;
        // Also allow messages that explicitly contain both start (התייצבות/איסוף) and end (סיום)
        return (text.contains("התייצבות") || text.contains("איסוף")) && text.contains("סיום");
    }

    private static String normalizeForHash(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

    private static String charSeqToString(CharSequence cs) {
        return cs != null ? cs.toString().trim() : "";
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(input.hashCode());
        }
    }
}

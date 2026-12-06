package com.example.safeher.utils;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/**
 * Shared defaults, intent keys, local voice-recording preferences, and formatting helpers
 * for Fake Call Assistance (Member 3 - Step 10). Completely local UI simulation with no telephony calls.
 */
public final class FakeCallConfig {

    public static final String EXTRA_CALLER_NAME = "extra_fake_caller_name";
    public static final String EXTRA_CALLER_INFO = "extra_fake_caller_info";

    public static final String DEFAULT_CALLER_NAME = "Mom";
    public static final String DEFAULT_CALLER_INFO = "Incoming call";

    private static final String PREFS_NAME = "safeher_fake_call_prefs";
    private static final String KEY_VOICE_URI = "voice_audio_uri";
    private static final String KEY_VOICE_NAME = "voice_audio_name";

    private FakeCallConfig() {
    }

    public static void saveVoiceAudio(Context context, String uriString, String displayName) {
        if (context == null) {
            return;
        }
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(KEY_VOICE_URI, uriString != null ? uriString.trim() : "")
                .putString(KEY_VOICE_NAME, displayName != null ? displayName.trim() : "")
                .apply();
    }

    public static String getSavedVoiceAudioUri(Context context) {
        if (context == null) {
            return "";
        }
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String uri = prefs.getString(KEY_VOICE_URI, "");
        return uri != null ? uri.trim() : "";
    }

    public static String getSavedVoiceAudioName(Context context) {
        if (context == null) {
            return "";
        }
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String name = prefs.getString(KEY_VOICE_NAME, "");
        return name != null ? name.trim() : "";
    }

    public static void clearVoiceAudio(Context context) {
        if (context == null) {
            return;
        }
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .remove(KEY_VOICE_URI)
                .remove(KEY_VOICE_NAME)
                .apply();
    }

    public static String normalizeCallerName(String rawName) {
        if (rawName == null || rawName.trim().isEmpty()) {
            return DEFAULT_CALLER_NAME;
        }
        return rawName.trim();
    }

    public static String normalizeCallerInfo(String rawInfo) {
        if (rawInfo == null || rawInfo.trim().isEmpty()) {
            return DEFAULT_CALLER_INFO;
        }
        return rawInfo.trim();
    }

    public static String extractInitial(String callerName) {
        String normalized = normalizeCallerName(callerName);
        return normalized.substring(0, 1).toUpperCase(Locale.US);
    }

    public static String formatCallDuration(long elapsedSeconds) {
        long safeSeconds = Math.max(0L, elapsedSeconds);
        long minutes = safeSeconds / 60L;
        long seconds = safeSeconds % 60L;
        return String.format(Locale.US, "%02d:%02d", minutes, seconds);
    }
}

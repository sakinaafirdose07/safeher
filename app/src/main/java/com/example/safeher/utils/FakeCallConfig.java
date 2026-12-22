package com.example.safeher.utils;

import java.util.Locale;

/**
 * Shared defaults, intent keys, and formatting helpers for Fake Call Assistance
 * (Member 3 - Step 10). Completely local UI simulation with no telephony calls.
 */
public final class FakeCallConfig {

    public static final String EXTRA_CALLER_NAME = "extra_fake_caller_name";
    public static final String EXTRA_CALLER_INFO = "extra_fake_caller_info";

    public static final String DEFAULT_CALLER_NAME = "Mom";
    public static final String DEFAULT_CALLER_INFO = "Incoming call";

    private FakeCallConfig() {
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

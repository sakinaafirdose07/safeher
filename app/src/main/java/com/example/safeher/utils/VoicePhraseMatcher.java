package com.example.safeher.utils;

import java.util.List;
import java.util.Locale;

/**
 * Normalizes and matches spoken transcripts against a configurable emergency phrase
 * for the Voice-Activated SOS module.
 */
public final class VoicePhraseMatcher {

    public static final String DEFAULT_EMERGENCY_PHRASE = "help me";

    private VoicePhraseMatcher() {
    }

    public static String normalizePhrase(String rawPhrase) {
        if (rawPhrase == null) {
            return DEFAULT_EMERGENCY_PHRASE;
        }
        String cleaned = cleanText(rawPhrase);
        return cleaned.isEmpty() ? DEFAULT_EMERGENCY_PHRASE : cleaned;
    }

    public static boolean matchesEmergencyPhrase(List<String> recognitionResults, String configuredPhrase) {
        if (recognitionResults == null || recognitionResults.isEmpty()) {
            return false;
        }
        String target = normalizePhrase(configuredPhrase);
        for (String candidate : recognitionResults) {
            String normalizedCandidate = cleanText(candidate);
            if (!normalizedCandidate.isEmpty() && containsWholePhrase(normalizedCandidate, target)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsWholePhrase(String candidate, String target) {
        if (candidate.equals(target)) {
            return true;
        }
        String paddedCandidate = " " + candidate + " ";
        String paddedTarget = " " + target + " ";
        return paddedCandidate.contains(paddedTarget);
    }

    private static String cleanText(String input) {
        if (input == null) {
            return "";
        }
        return input
                .toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}

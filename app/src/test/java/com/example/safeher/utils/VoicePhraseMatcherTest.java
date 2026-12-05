package com.example.safeher.utils;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VoicePhraseMatcherTest {

    @Test
    public void normalizePhraseFallsBackToDefaultAndCleansPunctuation() {
        assertEquals("help me", VoicePhraseMatcher.normalizePhrase(null));
        assertEquals("help me", VoicePhraseMatcher.normalizePhrase("   "));
        assertEquals("save me", VoicePhraseMatcher.normalizePhrase("  Save   Me! "));
        assertEquals("emergency sos", VoicePhraseMatcher.normalizePhrase("Emergency, SOS!!"));
    }

    @Test
    public void matchesExactAndEmbeddedWholePhrases() {
        assertTrue(VoicePhraseMatcher.matchesEmergencyPhrase(
                Collections.singletonList("Help me"), "help me"));
        assertTrue(VoicePhraseMatcher.matchesEmergencyPhrase(
                Arrays.asList("hello", "please help me right now"), "help me"));
        assertTrue(VoicePhraseMatcher.matchesEmergencyPhrase(
                Collections.singletonList("Emergency SOS!"), "emergency sos"));
    }

    @Test
    public void rejectsNonMatchingOrPartialWordSubstrings() {
        assertFalse(VoicePhraseMatcher.matchesEmergencyPhrase(null, "help me"));
        assertFalse(VoicePhraseMatcher.matchesEmergencyPhrase(Collections.emptyList(), "help me"));
        assertFalse(VoicePhraseMatcher.matchesEmergencyPhrase(
                Collections.singletonList("hello there"), "help me"));
        assertFalse(VoicePhraseMatcher.matchesEmergencyPhrase(
                Collections.singletonList("helpful meeting"), "help me"));
    }
}

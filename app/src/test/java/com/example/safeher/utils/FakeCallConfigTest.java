package com.example.safeher.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class FakeCallConfigTest {

    @Test
    public void neutralDefaultsAreUsedWhenBlankOrNull() {
        assertEquals("Mom", FakeCallConfig.DEFAULT_CALLER_NAME);
        assertEquals("Incoming call", FakeCallConfig.DEFAULT_CALLER_INFO);

        assertEquals("Mom", FakeCallConfig.normalizeCallerName(null));
        assertEquals("Mom", FakeCallConfig.normalizeCallerName("   "));
        assertEquals("Sister", FakeCallConfig.normalizeCallerName("  Sister  "));

        assertEquals("Incoming call", FakeCallConfig.normalizeCallerInfo(null));
        assertEquals("Incoming call", FakeCallConfig.normalizeCallerInfo(" "));
        assertEquals("Work call", FakeCallConfig.normalizeCallerInfo(" Work call "));
    }

    @Test
    public void extractInitialUsesNormalizedUppercase() {
        assertEquals("M", FakeCallConfig.extractInitial(""));
        assertEquals("O", FakeCallConfig.extractInitial("office"));
    }

    @Test
    public void formatCallDurationFormatsMinutesAndSeconds() {
        assertEquals("00:00", FakeCallConfig.formatCallDuration(-5L));
        assertEquals("00:00", FakeCallConfig.formatCallDuration(0L));
        assertEquals("00:09", FakeCallConfig.formatCallDuration(9L));
        assertEquals("01:05", FakeCallConfig.formatCallDuration(65L));
        assertEquals("10:00", FakeCallConfig.formatCallDuration(600L));
    }
}

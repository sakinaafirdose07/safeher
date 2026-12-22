package com.example.safeher.utils;

import com.example.safeher.utils.DistressDetector.DistressPattern;
import com.example.safeher.utils.DistressDetector.State;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class DistressDetectorTest {

    @Test
    public void disarmedDetectorIgnoresMotion() {
        DistressDetector detector = new DistressDetector(true);
        assertEquals(State.DISARMED, detector.getState(1000L));

        detector.onGyroscopeSample(1000L, 4.0f, 0f, 0f);
        assertNull(detector.onAccelerometerSample(1000L, 0f, 0f, 9.81f));
        assertNull(detector.onAccelerometerSample(1100L, 0f, 0f, 1.0f));
        assertNull(detector.onAccelerometerSample(1300L, 0f, 0f, 35.0f));
        assertEquals(State.DISARMED, detector.getState(1300L));
    }

    @Test
    public void restingGravityDoesNotTriggerFalsePositive() {
        DistressDetector detector = new DistressDetector(true);
        detector.setArmed(true, 1000L);

        for (int i = 0; i < 20; i++) {
            long t = 1000L + i * 50L;
            detector.onGyroscopeSample(t, 0.05f, 0.02f, 0.01f);
            assertNull(detector.onAccelerometerSample(t, 0.1f, -0.1f, 9.81f));
        }
        assertEquals(State.MONITORING, detector.getState(2000L));
    }

    @Test
    public void suddenFallWithGyroTriggersAndLatchesAlertPending() {
        DistressDetector detector = new DistressDetector(true);
        detector.setArmed(true, 1000L);

        // Baseline gravity
        assertNull(detector.onAccelerometerSample(1000L, 0f, 0f, 9.81f));
        // Free-fall dip (< 3.5 m/s^2)
        assertNull(detector.onAccelerometerSample(1200L, 0f, 0f, 1.2f));
        // Rotational tumble
        detector.onGyroscopeSample(1350L, 3.2f, 1.0f, 0.5f);
        // Impact spike (> 18 m/s^2 linear)
        DistressPattern pattern = detector.onAccelerometerSample(1400L, 0f, 0f, 30.0f);

        assertEquals(DistressPattern.SUDDEN_FALL, pattern);
        assertEquals(State.ALERT_PENDING, detector.getState(1400L));

        // Duplicate detection suppressed while alert is pending
        assertNull(detector.onAccelerometerSample(1500L, 0f, 0f, 35.0f));
    }

    @Test
    public void accelerometerOnlyFallbackDetectsStrongFall() {
        DistressDetector detector = new DistressDetector(false);
        detector.setArmed(true, 1000L);

        assertNull(detector.onAccelerometerSample(1000L, 0f, 0f, 9.81f));
        assertNull(detector.onAccelerometerSample(1150L, 0f, 0f, 1.0f));
        DistressPattern pattern = detector.onAccelerometerSample(1350L, 0f, 0f, 36.0f);

        assertEquals(DistressPattern.SUDDEN_FALL, pattern);
    }

    @Test
    public void violentShakingTriggersAndCooldownPreventsImmediateRetrigger() {
        DistressDetector detector = new DistressDetector(true);
        detector.setArmed(true, 1000L);

        // Initialize baseline gravity
        assertNull(detector.onAccelerometerSample(1000L, 0f, 0f, 9.81f));
        detector.onGyroscopeSample(1100L, 3.5f, 1.2f, 0.0f);

        // 4 distinct peaks spaced 220ms apart
        assertNull(detector.onAccelerometerSample(1200L, 22.0f, 0f, 9.81f));
        assertNull(detector.onAccelerometerSample(1420L, -22.0f, 0f, 9.81f));
        assertNull(detector.onAccelerometerSample(1640L, 22.0f, 0f, 9.81f));
        DistressPattern pattern = detector.onAccelerometerSample(1860L, -22.0f, 0f, 9.81f);

        assertEquals(DistressPattern.VIOLENT_SHAKING, pattern);
        assertEquals(State.ALERT_PENDING, detector.getState(1860L));

        // Acknowledge safe -> enters 30s cooldown
        detector.acknowledgeSafe(2000L);
        assertEquals(State.COOLDOWN, detector.getState(2000L));
        assertNull(detector.onAccelerometerSample(5000L, 0f, 0f, 35.0f));

        // After 30s cooldown, detector re-arms automatically
        assertEquals(State.MONITORING, detector.getState(32_000L));
    }

    @Test
    public void closelySpacedSingleJoltDoesNotTriggerShaking() {
        DistressDetector detector = new DistressDetector(true);
        detector.setArmed(true, 1000L);

        assertNull(detector.onAccelerometerSample(1000L, 0f, 0f, 9.81f));
        detector.onGyroscopeSample(1050L, 4.0f, 0f, 0f);

        // 4 samples only 30ms apart (< MIN_PEAK_GAP_MS = 180ms) -> counts as 1 peak
        assertNull(detector.onAccelerometerSample(1100L, 20.0f, 0f, 9.81f));
        assertNull(detector.onAccelerometerSample(1130L, 20.0f, 0f, 9.81f));
        assertNull(detector.onAccelerometerSample(1160L, 20.0f, 0f, 9.81f));
        assertNull(detector.onAccelerometerSample(1190L, 20.0f, 0f, 9.81f));
        assertEquals(State.MONITORING, detector.getState(1190L));
    }
}

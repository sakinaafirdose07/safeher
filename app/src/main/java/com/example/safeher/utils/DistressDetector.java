package com.example.safeher.utils;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Modular sensor-based distress detection processor for SafeHer (Member 3 - Step 7).
 *
 * <p>Processes accelerometer (m/s^2) and gyroscope (rad/s) readings to identify two
 * potentially abnormal physical movement patterns:
 * <ul>
 *   <li><b>Sudden Fall:</b> Brief near-free-fall drop in total acceleration (&lt; 3.5 m/s^2)
 *       followed within 900 ms by a high-impact linear acceleration spike (&gt;= 16.0 m/s^2),
 *       corroborated by rotational velocity when a gyroscope is present.</li>
 *   <li><b>Violent Shaking / Struggle:</b> At least 4 distinct high-acceleration peaks
 *       (&gt;= 14.5 m/s^2, spaced &gt;= 180 ms apart) within a 1.8-second sliding window,
 *       corroborated by elevated angular velocity (&gt;= 3.0 rad/s) when a gyroscope is present.</li>
 * </ul>
 *
 * <p><b>False-positive &amp; duplicate-alert safeguards:</b>
 * <ul>
 *   <li>Low-pass filter (alpha = 0.8) isolates dynamic linear acceleration from gravity.</li>
 *   <li>Single-event latch ({@link State#ALERT_PENDING}) prevents repeated triggers while
 *       waiting for user confirmation.</li>
 *   <li>30-second cooldown ({@link State#COOLDOWN}) prevents re-triggering immediately after
 *       dismissal or SOS dispatch before automatically re-arming.</li>
 * </ul>
 *
 * <p><b>Important Limitation:</b> Smartphone motion sensors cannot reliably detect every
 * real-world emergency, and vigorous everyday activities may occasionally resemble abnormal
 * motion. User confirmation with a countdown is always required before SOS dispatch.
 */
public class DistressDetector {

    public enum DistressPattern {
        SUDDEN_FALL("Possible sudden fall detected"),
        VIOLENT_SHAKING("Possible violent shaking detected");

        private final String description;

        DistressPattern(String description) {
            this.description = description;
        }

        public String getDescription() {
            return description;
        }
    }

    public enum State {
        DISARMED,
        MONITORING,
        ALERT_PENDING,
        COOLDOWN
    }

    public static final float GRAVITY_ALPHA = 0.8f;
    public static final float FREE_FALL_THRESHOLD_MS2 = 3.5f;
    public static final float FALL_IMPACT_LINEAR_THRESHOLD_MS2 = 16.0f;
    public static final float FALL_STRONG_IMPACT_FALLBACK_MS2 = 20.0f;
    public static final float FALL_GYRO_CONFIRM_RAD_S = 2.5f;
    public static final long FALL_IMPACT_WINDOW_MS = 900L;

    public static final float SHAKE_PEAK_LINEAR_THRESHOLD_MS2 = 14.5f;
    public static final float SHAKE_GYRO_CONFIRM_RAD_S = 3.0f;
    public static final long SHAKE_WINDOW_MS = 1800L;
    public static final long MIN_PEAK_GAP_MS = 180L;
    public static final int REQUIRED_SHAKE_PEAKS = 4;

    public static final long GYRO_CORROBORATION_WINDOW_MS = 1500L;
    public static final long COOLDOWN_DURATION_MS = 30_000L;

    private final boolean gyroscopeAvailable;
    private final float[] gravity = new float[3];
    private final Deque<Long> shakePeakTimestamps = new ArrayDeque<>();

    private boolean gravityInitialized = false;
    private State state = State.DISARMED;
    private long lastFreeFallTimestampMs = -1L;
    private long lastShakePeakTimestampMs = -1L;
    private long lastGyroTimestampMs = -1L;
    private float recentPeakGyroSpeed = 0f;
    private long cooldownEndsAtMs = 0L;

    private float lastLinearAccel = 0f;
    private float lastAngularSpeed = 0f;

    public DistressDetector(boolean gyroscopeAvailable) {
        this.gyroscopeAvailable = gyroscopeAvailable;
    }

    public synchronized void setArmed(boolean armed, long nowMs) {
        if (armed) {
            if (state == State.DISARMED) {
                clearTransientBuffers();
                state = State.MONITORING;
            }
        } else {
            clearTransientBuffers();
            cooldownEndsAtMs = 0L;
            state = State.DISARMED;
        }
    }

    public synchronized State getState(long nowMs) {
        updateCooldownIfElapsed(nowMs);
        return state;
    }

    public synchronized long getRemainingCooldownMs(long nowMs) {
        updateCooldownIfElapsed(nowMs);
        if (state != State.COOLDOWN) {
            return 0L;
        }
        return Math.max(0L, cooldownEndsAtMs - nowMs);
    }

    public synchronized float getLastLinearAccel() {
        return lastLinearAccel;
    }

    public synchronized float getLastAngularSpeed() {
        return lastAngularSpeed;
    }

    /**
     * Marks the detector as having entered the user confirmation countdown state
     * so duplicate detections are suppressed until resolved.
     */
    public synchronized void markAlertPending() {
        clearTransientBuffers();
        state = State.ALERT_PENDING;
    }

    /**
     * Called when the user confirms they are safe or cancels the alert.
     * Enters a 30-second cooldown before re-arming.
     */
    public synchronized void acknowledgeSafe(long nowMs) {
        clearTransientBuffers();
        if (state != State.DISARMED) {
            state = State.COOLDOWN;
            cooldownEndsAtMs = nowMs + COOLDOWN_DURATION_MS;
        }
    }

    /**
     * Called when SOS is triggered (either manually from alert or on countdown expiry).
     * Enters cooldown so the same movement does not immediately trigger again.
     */
    public synchronized void notifySosTriggered(long nowMs) {
        clearTransientBuffers();
        if (state != State.DISARMED) {
            state = State.COOLDOWN;
            cooldownEndsAtMs = nowMs + COOLDOWN_DURATION_MS;
        }
    }

    /**
     * Processes a gyroscope sample (rad/s).
     */
    public synchronized void onGyroscopeSample(long timestampMs, float gx, float gy, float gz) {
        updateCooldownIfElapsed(timestampMs);
        float speed = (float) Math.sqrt(gx * gx + gy * gy + gz * gz);
        lastAngularSpeed = speed;
        if (state != State.MONITORING) {
            return;
        }
        if (lastGyroTimestampMs < 0L || (timestampMs - lastGyroTimestampMs) > GYRO_CORROBORATION_WINDOW_MS) {
            recentPeakGyroSpeed = speed;
        } else if (speed > recentPeakGyroSpeed) {
            recentPeakGyroSpeed = speed;
        }
        lastGyroTimestampMs = timestampMs;
    }

    /**
     * Processes an accelerometer sample (m/s^2) and returns a detected {@link DistressPattern}
     * if an abnormal movement threshold is met, or {@code null} otherwise.
     */
    public synchronized DistressPattern onAccelerometerSample(long timestampMs, float ax, float ay, float az) {
        updateCooldownIfElapsed(timestampMs);

        if (!gravityInitialized) {
            gravity[0] = ax;
            gravity[1] = ay;
            gravity[2] = az;
            gravityInitialized = true;
            lastLinearAccel = 0f;
            return null;
        }

        gravity[0] = GRAVITY_ALPHA * gravity[0] + (1f - GRAVITY_ALPHA) * ax;
        gravity[1] = GRAVITY_ALPHA * gravity[1] + (1f - GRAVITY_ALPHA) * ay;
        gravity[2] = GRAVITY_ALPHA * gravity[2] + (1f - GRAVITY_ALPHA) * az;

        float lx = ax - gravity[0];
        float ly = ay - gravity[1];
        float lz = az - gravity[2];

        float totalAccel = (float) Math.sqrt(ax * ax + ay * ay + az * az);
        float linearAccel = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        lastLinearAccel = linearAccel;

        if (state != State.MONITORING) {
            return null;
        }

        boolean hasRecentGyro = gyroscopeAvailable
                && lastGyroTimestampMs >= 0L
                && (timestampMs - lastGyroTimestampMs) <= GYRO_CORROBORATION_WINDOW_MS;

        // 1. Sudden fall pattern: free-fall dip followed by high-impact spike
        if (totalAccel < FREE_FALL_THRESHOLD_MS2) {
            lastFreeFallTimestampMs = timestampMs;
        }
        if (lastFreeFallTimestampMs >= 0L
                && (timestampMs - lastFreeFallTimestampMs) <= FALL_IMPACT_WINDOW_MS
                && linearAccel >= FALL_IMPACT_LINEAR_THRESHOLD_MS2) {
            boolean gyroConfirmed = !hasRecentGyro
                    ? linearAccel >= FALL_STRONG_IMPACT_FALLBACK_MS2
                    : (recentPeakGyroSpeed >= FALL_GYRO_CONFIRM_RAD_S
                    || linearAccel >= FALL_STRONG_IMPACT_FALLBACK_MS2);
            if (gyroConfirmed) {
                markAlertPending();
                return DistressPattern.SUDDEN_FALL;
            }
        }

        // 2. Violent shaking / struggle pattern: repeated distinct peaks within sliding window
        while (!shakePeakTimestamps.isEmpty()
                && (timestampMs - shakePeakTimestamps.peekFirst()) > SHAKE_WINDOW_MS) {
            shakePeakTimestamps.pollFirst();
        }

        if (linearAccel >= SHAKE_PEAK_LINEAR_THRESHOLD_MS2
                && (lastShakePeakTimestampMs < 0L
                || (timestampMs - lastShakePeakTimestampMs) >= MIN_PEAK_GAP_MS)) {
            shakePeakTimestamps.addLast(timestampMs);
            lastShakePeakTimestampMs = timestampMs;

            if (shakePeakTimestamps.size() >= REQUIRED_SHAKE_PEAKS) {
                boolean gyroConfirmed = !hasRecentGyro || recentPeakGyroSpeed >= SHAKE_GYRO_CONFIRM_RAD_S;
                if (gyroConfirmed) {
                    markAlertPending();
                    return DistressPattern.VIOLENT_SHAKING;
                }
            }
        }

        return null;
    }

    private void updateCooldownIfElapsed(long nowMs) {
        if (state == State.COOLDOWN && nowMs >= cooldownEndsAtMs) {
            clearTransientBuffers();
            cooldownEndsAtMs = 0L;
            state = State.MONITORING;
        }
    }

    private void clearTransientBuffers() {
        lastFreeFallTimestampMs = -1L;
        lastShakePeakTimestampMs = -1L;
        lastGyroTimestampMs = -1L;
        recentPeakGyroSpeed = 0f;
        shakePeakTimestamps.clear();
        gravityInitialized = false;
    }
}

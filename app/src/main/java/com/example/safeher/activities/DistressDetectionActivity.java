package com.example.safeher.activities;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.ContextCompat;

import com.example.safeher.R;
import com.example.safeher.models.EmergencyContact;
import com.example.safeher.utils.DistressDetector;
import com.example.safeher.utils.DistressDetector.DistressPattern;
import com.example.safeher.utils.DistressDetector.State;
import com.example.safeher.utils.DistressSosHelper;
import com.example.safeher.utils.SosLocationHelper;
import com.example.safeher.utils.SosSessionManager;
import com.example.safeher.utils.SosSessionManager.SosSessionState;
import com.example.safeher.utils.SosSmsHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Foreground Sensor-Based Distress Detection screen (Member 3 - Step 7).
 * Monitors accelerometer and gyroscope while active in the foreground,
 * shows a 15-second confirmation countdown on suspected distress,
 * and reuses Member 2's existing SOS workflow if the countdown expires.
 */
public class DistressDetectionActivity extends AppCompatActivity implements SensorEventListener {

    private static final long CONFIRMATION_COUNTDOWN_MS = 15_000L;
    private static final long COUNTDOWN_TICK_MS = 500L;
    private static final long UI_STATUS_REFRESH_MS = 500L;

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private Sensor gyroscope;
    private boolean hasAccelerometer;
    private boolean hasGyroscope;
    private boolean sensorsRegistered = false;

    private DistressDetector distressDetector;
    private boolean monitoringEnabled = false;
    private String activeTriggerReason = "";

    private SwitchCompat switchMonitoring;
    private TextView tvMonitoringStatus;
    private TextView tvLiveSensorTelemetry;
    private TextView tvAccelStatus;
    private TextView tvGyroStatus;

    private MaterialCardView cardAlertCountdown;
    private TextView tvAlertTitle;
    private TextView tvAlertReason;
    private TextView tvCountdownSeconds;
    private TextView tvCountdownCaption;

    private CountDownTimer confirmationTimer;
    private AlertDialog sosProgressDialog;
    private List<EmergencyContact> pendingSosContacts;
    private String pendingTriggerReason = "";

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable statusRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            refreshMonitoringStatusUi();
            if (monitoringEnabled) {
                uiHandler.postDelayed(this, UI_STATUS_REFRESH_MS);
            }
        }
    };

    private final ActivityResultLauncher<String[]> sosPermissionsLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                List<EmergencyContact> contacts = pendingSosContacts;
                String reason = pendingTriggerReason;
                pendingSosContacts = null;
                pendingTriggerReason = "";
                if (isFinishing() || isDestroyed() || contacts == null || contacts.isEmpty()) {
                    return;
                }
                executeAutoSos(contacts, reason);
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_distress_detection);

        MaterialToolbar toolbar = findViewById(R.id.toolbarDistress);
        toolbar.setNavigationOnClickListener(v -> finish());

        switchMonitoring = findViewById(R.id.switchDistressMonitoring);
        tvMonitoringStatus = findViewById(R.id.tvMonitoringStatus);
        tvLiveSensorTelemetry = findViewById(R.id.tvLiveSensorTelemetry);
        tvAccelStatus = findViewById(R.id.tvAccelStatus);
        tvGyroStatus = findViewById(R.id.tvGyroStatus);

        cardAlertCountdown = findViewById(R.id.cardAlertCountdown);
        tvAlertTitle = findViewById(R.id.tvAlertTitle);
        tvAlertReason = findViewById(R.id.tvAlertReason);
        tvCountdownSeconds = findViewById(R.id.tvCountdownSeconds);
        tvCountdownCaption = findViewById(R.id.tvCountdownCaption);

        MaterialButton btnIAmSafe = findViewById(R.id.btnIAmSafe);
        MaterialButton btnCancelAlert = findViewById(R.id.btnCancelAlert);
        MaterialButton btnTriggerSosNow = findViewById(R.id.btnTriggerSosNow);
        MaterialButton btnSimulateDistress = findViewById(R.id.btnSimulateDistress);

        initSensors();
        distressDetector = new DistressDetector(hasGyroscope);

        switchMonitoring.setEnabled(hasAccelerometer);
        switchMonitoring.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                enableMonitoring();
            } else {
                disableMonitoring();
            }
        });

        btnIAmSafe.setOnClickListener(v -> dismissAlertAsSafe("Marked safe. Monitoring will re-arm after cooldown."));
        btnCancelAlert.setOnClickListener(v -> dismissAlertAsSafe("Distress alert cancelled."));
        btnTriggerSosNow.setOnClickListener(v -> {
            cancelConfirmationTimer();
            cardAlertCountdown.setVisibility(View.GONE);
            initiateAutoSos(activeTriggerReason);
        });
        btnSimulateDistress.setOnClickListener(v -> triggerDistressAlert("Simulated distress test"));

        refreshMonitoringStatusUi();
    }

    private void initSensors() {
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        }
        hasAccelerometer = accelerometer != null;
        hasGyroscope = gyroscope != null;

        tvAccelStatus.setText(hasAccelerometer
                ? "Accelerometer: Available (" + accelerometer.getName() + ")"
                : "Accelerometer: Unavailable on this device (Distress detection cannot run)");
        tvGyroStatus.setText(hasGyroscope
                ? "Gyroscope: Available (" + gyroscope.getName() + ")"
                : "Gyroscope: Unavailable (Using accelerometer-only fallback thresholds)");
    }

    private void enableMonitoring() {
        if (!hasAccelerometer) {
            monitoringEnabled = false;
            switchMonitoring.setChecked(false);
            Toast.makeText(this, "Accelerometer is required for distress detection.", Toast.LENGTH_LONG).show();
            refreshMonitoringStatusUi();
            return;
        }
        monitoringEnabled = true;
        distressDetector.setArmed(true, System.currentTimeMillis());
        registerSensorListeners();
        uiHandler.removeCallbacks(statusRefreshRunnable);
        uiHandler.post(statusRefreshRunnable);
        refreshMonitoringStatusUi();
    }

    private void disableMonitoring() {
        monitoringEnabled = false;
        unregisterSensorListeners();
        cancelConfirmationTimer();
        cardAlertCountdown.setVisibility(View.GONE);
        distressDetector.setArmed(false, System.currentTimeMillis());
        uiHandler.removeCallbacks(statusRefreshRunnable);
        refreshMonitoringStatusUi();
    }

    private void registerSensorListeners() {
        if (sensorManager == null || sensorsRegistered || !monitoringEnabled) {
            return;
        }
        if (accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
        }
        if (gyroscope != null) {
            sensorManager.registerListener(this, gyroscope, SensorManager.SENSOR_DELAY_UI);
        }
        sensorsRegistered = true;
    }

    private void unregisterSensorListeners() {
        if (sensorManager != null && sensorsRegistered) {
            sensorManager.unregisterListener(this);
            sensorsRegistered = false;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (monitoringEnabled) {
            registerSensorListeners();
            uiHandler.removeCallbacks(statusRefreshRunnable);
            uiHandler.post(statusRefreshRunnable);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterSensorListeners();
        uiHandler.removeCallbacks(statusRefreshRunnable);
    }

    @Override
    protected void onDestroy() {
        unregisterSensorListeners();
        cancelConfirmationTimer();
        uiHandler.removeCallbacks(statusRefreshRunnable);
        dismissProgressDialogSafely();
        super.onDestroy();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!monitoringEnabled || event == null || event.values == null || event.values.length < 3) {
            return;
        }
        long nowMs = System.currentTimeMillis();
        int type = event.sensor.getType();
        if (type == Sensor.TYPE_GYROSCOPE) {
            distressDetector.onGyroscopeSample(nowMs, event.values[0], event.values[1], event.values[2]);
        } else if (type == Sensor.TYPE_ACCELEROMETER) {
            DistressPattern detected = distressDetector.onAccelerometerSample(
                    nowMs, event.values[0], event.values[1], event.values[2]);
            if (detected != null) {
                triggerDistressAlert(detected.getDescription());
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No action required.
    }

    private void triggerDistressAlert(String reason) {
        if (confirmationTimer != null) {
            return;
        }
        if (SosSessionManager.getInstance().isDispatchLocked()) {
            Toast.makeText(this, "An SOS alert is already in progress.", Toast.LENGTH_SHORT).show();
            return;
        }

        activeTriggerReason = reason != null ? reason : "Abnormal movement detected";
        distressDetector.markAlertPending();

        tvAlertTitle.setText("Possible Distress Detected");
        tvAlertReason.setText(activeTriggerReason + ". Confirm you are safe or SOS will start automatically.");
        cardAlertCountdown.setVisibility(View.VISIBLE);
        refreshMonitoringStatusUi();

        confirmationTimer = new CountDownTimer(CONFIRMATION_COUNTDOWN_MS, COUNTDOWN_TICK_MS) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (isFinishing() || isDestroyed()) {
                    cancel();
                    return;
                }
                long secondsLeft = Math.max(1L, (millisUntilFinished + 999L) / 1000L);
                tvCountdownSeconds.setText(String.valueOf(secondsLeft));
                tvCountdownCaption.setText("Triggering SOS in " + secondsLeft
                        + (secondsLeft == 1 ? " second..." : " seconds..."));
            }

            @Override
            public void onFinish() {
                confirmationTimer = null;
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                cardAlertCountdown.setVisibility(View.GONE);
                initiateAutoSos(activeTriggerReason);
            }
        };
        confirmationTimer.start();
    }

    private void dismissAlertAsSafe(String message) {
        cancelConfirmationTimer();
        cardAlertCountdown.setVisibility(View.GONE);
        distressDetector.acknowledgeSafe(System.currentTimeMillis());
        refreshMonitoringStatusUi();
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void cancelConfirmationTimer() {
        if (confirmationTimer != null) {
            confirmationTimer.cancel();
            confirmationTimer = null;
        }
    }

    private void initiateAutoSos(String triggerReason) {
        distressDetector.notifySosTriggered(System.currentTimeMillis());
        refreshMonitoringStatusUi();

        if (SosSessionManager.getInstance().isDispatchLocked()) {
            Toast.makeText(this, "SOS dispatch already in progress. Duplicate alert prevented.", Toast.LENGTH_SHORT).show();
            return;
        }

        DistressSosHelper.loadContactsForAutoSos(this, new DistressSosHelper.DispatchListener() {
            @Override
            public void onContactsLoaded(List<EmergencyContact> contacts) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                requestPermissionsOrDispatch(contacts, triggerReason);
            }

            @Override
            public void onNoEmergencyContacts() {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                new MaterialAlertDialogBuilder(DistressDetectionActivity.this)
                        .setTitle("No Emergency Contacts")
                        .setMessage("Distress countdown expired, but you have no saved emergency contacts. Add at least one trusted contact to enable SOS alerts.")
                        .setPositiveButton("Add Contacts", (d, w) ->
                                startActivity(new Intent(DistressDetectionActivity.this, EmergencyContactsActivity.class)))
                        .setNegativeButton("Close", null)
                        .show();
            }

            @Override
            public void onContactsLoadFailed(String errorMessage) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                Toast.makeText(DistressDetectionActivity.this,
                        "Unable to load emergency contacts: " + errorMessage, Toast.LENGTH_LONG).show();
            }

            @Override
            public void onAlreadyInProgress() {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(DistressDetectionActivity.this,
                            "SOS dispatch already in progress.", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onProgressUpdate(String message) {
                // Not used during contact loading.
            }

            @Override
            public void onFinished(SosSessionState session) {
                // Not used during contact loading.
            }
        });
    }

    private void requestPermissionsOrDispatch(List<EmergencyContact> contacts, String triggerReason) {
        List<String> missingPermissions = new ArrayList<>();
        if (!SosLocationHelper.hasLocationPermission(this)) {
            missingPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
            missingPermissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (!SosSmsHelper.hasSmsPermission(this)) {
            missingPermissions.add(Manifest.permission.SEND_SMS);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            missingPermissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }

        if (!missingPermissions.isEmpty()) {
            pendingSosContacts = new ArrayList<>(contacts);
            pendingTriggerReason = triggerReason;
            sosPermissionsLauncher.launch(missingPermissions.toArray(new String[0]));
            return;
        }
        executeAutoSos(contacts, triggerReason);
    }

    private void executeAutoSos(List<EmergencyContact> contacts, String triggerReason) {
        if (SosSessionManager.getInstance().isDispatchLocked()) {
            Toast.makeText(this, "SOS dispatch already in progress.", Toast.LENGTH_SHORT).show();
            return;
        }

        dismissProgressDialogSafely();
        sosProgressDialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Sending Distress SOS")
                .setMessage("Preparing emergency alert...")
                .setCancelable(false)
                .create();
        sosProgressDialog.setCanceledOnTouchOutside(false);
        sosProgressDialog.show();

        DistressSosHelper.dispatchSos(this, contacts, true, triggerReason, new DistressSosHelper.DispatchListener() {
            @Override
            public void onContactsLoaded(List<EmergencyContact> c) {
            }

            @Override
            public void onNoEmergencyContacts() {
                dismissProgressDialogSafely();
            }

            @Override
            public void onContactsLoadFailed(String errorMessage) {
                dismissProgressDialogSafely();
            }

            @Override
            public void onAlreadyInProgress() {
                dismissProgressDialogSafely();
                Toast.makeText(DistressDetectionActivity.this,
                        "SOS dispatch already in progress.", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onProgressUpdate(String message) {
                if (sosProgressDialog != null && sosProgressDialog.isShowing()) {
                    sosProgressDialog.setMessage(message);
                }
            }

            @Override
            public void onFinished(SosSessionState session) {
                dismissProgressDialogSafely();
                if (!isFinishing() && !isDestroyed()) {
                    startActivity(new Intent(DistressDetectionActivity.this, SosResultActivity.class));
                }
            }
        });
    }

    private void dismissProgressDialogSafely() {
        if (sosProgressDialog != null && sosProgressDialog.isShowing()) {
            sosProgressDialog.dismiss();
        }
        sosProgressDialog = null;
    }

    private void refreshMonitoringStatusUi() {
        if (!hasAccelerometer) {
            tvMonitoringStatus.setText("Status: Unavailable (No accelerometer)");
            tvLiveSensorTelemetry.setText("This device lacks an accelerometer sensor required for distress detection.");
            return;
        }

        long nowMs = System.currentTimeMillis();
        State state = distressDetector.getState(nowMs);
        if (!monitoringEnabled || state == State.DISARMED) {
            tvMonitoringStatus.setText("Status: Disabled");
            tvLiveSensorTelemetry.setText("Enable monitoring to detect sudden falls or violent shaking while this screen is open.");
        } else if (state == State.ALERT_PENDING) {
            tvMonitoringStatus.setText("Status: Confirmation Countdown Active");
            tvLiveSensorTelemetry.setText("Monitoring paused while waiting for your safety confirmation.");
        } else if (state == State.COOLDOWN) {
            long sec = Math.max(1L, (distressDetector.getRemainingCooldownMs(nowMs) + 999L) / 1000L);
            tvMonitoringStatus.setText("Status: Cooldown (" + sec + "s before re-arming)");
            tvLiveSensorTelemetry.setText("Duplicate-alert cooldown active. Monitoring will resume automatically.");
        } else {
            tvMonitoringStatus.setText("Status: Active (Foreground Monitoring)");
            tvLiveSensorTelemetry.setText(String.format(Locale.US,
                    "Live Motion: %.1f m/s² linear | %.1f rad/s rotation",
                    distressDetector.getLastLinearAccel(),
                    distressDetector.getLastAngularSpeed()));
        }
    }
}

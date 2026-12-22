package com.example.safeher.activities;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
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
import com.example.safeher.utils.DistressSosHelper;
import com.example.safeher.utils.SosLocationHelper;
import com.example.safeher.utils.SosSessionManager;
import com.example.safeher.utils.SosSessionManager.SosSessionState;
import com.example.safeher.utils.SosSmsHelper;
import com.example.safeher.utils.VoicePhraseMatcher;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Foreground Voice-Activated SOS screen.
 * Uses Android's {@link SpeechRecognizer} while active in the foreground to listen for
 * a configurable emergency phrase and reuses Member 2's existing SOS workflow.
 */
public class VoiceSosActivity extends AppCompatActivity implements RecognitionListener {

    private static final String PREFS_NAME = "safeher_voice_sos_prefs";
    private static final String KEY_PHRASE = "emergency_phrase";
    private static final long RESTART_DELAY_MS = 500L;

    private SwitchCompat switchVoiceListening;
    private TextView tvVoiceState;
    private TextView tvVoiceTranscript;
    private TextView tvSpeechServiceStatus;
    private TextView tvMicPermissionStatus;
    private TextInputEditText etEmergencyPhrase;

    private SpeechRecognizer speechRecognizer;
    private boolean recognitionAvailable = false;
    private boolean listeningEnabled = false;
    private boolean isRecognizerListening = false;
    private String configuredPhrase = VoicePhraseMatcher.DEFAULT_EMERGENCY_PHRASE;

    private AlertDialog sosProgressDialog;
    private List<EmergencyContact> pendingSosContacts;
    private String pendingTriggerReason = "";

    private final Handler restartHandler = new Handler(Looper.getMainLooper());
    private final Runnable restartRunnable = this::startListeningSession;

    private final ActivityResultLauncher<String> micPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                updatePermissionStatusUi();
                if (granted) {
                    beginVoiceMonitoring();
                } else {
                    listeningEnabled = false;
                    switchVoiceListening.setChecked(false);
                    tvVoiceState.setText("Status: Microphone permission denied");
                    Toast.makeText(this,
                            "Microphone permission is required for Voice-Activated SOS.",
                            Toast.LENGTH_LONG).show();
                }
            });

    private final ActivityResultLauncher<String[]> sosPermissionsLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                List<EmergencyContact> contacts = pendingSosContacts;
                String reason = pendingTriggerReason;
                pendingSosContacts = null;
                pendingTriggerReason = "";
                if (isFinishing() || isDestroyed() || contacts == null || contacts.isEmpty()) {
                    return;
                }
                executeVoiceSos(contacts, reason);
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_voice_sos);

        MaterialToolbar toolbar = findViewById(R.id.toolbarVoiceSos);
        toolbar.setNavigationOnClickListener(v -> finish());

        switchVoiceListening = findViewById(R.id.switchVoiceListening);
        tvVoiceState = findViewById(R.id.tvVoiceState);
        tvVoiceTranscript = findViewById(R.id.tvVoiceTranscript);
        tvSpeechServiceStatus = findViewById(R.id.tvSpeechServiceStatus);
        tvMicPermissionStatus = findViewById(R.id.tvMicPermissionStatus);
        etEmergencyPhrase = findViewById(R.id.etEmergencyPhrase);

        ChipGroup chipGroupPhrases = findViewById(R.id.chipGroupVoicePhrases);
        MaterialButton btnSavePhrase = findViewById(R.id.btnSavePhrase);
        MaterialButton btnSimulateVoiceSos = findViewById(R.id.btnSimulateVoiceSos);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        configuredPhrase = VoicePhraseMatcher.normalizePhrase(
                prefs.getString(KEY_PHRASE, VoicePhraseMatcher.DEFAULT_EMERGENCY_PHRASE));
        etEmergencyPhrase.setText(configuredPhrase);

        recognitionAvailable = SpeechRecognizer.isRecognitionAvailable(this);
        tvSpeechServiceStatus.setText(recognitionAvailable
                ? "Speech Recognition: Available on this device"
                : "Speech Recognition: Unavailable on this device");
        switchVoiceListening.setEnabled(recognitionAvailable);

        updatePermissionStatusUi();

        chipGroupPhrases.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.chipPhraseHelpMe) {
                applyPhrase("help me");
            } else if (id == R.id.chipPhraseSaveMe) {
                applyPhrase("save me");
            } else if (id == R.id.chipPhraseEmergency) {
                applyPhrase("emergency sos");
            }
        });

        btnSavePhrase.setOnClickListener(v -> {
            String raw = etEmergencyPhrase.getText() != null
                    ? etEmergencyPhrase.getText().toString()
                    : "";
            applyPhrase(raw);
            Toast.makeText(this, "Emergency phrase set to \"" + configuredPhrase + "\"",
                    Toast.LENGTH_SHORT).show();
        });

        switchVoiceListening.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                enableVoiceMonitoring();
            } else {
                stopVoiceMonitoring("Status: Disabled");
            }
        });

        btnSimulateVoiceSos.setOnClickListener(v ->
                onEmergencyPhraseDetected("Simulated voice trigger (\"" + configuredPhrase + "\")"));
    }

    private void applyPhrase(String rawPhrase) {
        configuredPhrase = VoicePhraseMatcher.normalizePhrase(rawPhrase);
        etEmergencyPhrase.setText(configuredPhrase);
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(KEY_PHRASE, configuredPhrase)
                .apply();
        if (listeningEnabled) {
            tvVoiceState.setText("Status: Listening for \"" + configuredPhrase + "\"...");
        }
    }

    private void enableVoiceMonitoring() {
        if (!recognitionAvailable) {
            listeningEnabled = false;
            switchVoiceListening.setChecked(false);
            tvVoiceState.setText("Status: Speech recognition unavailable");
            return;
        }
        if (!hasMicPermission()) {
            tvVoiceState.setText("Status: Requesting microphone permission...");
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
            return;
        }
        beginVoiceMonitoring();
    }

    private void beginVoiceMonitoring() {
        listeningEnabled = true;
        initSpeechRecognizer();
        startListeningSession();
    }

    private void stopVoiceMonitoring(String statusMessage) {
        listeningEnabled = false;
        isRecognizerListening = false;
        restartHandler.removeCallbacks(restartRunnable);
        destroySpeechRecognizer();
        tvVoiceState.setText(statusMessage);
    }

    private void initSpeechRecognizer() {
        if (speechRecognizer == null && recognitionAvailable) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
            speechRecognizer.setRecognitionListener(this);
        }
    }

    private void destroySpeechRecognizer() {
        if (speechRecognizer != null) {
            try {
                speechRecognizer.stopListening();
                speechRecognizer.cancel();
                speechRecognizer.destroy();
            } catch (Exception ignored) {
                // Ignore recognizer teardown errors.
            }
            speechRecognizer = null;
        }
    }

    private void startListeningSession() {
        if (!listeningEnabled || !recognitionAvailable || !hasMicPermission()
                || isFinishing() || isDestroyed()) {
            return;
        }
        if (SosSessionManager.getInstance().isDispatchLocked()) {
            stopVoiceMonitoring("Status: Paused (SOS dispatch in progress)");
            switchVoiceListening.setChecked(false);
            return;
        }
        initSpeechRecognizer();
        if (speechRecognizer == null || isRecognizerListening) {
            return;
        }

        Intent recognizerIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toString());

        try {
            isRecognizerListening = true;
            tvVoiceState.setText("Status: Starting microphone for \"" + configuredPhrase + "\"...");
            speechRecognizer.startListening(recognizerIntent);
        } catch (Exception e) {
            isRecognizerListening = false;
            stopVoiceMonitoring("Status: Unable to start speech recognizer");
            switchVoiceListening.setChecked(false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePermissionStatusUi();
        if (listeningEnabled && hasMicPermission() && !isRecognizerListening) {
            startListeningSession();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        isRecognizerListening = false;
        restartHandler.removeCallbacks(restartRunnable);
        destroySpeechRecognizer();
    }

    @Override
    protected void onDestroy() {
        isRecognizerListening = false;
        restartHandler.removeCallbacks(restartRunnable);
        destroySpeechRecognizer();
        dismissProgressDialogSafely();
        super.onDestroy();
    }

    @Override
    public void onReadyForSpeech(Bundle params) {
        if (listeningEnabled) {
            tvVoiceState.setText("Status: Listening for \"" + configuredPhrase + "\"...");
        }
    }

    @Override
    public void onBeginningOfSpeech() {
        if (listeningEnabled) {
            tvVoiceState.setText("Status: Speech detected...");
        }
    }

    @Override
    public void onRmsChanged(float rmsdB) {
        // Not needed for UI.
    }

    @Override
    public void onBufferReceived(byte[] buffer) {
        // Not needed.
    }

    @Override
    public void onEndOfSpeech() {
        isRecognizerListening = false;
        if (listeningEnabled) {
            tvVoiceState.setText("Status: Processing speech...");
        }
    }

    @Override
    public void onError(int error) {
        isRecognizerListening = false;
        if (!listeningEnabled) {
            return;
        }
        String errorMessage = mapSpeechError(error);
        if (error == SpeechRecognizer.ERROR_NO_MATCH
                || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
            tvVoiceState.setText("Status: " + errorMessage + " (restarting...)");
            restartHandler.removeCallbacks(restartRunnable);
            restartHandler.postDelayed(restartRunnable, RESTART_DELAY_MS);
        } else {
            stopVoiceMonitoring("Status: Error — " + errorMessage);
            switchVoiceListening.setChecked(false);
        }
    }

    @Override
    public void onResults(Bundle results) {
        isRecognizerListening = false;
        handleRecognitionBundle(results, true);
    }

    @Override
    public void onPartialResults(Bundle partialResults) {
        handleRecognitionBundle(partialResults, false);
    }

    @Override
    public void onEvent(int eventType, Bundle params) {
        // Not needed.
    }

    private void handleRecognitionBundle(Bundle bundle, boolean isFinalResult) {
        if (bundle == null) {
            scheduleRestartIfNeeded(isFinalResult);
            return;
        }
        ArrayList<String> matches = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches != null && !matches.isEmpty()) {
            tvVoiceTranscript.setText("Last heard: \"" + matches.get(0) + "\"");
        }
        if (VoicePhraseMatcher.matchesEmergencyPhrase(matches, configuredPhrase)) {
            onEmergencyPhraseDetected("Voice phrase \"" + configuredPhrase + "\" detected");
            return;
        }
        scheduleRestartIfNeeded(isFinalResult);
    }

    private void scheduleRestartIfNeeded(boolean isFinalResult) {
        if (isFinalResult && listeningEnabled && !isFinishing() && !isDestroyed()) {
            restartHandler.removeCallbacks(restartRunnable);
            restartHandler.postDelayed(restartRunnable, RESTART_DELAY_MS);
        }
    }

    private void onEmergencyPhraseDetected(String triggerReason) {
        stopVoiceMonitoring("Status: Emergency phrase detected!");
        if (switchVoiceListening.isChecked()) {
            switchVoiceListening.setChecked(false);
        }

        if (SosSessionManager.getInstance().isDispatchLocked()) {
            Toast.makeText(this,
                    "SOS dispatch already in progress. Duplicate alert prevented.",
                    Toast.LENGTH_SHORT).show();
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
                new MaterialAlertDialogBuilder(VoiceSosActivity.this)
                        .setTitle("No Emergency Contacts")
                        .setMessage("Emergency phrase was detected, but no emergency contacts are saved. Add at least one trusted contact to enable SOS.")
                        .setPositiveButton("Add Contacts", (d, w) ->
                                startActivity(new Intent(VoiceSosActivity.this, EmergencyContactsActivity.class)))
                        .setNegativeButton("Close", null)
                        .show();
            }

            @Override
            public void onContactsLoadFailed(String errorMessage) {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(VoiceSosActivity.this,
                            "Unable to load emergency contacts: " + errorMessage,
                            Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onAlreadyInProgress() {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(VoiceSosActivity.this,
                            "SOS dispatch already in progress.",
                            Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onProgressUpdate(String message) {
            }

            @Override
            public void onFinished(SosSessionState session) {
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
        executeVoiceSos(contacts, triggerReason);
    }

    private void executeVoiceSos(List<EmergencyContact> contacts, String triggerReason) {
        if (SosSessionManager.getInstance().isDispatchLocked()) {
            Toast.makeText(this, "SOS dispatch already in progress.", Toast.LENGTH_SHORT).show();
            return;
        }

        dismissProgressDialogSafely();
        sosProgressDialog = new MaterialAlertDialogBuilder(this)
                .setTitle("Sending Voice-Activated SOS")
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
                Toast.makeText(VoiceSosActivity.this,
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
                    startActivity(new Intent(VoiceSosActivity.this, SosResultActivity.class));
                }
            }
        });
    }

    private boolean hasMicPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void updatePermissionStatusUi() {
        tvMicPermissionStatus.setText(hasMicPermission()
                ? "Microphone Permission: Granted"
                : "Microphone Permission: Required (requested when listening starts)");
    }

    private void dismissProgressDialogSafely() {
        if (sosProgressDialog != null && sosProgressDialog.isShowing()) {
            sosProgressDialog.dismiss();
        }
        sosProgressDialog = null;
    }

    private static String mapSpeechError(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO:
                return "Audio recording error";
            case SpeechRecognizer.ERROR_CLIENT:
                return "Speech client error";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "Microphone permission required";
            case SpeechRecognizer.ERROR_NETWORK:
                return "Network error";
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "Network timeout";
            case SpeechRecognizer.ERROR_NO_MATCH:
                return "No speech matched";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "Recognizer busy";
            case SpeechRecognizer.ERROR_SERVER:
                return "Speech server error";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "No speech input";
            default:
                return "Speech recognition error (" + error + ")";
        }
    }
}

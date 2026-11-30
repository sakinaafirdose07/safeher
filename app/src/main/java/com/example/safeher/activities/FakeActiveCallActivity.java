package com.example.safeher.activities;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.safeher.R;
import com.example.safeher.utils.FakeCallConfig;
import com.google.android.material.button.MaterialButton;

/**
 * Simulated Active Call screen (Member 3 - Step 10).
 * Displays caller info, live ongoing call timer (mm:ss), local Mute/Speaker toggles,
 * and an End Call button. No real telephony call is active.
 */
public class FakeActiveCallActivity extends AppCompatActivity {

    private static final String STATE_ELAPSED_SECONDS = "state_elapsed_seconds";

    private TextView tvCallTimer;
    private MaterialButton btnToggleMute;
    private MaterialButton btnToggleSpeaker;

    private long elapsedSeconds = 0L;
    private boolean isMuted = false;
    private boolean isSpeakerOn = false;

    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private final Runnable timerRunnable = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            elapsedSeconds++;
            tvCallTimer.setText(FakeCallConfig.formatCallDuration(elapsedSeconds));
            timerHandler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_fake_active_call);

        if (savedInstanceState != null) {
            elapsedSeconds = savedInstanceState.getLong(STATE_ELAPSED_SECONDS, 0L);
        }

        String callerName = FakeCallConfig.normalizeCallerName(
                getIntent().getStringExtra(FakeCallConfig.EXTRA_CALLER_NAME));
        String callerInfo = FakeCallConfig.normalizeCallerInfo(
                getIntent().getStringExtra(FakeCallConfig.EXTRA_CALLER_INFO));

        TextView tvInitial = findViewById(R.id.tvActiveCallerInitial);
        TextView tvCallerName = findViewById(R.id.tvActiveCallerName);
        TextView tvCallerInfo = findViewById(R.id.tvActiveCallerInfo);
        tvCallTimer = findViewById(R.id.tvActiveCallTimer);
        btnToggleMute = findViewById(R.id.btnToggleMute);
        btnToggleSpeaker = findViewById(R.id.btnToggleSpeaker);
        MaterialButton btnEndCall = findViewById(R.id.btnEndFakeCall);

        tvInitial.setText(FakeCallConfig.extractInitial(callerName));
        tvCallerName.setText(callerName);
        tvCallerInfo.setText(callerInfo);
        tvCallTimer.setText(FakeCallConfig.formatCallDuration(elapsedSeconds));

        btnToggleMute.setOnClickListener(v -> {
            isMuted = !isMuted;
            updateToggleStyle(btnToggleMute, isMuted, "Muted", "Mute");
        });

        btnToggleSpeaker.setOnClickListener(v -> {
            isSpeakerOn = !isSpeakerOn;
            updateToggleStyle(btnToggleSpeaker, isSpeakerOn, "Speaker On", "Speaker");
        });

        btnEndCall.setOnClickListener(v -> endCallAndFinish());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                endCallAndFinish();
            }
        });
    }

    private void updateToggleStyle(MaterialButton button, boolean active,
                                   String activeText, String inactiveText) {
        button.setText(active ? activeText : inactiveText);
        button.setBackgroundTintList(ColorStateList.valueOf(active ? 0x33FFFFFF : 0x00000000));
    }

    private void endCallAndFinish() {
        timerHandler.removeCallbacks(timerRunnable);
        finish();
    }

    @Override
    protected void onStart() {
        super.onStart();
        timerHandler.removeCallbacks(timerRunnable);
        timerHandler.postDelayed(timerRunnable, 1000L);
    }

    @Override
    protected void onStop() {
        timerHandler.removeCallbacks(timerRunnable);
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong(STATE_ELAPSED_SECONDS, elapsedSeconds);
    }

    @Override
    protected void onDestroy() {
        timerHandler.removeCallbacks(timerRunnable);
        super.onDestroy();
    }
}

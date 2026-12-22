package com.example.safeher.activities;

import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.View;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.safeher.R;
import com.example.safeher.utils.FakeCallConfig;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;

/**
 * Fake Call Assistance setup screen (Member 3 - Step 10).
 * Provides sensible neutral defaults ("Mom" / "Incoming call"), caller presets,
 * and immediate or delayed local incoming call simulation.
 */
public class FakeCallSetupActivity extends AppCompatActivity {

    private TextInputEditText etCallerName;
    private TextInputEditText etCallerInfo;
    private RadioGroup rgCallDelay;
    private TextView tvScheduledStatus;
    private MaterialButton btnStartConfiguredCall;

    private CountDownTimer delayTimer;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_fake_call_setup);

        MaterialToolbar toolbar = findViewById(R.id.toolbarFakeCallSetup);
        toolbar.setNavigationOnClickListener(v -> finish());

        etCallerName = findViewById(R.id.etCallerName);
        etCallerInfo = findViewById(R.id.etCallerInfo);
        rgCallDelay = findViewById(R.id.rgCallDelay);
        tvScheduledStatus = findViewById(R.id.tvScheduledStatus);
        btnStartConfiguredCall = findViewById(R.id.btnStartConfiguredCall);

        MaterialButton btnQuickFakeCall = findViewById(R.id.btnQuickFakeCall);
        ChipGroup chipGroupPresets = findViewById(R.id.chipGroupPresets);

        chipGroupPresets.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.chipMom) {
                etCallerName.setText("Mom");
                etCallerInfo.setText("Incoming call");
            } else if (id == R.id.chipDad) {
                etCallerName.setText("Dad");
                etCallerInfo.setText("Incoming call");
            } else if (id == R.id.chipSister) {
                etCallerName.setText("Sister");
                etCallerInfo.setText("Mobile");
            } else if (id == R.id.chipOffice) {
                etCallerName.setText("Office");
                etCallerInfo.setText("Work call");
            }
        });

        btnQuickFakeCall.setOnClickListener(v -> {
            cancelScheduledCall();
            launchIncomingCall();
        });

        btnStartConfiguredCall.setOnClickListener(v -> {
            if (delayTimer != null) {
                cancelScheduledCall();
                return;
            }
            long delayMs = getSelectedDelayMs();
            if (delayMs <= 0L) {
                launchIncomingCall();
            } else {
                startDelayedCall(delayMs);
            }
        });
    }

    private long getSelectedDelayMs() {
        int checkedId = rgCallDelay.getCheckedRadioButtonId();
        if (checkedId == R.id.rbDelay5s) {
            return 5_000L;
        } else if (checkedId == R.id.rbDelay10s) {
            return 10_000L;
        } else if (checkedId == R.id.rbDelay30s) {
            return 30_000L;
        }
        return 0L;
    }

    private void startDelayedCall(long delayMs) {
        cancelScheduledCall();
        tvScheduledStatus.setVisibility(View.VISIBLE);
        btnStartConfiguredCall.setText("Cancel Scheduled Call");

        delayTimer = new CountDownTimer(delayMs, 500L) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (isFinishing() || isDestroyed()) {
                    cancel();
                    return;
                }
                long seconds = Math.max(1L, (millisUntilFinished + 999L) / 1000L);
                tvScheduledStatus.setText("Incoming call simulation in " + seconds + "s...");
            }

            @Override
            public void onFinish() {
                delayTimer = null;
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                tvScheduledStatus.setVisibility(View.GONE);
                btnStartConfiguredCall.setText("Trigger Incoming Call Simulation");
                launchIncomingCall();
            }
        };
        delayTimer.start();
    }

    private void cancelScheduledCall() {
        if (delayTimer != null) {
            delayTimer.cancel();
            delayTimer = null;
        }
        if (tvScheduledStatus != null) {
            tvScheduledStatus.setVisibility(View.GONE);
        }
        if (btnStartConfiguredCall != null) {
            btnStartConfiguredCall.setText("Trigger Incoming Call Simulation");
        }
    }

    private void launchIncomingCall() {
        String callerName = FakeCallConfig.normalizeCallerName(
                etCallerName.getText() != null ? etCallerName.getText().toString() : null);
        String callerInfo = FakeCallConfig.normalizeCallerInfo(
                etCallerInfo.getText() != null ? etCallerInfo.getText().toString() : null);

        Intent intent = new Intent(this, FakeIncomingCallActivity.class);
        intent.putExtra(FakeCallConfig.EXTRA_CALLER_NAME, callerName);
        intent.putExtra(FakeCallConfig.EXTRA_CALLER_INFO, callerInfo);
        startActivity(intent);
    }

    @Override
    protected void onDestroy() {
        cancelScheduledCall();
        super.onDestroy();
    }
}

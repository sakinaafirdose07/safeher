package com.example.safeher.activities;

import android.content.Intent;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.safeher.R;
import com.example.safeher.utils.FakeCallConfig;
import com.google.android.material.button.MaterialButton;

/**
 * Simulated Incoming Call screen (Member 3 - Step 10).
 * Completely local UI simulation with optional local ringtone playback;
 * does not use telephony APIs or place real calls.
 */
public class FakeIncomingCallActivity extends AppCompatActivity {

    private String callerName;
    private String callerInfo;
    private Ringtone ringtone;
    private boolean callHandled = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_fake_incoming_call);

        callerName = FakeCallConfig.normalizeCallerName(
                getIntent().getStringExtra(FakeCallConfig.EXTRA_CALLER_NAME));
        callerInfo = FakeCallConfig.normalizeCallerInfo(
                getIntent().getStringExtra(FakeCallConfig.EXTRA_CALLER_INFO));

        TextView tvInitial = findViewById(R.id.tvIncomingCallerInitial);
        TextView tvCallerName = findViewById(R.id.tvIncomingCallerName);
        TextView tvCallerInfo = findViewById(R.id.tvIncomingCallerInfo);
        MaterialButton btnDecline = findViewById(R.id.btnDeclineFakeCall);
        MaterialButton btnAccept = findViewById(R.id.btnAcceptFakeCall);

        tvInitial.setText(FakeCallConfig.extractInitial(callerName));
        tvCallerName.setText(callerName);
        tvCallerInfo.setText(callerInfo);

        btnDecline.setOnClickListener(v -> declineAndFinish());
        btnAccept.setOnClickListener(v -> acceptAndOpenActiveCall());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                declineAndFinish();
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        startRingtoneSafely();
    }

    @Override
    protected void onStop() {
        stopRingtoneSafely();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        stopRingtoneSafely();
        super.onDestroy();
    }

    private void acceptAndOpenActiveCall() {
        if (callHandled) {
            return;
        }
        callHandled = true;
        stopRingtoneSafely();
        Intent intent = new Intent(this, FakeActiveCallActivity.class);
        intent.putExtra(FakeCallConfig.EXTRA_CALLER_NAME, callerName);
        intent.putExtra(FakeCallConfig.EXTRA_CALLER_INFO, callerInfo);
        startActivity(intent);
        finish();
    }

    private void declineAndFinish() {
        if (callHandled) {
            return;
        }
        callHandled = true;
        stopRingtoneSafely();
        finish();
    }

    private void startRingtoneSafely() {
        try {
            if (ringtone == null) {
                Uri ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
                if (ringtoneUri != null) {
                    ringtone = RingtoneManager.getRingtone(getApplicationContext(), ringtoneUri);
                }
            }
            if (ringtone != null && !ringtone.isPlaying()) {
                ringtone.play();
            }
        } catch (Exception ignored) {
            // Silent fallback if device has no ringtone or audio focus is restricted.
        }
    }

    private void stopRingtoneSafely() {
        try {
            if (ringtone != null && ringtone.isPlaying()) {
                ringtone.stop();
            }
        } catch (Exception ignored) {
            // Ignore audio cleanup errors.
        }
    }
}

package com.example.safeher.activities;

import android.content.Context;
import android.content.res.ColorStateList;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;
import android.widget.Toast;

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
    private static final String STATE_PLAYBACK_ATTEMPTED = "state_playback_attempted";

    private TextView tvCallTimer;
    private MaterialButton btnToggleMute;
    private MaterialButton btnToggleSpeaker;

    private long elapsedSeconds = 0L;
    private boolean isMuted = false;
    private boolean isSpeakerOn = false;
    private boolean playbackAttempted = false;
    private MediaPlayer mediaPlayer;
    private AudioManager audioManager;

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
            playbackAttempted = savedInstanceState.getBoolean(STATE_PLAYBACK_ATTEMPTED, false);
        }
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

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
            applyMuteState();
        });

        btnToggleSpeaker.setOnClickListener(v -> {
            isSpeakerOn = !isSpeakerOn;
            updateToggleStyle(btnToggleSpeaker, isSpeakerOn, "Speaker On", "Speaker");
            applySpeakerState();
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
        releaseMediaPlayer();
        finish();
    }

    @Override
    protected void onStart() {
        super.onStart();
        timerHandler.removeCallbacks(timerRunnable);
        timerHandler.postDelayed(timerRunnable, 1000L);
        if (!playbackAttempted) {
            playbackAttempted = true;
            startPrerecordedVoicePlayback();
        }
    }

    @Override
    protected void onStop() {
        timerHandler.removeCallbacks(timerRunnable);
        releaseMediaPlayer();
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong(STATE_ELAPSED_SECONDS, elapsedSeconds);
        outState.putBoolean(STATE_PLAYBACK_ATTEMPTED, playbackAttempted);
    }

    @Override
    protected void onDestroy() {
        timerHandler.removeCallbacks(timerRunnable);
        releaseMediaPlayer();
        super.onDestroy();
    }

    private void startPrerecordedVoicePlayback() {
        if (mediaPlayer != null) {
            return;
        }
        String uriString = FakeCallConfig.getSavedVoiceAudioUri(this);
        if (uriString.isEmpty()) {
            Toast.makeText(this,
                    "No voice recording selected. Choose an audio file in Fake Call Setup.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        try {
            MediaPlayer player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            player.setDataSource(getApplicationContext(), Uri.parse(uriString));
            player.setOnPreparedListener(mp -> {
                if (isFinishing() || isDestroyed() || mediaPlayer != mp) {
                    releasePlayerInstance(mp);
                    return;
                }
                applyMuteState();
                applySpeakerState();
                try {
                    mp.start();
                } catch (IllegalStateException e) {
                    releaseMediaPlayer();
                }
            });
            player.setOnCompletionListener(mp -> releaseMediaPlayer());
            player.setOnErrorListener((mp, what, extra) -> {
                releaseMediaPlayer();
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(FakeActiveCallActivity.this,
                            "Unable to play saved voice recording. Please select it again.",
                            Toast.LENGTH_LONG).show();
                }
                return true;
            });
            mediaPlayer = player;
            player.prepareAsync();
        } catch (Exception e) {
            releaseMediaPlayer();
            Toast.makeText(this,
                    "Saved voice recording could not be opened. Please select it again.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void applyMuteState() {
        if (mediaPlayer != null) {
            try {
                float vol = isMuted ? 0f : 1f;
                mediaPlayer.setVolume(vol, vol);
            } catch (IllegalStateException ignored) {
            }
        }
    }

    @SuppressWarnings("deprecation")
    private void applySpeakerState() {
        if (audioManager != null) {
            try {
                audioManager.setSpeakerphoneOn(isSpeakerOn);
            } catch (Exception ignored) {
            }
        }
    }

    @SuppressWarnings("deprecation")
    private void releaseMediaPlayer() {
        MediaPlayer player = mediaPlayer;
        mediaPlayer = null;
        releasePlayerInstance(player);
        if (audioManager != null && isSpeakerOn) {
            try {
                audioManager.setSpeakerphoneOn(false);
            } catch (Exception ignored) {
            }
        }
    }

    private static void releasePlayerInstance(@Nullable MediaPlayer player) {
        if (player == null) {
            return;
        }
        try {
            if (player.isPlaying()) {
                player.stop();
            }
        } catch (IllegalStateException ignored) {
        }
        try {
            player.reset();
        } catch (Exception ignored) {
        }
        try {
            player.release();
        } catch (Exception ignored) {
        }
    }
}

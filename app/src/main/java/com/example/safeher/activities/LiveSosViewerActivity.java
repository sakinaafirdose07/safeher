package com.example.safeher.activities;

import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.safeher.R;
import com.example.safeher.models.LiveSosSession;
import com.example.safeher.repositories.AuthRepository;
import com.example.safeher.repositories.LiveSosRepository;
import com.example.safeher.utils.EmergencyNavigationHelper;
import com.example.safeher.utils.UiFactory;
import com.example.safeher.utils.UiUtils;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.Locale;

/**
 * Contact-facing live SOS location tracker. Requires the viewing user to be authenticated
 * via Firebase Auth and supply both the SOS Session ID and 6-character Share Code.
 */
public class LiveSosViewerActivity extends AppCompatActivity {

    public static final String EXTRA_SESSION_ID = "extra_session_id";
    public static final String EXTRA_SHARE_CODE = "extra_share_code";

    private TextInputLayout tilSessionId;
    private TextInputLayout tilShareCode;
    private MaterialCardView resultCard;
    private TextView tvStatusBadge;
    private TextView tvDetails;
    private MaterialButton btnOpenMaps;
    private MaterialButton btnDirections;

    private LiveSosRepository liveSosRepository;
    private ListenerRegistration listenerRegistration;
    private LiveSosSession latestSession;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!AuthRepository.getInstance(this).isUserLoggedIn()) {
            Toast.makeText(this, "Please sign in to SafeHer to view a live SOS session.", Toast.LENGTH_LONG).show();
            Intent loginIntent = new Intent(this, LoginActivity.class);
            loginIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(loginIntent);
            finish();
            return;
        }

        liveSosRepository = LiveSosRepository.getInstance(this);

        LinearLayout rootWrapper = new LinearLayout(this);
        rootWrapper.setOrientation(LinearLayout.VERTICAL);
        rootWrapper.setBackgroundColor(UiFactory.COLOR_BACKGROUND);

        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle("Track Live SOS Location");
        toolbar.setTitleTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        toolbar.setBackgroundColor(UiFactory.COLOR_SURFACE);
        toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
        toolbar.setNavigationOnClickListener(v -> finish());
        rootWrapper.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout contentCol = UiFactory.createVerticalContainer(this, 18);

        contentCol.addView(UiFactory.createSubtitle(this,
                "Enter the SOS Session ID and 6-character Share Code from an emergency SMS to follow live updates."));

        MaterialCardView inputCard = UiFactory.createCard(this, 16);
        LinearLayout inputInner = UiFactory.createVerticalContainer(this, 16);

        tilSessionId = UiFactory.createTextInput(this, "SOS Session ID (e.g. SOS-A1B2C3D4)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS, false);
        inputInner.addView(tilSessionId, UiFactory.matchWrapParams(this, 0));

        tilShareCode = UiFactory.createTextInput(this, "Share Code (6 characters)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS, false);
        inputInner.addView(tilShareCode, UiFactory.matchWrapParams(this, 12));

        MaterialButton btnStartListening = UiFactory.createPrimaryButton(this, "Start Live Tracking");
        btnStartListening.setOnClickListener(v -> startTrackingFromInputs());
        inputInner.addView(btnStartListening, UiFactory.matchWrapParams(this, 14));

        inputCard.addView(inputInner);
        contentCol.addView(inputCard, UiFactory.matchWrapParams(this, 14));

        resultCard = UiFactory.createCard(this, 16);
        resultCard.setVisibility(View.GONE);
        LinearLayout resultInner = UiFactory.createVerticalContainer(this, 16);

        tvStatusBadge = new TextView(this);
        tvStatusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tvStatusBadge.setTypeface(null, Typeface.BOLD);
        resultInner.addView(tvStatusBadge);

        tvDetails = UiFactory.createSubtitle(this, "");
        tvDetails.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        tvDetails.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        resultInner.addView(tvDetails, UiFactory.matchWrapParams(this, 8));

        LinearLayout mapButtons = new LinearLayout(this);
        mapButtons.setOrientation(LinearLayout.HORIZONTAL);
        btnOpenMaps = UiFactory.createOutlinedButton(this, "Open Map", UiFactory.COLOR_PRIMARY);
        btnOpenMaps.setOnClickListener(v -> {
            if (latestSession != null) {
                String url = String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f",
                        latestSession.getLatitude(), latestSession.getLongitude());
                EmergencyNavigationHelper.openGoogleMapsUrl(this, url);
            }
        });
        LinearLayout.LayoutParams leftP = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        leftP.setMarginEnd(UiFactory.dp(this, 8));
        mapButtons.addView(btnOpenMaps, leftP);

        btnDirections = UiFactory.createOutlinedButton(this, "Directions", UiFactory.COLOR_SECONDARY);
        btnDirections.setOnClickListener(v -> {
            if (latestSession != null) {
                EmergencyNavigationHelper.openGoogleMapsDirections(
                        this, latestSession.getLatitude(), latestSession.getLongitude());
            }
        });
        mapButtons.addView(btnDirections, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        resultInner.addView(mapButtons, UiFactory.matchWrapParams(this, 12));

        resultCard.addView(resultInner);
        contentCol.addView(resultCard, UiFactory.matchWrapParams(this, 14));

        ScrollView scroll = UiFactory.createScrollRoot(this, contentCol);
        rootWrapper.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(rootWrapper);
        UiUtils.setupEdgeToEdge(this, rootWrapper);

        prefillFromIntent(getIntent());
    }

    private void prefillFromIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        String sessionId = intent.getStringExtra(EXTRA_SESSION_ID);
        String code = intent.getStringExtra(EXTRA_SHARE_CODE);
        Uri data = intent.getData();
        if (data != null) {
            if (sessionId == null) {
                sessionId = data.getQueryParameter("sessionId");
            }
            if (code == null) {
                code = data.getQueryParameter("code");
            }
        }
        if (sessionId != null) {
            UiFactory.setInputText(tilSessionId, sessionId.trim().toUpperCase(Locale.US));
        }
        if (code != null) {
            UiFactory.setInputText(tilShareCode, code.trim().toUpperCase(Locale.US));
        }
        if (sessionId != null && !sessionId.trim().isEmpty()
                && code != null && !code.trim().isEmpty()) {
            startTracking(sessionId.trim().toUpperCase(Locale.US), code.trim().toUpperCase(Locale.US));
        }
    }

    private void startTrackingFromInputs() {
        String sessionId = UiFactory.readInput(tilSessionId).trim().toUpperCase(Locale.US);
        String code = UiFactory.readInput(tilShareCode).trim().toUpperCase(Locale.US);
        if (sessionId.isEmpty()) {
            tilSessionId.setError("Enter the SOS Session ID");
            return;
        }
        tilSessionId.setError(null);
        if (code.length() < 6) {
            tilShareCode.setError("Enter the 6-character Share Code");
            return;
        }
        tilShareCode.setError(null);
        startTracking(sessionId, code);
    }

    private void startTracking(String sessionId, String enteredCode) {
        stopListening();
        resultCard.setVisibility(View.VISIBLE);
        tvStatusBadge.setTextColor(UiFactory.COLOR_PRIMARY);
        tvStatusBadge.setText("Connecting to live SOS session...");
        tvDetails.setText("Session: " + sessionId);
        btnOpenMaps.setEnabled(false);
        btnDirections.setEnabled(false);

        listenerRegistration = liveSosRepository.listenToSession(sessionId, new LiveSosRepository.SessionUpdateListener() {
            @Override
            public void onSessionData(LiveSosSession session) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (session.getShareCode() == null
                        || !session.getShareCode().trim().equalsIgnoreCase(enteredCode)) {
                    tvStatusBadge.setTextColor(UiFactory.COLOR_SOS_RED);
                    tvStatusBadge.setText("Invalid Share Code");
                    tvDetails.setText("The Share Code does not match this SOS session.");
                    btnOpenMaps.setEnabled(false);
                    btnDirections.setEnabled(false);
                    latestSession = null;
                    return;
                }

                latestSession = session;
                boolean active = session.isActive();
                tvStatusBadge.setTextColor(active ? UiFactory.COLOR_SOS_RED : UiFactory.COLOR_TEXT_SECONDARY);
                tvStatusBadge.setText(active ? "LIVE SOS SHARING ACTIVE" : "SOS SHARING ENDED");

                boolean hasCoords = session.getLatitude() != 0d || session.getLongitude() != 0d;
                String sender = session.getOwnerName() != null && !session.getOwnerName().trim().isEmpty()
                        ? session.getOwnerName().trim() : "SafeHer User";

                StringBuilder sb = new StringBuilder();
                sb.append("Sender: ").append(sender).append("\n");
                sb.append("Session ID: ").append(session.getSessionId()).append("\n");
                if (hasCoords) {
                    sb.append(String.format(Locale.US, "Coordinates: %.6f, %.6f\n",
                            session.getLatitude(), session.getLongitude()));
                    if (session.getAccuracyMeters() > 0f) {
                        sb.append("Accuracy: ~").append(Math.round(session.getAccuracyMeters())).append("m\n");
                    }
                } else {
                    sb.append("Coordinates: Waiting for sender GPS fix...\n");
                }
                sb.append("Last Updated: ")
                        .append(EmergencyNavigationHelper.formatTimestamp(session.getUpdatedAt()));
                if (!active && session.getEndedAt() > 0L) {
                    sb.append("\nEnded At: ")
                            .append(EmergencyNavigationHelper.formatTimestamp(session.getEndedAt()));
                }

                tvDetails.setText(sb.toString());
                btnOpenMaps.setEnabled(hasCoords);
                btnDirections.setEnabled(hasCoords);
            }

            @Override
            public void onError(String errorMessage) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                latestSession = null;
                tvStatusBadge.setTextColor(UiFactory.COLOR_SOS_RED);
                tvStatusBadge.setText("Live Tracking Unavailable");
                tvDetails.setText(errorMessage
                        + "\n\nNote: Access is automatically revoked once the sender stops live location sharing.");
                btnOpenMaps.setEnabled(false);
                btnDirections.setEnabled(false);
            }
        });
    }

    private void stopListening() {
        if (listenerRegistration != null) {
            listenerRegistration.remove();
            listenerRegistration = null;
        }
    }

    @Override
    protected void onDestroy() {
        stopListening();
        super.onDestroy();
    }
}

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
import com.example.safeher.models.SafeJourney;
import com.example.safeher.models.SharedJourneyView;
import com.example.safeher.repositories.AuthRepository;
import com.example.safeher.repositories.SafeJourneyRepository;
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
 * Authorized viewer screen for following a contact's shared Safe Journey via
 * safe_journeys/{journeyId}/shares/{shareToken}.
 */
public class SharedJourneyViewerActivity extends AppCompatActivity {

    public static final String EXTRA_JOURNEY_ID = "extra_journey_id";
    public static final String EXTRA_SHARE_TOKEN = "extra_share_token";

    private TextInputLayout tilJourneyId;
    private TextInputLayout tilShareToken;
    private MaterialCardView resultCard;
    private TextView tvStatusBadge;
    private TextView tvDetails;
    private MaterialButton btnOpenMaps;
    private MaterialButton btnDirections;

    private SafeJourneyRepository repository;
    private ListenerRegistration listenerRegistration;
    private SharedJourneyView latestView;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!AuthRepository.getInstance(this).isUserLoggedIn()) {
            Toast.makeText(this, "Please sign in to SafeHer to view a shared Safe Journey.", Toast.LENGTH_LONG).show();
            Intent loginIntent = new Intent(this, LoginActivity.class);
            loginIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(loginIntent);
            finish();
            return;
        }

        repository = SafeJourneyRepository.getInstance(this);

        LinearLayout rootWrapper = new LinearLayout(this);
        rootWrapper.setOrientation(LinearLayout.VERTICAL);
        rootWrapper.setBackgroundColor(UiFactory.COLOR_BACKGROUND);

        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle("Track Shared Safe Journey");
        toolbar.setTitleTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        toolbar.setBackgroundColor(UiFactory.COLOR_SURFACE);
        toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
        toolbar.setNavigationOnClickListener(v -> finish());
        rootWrapper.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout contentCol = UiFactory.createVerticalContainer(this, 18);

        contentCol.addView(UiFactory.createSubtitle(this,
                "Enter the Journey ID and Share Token from a SafeHer Safe Journey message to follow live updates."));

        MaterialCardView inputCard = UiFactory.createCard(this, 16);
        LinearLayout inputInner = UiFactory.createVerticalContainer(this, 16);

        tilJourneyId = UiFactory.createTextInput(this, "Journey ID (e.g. JRN-A1B2C3D4E5F6)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS, false);
        inputInner.addView(tilJourneyId, UiFactory.matchWrapParams(this, 0));

        tilShareToken = UiFactory.createTextInput(this, "Share Token (16 characters)",
                InputType.TYPE_CLASS_TEXT, false);
        inputInner.addView(tilShareToken, UiFactory.matchWrapParams(this, 12));

        MaterialButton btnStartTracking = UiFactory.createPrimaryButton(this, "Track Shared Journey");
        btnStartTracking.setOnClickListener(v -> startTrackingFromInputs());
        inputInner.addView(btnStartTracking, UiFactory.matchWrapParams(this, 14));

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
            if (latestView != null) {
                String url = String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f",
                        latestView.getLatitude(), latestView.getLongitude());
                EmergencyNavigationHelper.openGoogleMapsUrl(this, url);
            }
        });
        LinearLayout.LayoutParams leftP = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        leftP.setMarginEnd(UiFactory.dp(this, 8));
        mapButtons.addView(btnOpenMaps, leftP);

        btnDirections = UiFactory.createOutlinedButton(this, "Directions", UiFactory.COLOR_SECONDARY);
        btnDirections.setOnClickListener(v -> {
            if (latestView != null) {
                EmergencyNavigationHelper.openGoogleMapsDirections(
                        this, latestView.getLatitude(), latestView.getLongitude());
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
        String journeyId = intent.getStringExtra(EXTRA_JOURNEY_ID);
        String token = intent.getStringExtra(EXTRA_SHARE_TOKEN);
        Uri data = intent.getData();
        if (data != null) {
            if (journeyId == null) {
                journeyId = data.getQueryParameter("journeyId");
            }
            if (token == null) {
                token = data.getQueryParameter("token");
            }
        }
        if (journeyId != null) {
            UiFactory.setInputText(tilJourneyId, journeyId.trim().toUpperCase(Locale.US));
        }
        if (token != null) {
            UiFactory.setInputText(tilShareToken, token.trim());
        }
        if (journeyId != null && !journeyId.trim().isEmpty()
                && token != null && token.trim().length() >= 12) {
            startTracking(journeyId.trim().toUpperCase(Locale.US), token.trim());
        }
    }

    private void startTrackingFromInputs() {
        String journeyId = UiFactory.readInput(tilJourneyId).trim().toUpperCase(Locale.US);
        String token = UiFactory.readInput(tilShareToken).trim();
        if (journeyId.isEmpty()) {
            tilJourneyId.setError("Enter the Journey ID");
            return;
        }
        tilJourneyId.setError(null);
        if (token.length() < 12) {
            tilShareToken.setError("Enter the valid Share Token");
            return;
        }
        tilShareToken.setError(null);
        startTracking(journeyId, token);
    }

    private void startTracking(String journeyId, String shareToken) {
        stopListening();
        resultCard.setVisibility(View.VISIBLE);
        tvStatusBadge.setTextColor(UiFactory.COLOR_PRIMARY);
        tvStatusBadge.setText("Connecting to shared Safe Journey...");
        tvDetails.setText("Journey: " + journeyId);
        btnOpenMaps.setEnabled(false);
        btnDirections.setEnabled(false);

        listenerRegistration = repository.listenToSharedJourney(
                journeyId, shareToken, new SafeJourneyRepository.SharedJourneyListener() {
                    @Override
                    public void onJourneyData(SharedJourneyView view) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        latestView = view;
                        String status = view.getStatus() != null ? view.getStatus() : SafeJourney.STATUS_ACTIVE;
                        boolean active = SafeJourney.STATUS_ACTIVE.equals(status) && view.isSharingEnabled();
                        boolean overdue = SafeJourney.STATUS_OVERDUE.equals(status);

                        if (overdue) {
                            tvStatusBadge.setTextColor(UiFactory.COLOR_SOS_RED);
                            tvStatusBadge.setText("CHECK-IN OVERDUE");
                        } else if (SafeJourney.STATUS_ARRIVED.equals(status)) {
                            tvStatusBadge.setTextColor(0xFF2E7D32);
                            tvStatusBadge.setText("ARRIVED SAFELY");
                        } else if (active) {
                            tvStatusBadge.setTextColor(UiFactory.COLOR_SECONDARY);
                            tvStatusBadge.setText("LIVE JOURNEY SHARING ACTIVE");
                        } else {
                            tvStatusBadge.setTextColor(UiFactory.COLOR_TEXT_SECONDARY);
                            tvStatusBadge.setText("JOURNEY " + status);
                        }

                        boolean hasCoords = view.getLatitude() != 0d || view.getLongitude() != 0d;
                        String traveler = view.getOwnerName() != null && !view.getOwnerName().trim().isEmpty()
                                ? view.getOwnerName().trim() : "SafeHer Traveler";

                        StringBuilder sb = new StringBuilder();
                        sb.append("Traveler: ").append(traveler).append("\n");
                        sb.append("Destination: ").append(view.getDestination()).append("\n");
                        sb.append("Journey ID: ").append(view.getJourneyId()).append("\n");
                        sb.append("Status: ").append(status).append("\n");
                        if (hasCoords) {
                            sb.append(String.format(Locale.US, "Coordinates: %.6f, %.6f\n",
                                    view.getLatitude(), view.getLongitude()));
                            if (view.getAccuracyMeters() > 0f) {
                                sb.append("Accuracy: ~").append(Math.round(view.getAccuracyMeters())).append("m\n");
                            }
                        } else {
                            sb.append("Coordinates: Waiting for GPS fix...\n");
                        }
                        if (view.getNextCheckInAt() > 0L) {
                            sb.append("Next Check-In: ")
                                    .append(EmergencyNavigationHelper.formatTimestamp(view.getNextCheckInAt()))
                                    .append("\n");
                        }
                        sb.append("Last Updated: ")
                                .append(EmergencyNavigationHelper.formatTimestamp(view.getUpdatedAt()));
                        if (view.getEndedAt() > 0L) {
                            sb.append("\nEnded At: ")
                                    .append(EmergencyNavigationHelper.formatTimestamp(view.getEndedAt()));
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
                        latestView = null;
                        tvStatusBadge.setTextColor(UiFactory.COLOR_SOS_RED);
                        tvStatusBadge.setText("Shared Journey Unavailable");
                        tvDetails.setText(errorMessage
                                + "\n\nNote: Access is automatically revoked when sharing is turned off, "
                                + "the journey ends, or the share link expires.");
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

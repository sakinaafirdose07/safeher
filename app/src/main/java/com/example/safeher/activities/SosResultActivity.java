package com.example.safeher.activities;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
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
import com.example.safeher.models.EmergencyContact;
import com.example.safeher.models.PoliceStation;
import com.example.safeher.models.SosAlert;
import com.example.safeher.repositories.RepositoryCallback;
import com.example.safeher.repositories.SosAlertRepository;
import com.example.safeher.services.LiveLocationSharingService;
import com.example.safeher.utils.EmergencyNavigationHelper;
import com.example.safeher.utils.PoliceStationHelper;
import com.example.safeher.utils.SessionManager;
import com.example.safeher.utils.SosLocationHelper;
import com.example.safeher.utils.SosSessionManager;
import com.example.safeher.utils.SosSessionManager.RecipientSmsState;
import com.example.safeher.utils.SosSessionManager.SessionListener;
import com.example.safeher.utils.SosSessionManager.SmsRecipientStatus;
import com.example.safeher.utils.SosSessionManager.SosSessionState;
import com.example.safeher.utils.SosSmsHelper;
import com.example.safeher.utils.UiFactory;
import com.example.safeher.utils.UiUtils;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dedicated SOS status and result screen displaying session ID, per-contact SMS statuses,
 * selective retry for confirmed failures only, location & Maps link, Firestore logging status,
 * live location-sharing controls, and nearest police station / 112 access.
 */
public class SosResultActivity extends AppCompatActivity implements SessionListener {

    private TextView tvOverallTitle;
    private TextView tvSessionMeta;
    private TextView tvSmsSummary;
    private LinearLayout recipientsContainer;
    private TextView tvUnknownNotice;
    private TextView tvManualAttentionNotice;
    private MaterialButton btnRetryFailedSms;
    private MaterialButton btnManualSms;
    private MaterialButton btnAppSettings;

    private TextView tvLocationDetails;
    private MaterialButton btnOpenMap;

    private TextView tvFirestoreDetails;
    private MaterialButton btnRetryFirestore;

    private TextView tvLiveSharingDetails;
    private MaterialButton btnToggleLiveSharing;
    private MaterialButton btnShareLiveDetails;
    private MaterialButton btnOpenLiveViewer;

    private TextView tvPoliceDetails;
    private MaterialButton btnPoliceDirections;
    private MaterialButton btnPoliceCall;
    private MaterialButton btnAllPolice;

    private SosAlertRepository sosAlertRepository;
    private boolean policeQueryStarted = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sosAlertRepository = SosAlertRepository.getInstance(this);

        LinearLayout rootWrapper = new LinearLayout(this);
        rootWrapper.setOrientation(LinearLayout.VERTICAL);
        rootWrapper.setBackgroundColor(UiFactory.COLOR_BACKGROUND);

        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle("SOS Status & Summary");
        toolbar.setTitleTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        toolbar.setBackgroundColor(UiFactory.COLOR_SURFACE);
        toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
        toolbar.setNavigationOnClickListener(v -> finish());
        rootWrapper.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout contentCol = UiFactory.createVerticalContainer(this, 16);

        // 1. Overall Status Header Card
        MaterialCardView headerCard = UiFactory.createCard(this, 16);
        LinearLayout headerInner = UiFactory.createVerticalContainer(this, 16);
        tvOverallTitle = new TextView(this);
        tvOverallTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        tvOverallTitle.setTypeface(null, Typeface.BOLD);
        headerInner.addView(tvOverallTitle);

        tvSessionMeta = UiFactory.createSubtitle(this, "");
        tvSessionMeta.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        tvSessionMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        headerInner.addView(tvSessionMeta, UiFactory.matchWrapParams(this, 6));
        headerCard.addView(headerInner);
        contentCol.addView(headerCard, UiFactory.matchWrapParams(this, 0));

        // 2. Per-Contact SMS Status Card
        MaterialCardView smsCard = UiFactory.createCard(this, 16);
        LinearLayout smsInner = UiFactory.createVerticalContainer(this, 16);
        smsInner.addView(UiFactory.createSectionHeading(this, "Per-Contact SMS Status"));

        tvSmsSummary = UiFactory.createSubtitle(this, "");
        tvSmsSummary.setTextColor(UiFactory.COLOR_PRIMARY);
        tvSmsSummary.setTypeface(null, Typeface.BOLD);
        tvSmsSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        smsInner.addView(tvSmsSummary, UiFactory.matchWrapParams(this, 4));

        recipientsContainer = new LinearLayout(this);
        recipientsContainer.setOrientation(LinearLayout.VERTICAL);
        smsInner.addView(recipientsContainer, UiFactory.matchWrapParams(this, 8));

        tvUnknownNotice = UiFactory.createSubtitle(this, "");
        tvUnknownNotice.setTextColor(UiFactory.COLOR_WARN_TEXT);
        tvUnknownNotice.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvUnknownNotice.setVisibility(View.GONE);
        smsInner.addView(tvUnknownNotice, UiFactory.matchWrapParams(this, 6));

        tvManualAttentionNotice = UiFactory.createSubtitle(this, "");
        tvManualAttentionNotice.setTextColor(UiFactory.COLOR_SOS_RED);
        tvManualAttentionNotice.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvManualAttentionNotice.setVisibility(View.GONE);
        smsInner.addView(tvManualAttentionNotice, UiFactory.matchWrapParams(this, 6));

        btnRetryFailedSms = UiFactory.createPrimaryButton(this, "Retry Failed SMS");
        btnRetryFailedSms.setOnClickListener(v -> retryFailedContacts());
        btnRetryFailedSms.setVisibility(View.GONE);
        smsInner.addView(btnRetryFailedSms, UiFactory.matchWrapParams(this, 10));

        btnManualSms = UiFactory.createOutlinedButton(this, "Open SMS App (Failed Contacts Only)", UiFactory.COLOR_PRIMARY);
        btnManualSms.setOnClickListener(v -> openManualSmsForAttentionNeeded());
        btnManualSms.setVisibility(View.GONE);
        smsInner.addView(btnManualSms, UiFactory.matchWrapParams(this, 8));

        btnAppSettings = UiFactory.createOutlinedButton(this, "Open App Permissions Settings", UiFactory.COLOR_TEXT_SECONDARY);
        btnAppSettings.setOnClickListener(v -> openAppSettings());
        btnAppSettings.setVisibility(View.GONE);
        smsInner.addView(btnAppSettings, UiFactory.matchWrapParams(this, 8));

        smsCard.addView(smsInner);
        contentCol.addView(smsCard, UiFactory.matchWrapParams(this, 12));

        // 3. Location & Google Maps Link Card
        MaterialCardView locationCard = UiFactory.createCard(this, 16);
        LinearLayout locInner = UiFactory.createVerticalContainer(this, 16);
        locInner.addView(UiFactory.createSectionHeading(this, "Location & Google Maps Link"));
        tvLocationDetails = UiFactory.createSubtitle(this, "");
        tvLocationDetails.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        tvLocationDetails.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        locInner.addView(tvLocationDetails, UiFactory.matchWrapParams(this, 6));

        btnOpenMap = UiFactory.createOutlinedButton(this, "Open in Google Maps", UiFactory.COLOR_PRIMARY);
        btnOpenMap.setOnClickListener(v -> {
            SosSessionState session = SosSessionManager.getInstance().getCurrentSession();
            if (session != null && session.isLocationAvailable()) {
                EmergencyNavigationHelper.openGoogleMapsUrl(this, session.getGoogleMapsLink());
            }
        });
        locInner.addView(btnOpenMap, UiFactory.matchWrapParams(this, 10));
        locationCard.addView(locInner);
        contentCol.addView(locationCard, UiFactory.matchWrapParams(this, 12));

        // 4. Firebase Cloud Log Status Card
        MaterialCardView firestoreCard = UiFactory.createCard(this, 16);
        LinearLayout fsInner = UiFactory.createVerticalContainer(this, 16);
        fsInner.addView(UiFactory.createSectionHeading(this, "Firebase Cloud Log Status"));
        tvFirestoreDetails = UiFactory.createSubtitle(this, "");
        tvFirestoreDetails.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        tvFirestoreDetails.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        fsInner.addView(tvFirestoreDetails, UiFactory.matchWrapParams(this, 6));

        btnRetryFirestore = UiFactory.createOutlinedButton(this, "Retry Cloud Log", UiFactory.COLOR_SECONDARY);
        btnRetryFirestore.setOnClickListener(v -> retryCloudLog());
        btnRetryFirestore.setVisibility(View.GONE);
        fsInner.addView(btnRetryFirestore, UiFactory.matchWrapParams(this, 10));
        firestoreCard.addView(fsInner);
        contentCol.addView(firestoreCard, UiFactory.matchWrapParams(this, 12));

        // 5. Live Location Sharing Card
        MaterialCardView liveCard = UiFactory.createCard(this, 16);
        LinearLayout liveInner = UiFactory.createVerticalContainer(this, 16);
        liveInner.addView(UiFactory.createSectionHeading(this, "Live Location Sharing"));
        tvLiveSharingDetails = UiFactory.createSubtitle(this, "");
        tvLiveSharingDetails.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        tvLiveSharingDetails.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        liveInner.addView(tvLiveSharingDetails, UiFactory.matchWrapParams(this, 6));

        btnToggleLiveSharing = UiFactory.createPrimaryButton(this, "Stop Live Sharing");
        btnToggleLiveSharing.setOnClickListener(v -> toggleLiveSharing());
        liveInner.addView(btnToggleLiveSharing, UiFactory.matchWrapParams(this, 10));

        LinearLayout liveSecondaryRow = new LinearLayout(this);
        liveSecondaryRow.setOrientation(LinearLayout.HORIZONTAL);
        btnShareLiveDetails = UiFactory.createOutlinedButton(this, "Share Code", UiFactory.COLOR_PRIMARY);
        btnShareLiveDetails.setOnClickListener(v -> shareLiveSessionInfo());
        LinearLayout.LayoutParams pLeft = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pLeft.setMarginEnd(UiFactory.dp(this, 8));
        liveSecondaryRow.addView(btnShareLiveDetails, pLeft);

        btnOpenLiveViewer = UiFactory.createOutlinedButton(this, "Open Tracker", UiFactory.COLOR_SECONDARY);
        btnOpenLiveViewer.setOnClickListener(v -> openLiveViewer());
        liveSecondaryRow.addView(btnOpenLiveViewer, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        liveInner.addView(liveSecondaryRow, UiFactory.matchWrapParams(this, 8));

        liveCard.addView(liveInner);
        contentCol.addView(liveCard, UiFactory.matchWrapParams(this, 12));

        // 6. Nearby Police Station & Emergency 112 Card
        MaterialCardView policeCard = UiFactory.createCard(this, 16);
        LinearLayout policeInner = UiFactory.createVerticalContainer(this, 16);
        policeInner.addView(UiFactory.createSectionHeading(this, "Nearby Police & 112 Help"));
        tvPoliceDetails = UiFactory.createSubtitle(this, "");
        tvPoliceDetails.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        tvPoliceDetails.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        policeInner.addView(tvPoliceDetails, UiFactory.matchWrapParams(this, 6));

        LinearLayout policeBtnRow = new LinearLayout(this);
        policeBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnPoliceDirections = UiFactory.createOutlinedButton(this, "Directions", UiFactory.COLOR_PRIMARY);
        btnPoliceDirections.setVisibility(View.GONE);
        LinearLayout.LayoutParams pdP = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pdP.setMarginEnd(UiFactory.dp(this, 8));
        policeBtnRow.addView(btnPoliceDirections, pdP);

        btnPoliceCall = UiFactory.createOutlinedButton(this, "Call Station", UiFactory.COLOR_SECONDARY);
        btnPoliceCall.setVisibility(View.GONE);
        policeBtnRow.addView(btnPoliceCall, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        policeInner.addView(policeBtnRow, UiFactory.matchWrapParams(this, 8));

        LinearLayout policeBottomRow = new LinearLayout(this);
        policeBottomRow.setOrientation(LinearLayout.HORIZONTAL);
        btnAllPolice = UiFactory.createOutlinedButton(this, "All Nearby Police", UiFactory.COLOR_PRIMARY);
        btnAllPolice.setOnClickListener(v -> openNearbyPoliceScreen());
        LinearLayout.LayoutParams paP = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        paP.setMarginEnd(UiFactory.dp(this, 8));
        policeBottomRow.addView(btnAllPolice, paP);

        MaterialButton btnCall112 = UiFactory.createPrimaryButton(this, "Call 112");
        btnCall112.setBackgroundTintList(android.content.res.ColorStateList.valueOf(UiFactory.COLOR_SOS_RED));
        btnCall112.setOnClickListener(v -> EmergencyNavigationHelper.confirmAndDialEmergency112(this));
        policeBottomRow.addView(btnCall112, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        policeInner.addView(policeBottomRow, UiFactory.matchWrapParams(this, 8));

        policeCard.addView(policeInner);
        contentCol.addView(policeCard, UiFactory.matchWrapParams(this, 12));

        ScrollView scroll = UiFactory.createScrollRoot(this, contentCol);
        rootWrapper.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(rootWrapper);
        UiUtils.setupEdgeToEdge(this, rootWrapper);
    }

    @Override
    protected void onStart() {
        super.onStart();
        SosSessionManager.getInstance().addListener(this);
        SosSessionState session = SosSessionManager.getInstance().getCurrentSession();
        if (session == null) {
            Toast.makeText(this, "No active SOS session found.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        renderSession(session);
        maybeFetchNearestPolice(session);
    }

    @Override
    protected void onStop() {
        SosSessionManager.getInstance().removeListener(this);
        super.onStop();
    }

    @Override
    public void onSessionUpdated(SosSessionState session) {
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) {
                renderSession(session);
            }
        });
    }

    private void renderSession(SosSessionState session) {
        // 1. Honest overall title
        int sentOrDelivered = session.getSentOrDeliveredCount();
        int total = session.getContacts().size();
        int failed = session.getFailedCount();
        int unknown = session.getUnknownCount();
        int manual = session.getManualActionCount();

        if (session.isDispatchInProgress()) {
            tvOverallTitle.setTextColor(UiFactory.COLOR_PRIMARY);
            tvOverallTitle.setText("SOS Dispatch In Progress...");
        } else if (sentOrDelivered == total && total > 0 && session.isFirestoreRecorded()) {
            tvOverallTitle.setTextColor(UiFactory.COLOR_PRIMARY);
            tvOverallTitle.setText("SOS Alert Sent & Logged");
        } else if (sentOrDelivered > 0 && (failed > 0 || unknown > 0 || manual > 0)) {
            tvOverallTitle.setTextColor(UiFactory.COLOR_WARN_TEXT);
            tvOverallTitle.setText("SOS Partially Sent — Check Contacts Below");
        } else if (sentOrDelivered > 0) {
            tvOverallTitle.setTextColor(UiFactory.COLOR_PRIMARY);
            tvOverallTitle.setText("SOS SMS Sent");
        } else if (session.isFirestoreRecorded()) {
            tvOverallTitle.setTextColor(UiFactory.COLOR_WARN_TEXT);
            tvOverallTitle.setText("SOS Logged in Cloud (SMS Not Sent)");
        } else {
            tvOverallTitle.setTextColor(UiFactory.COLOR_SOS_RED);
            tvOverallTitle.setText("SOS Alert Not Confirmed");
        }

        tvSessionMeta.setText("Session ID: " + session.getSessionId()
                + "\nEmergency Contacts: " + total
                + "\nStarted: " + EmergencyNavigationHelper.formatTimestamp(session.getCreatedAt()));

        // 2. Per-contact SMS status
        tvSmsSummary.setText(session.buildSmsSummaryLine());
        recipientsContainer.removeAllViews();
        for (RecipientSmsState state : session.getRecipientStates()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, UiFactory.dp(this, 6), 0, UiFactory.dp(this, 6));

            TextView tvTitle = new TextView(this);
            tvTitle.setText(state.getName() + " (" + state.getPhoneNumber() + ") — "
                    + state.getStatus().getLabel());
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            tvTitle.setTypeface(null, Typeface.BOLD);
            tvTitle.setTextColor(resolveStatusColor(state.getStatus()));
            row.addView(tvTitle);

            if (!state.getStatusDetail().isEmpty()) {
                TextView tvDetail = UiFactory.createSubtitle(this, state.getStatusDetail());
                tvDetail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                row.addView(tvDetail);
            }
            recipientsContainer.addView(row);
        }

        if (unknown > 0) {
            tvUnknownNotice.setVisibility(View.VISIBLE);
            tvUnknownNotice.setText("Status unknown for " + unknown + " contact(s): carrier confirmation "
                    + "was delayed. SafeHer will NOT resend automatically to prevent duplicate SMS.");
        } else {
            tvUnknownNotice.setVisibility(View.GONE);
        }

        List<RecipientSmsState> attentionList = session.getManualAttentionRecipients();
        if (!attentionList.isEmpty()) {
            StringBuilder names = new StringBuilder();
            for (int i = 0; i < attentionList.size(); i++) {
                if (i > 0) {
                    names.append(", ");
                }
                names.append(attentionList.get(i).getName());
            }
            tvManualAttentionNotice.setVisibility(View.VISIBLE);
            tvManualAttentionNotice.setText("Contacts needing attention (" + attentionList.size() + "): " + names);
        } else {
            tvManualAttentionNotice.setVisibility(View.GONE);
        }

        List<RecipientSmsState> retryable = session.getRetryableRecipients();
        if (!retryable.isEmpty() && !session.isDispatchInProgress()) {
            btnRetryFailedSms.setVisibility(View.VISIBLE);
            btnRetryFailedSms.setEnabled(!session.isRetryInProgress());
            btnRetryFailedSms.setText(session.isRetryInProgress()
                    ? "Retrying Failed SMS..."
                    : "Retry Failed SMS (" + retryable.size() + ")");
        } else {
            btnRetryFailedSms.setVisibility(View.GONE);
        }

        if (!attentionList.isEmpty() && !session.isDispatchInProgress()) {
            btnManualSms.setVisibility(View.VISIBLE);
            btnManualSms.setText("Open SMS App for " + attentionList.size() + " Unsent Contact(s)");
        } else {
            btnManualSms.setVisibility(View.GONE);
        }

        boolean missingPermission = !SosLocationHelper.hasLocationPermission(this)
                || !SosSmsHelper.hasSmsPermission(this);
        btnAppSettings.setVisibility(missingPermission ? View.VISIBLE : View.GONE);

        // 3. Location
        if (session.isLocationAvailable()) {
            StringBuilder loc = new StringBuilder();
            loc.append(String.format(Locale.US, "Available (%.6f, %.6f)",
                    session.getLatitude(), session.getLongitude()));
            if (session.getLocationAccuracyMeters() > 0f) {
                loc.append("\nAccuracy: ~").append(Math.round(session.getLocationAccuracyMeters())).append("m");
            }
            if (!session.getLocationProvider().isEmpty()) {
                loc.append(" (").append(session.getLocationProvider()).append(")");
            }
            loc.append("\nGoogle Maps Link: ").append(session.getGoogleMapsLink());
            tvLocationDetails.setText(loc.toString());
            btnOpenMap.setVisibility(View.VISIBLE);
        } else {
            tvLocationDetails.setText("Unavailable — " + session.getLocationUnavailableReason());
            btnOpenMap.setVisibility(View.GONE);
        }

        // 4. Firestore Cloud Log
        if (session.isFirestoreRecorded()) {
            tvFirestoreDetails.setText("Recorded in Cloud Firestore\nAlert ID: " + session.getFirestoreAlertId()
                    + "\nNote: Firestore only logs the alert under your account; automatic push/SMS from the cloud requires a Cloud Function.");
            btnRetryFirestore.setVisibility(View.GONE);
        } else {
            String err = !session.getFirestoreError().isEmpty()
                    ? session.getFirestoreError()
                    : "Not yet recorded.";
            tvFirestoreDetails.setText("Not recorded — " + err);
            btnRetryFirestore.setVisibility(session.isDispatchInProgress() ? View.GONE : View.VISIBLE);
        }

        // 5. Live Location Sharing
        StringBuilder liveText = new StringBuilder();
        liveText.append("Status: ").append(session.isLiveSharingActive() ? "ACTIVE" : "INACTIVE");
        if (!session.getLiveSharingStatusMessage().isEmpty()) {
            liveText.append(" (").append(session.getLiveSharingStatusMessage()).append(")");
        }
        liveText.append("\nSession ID: ").append(session.getSessionId())
                .append("\nShare Code: ").append(session.getShareCode());
        if (session.getLiveLastUpdatedAt() > 0L) {
            liveText.append(String.format(Locale.US, "\nLatest Coords: %.6f, %.6f",
                    session.getLiveLatitude(), session.getLiveLongitude()));
            liveText.append("\nLast Updated: ")
                    .append(EmergencyNavigationHelper.formatTimestamp(session.getLiveLastUpdatedAt()));
        }
        if (!session.getLiveSharingError().isEmpty()) {
            liveText.append("\nWarning: ").append(session.getLiveSharingError());
        }
        tvLiveSharingDetails.setText(liveText.toString());

        if (session.isLiveSharingActive()) {
            btnToggleLiveSharing.setText("Stop Live Sharing");
            btnToggleLiveSharing.setBackgroundTintList(android.content.res.ColorStateList.valueOf(UiFactory.COLOR_SOS_RED));
        } else {
            btnToggleLiveSharing.setText("Start Live Sharing");
            btnToggleLiveSharing.setBackgroundTintList(android.content.res.ColorStateList.valueOf(UiFactory.COLOR_PRIMARY));
        }

        // 6. Nearby Police Station
        PoliceStation station = session.getNearestPoliceStation();
        if (station != null) {
            StringBuilder p = new StringBuilder();
            p.append(station.getName()).append(" (").append(station.formatDistance()).append(")")
                    .append("\nAddress: ").append(station.getAddress())
                    .append("\nPhone: ").append(station.hasPhoneNumber()
                            ? station.getPhoneNumber() : "Not publicly listed")
                    .append("\nNote: Official police dispatch API unavailable; SafeHer does not auto-notify police.");
            tvPoliceDetails.setText(p.toString());
            btnPoliceDirections.setVisibility(View.VISIBLE);
            btnPoliceDirections.setOnClickListener(v ->
                    EmergencyNavigationHelper.openGoogleMapsDirections(
                            this, station.getLatitude(), station.getLongitude()));
            if (station.hasPhoneNumber()) {
                btnPoliceCall.setVisibility(View.VISIBLE);
                btnPoliceCall.setOnClickListener(v ->
                        EmergencyNavigationHelper.confirmAndDialNumber(
                                this, station.getName(), station.getPhoneNumber()));
            } else {
                btnPoliceCall.setVisibility(View.GONE);
            }
        } else {
            String status = !session.getPoliceLookupStatus().isEmpty()
                    ? session.getPoliceLookupStatus()
                    : "Tap 'All Nearby Police' to discover stations near your location.";
            tvPoliceDetails.setText(status);
            btnPoliceDirections.setVisibility(View.GONE);
            btnPoliceCall.setVisibility(View.GONE);
        }
    }

    private int resolveStatusColor(SmsRecipientStatus status) {
        if (status == SmsRecipientStatus.DELIVERED || status == SmsRecipientStatus.SENT_TO_CARRIER) {
            return UiFactory.COLOR_PRIMARY;
        }
        if (status == SmsRecipientStatus.FAILED || status == SmsRecipientStatus.MANUAL_ACTION_REQUIRED) {
            return UiFactory.COLOR_SOS_RED;
        }
        if (status == SmsRecipientStatus.STATUS_UNKNOWN) {
            return UiFactory.COLOR_WARN_TEXT;
        }
        return UiFactory.COLOR_TEXT_SECONDARY;
    }

    private void retryFailedContacts() {
        SosSessionState session = SosSessionManager.getInstance().getCurrentSession();
        if (session == null || session.isRetryInProgress()) {
            return;
        }
        SosSmsHelper.retryFailedRecipients(this, session, updatedSession -> {
            // Update Firestore log if it was already recorded (or let user see updated counts)
            if (updatedSession.isFirestoreRecorded()) {
                persistAlertToFirestore(updatedSession, true);
            }
        });
    }

    private void openManualSmsForAttentionNeeded() {
        SosSessionState session = SosSessionManager.getInstance().getCurrentSession();
        if (session == null) {
            return;
        }
        List<RecipientSmsState> needAttention = session.getManualAttentionRecipients();
        if (needAttention.isEmpty()) {
            Toast.makeText(this, "No failed contacts require manual SMS.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            startActivity(SosSmsHelper.buildSmsComposerIntentForRecipients(
                    needAttention, session.getAlertMessage()));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No SMS app found on this device.", Toast.LENGTH_SHORT).show();
        }
    }

    private void retryCloudLog() {
        SosSessionState session = SosSessionManager.getInstance().getCurrentSession();
        if (session == null) {
            return;
        }
        btnRetryFirestore.setEnabled(false);
        btnRetryFirestore.setText("Recording...");
        persistAlertToFirestore(session, false);
    }

    private void persistAlertToFirestore(SosSessionState session, boolean silent) {
        List<String> phones = new ArrayList<>();
        for (EmergencyContact c : session.getContacts()) {
            phones.add(c.getPhoneNumber());
        }
        String status;
        if (session.getSentOrDeliveredCount() == session.getContacts().size()) {
            status = "sms_sent";
        } else if (session.getSentOrDeliveredCount() > 0) {
            status = "sms_partial";
        } else if (session.getUnknownCount() > 0) {
            status = "sms_uncertain";
        } else {
            status = "recorded_only_sms_failed";
        }

        SosAlert alert = new SosAlert(
                session.getFirestoreAlertId().isEmpty() ? null : session.getFirestoreAlertId(),
                null,
                SessionManager.getCurrentUserDisplayName(this),
                session.getAlertMessage(),
                session.isLocationAvailable(),
                session.getLatitude(),
                session.getLongitude(),
                session.getLocationAccuracyMeters(),
                session.getLocationProvider(),
                session.getContacts().size(),
                phones,
                session.getSentToCarrierOnlyCount() + session.getDeliveredCount(),
                session.getFailedCount(),
                status,
                session.getCreatedAt()
        );
        alert.setSessionId(session.getSessionId());
        alert.setSmsDeliveredCount(session.getDeliveredCount());
        alert.setSmsUnknownCount(session.getUnknownCount());
        alert.setSmsManualActionCount(session.getManualActionCount());
        alert.setLiveSharingEnabled(session.isLiveSharingActive());

        sosAlertRepository.recordSosAlertForCurrentUser(alert, new RepositoryCallback<SosAlert>() {
            @Override
            public void onSuccess(SosAlert savedAlert) {
                session.setFirestoreSuccess(savedAlert.getId());
                SosSessionManager.getInstance().notifySessionUpdated();
                if (!silent && !isFinishing()) {
                    btnRetryFirestore.setEnabled(true);
                    btnRetryFirestore.setText("Retry Cloud Log");
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!silent) {
                    session.setFirestoreFailure(errorMessage);
                    SosSessionManager.getInstance().notifySessionUpdated();
                    if (!isFinishing()) {
                        btnRetryFirestore.setEnabled(true);
                        btnRetryFirestore.setText("Retry Cloud Log");
                    }
                }
            }
        });
    }

    private void toggleLiveSharing() {
        SosSessionState session = SosSessionManager.getInstance().getCurrentSession();
        if (session == null) {
            return;
        }
        if (session.isLiveSharingActive()) {
            LiveLocationSharingService.stopSharing(this);
        } else {
            if (!SosLocationHelper.hasLocationPermission(this)) {
                Toast.makeText(this, "Grant Location permission in App Settings to start live sharing.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (SessionManager.getCurrentUserId(this) == null) {
                Toast.makeText(this, "Sign in to SafeHer to start Firestore live sharing.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            LiveLocationSharingService.startSharing(
                    this, session, SessionManager.getCurrentUserDisplayName(this));
        }
    }

    private void shareLiveSessionInfo() {
        SosSessionState session = SosSessionManager.getInstance().getCurrentSession();
        if (session == null) {
            return;
        }
        String text = "Track my SafeHer Live SOS Location:\n"
                + "Session ID: " + session.getSessionId() + "\n"
                + "Share Code: " + session.getShareCode() + "\n"
                + "SafeHer App Link: safeher://live-sos?sessionId=" + session.getSessionId()
                + "&code=" + session.getShareCode();
        if (session.isLocationAvailable()) {
            text += "\nLast GPS Link: " + session.getGoogleMapsLink();
        }
        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(sendIntent, "Share Live SOS Details"));
    }

    private void openLiveViewer() {
        SosSessionState session = SosSessionManager.getInstance().getCurrentSession();
        Intent intent = new Intent(this, LiveSosViewerActivity.class);
        if (session != null) {
            intent.putExtra(LiveSosViewerActivity.EXTRA_SESSION_ID, session.getSessionId());
            intent.putExtra(LiveSosViewerActivity.EXTRA_SHARE_CODE, session.getShareCode());
        }
        startActivity(intent);
    }

    private void maybeFetchNearestPolice(SosSessionState session) {
        if (policeQueryStarted || session.getNearestPoliceStation() != null) {
            return;
        }
        if (!session.isLocationAvailable()) {
            session.setPoliceLookupStatus("GPS location unavailable; tap 'All Nearby Police' to refresh GPS or open Google Maps.");
            renderSession(session);
            return;
        }
        policeQueryStarted = true;
        session.setPoliceLookupStatus("Searching nearest police station via OpenStreetMap...");
        renderSession(session);

        PoliceStationHelper.findNearbyPoliceStations(
                session.getLatitude(),
                session.getLongitude(),
                new PoliceStationHelper.PoliceSearchCallback() {
                    @Override
                    public void onSuccess(List<PoliceStation> stations) {
                        if (stations != null && !stations.isEmpty()) {
                            session.setNearestPoliceStation(stations.get(0));
                            session.setPoliceLookupStatus("");
                        } else {
                            session.setPoliceLookupStatus("No police stations returned within 5 km in OpenStreetMap.");
                        }
                        SosSessionManager.getInstance().notifySessionUpdated();
                    }

                    @Override
                    public void onError(String errorMessage) {
                        session.setPoliceLookupStatus("Police lookup failed: " + errorMessage);
                        SosSessionManager.getInstance().notifySessionUpdated();
                    }
                }
        );
    }

    private void openNearbyPoliceScreen() {
        SosSessionState session = SosSessionManager.getInstance().getCurrentSession();
        Intent intent = new Intent(this, NearbyPoliceActivity.class);
        if (session != null && session.isLocationAvailable()) {
            intent.putExtra(NearbyPoliceActivity.EXTRA_HAS_LOCATION, true);
            intent.putExtra(NearbyPoliceActivity.EXTRA_LAT, session.getLatitude());
            intent.putExtra(NearbyPoliceActivity.EXTRA_LNG, session.getLongitude());
        }
        startActivity(intent);
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", getPackageName(), null));
        startActivity(intent);
    }
}

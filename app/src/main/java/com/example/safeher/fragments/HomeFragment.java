package com.example.safeher.fragments;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.safeher.MainActivity;
import com.example.safeher.R;
import com.example.safeher.activities.DistressDetectionActivity;
import com.example.safeher.activities.EmergencyContactsActivity;
import com.example.safeher.activities.FakeCallSetupActivity;
import com.example.safeher.activities.NearbyPoliceActivity;
import com.example.safeher.activities.SosResultActivity;
import com.example.safeher.activities.VoiceSosActivity;
import com.example.safeher.models.EmergencyContact;
import com.example.safeher.models.SosAlert;
import com.example.safeher.models.UserProfile;
import com.example.safeher.repositories.EmergencyContactRepository;
import com.example.safeher.repositories.RepositoryCallback;
import com.example.safeher.repositories.SosAlertRepository;
import com.example.safeher.repositories.UserRepository;
import com.example.safeher.services.LiveLocationSharingService;
import com.example.safeher.utils.EmergencyNavigationHelper;
import com.example.safeher.utils.SessionManager;
import com.example.safeher.utils.SosLocationHelper;
import com.example.safeher.utils.SosSessionManager;
import com.example.safeher.utils.SosSessionManager.SessionListener;
import com.example.safeher.utils.SosSessionManager.SosSessionState;
import com.example.safeher.utils.SosSmsHelper;
import com.example.safeher.utils.UiFactory;
import com.example.safeher.utils.ValidationUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * Programmatic Java Home Dashboard with personalized welcome message,
 * SOS confirmation countdown with location + multi-contact SMS + Firestore alert dispatch
 * + live location sharing status, and navigation to all SafeHer sections.
 */
public class HomeFragment extends Fragment implements SessionListener {

    private static final long SOS_COUNTDOWN_MS = 5000L;
    private static final long SOS_COUNTDOWN_INTERVAL_MS = 500L;
    private static final long SOS_LOCATION_TIMEOUT_MS = 6000L;

    private TextView tvWelcome;
    private TextView tvSosContactsSummary;
    private MaterialCardView liveBannerCard;
    private TextView tvLiveBannerStatus;

    private UserRepository userRepository;
    private EmergencyContactRepository contactRepository;
    private SosAlertRepository sosAlertRepository;
    private int savedContactsCount = 0;
    private String currentUserName = "";
    private CountDownTimer sosCountDownTimer;
    private AlertDialog sosConfirmationDialog;
    private AlertDialog sosProgressDialog;
    private List<EmergencyContact> pendingSosContacts;
    private boolean pendingLiveSharingConsent = true;
    private SosLocationHelper.LocationRequestHandle activeLocationRequest;
    private SosSmsHelper.SmsDispatchHandle activeSmsDispatch;

    private final ActivityResultLauncher<String[]> sosPermissionsLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                List<EmergencyContact> contactsToSend = pendingSosContacts;
                boolean liveConsent = pendingLiveSharingConsent;
                pendingSosContacts = null;
                if (!isAdded() || contactsToSend == null || contactsToSend.isEmpty()) {
                    return;
                }
                executeSosDispatch(contactsToSend, liveConsent);
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Context context = requireContext();
        userRepository = UserRepository.getInstance(context);
        contactRepository = EmergencyContactRepository.getInstance(context);
        sosAlertRepository = SosAlertRepository.getInstance(context);

        LinearLayout rootCol = UiFactory.createVerticalContainer(context, 20);

        tvWelcome = UiFactory.createTitle(context, "Welcome to SafeHer");
        rootCol.addView(tvWelcome);

        TextView subtitle = UiFactory.createSubtitle(context, "Your personal safety hub is ready");
        rootCol.addView(subtitle, UiFactory.matchWrapParams(context, 4));

        // Active Live Location Sharing Banner (shown only while live sharing is active)
        liveBannerCard = UiFactory.createCard(context, 16);
        liveBannerCard.setCardBackgroundColor(UiFactory.COLOR_PRIMARY_CONTAINER);
        liveBannerCard.setStrokeColor(UiFactory.COLOR_SOS_RED);
        liveBannerCard.setVisibility(View.GONE);
        LinearLayout liveBannerInner = UiFactory.createVerticalContainer(context, 14);
        TextView liveTitle = UiFactory.createSectionHeading(context, "Live SOS Location Sharing Active");
        liveTitle.setTextColor(UiFactory.COLOR_SOS_RED);
        liveBannerInner.addView(liveTitle);

        tvLiveBannerStatus = UiFactory.createSubtitle(context, "");
        tvLiveBannerStatus.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        tvLiveBannerStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        liveBannerInner.addView(tvLiveBannerStatus, UiFactory.matchWrapParams(context, 4));

        LinearLayout liveBtnRow = new LinearLayout(context);
        liveBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton btnViewSos = UiFactory.createOutlinedButton(context, "View SOS Status", UiFactory.COLOR_PRIMARY);
        btnViewSos.setOnClickListener(v -> startActivity(new Intent(requireContext(), SosResultActivity.class)));
        LinearLayout.LayoutParams lpLeft = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpLeft.setMarginEnd(UiFactory.dp(context, 8));
        liveBtnRow.addView(btnViewSos, lpLeft);

        MaterialButton btnStopLive = UiFactory.createPrimaryButton(context, "Stop Sharing");
        btnStopLive.setBackgroundTintList(android.content.res.ColorStateList.valueOf(UiFactory.COLOR_SOS_RED));
        btnStopLive.setOnClickListener(v -> LiveLocationSharingService.stopSharing(requireContext()));
        liveBtnRow.addView(btnStopLive, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        liveBannerInner.addView(liveBtnRow, UiFactory.matchWrapParams(context, 10));

        liveBannerCard.addView(liveBannerInner);
        rootCol.addView(liveBannerCard, UiFactory.matchWrapParams(context, 12));

        // SOS Card
        MaterialCardView sosCard = UiFactory.createCard(context, 20);
        LinearLayout sosInner = new LinearLayout(context);
        sosInner.setOrientation(LinearLayout.VERTICAL);
        sosInner.setGravity(Gravity.CENTER_HORIZONTAL);
        int sosPad = UiFactory.dp(context, 20);
        sosInner.setPadding(sosPad, sosPad, sosPad, sosPad);

        FrameLayout btnSos = new FrameLayout(context);
        btnSos.setBackground(UiFactory.createSosCircleDrawable(context));
        btnSos.setClickable(true);
        btnSos.setFocusable(true);
        btnSos.setOnClickListener(v -> startSosConfirmationFlow());

        LinearLayout sosTextCol = new LinearLayout(context);
        sosTextCol.setOrientation(LinearLayout.VERTICAL);
        sosTextCol.setGravity(Gravity.CENTER);

        TextView sosLabel = new TextView(context);
        sosLabel.setText("SOS");
        sosLabel.setTextColor(Color.WHITE);
        sosLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        sosLabel.setTypeface(null, Typeface.BOLD);
        sosTextCol.addView(sosLabel);

        TextView sosSub = new TextView(context);
        sosSub.setText("Emergency Alert");
        sosSub.setTextColor(Color.WHITE);
        sosSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sosTextCol.addView(sosSub);

        FrameLayout.LayoutParams centerParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        centerParams.gravity = Gravity.CENTER;
        btnSos.addView(sosTextCol, centerParams);

        int sosSize = UiFactory.dp(context, 156);
        sosInner.addView(btnSos, new LinearLayout.LayoutParams(sosSize, sosSize));

        tvSosContactsSummary = new TextView(context);
        tvSosContactsSummary.setText("Checking trusted contacts...");
        tvSosContactsSummary.setTextColor(UiFactory.COLOR_PRIMARY);
        tvSosContactsSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvSosContactsSummary.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        summaryParams.topMargin = UiFactory.dp(context, 12);
        sosInner.addView(tvSosContactsSummary, summaryParams);

        TextView sosNote = UiFactory.createSubtitle(context,
                "Tap SOS to confirm, start a 5-second countdown, and send an alert with your location.");
        sosNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sosNote.setGravity(Gravity.CENTER);
        sosInner.addView(sosNote, UiFactory.matchWrapParams(context, 6));

        sosCard.addView(sosInner);
        rootCol.addView(sosCard, UiFactory.matchWrapParams(context, 18));

        TextView actionsHeading = UiFactory.createSectionHeading(context, "Quick Actions");
        LinearLayout.LayoutParams headingParams = UiFactory.matchWrapParams(context, 20);
        headingParams.bottomMargin = UiFactory.dp(context, 10);
        rootCol.addView(actionsHeading, headingParams);

        addQuickAction(rootCol, context, R.drawable.ic_contacts, UiFactory.COLOR_PRIMARY,
                "My Emergency Contacts", "Add, edit, and manage trusted contacts",
                v -> startActivity(new Intent(requireContext(), EmergencyContactsActivity.class)));

        addQuickAction(rootCol, context, R.drawable.ic_person, UiFactory.COLOR_PRIMARY,
                "My Profile", "View or update your personal details",
                v -> switchTab(MainActivity.NAV_PROFILE));

        addQuickAction(rootCol, context, R.drawable.ic_journey, UiFactory.COLOR_SECONDARY,
                "Safe Journey", "Live trip sharing (Member 4 module)",
                v -> switchTab(MainActivity.NAV_JOURNEY));

        addQuickAction(rootCol, context, R.drawable.ic_location, UiFactory.COLOR_SECONDARY,
                "Nearby Help", "Police stations, directions & 112 help",
                v -> startActivity(new Intent(requireContext(), NearbyPoliceActivity.class)));

        addQuickAction(rootCol, context, R.drawable.ic_shield, UiFactory.COLOR_SOS_RED,
                "Distress Detection", "Fall & shake sensor alert with SOS countdown",
                v -> startActivity(new Intent(requireContext(), DistressDetectionActivity.class)));

        addQuickAction(rootCol, context, R.drawable.ic_shield, UiFactory.COLOR_SOS_RED,
                "Voice-Activated SOS", "Speak your emergency phrase to trigger SOS",
                v -> startActivity(new Intent(requireContext(), VoiceSosActivity.class)));

        addQuickAction(rootCol, context, R.drawable.ic_person, UiFactory.COLOR_PRIMARY,
                "Fake Call Assistance", "Simulate an incoming call discreetly",
                v -> startActivity(new Intent(requireContext(), FakeCallSetupActivity.class)));

        addQuickAction(rootCol, context, R.drawable.ic_settings, UiFactory.COLOR_PRIMARY,
                "Safety Settings", "Emergency & alert preferences",
                v -> switchTab(MainActivity.NAV_SAFETY));

        updateWelcomeText(SessionManager.getCurrentUserDisplayName(context));
        return UiFactory.createScrollRoot(context, rootCol);
    }

    private void addQuickAction(LinearLayout parent, Context context, int iconRes, int tint,
                                String title, String subtitle, View.OnClickListener listener) {
        MaterialCardView card = UiFactory.createActionCard(context, iconRes, tint, title, subtitle, listener);
        LinearLayout.LayoutParams params = UiFactory.matchWrapParams(context, 0);
        params.bottomMargin = UiFactory.dp(context, 10);
        parent.addView(card, params);
    }

    @Override
    public void onStart() {
        super.onStart();
        SosSessionManager.getInstance().addListener(this);
        updateLiveBanner(SosSessionManager.getInstance().getCurrentSession());
    }

    @Override
    public void onResume() {
        super.onResume();
        loadDashboardData();
        updateLiveBanner(SosSessionManager.getInstance().getCurrentSession());
    }

    @Override
    public void onStop() {
        SosSessionManager.getInstance().removeListener(this);
        super.onStop();
    }

    @Override
    public void onSessionUpdated(SosSessionState session) {
        if (getActivity() != null) {
            getActivity().runOnUiThread(() -> updateLiveBanner(session));
        }
    }

    private void updateLiveBanner(@Nullable SosSessionState session) {
        if (!isAdded() || liveBannerCard == null || tvLiveBannerStatus == null) {
            return;
        }
        if (session != null && session.isLiveSharingActive()) {
            liveBannerCard.setVisibility(View.VISIBLE);
            String updated = session.getLiveLastUpdatedAt() > 0L
                    ? EmergencyNavigationHelper.formatTimestamp(session.getLiveLastUpdatedAt())
                    : "Waiting for GPS fix";
            tvLiveBannerStatus.setText("Session: " + session.getSessionId()
                    + " | Code: " + session.getShareCode()
                    + "\nLast updated: " + updated);
        } else {
            liveBannerCard.setVisibility(View.GONE);
        }
    }

    private void loadDashboardData() {
        userRepository.getCurrentUserProfile(new RepositoryCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile profile) {
                if (!isAdded()) {
                    return;
                }
                updateWelcomeText(profile != null ? profile.getFullName() : "");
            }

            @Override
            public void onError(String errorMessage) {
                if (!isAdded()) {
                    return;
                }
                updateWelcomeText(SessionManager.getCurrentUserDisplayName(requireContext()));
            }
        });

        contactRepository.getCurrentUserEmergencyContacts(new RepositoryCallback<List<EmergencyContact>>() {
            @Override
            public void onSuccess(List<EmergencyContact> contacts) {
                if (!isAdded()) {
                    return;
                }
                savedContactsCount = contacts != null ? contacts.size() : 0;
                if (savedContactsCount == 0) {
                    tvSosContactsSummary.setText("No emergency contacts saved yet");
                } else if (savedContactsCount == 1) {
                    tvSosContactsSummary.setText("1 trusted contact ready for SOS");
                } else {
                    tvSosContactsSummary.setText(savedContactsCount + " trusted contacts ready for SOS");
                }
            }

            @Override
            public void onError(String errorMessage) {
                if (!isAdded()) {
                    return;
                }
                tvSosContactsSummary.setText("Tap My Emergency Contacts to manage contacts");
            }
        });
    }

    private void updateWelcomeText(String fullName) {
        if (fullName != null && !fullName.trim().isEmpty()) {
            currentUserName = fullName.trim();
            tvWelcome.setText("Welcome, " + currentUserName);
        } else {
            currentUserName = "";
            tvWelcome.setText("Welcome to SafeHer");
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        cancelSosCountdown();
        cancelActiveDispatchHandles();
        dismissDialogSafely(sosConfirmationDialog);
        sosConfirmationDialog = null;
        dismissDialogSafely(sosProgressDialog);
        sosProgressDialog = null;
        pendingSosContacts = null;
    }

    private void startSosConfirmationFlow() {
        if (!isAdded() || (sosConfirmationDialog != null && sosConfirmationDialog.isShowing())) {
            return;
        }
        if (SosSessionManager.getInstance().isDispatchLocked()
                || (sosProgressDialog != null && sosProgressDialog.isShowing())
                || pendingSosContacts != null) {
            Toast.makeText(requireContext(),
                    "An SOS alert is already being dispatched.", Toast.LENGTH_SHORT).show();
            return;
        }

        Context context = requireContext();
        LinearLayout dialogContainer = UiFactory.createVerticalContainer(context, 20);
        dialogContainer.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView tvCountdownNumber = new TextView(context);
        tvCountdownNumber.setText("5");
        tvCountdownNumber.setTextColor(UiFactory.COLOR_SOS_RED);
        tvCountdownNumber.setTextSize(TypedValue.COMPLEX_UNIT_SP, 40);
        tvCountdownNumber.setTypeface(null, Typeface.BOLD);
        tvCountdownNumber.setGravity(Gravity.CENTER);
        dialogContainer.addView(tvCountdownNumber);

        TextView tvCountdownMessage = UiFactory.createSubtitle(context,
                "Loading your emergency contacts...");
        tvCountdownMessage.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        tvCountdownMessage.setTypeface(null, Typeface.BOLD);
        tvCountdownMessage.setGravity(Gravity.CENTER);
        dialogContainer.addView(tvCountdownMessage, UiFactory.matchWrapParams(context, 6));

        TextView tvContactsDetails = UiFactory.createSubtitle(context,
                "Retrieving saved trusted contacts before starting countdown.");
        tvContactsDetails.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvContactsDetails.setGravity(Gravity.CENTER);
        dialogContainer.addView(tvContactsDetails, UiFactory.matchWrapParams(context, 10));

        CheckBox cbLiveSharing = new CheckBox(context);
        cbLiveSharing.setText("Share live location until I tap Stop");
        cbLiveSharing.setChecked(true);
        cbLiveSharing.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        cbLiveSharing.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        dialogContainer.addView(cbLiveSharing, UiFactory.matchWrapParams(context, 12));

        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle("Confirm SOS Emergency")
                .setView(dialogContainer)
                .setCancelable(false)
                .setPositiveButton("Trigger Now", null)
                .setNegativeButton("Cancel", (d, which) -> {
                    cancelSosCountdown();
                    if (isAdded()) {
                        Toast.makeText(requireContext(), "SOS cancelled", Toast.LENGTH_SHORT).show();
                    }
                })
                .create();

        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(d -> {
            cancelSosCountdown();
            if (sosConfirmationDialog == dialog) {
                sosConfirmationDialog = null;
            }
        });

        sosConfirmationDialog = dialog;
        dialog.show();

        // Wait until EmergencyContactRepository returns before starting countdown or allowing Trigger Now
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);

        contactRepository.getCurrentUserEmergencyContacts(new RepositoryCallback<List<EmergencyContact>>() {
            @Override
            public void onSuccess(List<EmergencyContact> contacts) {
                if (!isAdded() || !dialog.isShowing()) {
                    return;
                }
                int count = contacts != null ? contacts.size() : 0;
                savedContactsCount = count;

                if (count == 0) {
                    cbLiveSharing.setVisibility(View.GONE);
                    showContactsUnavailableState(
                            dialog,
                            tvCountdownNumber,
                            tvCountdownMessage,
                            tvContactsDetails,
                            "No emergency contacts saved",
                            "Please add at least one trusted emergency contact before triggering SOS.",
                            "Add Contacts"
                    );
                    return;
                }

                tvContactsDetails.setText(buildContactSummaryText(contacts));
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Trigger Now");
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    boolean liveConsent = cbLiveSharing.isChecked();
                    cancelSosCountdown();
                    dialog.dismiss();
                    triggerSosProcess(contacts, liveConsent);
                });

                startSosCountdown(dialog, tvCountdownNumber, tvCountdownMessage, contacts, cbLiveSharing);
            }

            @Override
            public void onError(String errorMessage) {
                if (!isAdded() || !dialog.isShowing()) {
                    return;
                }
                cbLiveSharing.setVisibility(View.GONE);
                String details = (errorMessage != null && !errorMessage.trim().isEmpty())
                        ? errorMessage
                        : "Could not retrieve your saved emergency contacts.";
                showContactsUnavailableState(
                        dialog,
                        tvCountdownNumber,
                        tvCountdownMessage,
                        tvContactsDetails,
                        "Unable to load contacts",
                        details,
                        "Manage Contacts"
                );
            }
        });
    }

    private void showContactsUnavailableState(AlertDialog dialog, TextView tvCountdownNumber,
                                              TextView tvCountdownMessage, TextView tvContactsDetails,
                                              String message, String details, String actionLabel) {
        tvCountdownNumber.setText("!");
        tvCountdownMessage.setText(message);
        tvContactsDetails.setText(details);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(actionLabel);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            dialog.dismiss();
            if (isAdded()) {
                startActivity(new Intent(requireContext(), EmergencyContactsActivity.class));
            }
        });
    }

    private void startSosCountdown(AlertDialog dialog, TextView tvCountdownNumber,
                                   TextView tvCountdownMessage, List<EmergencyContact> contacts,
                                   CheckBox cbLiveSharing) {
        cancelSosCountdown();
        sosCountDownTimer = new CountDownTimer(SOS_COUNTDOWN_MS, SOS_COUNTDOWN_INTERVAL_MS) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (!isAdded() || !dialog.isShowing()) {
                    cancel();
                    return;
                }
                long secondsLeft = Math.max(1L, (millisUntilFinished + 999L) / 1000L);
                tvCountdownNumber.setText(String.valueOf(secondsLeft));
                tvCountdownMessage.setText("Triggering SOS in " + secondsLeft
                        + (secondsLeft == 1 ? " second..." : " seconds..."));
            }

            @Override
            public void onFinish() {
                sosCountDownTimer = null;
                if (!isAdded() || !dialog.isShowing()) {
                    return;
                }
                boolean liveConsent = cbLiveSharing != null && cbLiveSharing.isChecked();
                dialog.dismiss();
                triggerSosProcess(contacts, liveConsent);
            }
        };
        sosCountDownTimer.start();
    }

    private void cancelSosCountdown() {
        if (sosCountDownTimer != null) {
            sosCountDownTimer.cancel();
            sosCountDownTimer = null;
        }
    }

    private void triggerSosProcess(List<EmergencyContact> contacts, boolean liveSharingConsent) {
        if (!isAdded() || contacts == null || contacts.isEmpty()) {
            return;
        }
        if (SosSessionManager.getInstance().isDispatchLocked() || pendingSosContacts != null) {
            return;
        }
        Context context = requireContext();
        List<String> missingPermissions = new ArrayList<>();
        if (!SosLocationHelper.hasLocationPermission(context)) {
            missingPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
            missingPermissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (!SosSmsHelper.hasSmsPermission(context)) {
            missingPermissions.add(Manifest.permission.SEND_SMS);
        }
        if (liveSharingConsent
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            missingPermissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }

        if (!missingPermissions.isEmpty()) {
            pendingSosContacts = new ArrayList<>(contacts);
            pendingLiveSharingConsent = liveSharingConsent;
            sosPermissionsLauncher.launch(missingPermissions.toArray(new String[0]));
            return;
        }
        executeSosDispatch(contacts, liveSharingConsent);
    }

    private void executeSosDispatch(List<EmergencyContact> contacts, boolean liveSharingConsent) {
        if (!isAdded() || contacts == null || contacts.isEmpty()
                || (sosProgressDialog != null && sosProgressDialog.isShowing())) {
            return;
        }

        SosSessionState session = SosSessionManager.getInstance()
                .startNewSession(contacts, liveSharingConsent);
        if (session == null) {
            Toast.makeText(requireContext(),
                    "An SOS alert is already being dispatched.", Toast.LENGTH_SHORT).show();
            return;
        }

        Context context = requireContext();
        AlertDialog progressDialog = new MaterialAlertDialogBuilder(context)
                .setTitle("Sending SOS (" + session.getSessionId() + ")")
                .setMessage("Obtaining your current location...")
                .setCancelable(false)
                .setNegativeButton("Cancel", (d, which) -> {
                    cancelActiveDispatchHandles();
                    session.setDispatchInProgress(false);
                    SosSessionManager.getInstance().notifySessionUpdated();
                    if (isAdded()) {
                        Toast.makeText(requireContext(), "SOS cancelled", Toast.LENGTH_SHORT).show();
                    }
                })
                .create();
        progressDialog.setCanceledOnTouchOutside(false);
        sosProgressDialog = progressDialog;
        progressDialog.show();

        activeLocationRequest = SosLocationHelper.fetchCurrentLocation(
                context,
                SOS_LOCATION_TIMEOUT_MS,
                locationResult -> {
                    activeLocationRequest = null;
                    if (!isAdded() || sosProgressDialog != progressDialog || !progressDialog.isShowing()) {
                        session.setDispatchInProgress(false);
                        return;
                    }

                    if (locationResult.isAvailable()) {
                        session.setLocationAvailableResult(
                                locationResult.getLatitude(),
                                locationResult.getLongitude(),
                                locationResult.getAccuracyMeters(),
                                locationResult.getProvider()
                        );
                    } else {
                        session.setLocationUnavailableResult(locationResult.getUnavailableReason());
                    }

                    Button cancelButton = progressDialog.getButton(AlertDialog.BUTTON_NEGATIVE);
                    if (cancelButton != null) {
                        cancelButton.setEnabled(false);
                    }
                    progressDialog.setMessage("Sending SMS individually to " + contacts.size()
                            + " contact(s) and recording SOS alert...");

                    String alertMessage = buildSosAlertMessage(session, locationResult);
                    session.setAlertMessage(alertMessage);

                    if (liveSharingConsent
                            && SosLocationHelper.hasLocationPermission(context)
                            && SessionManager.getCurrentUserId(context) != null) {
                        LiveLocationSharingService.startSharing(context, session, resolveSenderName());
                    } else if (liveSharingConsent) {
                        String reason = !SosLocationHelper.hasLocationPermission(context)
                                ? "Location permission denied"
                                : "User not signed in to Firebase";
                        session.setLiveSharingStopped(reason);
                    } else {
                        session.setLiveSharingStopped("Not enabled by user");
                    }

                    activeSmsDispatch = SosSmsHelper.sendAllForSession(
                            context,
                            session,
                            updatedSession -> {
                                activeSmsDispatch = null;
                                if (!isAdded()) {
                                    updatedSession.setDispatchInProgress(false);
                                    return;
                                }
                                recordSosAlertInFirestore(updatedSession, progressDialog);
                            }
                    );
                }
        );
    }

    private void recordSosAlertInFirestore(SosSessionState session, AlertDialog progressDialog) {
        List<String> recipientPhones = new ArrayList<>();
        for (EmergencyContact contact : session.getContacts()) {
            String phone = ValidationUtils.normalizePhoneNumber(contact.getPhoneNumber());
            if (!phone.isEmpty()) {
                recipientPhones.add(phone);
            }
        }

        String status;
        int sentOrDelivered = session.getSentOrDeliveredCount();
        if (sentOrDelivered == session.getContacts().size()) {
            status = "sms_sent";
        } else if (sentOrDelivered > 0) {
            status = "sms_partial";
        } else if (session.getUnknownCount() > 0) {
            status = "sms_uncertain";
        } else {
            status = "recorded_only_sms_failed";
        }

        SosAlert alert = new SosAlert(
                null,
                null,
                resolveSenderName(),
                session.getAlertMessage(),
                session.isLocationAvailable(),
                session.getLatitude(),
                session.getLongitude(),
                session.getLocationAccuracyMeters(),
                session.getLocationProvider(),
                session.getContacts().size(),
                recipientPhones,
                sentOrDelivered,
                session.getFailedCount(),
                status,
                session.getCreatedAt()
        );
        alert.setSessionId(session.getSessionId());
        alert.setSmsDeliveredCount(session.getDeliveredCount());
        alert.setSmsUnknownCount(session.getUnknownCount());
        alert.setSmsManualActionCount(session.getManualActionCount());
        alert.setLiveSharingEnabled(session.isLiveSharingRequested());

        sosAlertRepository.recordSosAlertForCurrentUser(alert, new RepositoryCallback<SosAlert>() {
            @Override
            public void onSuccess(SosAlert savedAlert) {
                session.setFirestoreSuccess(savedAlert.getId());
                session.setDispatchInProgress(false);
                SosSessionManager.getInstance().notifySessionUpdated();
                finishDispatchAndOpenResult(progressDialog);
            }

            @Override
            public void onError(String errorMessage) {
                session.setFirestoreFailure(errorMessage);
                session.setDispatchInProgress(false);
                SosSessionManager.getInstance().notifySessionUpdated();
                finishDispatchAndOpenResult(progressDialog);
            }
        });
    }

    private void finishDispatchAndOpenResult(AlertDialog progressDialog) {
        if (!isAdded()) {
            return;
        }
        if (sosProgressDialog == progressDialog) {
            sosProgressDialog = null;
        }
        dismissDialogSafely(progressDialog);
        startActivity(new Intent(requireContext(), SosResultActivity.class));
    }

    private String buildSosAlertMessage(SosSessionState session,
                                        SosLocationHelper.LocationResult locationResult) {
        String senderName = resolveSenderName();
        StringBuilder sb = new StringBuilder();
        if (!senderName.isEmpty()) {
            sb.append("EMERGENCY SOS from ").append(senderName).append("! I need immediate help.");
        } else {
            sb.append("EMERGENCY SOS! I need immediate help.");
        }
        sb.append("\nLocation: ").append(locationResult.formatForAlert());
        if (session.isLiveSharingRequested()) {
            sb.append("\nLive SOS Session: ").append(session.getSessionId())
                    .append(" | Code: ").append(session.getShareCode());
        }
        return sb.toString();
    }

    private String resolveSenderName() {
        if (!currentUserName.isEmpty()) {
            return currentUserName;
        }
        if (!isAdded()) {
            return "";
        }
        return SessionManager.getCurrentUserDisplayName(requireContext());
    }

    private void cancelActiveDispatchHandles() {
        if (activeLocationRequest != null) {
            activeLocationRequest.cancel();
            activeLocationRequest = null;
        }
        if (activeSmsDispatch != null) {
            activeSmsDispatch.cancel();
            activeSmsDispatch = null;
        }
        SosSessionState session = SosSessionManager.getInstance().getCurrentSession();
        if (session != null && session.isDispatchInProgress()) {
            session.setDispatchInProgress(false);
        }
    }

    private void dismissDialogSafely(@Nullable AlertDialog dialog) {
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
        }
    }

    private String buildContactSummaryText(List<EmergencyContact> contacts) {
        StringBuilder names = new StringBuilder();
        int limit = Math.min(contacts.size(), 3);
        for (int i = 0; i < limit; i++) {
            if (i > 0) {
                names.append(", ");
            }
            String name = contacts.get(i).getName();
            names.append(name != null && !name.trim().isEmpty() ? name.trim() : "Unnamed contact");
        }
        if (contacts.size() > limit) {
            names.append(" +").append(contacts.size() - limit).append(" more");
        }
        return contacts.size() + " trusted contact(s) ready: " + names;
    }

    private void switchTab(int menuItemId) {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).navigateToTab(menuItemId);
        }
    }
}

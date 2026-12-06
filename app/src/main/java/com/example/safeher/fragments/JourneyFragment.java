package com.example.safeher.fragments;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.telephony.SmsManager;
import android.text.InputType;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.ContextCompat;
import androidx.core.location.LocationManagerCompat;
import androidx.fragment.app.Fragment;

import com.example.safeher.R;
import com.example.safeher.activities.EmergencyContactsActivity;
import com.example.safeher.activities.SharedJourneyViewerActivity;
import com.example.safeher.activities.SosResultActivity;
import com.example.safeher.models.EmergencyContact;
import com.example.safeher.models.SafeJourney;
import com.example.safeher.models.UserProfile;
import com.example.safeher.repositories.EmergencyContactRepository;
import com.example.safeher.repositories.RepositoryCallback;
import com.example.safeher.repositories.SafeJourneyRepository;
import com.example.safeher.repositories.UserRepository;
import com.example.safeher.services.SafeJourneyTrackingService;
import com.example.safeher.utils.DistressSosHelper;
import com.example.safeher.utils.EmergencyNavigationHelper;
import com.example.safeher.utils.SafeJourneyManager;
import com.example.safeher.utils.SafeJourneySmsHelper;
import com.example.safeher.utils.SessionManager;
import com.example.safeher.utils.SosLocationHelper;
import com.example.safeher.utils.SosSessionManager;
import com.example.safeher.utils.SosSmsHelper;
import com.example.safeher.utils.UiFactory;
import com.google.firebase.FirebaseApp;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Complete Safe Journey module for live GPS trip sharing, check-in timers,
 * trusted contact selection, arrival confirmation, and safe SOS escalation.
 */
public class JourneyFragment extends Fragment implements SafeJourneyManager.JourneyListener {

    private static final int[] DURATION_OPTIONS_MIN = {15, 30, 45, 60};
    private static final long INITIAL_FIX_TIMEOUT_MS = 5000L;

    private SafeJourneyRepository journeyRepository;
    private EmergencyContactRepository contactRepository;

    private final List<EmergencyContact> allContacts = new ArrayList<>();
    private final List<EmergencyContact> selectedContacts = new ArrayList<>();
    private int selectedDurationMinutes = 30;
    private boolean pendingStartAfterPermission = false;
    private boolean pendingStartAfterSmsPermission = false;

    private final ActivityResultLauncher<String> smsPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (pendingStartAfterSmsPermission) {
                    pendingStartAfterSmsPermission = false;
                    if (!granted && isAdded()) {
                        Toast.makeText(requireContext(),
                                "SMS permission denied. Journey will start with manual Share Link fallback.",
                                Toast.LENGTH_LONG).show();
                    }
                    continueStartAfterSmsCheck();
                }
            });

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable countdownTicker = new Runnable() {
        @Override
        public void run() {
            updateCountdownUi(SafeJourneyManager.getInstance().getCurrentJourney());
            SafeJourney current = SafeJourneyManager.getInstance().getCurrentJourney();
            if (current != null && current.isOngoing() && isAdded()) {
                uiHandler.postDelayed(this, 1000L);
            }
        }
    };

    // Start card views
    private MaterialCardView setupCard;
    private TextInputLayout tilDestination;
    private MaterialButton[] durationButtons;
    private TextView tvSelectedContactsSummary;
    private SwitchCompat switchLiveSharing;
    private SwitchCompat switchAutoSms;
    private MaterialButton btnStartJourney;

    // Active / status card views
    private MaterialCardView activeCard;
    private TextView tvStatusBadge;
    private TextView tvJourneyDetails;
    private TextView tvAutoSmsStatus;
    private TextView tvSmsNotificationStatus;
    private TextView tvSharingStatus;
    private TextView tvCountdown;
    private TextView tvCountdownWarning;
    private TextView tvTrustedContactsActive;
    private MaterialButton btnOpenMap;
    private MaterialButton btnDirections;
    private MaterialButton btnShareJourney;
    private MaterialButton btnToggleSharing;
    private MaterialButton btnCheckInSafe;
    private MaterialButton btnExtendTimer;
    private MaterialButton btnEscalateSos;
    private MaterialButton btnConfirmArrival;
    private MaterialButton btnEndJourney;
    private MaterialButton btnStartAnother;

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean granted = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION))
                        || Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                if (pendingStartAfterPermission) {
                    pendingStartAfterPermission = false;
                    if (granted) {
                        beginJourneyFlow();
                    } else if (isAdded()) {
                        new MaterialAlertDialogBuilder(requireContext())
                                .setTitle("Location Permission Denied")
                                .setMessage("Safe Journey can still track your check-in timer, "
                                        + "but live GPS coordinates require Location permission. "
                                        + "Start without live GPS?")
                                .setPositiveButton("Start Timer Only", (d, w) -> {
                                    if (switchLiveSharing != null) {
                                        switchLiveSharing.setChecked(false);
                                    }
                                    createAndSaveJourney(SosLocationHelper.LocationResult.unavailable(
                                            "Location permission denied"));
                                })
                                .setNegativeButton("Cancel", null)
                                .show();
                    }
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Context context = requireContext();
        journeyRepository = SafeJourneyRepository.getInstance(context);
        contactRepository = EmergencyContactRepository.getInstance(context);

        LinearLayout rootCol = UiFactory.createVerticalContainer(context, 20);
        rootCol.addView(UiFactory.createFirebaseBanner(context), UiFactory.matchWrapParams(context, 0));
        rootCol.addView(UiFactory.createTitle(context, "Safe Journey"), UiFactory.matchWrapParams(context, 8));
        rootCol.addView(UiFactory.createSubtitle(context,
                        "Live GPS trip sharing, check-in countdown & arrival alerts"),
                UiFactory.matchWrapParams(context, 4));

        buildSetupCard(context, rootCol);
        buildActiveCard(context, rootCol);

        MaterialButton btnTrackShared = UiFactory.createOutlinedButton(
                context, "Track Someone's Shared Journey", UiFactory.COLOR_SECONDARY);
        btnTrackShared.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SharedJourneyViewerActivity.class)));
        rootCol.addView(btnTrackShared, UiFactory.matchWrapParams(context, 16));

        return UiFactory.createScrollRoot(context, rootCol);
    }

    private void buildSetupCard(Context context, LinearLayout rootCol) {
        setupCard = UiFactory.createCard(context, 16);
        LinearLayout inner = UiFactory.createVerticalContainer(context, 16);

        inner.addView(UiFactory.createSectionHeading(context, "Start Safe Journey"));

        tilDestination = UiFactory.createTextInput(context, "Destination (e.g. Home, Hostel, Metro)",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, false);
        inner.addView(tilDestination, UiFactory.matchWrapParams(context, 12));

        TextView tvDurationLabel = UiFactory.createSubtitle(context, "Check-in Timer Duration");
        tvDurationLabel.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        tvDurationLabel.setTypeface(null, Typeface.BOLD);
        inner.addView(tvDurationLabel, UiFactory.matchWrapParams(context, 14));

        LinearLayout durationRow = new LinearLayout(context);
        durationRow.setOrientation(LinearLayout.HORIZONTAL);
        durationButtons = new MaterialButton[DURATION_OPTIONS_MIN.length];
        for (int i = 0; i < DURATION_OPTIONS_MIN.length; i++) {
            final int mins = DURATION_OPTIONS_MIN[i];
            MaterialButton btn = UiFactory.createOutlinedButton(context, mins + "m", UiFactory.COLOR_PRIMARY);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            btn.setOnClickListener(v -> {
                selectedDurationMinutes = mins;
                refreshDurationButtons();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < DURATION_OPTIONS_MIN.length - 1) {
                p.setMarginEnd(UiFactory.dp(context, 6));
            }
            durationRow.addView(btn, p);
            durationButtons[i] = btn;
        }
        inner.addView(durationRow, UiFactory.matchWrapParams(context, 8));
        refreshDurationButtons();

        tvSelectedContactsSummary = UiFactory.createSubtitle(context, "Loading emergency contacts...");
        inner.addView(tvSelectedContactsSummary, UiFactory.matchWrapParams(context, 14));

        LinearLayout contactActions = new LinearLayout(context);
        contactActions.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton btnChooseContacts = UiFactory.createOutlinedButton(
                context, "Select Contacts", UiFactory.COLOR_PRIMARY);
        btnChooseContacts.setOnClickListener(v -> showContactSelectionDialog());
        LinearLayout.LayoutParams leftP = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        leftP.setMarginEnd(UiFactory.dp(context, 8));
        contactActions.addView(btnChooseContacts, leftP);

        MaterialButton btnManageContacts = UiFactory.createOutlinedButton(
                context, "Manage", UiFactory.COLOR_SECONDARY);
        btnManageContacts.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), EmergencyContactsActivity.class)));
        contactActions.addView(btnManageContacts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        inner.addView(contactActions, UiFactory.matchWrapParams(context, 8));

        LinearLayout shareRow = new LinearLayout(context);
        shareRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView tvShareLabel = UiFactory.createSubtitle(context, "Enable Live GPS Trip Sharing");
        tvShareLabel.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        shareRow.addView(tvShareLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        switchLiveSharing = new SwitchCompat(context);
        switchLiveSharing.setChecked(true);
        shareRow.addView(switchLiveSharing);
        inner.addView(shareRow, UiFactory.matchWrapParams(context, 14));

        LinearLayout autoSmsRow = new LinearLayout(context);
        autoSmsRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView tvAutoSmsLabel = UiFactory.createSubtitle(context, "Automatic SMS Sharing (Notify Contacts)");
        tvAutoSmsLabel.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        autoSmsRow.addView(tvAutoSmsLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        switchAutoSms = new SwitchCompat(context);
        switchAutoSms.setChecked(true);
        autoSmsRow.addView(switchAutoSms);
        inner.addView(autoSmsRow, UiFactory.matchWrapParams(context, 10));

        btnStartJourney = UiFactory.createPrimaryButton(context, "Start Safe Journey");
        btnStartJourney.setOnClickListener(v -> onStartJourneyClicked());
        inner.addView(btnStartJourney, UiFactory.matchWrapParams(context, 16));

        setupCard.addView(inner);
        rootCol.addView(setupCard, UiFactory.matchWrapParams(context, 16));
    }

    private void buildActiveCard(Context context, LinearLayout rootCol) {
        activeCard = UiFactory.createCard(context, 16);
        activeCard.setVisibility(View.GONE);
        LinearLayout inner = UiFactory.createVerticalContainer(context, 16);

        tvStatusBadge = new TextView(context);
        tvStatusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tvStatusBadge.setTypeface(null, Typeface.BOLD);
        inner.addView(tvStatusBadge);

        tvJourneyDetails = UiFactory.createSubtitle(context, "");
        tvJourneyDetails.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        tvJourneyDetails.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        inner.addView(tvJourneyDetails, UiFactory.matchWrapParams(context, 8));

        LinearLayout mapRow = new LinearLayout(context);
        mapRow.setOrientation(LinearLayout.HORIZONTAL);
        btnOpenMap = UiFactory.createOutlinedButton(context, "Open on Map", UiFactory.COLOR_PRIMARY);
        btnOpenMap.setOnClickListener(v -> {
            SafeJourney j = SafeJourneyManager.getInstance().getCurrentJourney();
            if (j != null && (j.getLatitude() != 0d || j.getLongitude() != 0d)) {
                String url = String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f",
                        j.getLatitude(), j.getLongitude());
                EmergencyNavigationHelper.openGoogleMapsUrl(requireContext(), url);
            }
        });
        LinearLayout.LayoutParams leftP = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        leftP.setMarginEnd(UiFactory.dp(context, 8));
        mapRow.addView(btnOpenMap, leftP);

        btnDirections = UiFactory.createOutlinedButton(context, "Directions", UiFactory.COLOR_SECONDARY);
        btnDirections.setOnClickListener(v -> {
            SafeJourney j = SafeJourneyManager.getInstance().getCurrentJourney();
            if (j != null && (j.getLatitude() != 0d || j.getLongitude() != 0d)) {
                EmergencyNavigationHelper.openGoogleMapsDirections(
                        requireContext(), j.getLatitude(), j.getLongitude());
            }
        });
        mapRow.addView(btnDirections, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        inner.addView(mapRow, UiFactory.matchWrapParams(context, 10));

        // Live sharing & automatic SMS section
        inner.addView(UiFactory.createSectionHeading(context, "Live Location & SMS Notifications"),
                UiFactory.matchWrapParams(context, 16));
        tvAutoSmsStatus = UiFactory.createSubtitle(context, "");
        tvAutoSmsStatus.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        inner.addView(tvAutoSmsStatus, UiFactory.matchWrapParams(context, 4));
        tvSmsNotificationStatus = UiFactory.createSubtitle(context, "");
        inner.addView(tvSmsNotificationStatus, UiFactory.matchWrapParams(context, 4));
        tvSharingStatus = UiFactory.createSubtitle(context, "");
        inner.addView(tvSharingStatus, UiFactory.matchWrapParams(context, 4));

        LinearLayout shareBtnRow = new LinearLayout(context);
        shareBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnShareJourney = UiFactory.createOutlinedButton(context, "Share Link (Fallback)", UiFactory.COLOR_PRIMARY);
        btnShareJourney.setOnClickListener(v -> shareCurrentJourney());
        LinearLayout.LayoutParams shareLeftP = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        shareLeftP.setMarginEnd(UiFactory.dp(context, 8));
        shareBtnRow.addView(btnShareJourney, shareLeftP);

        btnToggleSharing = UiFactory.createOutlinedButton(context, "Revoke Sharing", UiFactory.COLOR_SOS_RED);
        btnToggleSharing.setOnClickListener(v -> toggleSharingAccess());
        shareBtnRow.addView(btnToggleSharing, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        inner.addView(shareBtnRow, UiFactory.matchWrapParams(context, 8));

        // Check-in countdown section
        inner.addView(UiFactory.createSectionHeading(context, "Check-In Countdown"),
                UiFactory.matchWrapParams(context, 16));
        tvCountdown = new TextView(context);
        tvCountdown.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        tvCountdown.setTypeface(null, Typeface.BOLD);
        tvCountdown.setTextColor(UiFactory.COLOR_PRIMARY);
        inner.addView(tvCountdown, UiFactory.matchWrapParams(context, 4));

        tvCountdownWarning = UiFactory.createSubtitle(context, "");
        tvCountdownWarning.setTextColor(UiFactory.COLOR_SOS_RED);
        tvCountdownWarning.setTypeface(null, Typeface.BOLD);
        tvCountdownWarning.setVisibility(View.GONE);
        inner.addView(tvCountdownWarning, UiFactory.matchWrapParams(context, 4));

        LinearLayout checkInRow = new LinearLayout(context);
        checkInRow.setOrientation(LinearLayout.HORIZONTAL);
        btnCheckInSafe = UiFactory.createPrimaryButton(context, "I'm Safe");
        btnCheckInSafe.setOnClickListener(v -> performSafeCheckIn());
        LinearLayout.LayoutParams ciLeftP = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ciLeftP.setMarginEnd(UiFactory.dp(context, 8));
        checkInRow.addView(btnCheckInSafe, ciLeftP);

        btnExtendTimer = UiFactory.createOutlinedButton(context, "+15m Extend", UiFactory.COLOR_SECONDARY);
        btnExtendTimer.setOnClickListener(v -> extendCheckInTimer());
        checkInRow.addView(btnExtendTimer, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        inner.addView(checkInRow, UiFactory.matchWrapParams(context, 10));

        btnEscalateSos = UiFactory.createOutlinedButton(context, "Escalate to Emergency SOS", UiFactory.COLOR_SOS_RED);
        btnEscalateSos.setOnClickListener(v -> confirmEscalateToSos());
        inner.addView(btnEscalateSos, UiFactory.matchWrapParams(context, 8));

        // Trusted contacts summary
        inner.addView(UiFactory.createSectionHeading(context, "Trusted Contacts"),
                UiFactory.matchWrapParams(context, 16));
        tvTrustedContactsActive = UiFactory.createSubtitle(context, "");
        inner.addView(tvTrustedContactsActive, UiFactory.matchWrapParams(context, 4));

        // Arrival & End Journey
        btnConfirmArrival = UiFactory.createPrimaryButton(context, "Confirm Arrival");
        btnConfirmArrival.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF2E7D32));
        btnConfirmArrival.setOnClickListener(v -> confirmArrival());
        inner.addView(btnConfirmArrival, UiFactory.matchWrapParams(context, 16));

        btnEndJourney = UiFactory.createOutlinedButton(context, "End / Cancel Journey", UiFactory.COLOR_SOS_RED);
        btnEndJourney.setOnClickListener(v -> confirmEndJourney());
        inner.addView(btnEndJourney, UiFactory.matchWrapParams(context, 8));

        btnStartAnother = UiFactory.createPrimaryButton(context, "Start New Journey");
        btnStartAnother.setVisibility(View.GONE);
        btnStartAnother.setOnClickListener(v -> {
            SafeJourneyManager.getInstance().setCurrentJourney(null);
            renderJourney(null);
        });
        inner.addView(btnStartAnother, UiFactory.matchWrapParams(context, 12));

        activeCard.addView(inner);
        rootCol.addView(activeCard, UiFactory.matchWrapParams(context, 16));
    }

    private void refreshDurationButtons() {
        for (int i = 0; i < DURATION_OPTIONS_MIN.length; i++) {
            boolean selected = DURATION_OPTIONS_MIN[i] == selectedDurationMinutes;
            MaterialButton btn = durationButtons[i];
            if (selected) {
                btn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(UiFactory.COLOR_PRIMARY));
                btn.setTextColor(android.graphics.Color.WHITE);
            } else {
                btn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
                btn.setTextColor(UiFactory.COLOR_PRIMARY);
            }
        }
    }

    private void loadContacts() {
        contactRepository.getCurrentUserEmergencyContacts(new RepositoryCallback<List<EmergencyContact>>() {
            @Override
            public void onSuccess(List<EmergencyContact> contacts) {
                if (!isAdded()) {
                    return;
                }
                allContacts.clear();
                if (contacts != null) {
                    allContacts.addAll(contacts);
                }
                if (selectedContacts.isEmpty() && !allContacts.isEmpty()) {
                    selectedContacts.addAll(allContacts);
                }
                updateSelectedContactsSummary();
            }

            @Override
            public void onError(String errorMessage) {
                if (isAdded() && tvSelectedContactsSummary != null) {
                    tvSelectedContactsSummary.setText("Contacts unavailable: " + errorMessage);
                }
            }
        });
    }

    private void updateSelectedContactsSummary() {
        if (tvSelectedContactsSummary == null) {
            return;
        }
        if (allContacts.isEmpty()) {
            tvSelectedContactsSummary.setText("No emergency contacts saved yet. Tap Manage to add trusted contacts.");
        } else if (selectedContacts.isEmpty()) {
            tvSelectedContactsSummary.setText("0 of " + allContacts.size() + " trusted contacts selected.");
        } else {
            StringBuilder names = new StringBuilder();
            for (int i = 0; i < selectedContacts.size(); i++) {
                if (i > 0) {
                    names.append(", ");
                }
                names.append(selectedContacts.get(i).getName());
            }
            tvSelectedContactsSummary.setText("Trusted contacts (" + selectedContacts.size() + "): " + names);
        }
    }

    private void showContactSelectionDialog() {
        if (allContacts.isEmpty()) {
            Toast.makeText(requireContext(), "Add emergency contacts first.", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(requireContext(), EmergencyContactsActivity.class));
            return;
        }
        String[] labels = new String[allContacts.size()];
        boolean[] checked = new boolean[allContacts.size()];
        for (int i = 0; i < allContacts.size(); i++) {
            EmergencyContact c = allContacts.get(i);
            labels[i] = c.getName() + " (" + c.getPhoneNumber() + ")";
            checked[i] = isContactSelected(c);
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Select Trusted Contacts")
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Done", (dialog, which) -> {
                    selectedContacts.clear();
                    for (int i = 0; i < allContacts.size(); i++) {
                        if (checked[i]) {
                            selectedContacts.add(allContacts.get(i));
                        }
                    }
                    updateSelectedContactsSummary();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private boolean isContactSelected(EmergencyContact candidate) {
        for (EmergencyContact c : selectedContacts) {
            if (c.getId() != null && c.getId().equals(candidate.getId())) {
                return true;
            }
        }
        return false;
    }

    private void onStartJourneyClicked() {
        String destination = UiFactory.readInput(tilDestination).trim();
        if (destination.isEmpty()) {
            tilDestination.setError("Enter your destination");
            return;
        }
        tilDestination.setError(null);

        if (SessionManager.getCurrentUserId(requireContext()) == null) {
            Toast.makeText(requireContext(), "Please sign in to start a Safe Journey.", Toast.LENGTH_LONG).show();
            return;
        }

        boolean autoSmsRequested = switchAutoSms != null && switchAutoSms.isChecked();
        boolean sharingRequested = switchLiveSharing != null && switchLiveSharing.isChecked();
        if (autoSmsRequested && sharingRequested && !selectedContacts.isEmpty()
                && !SosSmsHelper.hasSmsPermission(requireContext())) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("SMS Permission for Automatic Sharing")
                    .setMessage("SafeHer needs SMS permission to automatically send your live journey "
                            + "tracking link to your selected trusted contacts when you start a journey.\n\n"
                            + "If you decline, you can still share the link manually using Share Link.")
                    .setPositiveButton("Grant SMS Permission", (d, w) -> {
                        pendingStartAfterSmsPermission = true;
                        smsPermissionLauncher.launch(Manifest.permission.SEND_SMS);
                    })
                    .setNegativeButton("Start Without Auto-SMS", (d, w) -> {
                        if (switchAutoSms != null) {
                            switchAutoSms.setChecked(false);
                        }
                        continueStartAfterSmsCheck();
                    })
                    .show();
            return;
        }
        continueStartAfterSmsCheck();
    }

    private void continueStartAfterSmsCheck() {
        if (!SosLocationHelper.hasLocationPermission(requireContext())) {
            pendingStartAfterPermission = true;
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
            return;
        }
        beginJourneyFlow();
    }

    private void beginJourneyFlow() {
        Context context = requireContext();
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm != null && !LocationManagerCompat.isLocationEnabled(lm)) {
            new MaterialAlertDialogBuilder(context)
                    .setTitle("Device Location Disabled")
                    .setMessage("GPS / Location Services are turned off. Turn on Location for live trip tracking, "
                            + "or start with the check-in timer only.")
                    .setPositiveButton("Location Settings", (d, w) ->
                            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                    .setNeutralButton("Start Timer Only", (d, w) ->
                            createAndSaveJourney(SosLocationHelper.LocationResult.unavailable("Device GPS disabled")))
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }

        btnStartJourney.setEnabled(false);
        btnStartJourney.setText("Starting Safe Journey...");
        SosLocationHelper.fetchCurrentLocation(context, INITIAL_FIX_TIMEOUT_MS, result -> {
            if (!isAdded()) {
                return;
            }
            createAndSaveJourney(result);
        });
    }

    private void createAndSaveJourney(SosLocationHelper.LocationResult locationResult) {
        Context context = requireContext();
        String uid = SessionManager.getCurrentUserId(context);
        String fallbackName = SessionManager.getCurrentUserDisplayName(context);

        UserRepository.getInstance(context).getCurrentUserProfile(new RepositoryCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile profile) {
                if (!isAdded()) {
                    return;
                }
                String resolvedName = (profile != null && profile.getFullName() != null
                        && !profile.getFullName().trim().isEmpty())
                        ? profile.getFullName().trim()
                        : fallbackName;
                persistAndLaunchJourney(uid, resolvedName, locationResult);
            }

            @Override
            public void onError(String errorMessage) {
                if (!isAdded()) {
                    return;
                }
                persistAndLaunchJourney(uid, fallbackName, locationResult);
            }
        });
    }

    private void persistAndLaunchJourney(String uid, String ownerName,
                                         SosLocationHelper.LocationResult locationResult) {
        Context context = requireContext();
        String destination = UiFactory.readInput(tilDestination).trim();
        boolean sharingEnabled = switchLiveSharing != null && switchLiveSharing.isChecked();
        boolean autoSmsRequested = switchAutoSms != null && switchAutoSms.isChecked();
        long now = System.currentTimeMillis();

        SafeJourney journey = SafeJourneyManager.createNewJourney(
                uid, ownerName, destination, selectedDurationMinutes, sharingEnabled, selectedContacts, now);
        if (locationResult != null && locationResult.isAvailable()) {
            journey.setLatitude(locationResult.getLatitude());
            journey.setLongitude(locationResult.getLongitude());
            journey.setAccuracyMeters(locationResult.getAccuracyMeters());
            journey.setProvider(locationResult.getProvider());
        } else if (locationResult != null) {
            SafeJourneyManager.getInstance().setLastLocationError(locationResult.getUnavailableReason());
        }

        journeyRepository.startJourney(journey, new RepositoryCallback<SafeJourney>() {
            @Override
            public void onSuccess(SafeJourney saved) {
                if (!isAdded()) {
                    return;
                }
                btnStartJourney.setEnabled(true);
                btnStartJourney.setText("Start Safe Journey");
                SafeJourneyManager.getInstance().setLastSyncError("");
                SafeJourneyManager.getInstance().setAutoSmsEnabledForCurrent(autoSmsRequested);
                SafeJourneyManager.getInstance().setCurrentJourney(saved);
                if (SosLocationHelper.hasLocationPermission(requireContext())) {
                    SafeJourneyTrackingService.startTracking(requireContext());
                }
                dispatchStartSmsIfEnabled(saved, autoSmsRequested);
                Toast.makeText(requireContext(), "Safe Journey started!", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String errorMessage) {
                if (!isAdded()) {
                    return;
                }
                btnStartJourney.setEnabled(true);
                btnStartJourney.setText("Start Safe Journey");
                Toast.makeText(requireContext(), "Could not start journey: " + errorMessage, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void dispatchStartSmsIfEnabled(SafeJourney saved, boolean autoSmsRequested) {
        if (!saved.isSharingEnabled()) {
            SafeJourneyManager.getInstance().setSmsDispatchResult("Live sharing is disabled.", 0);
            return;
        }
        if (saved.getSelectedContactPhones() == null || saved.getSelectedContactPhones().isEmpty()) {
            SafeJourneyManager.getInstance().setSmsDispatchResult("No trusted contacts selected.", 0);
            return;
        }
        if (!autoSmsRequested) {
            SafeJourneyManager.getInstance().setSmsDispatchResult(
                    "Automatic SMS disabled. Use Share Link (Fallback) to notify contacts.", 0);
            return;
        }
        if (!SafeJourneyManager.getInstance().claimStartSmsDispatch(saved.getJourneyId())) {
            return;
        }
        String smsBody = SafeJourneyManager.buildShareMessage(saved, resolveFirebaseProjectId());
        SafeJourneySmsHelper.sendJourneySms(requireContext(), saved.getSelectedContactPhones(), smsBody, summary -> {
            if (!isAdded()) {
                return;
            }
            int count = summary.getDeliveredCount() > 0
                    ? summary.getDeliveredCount()
                    : summary.getSubmittedCount();
            SafeJourneyManager.getInstance().setSmsDispatchResult(summary.getStatusMessage(), count);
        });
    }

    private String resolveFirebaseProjectId() {
        try {
            return FirebaseApp.getInstance().getOptions().getProjectId();
        } catch (Exception e) {
            return "";
        }
    }

    private void shareCurrentJourney() {
        SafeJourney journey = SafeJourneyManager.getInstance().getCurrentJourney();
        if (journey == null) {
            return;
        }
        if (!journey.isSharingEnabled()) {
            Toast.makeText(requireContext(), "Live sharing is currently disabled. Enable it first.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_TEXT,
                SafeJourneyManager.buildShareMessage(journey, resolveFirebaseProjectId()));
        startActivity(Intent.createChooser(sendIntent, "Share Safe Journey"));
    }

    private void toggleSharingAccess() {
        SafeJourney journey = SafeJourneyManager.getInstance().getCurrentJourney();
        if (journey == null || !journey.isOngoing()) {
            return;
        }
        boolean nextState = !journey.isSharingEnabled();
        long now = System.currentTimeMillis();
        journeyRepository.setSharingEnabled(journey, nextState, now, new RepositoryCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                if (!isAdded()) {
                    return;
                }
                journey.setSharingEnabled(nextState);
                journey.setUpdatedAt(now);
                SafeJourneyManager.getInstance().notifyJourneyUpdated();
                Toast.makeText(requireContext(),
                        nextState ? "Live sharing enabled." : "Sharing access revoked for viewers.",
                        Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String errorMessage) {
                if (isAdded()) {
                    Toast.makeText(requireContext(), "Failed to update sharing: " + errorMessage, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void performSafeCheckIn() {
        SafeJourney journey = SafeJourneyManager.getInstance().getCurrentJourney();
        if (journey == null || !journey.isOngoing()) {
            return;
        }
        long now = System.currentTimeMillis();
        long durationMs = Math.max(1, journey.getCheckInDurationMinutes()) * 60L * 1000L;
        long nextCheckInAt = now + durationMs;
        long expiresAt = SafeJourneyManager.computeExpiryTimestamp(now, journey.getCheckInDurationMinutes());

        journeyRepository.checkInSafe(
                journey.getJourneyId(),
                journey.getShareToken(),
                journey.isSharingEnabled(),
                nextCheckInAt,
                expiresAt,
                now,
                new RepositoryCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        if (!isAdded()) {
                            return;
                        }
                        journey.setStatus(SafeJourney.STATUS_ACTIVE);
                        journey.setLastCheckInAt(now);
                        journey.setNextCheckInAt(nextCheckInAt);
                        journey.setExpiresAt(expiresAt);
                        journey.setUpdatedAt(now);
                        SafeJourneyManager.getInstance().notifyJourneyUpdated();
                        Toast.makeText(requireContext(), "Checked in safe! Timer reset.", Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onError(String errorMessage) {
                        if (isAdded()) {
                            Toast.makeText(requireContext(), "Check-in sync failed: " + errorMessage, Toast.LENGTH_LONG).show();
                        }
                    }
                });
    }

    private void extendCheckInTimer() {
        SafeJourney journey = SafeJourneyManager.getInstance().getCurrentJourney();
        if (journey == null || !journey.isOngoing()) {
            return;
        }
        long now = System.currentTimeMillis();
        long base = Math.max(now, journey.getNextCheckInAt());
        long nextCheckInAt = base + 15L * 60L * 1000L;
        long expiresAt = Math.max(journey.getExpiresAt(), nextCheckInAt + 60L * 60L * 1000L);

        journeyRepository.checkInSafe(
                journey.getJourneyId(),
                journey.getShareToken(),
                journey.isSharingEnabled(),
                nextCheckInAt,
                expiresAt,
                now,
                new RepositoryCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        if (!isAdded()) {
                            return;
                        }
                        journey.setStatus(SafeJourney.STATUS_ACTIVE);
                        journey.setNextCheckInAt(nextCheckInAt);
                        journey.setExpiresAt(expiresAt);
                        journey.setUpdatedAt(now);
                        SafeJourneyManager.getInstance().notifyJourneyUpdated();
                        Toast.makeText(requireContext(), "Check-in timer extended by 15 minutes.", Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onError(String errorMessage) {
                        if (isAdded()) {
                            Toast.makeText(requireContext(), "Failed to extend timer: " + errorMessage, Toast.LENGTH_LONG).show();
                        }
                    }
                });
    }

    private void confirmEscalateToSos() {
        if (SosSessionManager.getInstance().isDispatchLocked()) {
            Toast.makeText(requireContext(), "An SOS dispatch is already in progress.", Toast.LENGTH_SHORT).show();
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Escalate Journey to Emergency SOS?")
                .setMessage("This will trigger SafeHer's emergency SOS alert and notify your emergency contacts with your current location.")
                .setPositiveButton("Trigger SOS", (d, w) -> escalateToSos())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void escalateToSos() {
        DistressSosHelper.loadContactsForAutoSos(requireContext(), new DistressSosHelper.DispatchListener() {
            @Override
            public void onContactsLoaded(List<EmergencyContact> contacts) {
                if (!isAdded()) {
                    return;
                }
                DistressSosHelper.dispatchSos(requireContext(), contacts, true,
                        "Safe Journey Check-In Escalation", new DistressSosHelper.DispatchListener() {
                            @Override
                            public void onContactsLoaded(List<EmergencyContact> c) {
                            }

                            @Override
                            public void onNoEmergencyContacts() {
                            }

                            @Override
                            public void onContactsLoadFailed(String errorMessage) {
                            }

                            @Override
                            public void onAlreadyInProgress() {
                                if (isAdded()) {
                                    Toast.makeText(requireContext(), "SOS already in progress.", Toast.LENGTH_SHORT).show();
                                }
                            }

                            @Override
                            public void onProgressUpdate(String message) {
                            }

                            @Override
                            public void onFinished(SosSessionManager.SosSessionState session) {
                                if (isAdded()) {
                                    startActivity(new Intent(requireContext(), SosResultActivity.class));
                                }
                            }
                        });
            }

            @Override
            public void onNoEmergencyContacts() {
                if (isAdded()) {
                    Toast.makeText(requireContext(), "Add emergency contacts first.", Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onContactsLoadFailed(String errorMessage) {
                if (isAdded()) {
                    Toast.makeText(requireContext(), "Failed to load contacts: " + errorMessage, Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onAlreadyInProgress() {
                if (isAdded()) {
                    Toast.makeText(requireContext(), "SOS dispatch already in progress.", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onProgressUpdate(String message) {
            }

            @Override
            public void onFinished(SosSessionManager.SosSessionState session) {
            }
        });
    }

    private void confirmArrival() {
        SafeJourney journey = SafeJourneyManager.getInstance().getCurrentJourney();
        if (journey == null || !journey.isOngoing()) {
            return;
        }
        completeJourneyWithStatus(journey, SafeJourney.STATUS_ARRIVED, true);
    }

    private void confirmEndJourney() {
        SafeJourney journey = SafeJourneyManager.getInstance().getCurrentJourney();
        if (journey == null || !journey.isOngoing()) {
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("End Safe Journey?")
                .setMessage("This will stop live GPS tracking and revoke sharing access for viewers.")
                .setPositiveButton("End Journey", (d, w) ->
                        completeJourneyWithStatus(journey, SafeJourney.STATUS_ENDED, false))
                .setNeutralButton("Cancel Journey", (d, w) ->
                        completeJourneyWithStatus(journey, SafeJourney.STATUS_CANCELLED, false))
                .setNegativeButton("Keep Active", null)
                .show();
    }

    private void completeJourneyWithStatus(SafeJourney journey, String finalStatus, boolean offerArrivalNotify) {
        long now = System.currentTimeMillis();
        SafeJourneyTrackingService.stopTracking(requireContext());
        journeyRepository.completeJourney(
                journey.getJourneyId(),
                journey.getShareToken(),
                finalStatus,
                now,
                new RepositoryCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        if (!isAdded()) {
                            return;
                        }
                        journey.setStatus(finalStatus);
                        journey.setSharingEnabled(false);
                        journey.setEndedAt(now);
                        journey.setUpdatedAt(now);
                        SafeJourneyManager.getInstance().notifyJourneyUpdated();
                        if (offerArrivalNotify) {
                            dispatchArrivalSmsAutomatically(journey);
                        } else {
                            Toast.makeText(requireContext(), "Journey " + finalStatus + ". Sharing revoked.", Toast.LENGTH_SHORT).show();
                        }
                    }

                    @Override
                    public void onError(String errorMessage) {
                        if (isAdded()) {
                            Toast.makeText(requireContext(), "Failed to update journey: " + errorMessage, Toast.LENGTH_LONG).show();
                        }
                    }
                });
    }

    private void dispatchArrivalSmsAutomatically(SafeJourney journey) {
        String message = SafeJourneyManager.buildArrivalMessage(journey);
        List<String> phones = journey.getSelectedContactPhones();
        if (phones == null || phones.isEmpty()) {
            Toast.makeText(requireContext(), "Arrived safely! Sharing access revoked.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!SafeJourneyManager.getInstance().claimArrivalSmsDispatch(journey.getJourneyId())) {
            return;
        }
        if (SosSmsHelper.hasSmsPermission(requireContext()) && SosSmsHelper.hasTelephonyHardware(requireContext())) {
            SafeJourneySmsHelper.sendJourneySms(requireContext(), phones, message, summary -> {
                if (!isAdded()) {
                    return;
                }
                int count = summary.getDeliveredCount() > 0
                        ? summary.getDeliveredCount()
                        : summary.getSubmittedCount();
                SafeJourneyManager.getInstance().setSmsDispatchResult(
                        "Arrival: " + summary.getStatusMessage(), count);
            });
            Toast.makeText(requireContext(), "Arrived safely! Sending arrival SMS to contacts.", Toast.LENGTH_SHORT).show();
        } else {
            SafeJourneyManager.getInstance().setSmsDispatchResult(
                    "Arrival recorded; SMS unavailable — use Share Update if needed.", 0);
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Arrived Safely!")
                    .setMessage("Your journey is marked ARRIVED and live location sharing has been revoked.\n\n"
                            + "Automatic arrival SMS could not be sent (SMS permission or SIM unavailable). "
                            + "Notify contacts manually?")
                    .setPositiveButton("Open SMS App", (d, w) -> sendArrivalSmsOrFallback(phones, message))
                    .setNeutralButton("Share Update", (d, w) -> {
                        Intent sendIntent = new Intent(Intent.ACTION_SEND);
                        sendIntent.setType("text/plain");
                        sendIntent.putExtra(Intent.EXTRA_TEXT, message);
                        startActivity(Intent.createChooser(sendIntent, "Send Arrival Notification"));
                    })
                    .setNegativeButton("Done", null)
                    .show();
        }
    }

    private void sendArrivalSmsOrFallback(List<String> phones, String message) {
        if (phones == null || phones.isEmpty()) {
            Toast.makeText(requireContext(), "No trusted contact phone numbers selected.", Toast.LENGTH_SHORT).show();
            return;
        }
        Context context = requireContext();
        if (SosSmsHelper.hasSmsPermission(context) && SosSmsHelper.hasTelephonyHardware(context)) {
            try {
                SmsManager smsManager = context.getSystemService(SmsManager.class);
                if (smsManager != null) {
                    for (String phone : phones) {
                        smsManager.sendTextMessage(phone, null, message, null, null);
                    }
                    Toast.makeText(context, "Arrival SMS sent to " + phones.size() + " contact(s).", Toast.LENGTH_SHORT).show();
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        String joined = android.text.TextUtils.join(";", phones);
        Intent smsIntent = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + joined));
        smsIntent.putExtra("sms_body", message);
        try {
            startActivity(smsIntent);
        } catch (Exception e) {
            Toast.makeText(context, "No SMS app available.", Toast.LENGTH_SHORT).show();
        }
    }

    private void renderJourney(@Nullable SafeJourney journey) {
        if (!isAdded() || setupCard == null || activeCard == null) {
            return;
        }
        if (journey == null) {
            setupCard.setVisibility(View.VISIBLE);
            activeCard.setVisibility(View.GONE);
            uiHandler.removeCallbacks(countdownTicker);
            return;
        }

        setupCard.setVisibility(View.GONE);
        activeCard.setVisibility(View.VISIBLE);

        boolean ongoing = journey.isOngoing();
        String status = journey.getStatus() != null ? journey.getStatus() : SafeJourney.STATUS_ACTIVE;
        if (SafeJourney.STATUS_ARRIVED.equals(status)) {
            tvStatusBadge.setTextColor(0xFF2E7D32);
            tvStatusBadge.setText("JOURNEY COMPLETED — ARRIVED SAFELY");
        } else if (SafeJourney.STATUS_OVERDUE.equals(status)) {
            tvStatusBadge.setTextColor(UiFactory.COLOR_SOS_RED);
            tvStatusBadge.setText("CHECK-IN OVERDUE");
        } else if (ongoing) {
            tvStatusBadge.setTextColor(UiFactory.COLOR_SECONDARY);
            tvStatusBadge.setText("SAFE JOURNEY ACTIVE");
        } else {
            tvStatusBadge.setTextColor(UiFactory.COLOR_TEXT_SECONDARY);
            tvStatusBadge.setText("JOURNEY " + status);
        }

        boolean hasCoords = journey.getLatitude() != 0d || journey.getLongitude() != 0d;
        StringBuilder details = new StringBuilder();
        details.append("Destination: ").append(journey.getDestination()).append("\n");
        details.append("Journey ID: ").append(journey.getJourneyId()).append("\n");
        if (hasCoords) {
            details.append(String.format(Locale.US, "Current GPS: %.6f, %.6f\n",
                    journey.getLatitude(), journey.getLongitude()));
            if (journey.getAccuracyMeters() > 0f) {
                details.append("Accuracy: ~").append(Math.round(journey.getAccuracyMeters())).append("m\n");
            }
        } else {
            details.append("Current GPS: Waiting for location fix...\n");
        }
        details.append("Last Updated: ").append(EmergencyNavigationHelper.formatTimestamp(journey.getUpdatedAt()));
        String locErr = SafeJourneyManager.getInstance().getLastLocationError();
        if (!locErr.isEmpty() && ongoing) {
            details.append("\nLocation Note: ").append(locErr);
        }
        String syncErr = SafeJourneyManager.getInstance().getLastSyncError();
        if (!syncErr.isEmpty() && ongoing) {
            details.append("\nCloud Sync Note: ").append(syncErr);
        }
        tvJourneyDetails.setText(details.toString());

        btnOpenMap.setEnabled(hasCoords);
        btnDirections.setEnabled(hasCoords);

        boolean autoSmsEnabled = SafeJourneyManager.getInstance().isAutoSmsEnabledForCurrent();
        int totalContacts = journey.getSelectedContactPhones() != null
                ? journey.getSelectedContactPhones().size() : 0;
        int notifiedCount = SafeJourneyManager.getInstance().getLastSmsNotifiedCount();
        String smsStatus = SafeJourneyManager.getInstance().getLastSmsStatus();

        tvAutoSmsStatus.setText("Automatic SMS Sharing: " + (autoSmsEnabled ? "Enabled" : "Disabled"));
        if (smsStatus.isEmpty()) {
            tvSmsNotificationStatus.setText("Contacts Notified: " + notifiedCount + "/" + totalContacts);
        } else {
            tvSmsNotificationStatus.setText("Notification Status: " + smsStatus
                    + " (Notified: " + notifiedCount + "/" + totalContacts + ")");
        }

        if (ongoing) {
            tvSharingStatus.setText(journey.isSharingEnabled()
                    ? "Live Location Sharing: ACTIVE (Encrypted share link active)"
                    : "Live Location Sharing: PAUSED / REVOKED");
            btnToggleSharing.setText(journey.isSharingEnabled() ? "Revoke Sharing" : "Enable Sharing");
            btnShareJourney.setEnabled(journey.isSharingEnabled());
        } else {
            tvSharingStatus.setText("Live Location Sharing: REVOKED — journey has ended.");
            btnShareJourney.setEnabled(false);
        }

        btnShareJourney.setVisibility(ongoing ? View.VISIBLE : View.GONE);
        btnToggleSharing.setVisibility(ongoing ? View.VISIBLE : View.GONE);
        btnCheckInSafe.setVisibility(ongoing ? View.VISIBLE : View.GONE);
        btnExtendTimer.setVisibility(ongoing ? View.VISIBLE : View.GONE);
        btnEscalateSos.setVisibility(ongoing ? View.VISIBLE : View.GONE);
        btnConfirmArrival.setVisibility(ongoing ? View.VISIBLE : View.GONE);
        btnEndJourney.setVisibility(ongoing ? View.VISIBLE : View.GONE);
        btnStartAnother.setVisibility(ongoing ? View.GONE : View.VISIBLE);

        List<String> names = journey.getSelectedContactNames();
        if (names == null || names.isEmpty()) {
            tvTrustedContactsActive.setText("No trusted contacts attached to this journey.");
        } else {
            tvTrustedContactsActive.setText(android.text.TextUtils.join(", ", names));
        }

        updateCountdownUi(journey);
        uiHandler.removeCallbacks(countdownTicker);
        if (ongoing) {
            uiHandler.post(countdownTicker);
        }
    }

    private void updateCountdownUi(@Nullable SafeJourney journey) {
        if (!isAdded() || tvCountdown == null || tvCountdownWarning == null) {
            return;
        }
        if (journey == null || !journey.isOngoing()) {
            tvCountdown.setText("--:--");
            tvCountdownWarning.setVisibility(View.GONE);
            return;
        }
        long now = System.currentTimeMillis();
        long remaining = SafeJourneyManager.getRemainingCheckInMs(journey, now);
        tvCountdown.setText(SafeJourneyManager.formatCountdown(remaining));

        if (SafeJourneyManager.isCheckInOverdue(journey, now)) {
            tvCountdown.setTextColor(UiFactory.COLOR_SOS_RED);
            tvCountdownWarning.setText("CHECK-IN OVERDUE! Tap 'I'm Safe' or escalate to SOS.");
            tvCountdownWarning.setVisibility(View.VISIBLE);
        } else if (SafeJourneyManager.isCheckInWarningDue(journey, now)) {
            tvCountdown.setTextColor(0xFFE65100);
            tvCountdownWarning.setText("Check-in due soon! Please confirm you are safe.");
            tvCountdownWarning.setVisibility(View.VISIBLE);
        } else {
            tvCountdown.setTextColor(UiFactory.COLOR_PRIMARY);
            tvCountdownWarning.setVisibility(View.GONE);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        SafeJourneyManager.getInstance().addListener(this);
        loadContacts();
        SafeJourney current = SafeJourneyManager.getInstance().getCurrentJourney();
        if (current == null && SessionManager.getCurrentUserId(requireContext()) != null) {
            journeyRepository.loadLatestOngoingJourney(new RepositoryCallback<SafeJourney>() {
                @Override
                public void onSuccess(SafeJourney loaded) {
                    if (isAdded() && loaded != null && SafeJourneyManager.getInstance().getCurrentJourney() == null) {
                        SafeJourneyManager.getInstance().setCurrentJourney(loaded);
                    }
                }

                @Override
                public void onError(String errorMessage) {
                }
            });
        }
        renderJourney(SafeJourneyManager.getInstance().getCurrentJourney());
    }

    @Override
    public void onStop() {
        SafeJourneyManager.getInstance().removeListener(this);
        uiHandler.removeCallbacks(countdownTicker);
        super.onStop();
    }

    @Override
    public void onJourneyUpdated(SafeJourney journey) {
        if (isAdded()) {
            uiHandler.post(() -> renderJourney(journey));
        }
    }
}

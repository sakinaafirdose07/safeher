package com.example.safeher.fragments;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.example.safeher.MainActivity;
import com.example.safeher.R;
import com.example.safeher.activities.EmergencyContactsActivity;
import com.example.safeher.models.EmergencyContact;
import com.example.safeher.models.UserProfile;
import com.example.safeher.repositories.EmergencyContactRepository;
import com.example.safeher.repositories.RepositoryCallback;
import com.example.safeher.repositories.UserRepository;
import com.example.safeher.utils.SessionManager;
import com.example.safeher.utils.UiFactory;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/**
 * Programmatic Java Home Dashboard with personalized welcome message,
 * UI-only SOS button, and navigation to all SafeHer sections.
 */
public class HomeFragment extends Fragment {

    private TextView tvWelcome;
    private TextView tvSosContactsSummary;

    private UserRepository userRepository;
    private EmergencyContactRepository contactRepository;
    private int savedContactsCount = 0;
    private static final long SOS_COUNTDOWN_MS = 5000L;
    private static final long SOS_COUNTDOWN_INTERVAL_MS = 500L;
    private CountDownTimer sosCountDownTimer;
    private AlertDialog sosConfirmationDialog;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Context context = requireContext();
        userRepository = UserRepository.getInstance(context);
        contactRepository = EmergencyContactRepository.getInstance(context);

        LinearLayout rootCol = UiFactory.createVerticalContainer(context, 20);

        tvWelcome = UiFactory.createTitle(context, "Welcome to SafeHer");
        rootCol.addView(tvWelcome);

        TextView subtitle = UiFactory.createSubtitle(context, "Your personal safety hub is ready");
        rootCol.addView(subtitle, UiFactory.matchWrapParams(context, 4));

        // SOS Card (UI Only; actual alert logic belongs to Member 2)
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
                "Tap SOS to open confirmation and a 5-second cancelable countdown.");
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
                "Nearby Help", "Police & safe zones (Member 3 module)",
                v -> switchTab(MainActivity.NAV_SAFETY));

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
    public void onResume() {
        super.onResume();
        loadDashboardData();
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
            tvWelcome.setText("Welcome, " + fullName.trim());
        } else {
            tvWelcome.setText("Welcome to SafeHer");
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        cancelSosCountdown();
        if (sosConfirmationDialog != null && sosConfirmationDialog.isShowing()) {
            sosConfirmationDialog.dismiss();
        }
        sosConfirmationDialog = null;
    }

    private void startSosConfirmationFlow() {
        if (!isAdded() || (sosConfirmationDialog != null && sosConfirmationDialog.isShowing())) {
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
                    cancelSosCountdown();
                    dialog.dismiss();
                    triggerSosProcess(contacts);
                });

                startSosCountdown(dialog, tvCountdownNumber, tvCountdownMessage, contacts);
            }

            @Override
            public void onError(String errorMessage) {
                if (!isAdded() || !dialog.isShowing()) {
                    return;
                }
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
                                   TextView tvCountdownMessage, List<EmergencyContact> contacts) {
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
                dialog.dismiss();
                triggerSosProcess(contacts);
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

    private void triggerSosProcess(List<EmergencyContact> contacts) {
        if (!isAdded()) {
            return;
        }
        String message = "SOS countdown completed and confirmed.\n\n"
                + "Emergency contacts retrieved (" + contacts.size() + "):\n"
                + buildContactListText(contacts)
                + "\nNote: SMS and live GPS location dispatch will be added in the next milestones.";

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("SOS Process Triggered")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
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

    private String buildContactListText(List<EmergencyContact> contacts) {
        StringBuilder sb = new StringBuilder();
        for (EmergencyContact contact : contacts) {
            String name = contact.getName() != null && !contact.getName().trim().isEmpty()
                    ? contact.getName().trim() : "Unnamed contact";
            String phone = contact.getPhoneNumber() != null && !contact.getPhoneNumber().trim().isEmpty()
                    ? contact.getPhoneNumber().trim() : "No phone number";
            sb.append("• ")
                    .append(name)
                    .append(" (")
                    .append(phone)
                    .append(")\n");
        }
        return sb.toString();
    }

    private void switchTab(int menuItemId) {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).navigateToTab(menuItemId);
        }
    }
}

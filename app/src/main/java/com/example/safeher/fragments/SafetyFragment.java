package com.example.safeher.fragments;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;


import androidx.activity.OnBackPressedCallback;


import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.safeher.R;
import com.example.safeher.activities.DistressDetectionActivity;
import com.example.safeher.activities.EmergencyContactsActivity;
import com.example.safeher.activities.FakeCallSetupActivity;
import com.example.safeher.activities.LiveSosViewerActivity;
import com.example.safeher.activities.NearbyPoliceActivity;
import com.example.safeher.activities.SosResultActivity;
import com.example.safeher.activities.VoiceSosActivity;
import com.example.safeher.models.EmergencyContact;
import com.example.safeher.repositories.EmergencyContactRepository;
import com.example.safeher.repositories.RepositoryCallback;
import com.example.safeher.utils.FirebaseConfig;
import com.example.safeher.utils.SosSessionManager;
import com.example.safeher.utils.UiFactory;
import com.google.android.material.card.MaterialCardView;

import java.util.List;

/**
 * Programmatic Java Safety & Settings screen with Emergency Contacts access,
 * Nearby Help (Member 3) & SOS (Member 2) placeholders, and Firebase status.
 */
public class SafetyFragment extends Fragment {

    private TextView tvContactsSubtitle;
    private TextView tvFirebaseStatus;
    private EmergencyContactRepository contactRepository;
    private ScrollView scrollRoot;
    private FrameLayout chatbotContainer;
    private OnBackPressedCallback chatbotBackCallback;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Context context = requireContext();
        contactRepository = EmergencyContactRepository.getInstance(context);

        LinearLayout rootCol = UiFactory.createVerticalContainer(context, 20);
        rootCol.addView(UiFactory.createTitle(context, "Safety & Settings"));
        rootCol.addView(UiFactory.createSubtitle(context,
                        "Emergency contacts, safety preferences, and upcoming modules"),
                UiFactory.matchWrapParams(context, 4));

        // Emergency Contacts shortcut
        MaterialCardView contactsCard = UiFactory.createActionCard(
                context, R.drawable.ic_contacts, UiFactory.COLOR_PRIMARY,
                "My Emergency Contacts", "Manage trusted contacts for alerts",
                v -> startActivity(new Intent(requireContext(), EmergencyContactsActivity.class)));
        tvContactsSubtitle = findSubtitleTextView(contactsCard);
        rootCol.addView(contactsCard, UiFactory.matchWrapParams(context, 18));

        // Nearby Help module (reused for live police station discovery & 112)
        MaterialCardView nearbyCard = UiFactory.createActionCard(
                context, R.drawable.ic_location, UiFactory.COLOR_SECONDARY,
                "Nearby Help — Police & 112",
                "Find nearest police stations, directions, phone & 112 help",
                v -> startActivity(new Intent(requireContext(), NearbyPoliceActivity.class)));
        rootCol.addView(nearbyCard, UiFactory.matchWrapParams(context, 12));

        // Distress Detection module (Member 3 - Step 7)
        MaterialCardView distressCard = UiFactory.createActionCard(
                context, R.drawable.ic_shield, UiFactory.COLOR_SOS_RED,
                "Distress Detection",
                "Foreground fall & shake monitoring with SOS countdown",
                v -> startActivity(new Intent(requireContext(), DistressDetectionActivity.class)));
        rootCol.addView(distressCard, UiFactory.matchWrapParams(context, 12));

        // Voice-Activated SOS module
        MaterialCardView voiceSosCard = UiFactory.createActionCard(
                context, R.drawable.ic_shield, UiFactory.COLOR_SOS_RED,
                "Voice-Activated SOS",
                "Foreground speech recognition to trigger emergency SOS",
                v -> startActivity(new Intent(requireContext(), VoiceSosActivity.class)));
        rootCol.addView(voiceSosCard, UiFactory.matchWrapParams(context, 12));

        // Fake Call Assistance module (Member 3 - Step 10)
        MaterialCardView fakeCallCard = UiFactory.createActionCard(
                context, R.drawable.ic_person, UiFactory.COLOR_PRIMARY,
                "Fake Call Assistance",
                "Simulate an incoming call to exit unsafe situations",
                v -> startActivity(new Intent(requireContext(), FakeCallSetupActivity.class)));
        rootCol.addView(fakeCallCard, UiFactory.matchWrapParams(context, 12));

        // Vehicle Verification module (Offline Demo)
        MaterialCardView vehicleVerifyCard = UiFactory.createActionCard(
                context, R.drawable.ic_shield, UiFactory.COLOR_SECONDARY,
                "Vehicle Verification (Demo)",
                "Check sample vehicle registration records offline",
                v -> startActivity(new Intent(requireContext(), com.example.safeher.activities.VehicleVerificationActivity.class)));
        rootCol.addView(vehicleVerifyCard, UiFactory.matchWrapParams(context, 12));

        // Track Live SOS Location (contact-facing screen)
        MaterialCardView liveTrackerCard = UiFactory.createActionCard(
                context, R.drawable.ic_shield, UiFactory.COLOR_SOS_RED,
                "Track Shared Live SOS",
                "Enter a Session ID & Share Code to follow a contact's live location",
                v -> startActivity(new Intent(requireContext(), LiveSosViewerActivity.class)));
        rootCol.addView(liveTrackerCard, UiFactory.matchWrapParams(context, 12));

        // Latest SOS Session Status shortcut
        MaterialCardView sosStatusCard = UiFactory.createActionCard(
                context, R.drawable.ic_contacts, UiFactory.COLOR_PRIMARY,
                "Latest SOS Status & Summary",
                "View per-contact SMS status, Cloud Log & live sharing controls",
                v -> {
                    if (SosSessionManager.getInstance().getCurrentSession() != null) {
                        startActivity(new Intent(requireContext(), SosResultActivity.class));
                    } else {
                        android.widget.Toast.makeText(requireContext(),
                                "No SOS session has been started yet.",
                                android.widget.Toast.LENGTH_SHORT).show();
                    }
                });
        rootCol.addView(sosStatusCard, UiFactory.matchWrapParams(context, 12));

        // Safety Assistant Chatbot (Member 4)
        MaterialCardView chatbotCard = UiFactory.createActionCard(
                context, R.drawable.ic_chat, UiFactory.COLOR_PRIMARY,
                "Safety Assistant Chatbot",
                "Offline safety guidance, emergency steps & tips",
                v -> openSafetyChatbot());
        rootCol.addView(chatbotCard, UiFactory.matchWrapParams(context, 12));

        // Firebase Connection Status Card
        MaterialCardView statusCard = UiFactory.createCard(context, 16);
        LinearLayout statusInner = UiFactory.createVerticalContainer(context, 16);
        TextView statusTitle = new TextView(context);
        statusTitle.setText("Firebase Backend Status");
        statusTitle.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        statusTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        statusTitle.setTypeface(null, Typeface.BOLD);
        statusInner.addView(statusTitle);

        tvFirebaseStatus = UiFactory.createSubtitle(context, "");
        tvFirebaseStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        statusInner.addView(tvFirebaseStatus, UiFactory.matchWrapParams(context, 6));
        statusCard.addView(statusInner);
        rootCol.addView(statusCard, UiFactory.matchWrapParams(context, 12));

        updateBackendStatus();
        scrollRoot = UiFactory.createScrollRoot(context, rootCol);

        FrameLayout rootContainer = new FrameLayout(context);
        rootContainer.addView(scrollRoot, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        chatbotContainer = new FrameLayout(context);
        chatbotContainer.setId(R.id.safety_chatbot_container);
        chatbotContainer.setVisibility(View.GONE);
        rootContainer.addView(chatbotContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        return rootContainer;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        chatbotBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                if (getChildFragmentManager().getBackStackEntryCount() > 0) {
                    getChildFragmentManager().popBackStack();
                }
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), chatbotBackCallback);
        getChildFragmentManager().addOnBackStackChangedListener(this::syncChatbotVisibility);
        syncChatbotVisibility();
    }

    private void openSafetyChatbot() {
        if (!isAdded() || getChildFragmentManager().getBackStackEntryCount() > 0) {
            return;
        }
        if (chatbotContainer != null) {
            chatbotContainer.setVisibility(View.VISIBLE);
        }
        if (scrollRoot != null) {
            scrollRoot.setVisibility(View.GONE);
        }
        if (chatbotBackCallback != null) {
            chatbotBackCallback.setEnabled(true);
        }
        getChildFragmentManager()
                .beginTransaction()
                .replace(R.id.safety_chatbot_container, new SafetyChatbotFragment())
                .addToBackStack("safety_chatbot")
                .commit();
    }

    private void syncChatbotVisibility() {
        if (!isAdded()) {
            return;
        }
        boolean showingChatbot = getChildFragmentManager().getBackStackEntryCount() > 0;
        if (chatbotContainer != null) {
            chatbotContainer.setVisibility(showingChatbot ? View.VISIBLE : View.GONE);
        }
        if (scrollRoot != null) {
            scrollRoot.setVisibility(showingChatbot ? View.GONE : View.VISIBLE);
        }
        if (chatbotBackCallback != null) {
            chatbotBackCallback.setEnabled(showingChatbot);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        updateBackendStatus();
        loadContactsCount();
    }

    private void updateBackendStatus() {
        if (!isAdded() || tvFirebaseStatus == null) {
            return;
        }
        if (FirebaseConfig.isFirebaseConfigured(requireContext())) {
            tvFirebaseStatus.setText("Connected to Firebase Authentication & Firebase Cloud Firestore.");
        } else {
            tvFirebaseStatus.setText("Not configured yet: add app/google-services.json from Firebase Console to connect Firebase Auth & Firestore.");
        }
    }

    private void loadContactsCount() {
        if (tvContactsSubtitle == null) {
            return;
        }
        contactRepository.getCurrentUserEmergencyContacts(new RepositoryCallback<List<EmergencyContact>>() {
            @Override
            public void onSuccess(List<EmergencyContact> contacts) {
                if (!isAdded()) {
                    return;
                }
                int count = contacts != null ? contacts.size() : 0;
                tvContactsSubtitle.setText(count + " trusted contact(s) saved in Firestore");
            }

            @Override
            public void onError(String errorMessage) {
                if (!isAdded()) {
                    return;
                }
                tvContactsSubtitle.setText("Manage trusted contacts for alerts");
            }
        });
    }

    private TextView findSubtitleTextView(MaterialCardView card) {
        if (card.getChildCount() > 0 && card.getChildAt(0) instanceof LinearLayout) {
            LinearLayout row = (LinearLayout) card.getChildAt(0);
            if (row.getChildCount() > 1 && row.getChildAt(1) instanceof LinearLayout) {
                LinearLayout textCol = (LinearLayout) row.getChildAt(1);
                if (textCol.getChildCount() > 1 && textCol.getChildAt(1) instanceof TextView) {
                    return (TextView) textCol.getChildAt(1);
                }
            }
        }
        return null;
    }
}

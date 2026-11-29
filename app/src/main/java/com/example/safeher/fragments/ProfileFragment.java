package com.example.safeher.fragments;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.safeher.activities.LoginActivity;
import com.example.safeher.models.UserProfile;
import com.example.safeher.repositories.AuthRepository;
import com.example.safeher.repositories.RepositoryCallback;
import com.example.safeher.repositories.UserRepository;
import com.example.safeher.utils.UiFactory;
import com.example.safeher.utils.ValidationUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Programmatic Java User Profile screen backed by Firebase Cloud Firestore (users/{uid}),
 * supporting view, edit, save, and Firebase logout.
 */
public class ProfileFragment extends Fragment {

    private TextInputLayout tilFullName;
    private TextInputLayout tilEmail;
    private TextInputLayout tilPhone;

    private MaterialButton btnEditProfile;
    private MaterialButton btnSaveProfile;
    private MaterialButton btnCancelEdit;
    private MaterialButton btnLogout;
    private LinearLayout layoutEditActions;
    private ProgressBar progressBar;

    private AuthRepository authRepository;
    private UserRepository userRepository;
    private UserProfile loadedProfile;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Context context = requireContext();
        authRepository = AuthRepository.getInstance(context);
        userRepository = UserRepository.getInstance(context);

        LinearLayout rootCol = UiFactory.createVerticalContainer(context, 20);
        rootCol.addView(UiFactory.createTitle(context, "My Profile"));
        rootCol.addView(UiFactory.createSubtitle(context, "Manage your SafeHer account details"),
                UiFactory.matchWrapParams(context, 4));

        MaterialCardView card = UiFactory.createCard(context, 18);
        LinearLayout formCol = UiFactory.createVerticalContainer(context, 18);

        tilFullName = UiFactory.createTextInput(
                context, "Full Name",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME
                        | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                false);
        setInputEnabled(tilFullName, false);
        formCol.addView(tilFullName, UiFactory.matchWrapParams(context, 0));

        tilEmail = UiFactory.createTextInput(
                context, "Email Address",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                false);
        tilEmail.setHelperText("Linked to your Firebase Authentication account");
        setInputEnabled(tilEmail, false);
        formCol.addView(tilEmail, UiFactory.matchWrapParams(context, 12));

        tilPhone = UiFactory.createTextInput(
                context, "Phone Number",
                InputType.TYPE_CLASS_PHONE,
                false);
        setInputEnabled(tilPhone, false);
        formCol.addView(tilPhone, UiFactory.matchWrapParams(context, 12));

        progressBar = new ProgressBar(context);
        progressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams pbParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pbParams.gravity = Gravity.CENTER_HORIZONTAL;
        pbParams.topMargin = UiFactory.dp(context, 14);
        formCol.addView(progressBar, pbParams);

        btnEditProfile = UiFactory.createPrimaryButton(context, "Edit Profile");
        formCol.addView(btnEditProfile, UiFactory.matchWrapParams(context, 18));

        layoutEditActions = new LinearLayout(context);
        layoutEditActions.setOrientation(LinearLayout.HORIZONTAL);
        layoutEditActions.setVisibility(View.GONE);

        btnCancelEdit = UiFactory.createOutlinedButton(context, "Cancel", UiFactory.COLOR_PRIMARY);
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cancelParams.setMarginEnd(UiFactory.dp(context, 8));
        layoutEditActions.addView(btnCancelEdit, cancelParams);

        btnSaveProfile = UiFactory.createPrimaryButton(context, "Save Changes");
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        saveParams.setMarginStart(UiFactory.dp(context, 8));
        layoutEditActions.addView(btnSaveProfile, saveParams);

        formCol.addView(layoutEditActions, UiFactory.matchWrapParams(context, 18));
        card.addView(formCol);
        rootCol.addView(card, UiFactory.matchWrapParams(context, 18));

        btnLogout = UiFactory.createOutlinedButton(context, "Logout", UiFactory.COLOR_SOS_RED);
        btnLogout.setIconResource(com.example.safeher.R.drawable.ic_logout);
        btnLogout.setIconTint(android.content.res.ColorStateList.valueOf(UiFactory.COLOR_SOS_RED));
        rootCol.addView(btnLogout, UiFactory.matchWrapParams(context, 20));

        btnEditProfile.setOnClickListener(v -> setEditMode(true));
        btnCancelEdit.setOnClickListener(v -> {
            populateFields(loadedProfile);
            setEditMode(false);
        });
        btnSaveProfile.setOnClickListener(v -> saveChanges());
        btnLogout.setOnClickListener(v -> confirmLogout());

        loadProfile();
        return UiFactory.createScrollRoot(context, rootCol);
    }

    private void loadProfile() {
        setLoading(true);
        userRepository.getCurrentUserProfile(new RepositoryCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile profile) {
                if (!isAdded()) {
                    return;
                }
                setLoading(false);
                loadedProfile = profile;
                populateFields(profile);
            }

            @Override
            public void onError(String errorMessage) {
                if (!isAdded()) {
                    return;
                }
                setLoading(false);
                String email = authRepository.getCurrentUserEmail();
                if (email != null) {
                    UiFactory.setInputText(tilEmail, email);
                }
                Toast.makeText(requireContext(), errorMessage, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void populateFields(UserProfile profile) {
        if (profile == null) {
            return;
        }
        UiFactory.setInputText(tilFullName, profile.getFullName());
        UiFactory.setInputText(tilEmail, profile.getEmail());
        UiFactory.setInputText(tilPhone, profile.getPhoneNumber());
    }

    private void setInputEnabled(TextInputLayout til, boolean enabled) {
        if (til != null && til.getEditText() != null) {
            til.getEditText().setEnabled(enabled);
        }
    }

    private void setEditMode(boolean editing) {
        tilFullName.setError(null);
        tilPhone.setError(null);
        setInputEnabled(tilFullName, editing);
        setInputEnabled(tilPhone, editing);
        btnEditProfile.setVisibility(editing ? View.GONE : View.VISIBLE);
        layoutEditActions.setVisibility(editing ? View.VISIBLE : View.GONE);
        if (editing) {
            tilFullName.requestFocus();
        }
    }

    private void saveChanges() {
        tilFullName.setError(null);
        tilPhone.setError(null);

        String fullName = UiFactory.readInput(tilFullName);
        String phone = UiFactory.readInput(tilPhone);

        String nameError = ValidationUtils.validateFullName(fullName);
        if (nameError != null) {
            tilFullName.setError(nameError);
            tilFullName.requestFocus();
            return;
        }

        String phoneError = ValidationUtils.validatePhoneNumber(phone);
        if (phoneError != null) {
            tilPhone.setError(phoneError);
            tilPhone.requestFocus();
            return;
        }

        String uid = authRepository.getCurrentUserId();
        if (uid == null) {
            Toast.makeText(requireContext(), "Session expired. Please sign in again.", Toast.LENGTH_SHORT).show();
            performLogout();
            return;
        }

        setLoading(true);
        userRepository.updateUserProfile(uid, fullName, phone, new RepositoryCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile updatedProfile) {
                if (!isAdded()) {
                    return;
                }
                setLoading(false);
                loadedProfile = updatedProfile;
                populateFields(updatedProfile);
                setEditMode(false);
                Toast.makeText(requireContext(), "Profile updated in Firestore", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String errorMessage) {
                if (!isAdded()) {
                    return;
                }
                setLoading(false);
                Toast.makeText(requireContext(), errorMessage, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void confirmLogout() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Logout")
                .setMessage("Are you sure you want to sign out of SafeHer?")
                .setPositiveButton("Logout", (dialog, which) -> performLogout())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void performLogout() {
        authRepository.logout();
        Intent intent = new Intent(requireContext(), LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        requireActivity().finish();
    }

    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnEditProfile.setEnabled(!loading);
        btnSaveProfile.setEnabled(!loading);
        btnCancelEdit.setEnabled(!loading);
        btnLogout.setEnabled(!loading);
    }
}

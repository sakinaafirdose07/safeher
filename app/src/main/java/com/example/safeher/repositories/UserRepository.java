package com.example.safeher.repositories;

import android.content.Context;

import com.example.safeher.models.UserProfile;
import com.example.safeher.utils.Constants;
import com.example.safeher.utils.FirebaseConfig;
import com.example.safeher.utils.SessionManager;
import com.example.safeher.utils.ValidationUtils;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

/**
 * Repository for reading and updating user profile documents in Firebase Cloud Firestore (users/{uid}).
 * Shared across Member 1 and other team modules.
 */
public class UserRepository {

    private final Context appContext;

    public UserRepository(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static UserRepository getInstance(Context context) {
        return new UserRepository(context);
    }

    public void getCurrentUserProfile(RepositoryCallback<UserProfile> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        String uid = SessionManager.getCurrentUserId(appContext);
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("User is not authenticated.");
            return;
        }
        getUserProfile(uid, callback);
    }

    public void getUserProfile(String uid, RepositoryCallback<UserProfile> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("Invalid user ID.");
            return;
        }

        FirebaseFirestore.getInstance()
                .collection(Constants.COLLECTION_USERS)
                .document(uid)
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (snapshot.exists()) {
                        UserProfile profile = snapshot.toObject(UserProfile.class);
                        if (profile != null) {
                            if (profile.getUid() == null || profile.getUid().isEmpty()) {
                                profile.setUid(uid);
                            }
                            callback.onSuccess(profile);
                            return;
                        }
                    }
                    FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
                    if (currentUser != null && uid.equals(currentUser.getUid())) {
                        long now = System.currentTimeMillis();
                        String fallbackName = currentUser.getDisplayName() != null
                                ? currentUser.getDisplayName() : "";
                        String fallbackEmail = currentUser.getEmail() != null
                                ? currentUser.getEmail() : "";
                        callback.onSuccess(new UserProfile(uid, fallbackName, fallbackEmail, "", now, now));
                    } else {
                        callback.onError("User profile not found in Firestore.");
                    }
                })
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to load profile."
                ));
    }

    public void saveUserProfile(UserProfile profile, RepositoryCallback<UserProfile> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        if (profile == null || profile.getUid() == null || profile.getUid().trim().isEmpty()) {
            callback.onError("Invalid user profile.");
            return;
        }

        FirebaseFirestore.getInstance()
                .collection(Constants.COLLECTION_USERS)
                .document(profile.getUid())
                .set(profile)
                .addOnSuccessListener(unused -> callback.onSuccess(profile))
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to save profile."
                ));
    }

    public void updateUserProfile(String uid, String fullName, String phoneNumber,
                                  RepositoryCallback<UserProfile> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        String nameError = ValidationUtils.validateFullName(fullName);
        if (nameError != null) {
            callback.onError(nameError);
            return;
        }
        String phoneError = ValidationUtils.validatePhoneNumber(phoneNumber);
        if (phoneError != null) {
            callback.onError(phoneError);
            return;
        }

        String trimmedName = fullName.trim();
        String normalizedPhone = ValidationUtils.normalizePhoneNumber(phoneNumber);
        long now = System.currentTimeMillis();

        FirebaseUser firebaseUser = FirebaseAuth.getInstance().getCurrentUser();
        String email = firebaseUser != null && firebaseUser.getEmail() != null ? firebaseUser.getEmail() : "";

        Map<String, Object> updates = new HashMap<>();
        updates.put("uid", uid);
        updates.put("fullName", trimmedName);
        updates.put("phoneNumber", normalizedPhone);
        updates.put("updatedAt", now);
        if (!email.isEmpty()) {
            updates.put("email", email);
        }

        FirebaseFirestore.getInstance()
                .collection(Constants.COLLECTION_USERS)
                .document(uid)
                .set(updates, SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    if (firebaseUser != null) {
                        UserProfileChangeRequest req = new UserProfileChangeRequest.Builder()
                                .setDisplayName(trimmedName)
                                .build();
                        firebaseUser.updateProfile(req);
                    }
                    getUserProfile(uid, callback);
                })
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to update profile."
                ));
    }
}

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

/**
 * Repository handling Firebase Authentication (register, login, password reset, logout, session).
 */
public class AuthRepository {

    private final Context appContext;
    private final UserRepository userRepository;

    public AuthRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.userRepository = new UserRepository(appContext);
    }

    public static AuthRepository getInstance(Context context) {
        return new AuthRepository(context);
    }

    public boolean isFirebaseConfigured() {
        return FirebaseConfig.isFirebaseConfigured(appContext);
    }

    public boolean isUserLoggedIn() {
        return SessionManager.isLoggedIn(appContext);
    }

    public String getCurrentUserId() {
        return SessionManager.getCurrentUserId(appContext);
    }

    public String getCurrentUserEmail() {
        return SessionManager.getCurrentUserEmail(appContext);
    }

    public FirebaseUser getCurrentFirebaseUser() {
        if (!isFirebaseConfigured()) {
            return null;
        }
        return FirebaseAuth.getInstance().getCurrentUser();
    }

    public void register(String fullName, String email, String phoneNumber, String password,
                         RepositoryCallback<UserProfile> callback) {
        if (!isFirebaseConfigured()) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }

        String trimmedName = fullName.trim();
        String trimmedEmail = email.trim();
        String normalizedPhone = ValidationUtils.normalizePhoneNumber(phoneNumber);

        FirebaseAuth.getInstance()
                .createUserWithEmailAndPassword(trimmedEmail, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser firebaseUser = authResult.getUser();
                    if (firebaseUser == null) {
                        callback.onError("Registration succeeded, but user session was unavailable.");
                        return;
                    }

                    UserProfileChangeRequest profileUpdate = new UserProfileChangeRequest.Builder()
                            .setDisplayName(trimmedName)
                            .build();
                    firebaseUser.updateProfile(profileUpdate);

                    long now = System.currentTimeMillis();
                    UserProfile profile = new UserProfile(
                            firebaseUser.getUid(),
                            trimmedName,
                            trimmedEmail,
                            normalizedPhone,
                            now,
                            now
                    );

                    userRepository.saveUserProfile(profile, new RepositoryCallback<UserProfile>() {
                        @Override
                        public void onSuccess(UserProfile savedProfile) {
                            callback.onSuccess(savedProfile);
                        }

                        @Override
                        public void onError(String errorMessage) {
                            callback.onError("Account created, but failed to save profile in Firestore: " + errorMessage);
                        }
                    });
                })
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Registration failed."
                ));
    }

    public void login(String email, String password, RepositoryCallback<UserProfile> callback) {
        if (!isFirebaseConfigured()) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }

        String trimmedEmail = email.trim();
        FirebaseAuth.getInstance()
                .signInWithEmailAndPassword(trimmedEmail, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser firebaseUser = authResult.getUser();
                    if (firebaseUser == null) {
                        callback.onError("Login failed: no user returned.");
                        return;
                    }
                    userRepository.getUserProfile(firebaseUser.getUid(), new RepositoryCallback<UserProfile>() {
                        @Override
                        public void onSuccess(UserProfile profile) {
                            callback.onSuccess(profile);
                        }

                        @Override
                        public void onError(String errorMessage) {
                            long now = System.currentTimeMillis();
                            String name = firebaseUser.getDisplayName() != null ? firebaseUser.getDisplayName() : "";
                            callback.onSuccess(new UserProfile(
                                    firebaseUser.getUid(), name, trimmedEmail, "", now, now
                            ));
                        }
                    });
                })
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Login failed."
                ));
    }

    public void sendPasswordResetEmail(String email, RepositoryCallback<Void> callback) {
        if (!isFirebaseConfigured()) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }

        FirebaseAuth.getInstance()
                .sendPasswordResetEmail(email.trim())
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to send reset email."
                ));
    }

    public void logout() {
        if (isFirebaseConfigured()) {
            FirebaseAuth.getInstance().signOut();
        }
    }
}

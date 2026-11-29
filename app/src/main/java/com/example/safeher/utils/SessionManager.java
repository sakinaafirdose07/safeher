package com.example.safeher.utils;

import android.content.Context;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/**
 * Helper for inspecting the active Firebase Authentication session safely.
 */
public final class SessionManager {

    private SessionManager() {
    }

    public static boolean isLoggedIn(Context context) {
        if (!FirebaseConfig.isFirebaseConfigured(context)) {
            return false;
        }
        return FirebaseAuth.getInstance().getCurrentUser() != null;
    }

    public static String getCurrentUserId(Context context) {
        if (!FirebaseConfig.isFirebaseConfigured(context)) {
            return null;
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null ? user.getUid() : null;
    }

    public static String getCurrentUserEmail(Context context) {
        if (!FirebaseConfig.isFirebaseConfigured(context)) {
            return null;
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null ? user.getEmail() : null;
    }

    public static String getCurrentUserDisplayName(Context context) {
        if (!FirebaseConfig.isFirebaseConfigured(context)) {
            return "";
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null && user.getDisplayName() != null) {
            return user.getDisplayName().trim();
        }
        return "";
    }
}

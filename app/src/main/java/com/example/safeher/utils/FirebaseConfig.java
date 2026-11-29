package com.example.safeher.utils;

import android.content.Context;

import com.google.firebase.FirebaseApp;

/**
 * Checks whether Firebase has been configured via app/google-services.json.
 */
public final class FirebaseConfig {

    private FirebaseConfig() {
    }

    /**
     * Returns true only when FirebaseApp has valid configuration resources from google-services.json.
     */
    public static boolean isFirebaseConfigured(Context context) {
        if (context == null) {
            return false;
        }
        Context appContext = context.getApplicationContext();
        try {
            if (!FirebaseApp.getApps(appContext).isEmpty()) {
                return true;
            }
            return FirebaseApp.initializeApp(appContext) != null;
        } catch (Exception e) {
            return false;
        }
    }
}

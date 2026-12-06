package com.example.safeher.utils;

/**
 * Shared constants for Firebase Cloud Firestore collections and navigation.
 */
public final class Constants {

    private Constants() {
    }

    public static final String COLLECTION_USERS = "users";
    public static final String SUBCOLLECTION_EMERGENCY_CONTACTS = "emergency_contacts";
    public static final String SUBCOLLECTION_SOS_ALERTS = "sos_alerts";
    public static final String COLLECTION_LIVE_SOS_SESSIONS = "live_sos_sessions";
    public static final String COLLECTION_SAFE_JOURNEYS = "safe_journeys";
    public static final String SUBCOLLECTION_JOURNEY_SHARES = "shares";

    public static final String FIREBASE_NOT_CONFIGURED_MSG =
            "Firebase is not configured yet. Add app/google-services.json from Firebase Console and rebuild.";
}

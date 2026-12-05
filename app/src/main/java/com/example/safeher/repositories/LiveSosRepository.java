package com.example.safeher.repositories;

import android.content.Context;

import com.example.safeher.models.LiveSosSession;
import com.example.safeher.utils.Constants;
import com.example.safeher.utils.FirebaseConfig;
import com.example.safeher.utils.SessionManager;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.HashMap;
import java.util.Map;

/**
 * Repository for managing live SOS location-sharing documents in Firestore under
 * live_sos_sessions/{sessionId}.
 */
public class LiveSosRepository {

    public interface SessionUpdateListener {
        void onSessionData(LiveSosSession session);
        void onError(String errorMessage);
    }

    private final Context appContext;

    public LiveSosRepository(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static LiveSosRepository getInstance(Context context) {
        return new LiveSosRepository(context);
    }

    public void startOrUpdateSession(LiveSosSession session, RepositoryCallback<LiveSosSession> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        String uid = SessionManager.getCurrentUserId(appContext);
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("User is not authenticated.");
            return;
        }
        if (session == null || session.getSessionId() == null || session.getSessionId().trim().isEmpty()) {
            callback.onError("Invalid live SOS session.");
            return;
        }
        session.setOwnerUid(uid);
        DocumentReference ref = FirebaseFirestore.getInstance()
                .collection(Constants.COLLECTION_LIVE_SOS_SESSIONS)
                .document(session.getSessionId());
        ref.set(session)
                .addOnSuccessListener(unused -> callback.onSuccess(session))
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null
                                ? e.getLocalizedMessage()
                                : "Failed to start live location sharing in Firestore."
                ));
    }

    public void updateLocation(String sessionId, double latitude, double longitude,
                               float accuracyMeters, String provider, long updatedAt,
                               RepositoryCallback<Void> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        String uid = SessionManager.getCurrentUserId(appContext);
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("User is not authenticated.");
            return;
        }
        Map<String, Object> updates = new HashMap<>();
        updates.put("ownerUid", uid);
        updates.put("active", true);
        updates.put("latitude", latitude);
        updates.put("longitude", longitude);
        updates.put("accuracyMeters", accuracyMeters);
        updates.put("provider", provider != null ? provider : "");
        updates.put("updatedAt", updatedAt);

        FirebaseFirestore.getInstance()
                .collection(Constants.COLLECTION_LIVE_SOS_SESSIONS)
                .document(sessionId)
                .update(updates)
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null
                                ? e.getLocalizedMessage()
                                : "Failed to update live location."
                ));
    }

    public void stopSession(String sessionId, RepositoryCallback<Void> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        String uid = SessionManager.getCurrentUserId(appContext);
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("User is not authenticated.");
            return;
        }
        long now = System.currentTimeMillis();
        Map<String, Object> updates = new HashMap<>();
        updates.put("ownerUid", uid);
        updates.put("active", false);
        updates.put("endedAt", now);
        updates.put("updatedAt", now);

        FirebaseFirestore.getInstance()
                .collection(Constants.COLLECTION_LIVE_SOS_SESSIONS)
                .document(sessionId)
                .update(updates)
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null
                                ? e.getLocalizedMessage()
                                : "Failed to stop live location sharing."
                ));
    }

    public ListenerRegistration listenToSession(String sessionId, SessionUpdateListener listener) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            listener.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return null;
        }
        if (SessionManager.getCurrentUserId(appContext) == null) {
            listener.onError("Sign in to SafeHer to view a shared live SOS location.");
            return null;
        }
        if (sessionId == null || sessionId.trim().isEmpty()) {
            listener.onError("Enter a valid SOS Session ID.");
            return null;
        }

        return FirebaseFirestore.getInstance()
                .collection(Constants.COLLECTION_LIVE_SOS_SESSIONS)
                .document(sessionId.trim())
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        listener.onError(error.getLocalizedMessage() != null
                                ? error.getLocalizedMessage()
                                : "Unable to read live location session.");
                        return;
                    }
                    if (snapshot == null || !snapshot.exists()) {
                        listener.onError("Live SOS session not found or has ended.");
                        return;
                    }
                    LiveSosSession session = snapshot.toObject(LiveSosSession.class);
                    if (session == null) {
                        listener.onError("Invalid live location session data.");
                        return;
                    }
                    listener.onSessionData(session);
                });
    }
}

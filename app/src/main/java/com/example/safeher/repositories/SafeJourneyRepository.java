package com.example.safeher.repositories;

import android.content.Context;

import com.example.safeher.models.SafeJourney;
import com.example.safeher.models.SharedJourneyView;
import com.example.safeher.utils.Constants;
import com.example.safeher.utils.FirebaseConfig;
import com.example.safeher.utils.SessionManager;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Repository for Safe Journey documents in Firestore under safe_journeys/{journeyId}
 * and capability-token viewer projections under safe_journeys/{journeyId}/shares/{shareToken}.
 */
public class SafeJourneyRepository {

    public interface SharedJourneyListener {
        void onJourneyData(SharedJourneyView view);

        void onError(String errorMessage);
    }

    private final Context appContext;

    public SafeJourneyRepository(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static SafeJourneyRepository getInstance(Context context) {
        return new SafeJourneyRepository(context);
    }

    public void startJourney(SafeJourney journey, RepositoryCallback<SafeJourney> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        String uid = SessionManager.getCurrentUserId(appContext);
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("User is not authenticated.");
            return;
        }
        if (journey == null || journey.getJourneyId() == null || journey.getJourneyId().trim().isEmpty()) {
            callback.onError("Invalid Safe Journey.");
            return;
        }

        journey.setOwnerUid(uid);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference journeyRef = db.collection(Constants.COLLECTION_SAFE_JOURNEYS)
                .document(journey.getJourneyId());

        WriteBatch batch = db.batch();
        batch.set(journeyRef, journey);
        if (journey.getShareToken() != null && journey.getShareToken().length() >= 12) {
            DocumentReference shareRef = journeyRef.collection(Constants.SUBCOLLECTION_JOURNEY_SHARES)
                    .document(journey.getShareToken());
            batch.set(shareRef, journey.toSharedView());
        }

        batch.commit()
                .addOnSuccessListener(unused -> callback.onSuccess(journey))
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null
                                ? e.getLocalizedMessage()
                                : "Failed to save Safe Journey in Firestore."
                ));
    }

    public void updateLocation(String journeyId,
                               String shareToken,
                               boolean sharingEnabled,
                               double latitude,
                               double longitude,
                               float accuracyMeters,
                               String provider,
                               long updatedAt,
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

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference journeyRef = db.collection(Constants.COLLECTION_SAFE_JOURNEYS)
                .document(journeyId);

        Map<String, Object> updates = new HashMap<>();
        updates.put("ownerUid", uid);
        updates.put("latitude", latitude);
        updates.put("longitude", longitude);
        updates.put("accuracyMeters", accuracyMeters);
        updates.put("provider", provider != null ? provider : "");
        updates.put("updatedAt", updatedAt);

        WriteBatch batch = db.batch();
        batch.update(journeyRef, updates);
        if (sharingEnabled && shareToken != null && shareToken.length() >= 12) {
            DocumentReference shareRef = journeyRef.collection(Constants.SUBCOLLECTION_JOURNEY_SHARES)
                    .document(shareToken);
            batch.update(shareRef, updates);
        }

        batch.commit()
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null
                                ? e.getLocalizedMessage()
                                : "Failed to update journey location."
                ));
    }

    public void checkInSafe(String journeyId,
                            String shareToken,
                            boolean sharingEnabled,
                            long nextCheckInAt,
                            long expiresAt,
                            long nowMillis,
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

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference journeyRef = db.collection(Constants.COLLECTION_SAFE_JOURNEYS)
                .document(journeyId);

        Map<String, Object> journeyUpdates = new HashMap<>();
        journeyUpdates.put("ownerUid", uid);
        journeyUpdates.put("status", SafeJourney.STATUS_ACTIVE);
        journeyUpdates.put("lastCheckInAt", nowMillis);
        journeyUpdates.put("nextCheckInAt", nextCheckInAt);
        journeyUpdates.put("expiresAt", expiresAt);
        journeyUpdates.put("updatedAt", nowMillis);

        WriteBatch batch = db.batch();
        batch.update(journeyRef, journeyUpdates);
        if (sharingEnabled && shareToken != null && shareToken.length() >= 12) {
            Map<String, Object> shareUpdates = new HashMap<>();
            shareUpdates.put("ownerUid", uid);
            shareUpdates.put("status", SafeJourney.STATUS_ACTIVE);
            shareUpdates.put("nextCheckInAt", nextCheckInAt);
            shareUpdates.put("expiresAt", expiresAt);
            shareUpdates.put("updatedAt", nowMillis);
            DocumentReference shareRef = journeyRef.collection(Constants.SUBCOLLECTION_JOURNEY_SHARES)
                    .document(shareToken);
            batch.update(shareRef, shareUpdates);
        }

        batch.commit()
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null
                                ? e.getLocalizedMessage()
                                : "Failed to record safe check-in."
                ));
    }

    public void markOverdue(String journeyId,
                            String shareToken,
                            boolean sharingEnabled,
                            long nowMillis,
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

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference journeyRef = db.collection(Constants.COLLECTION_SAFE_JOURNEYS)
                .document(journeyId);

        Map<String, Object> updates = new HashMap<>();
        updates.put("ownerUid", uid);
        updates.put("status", SafeJourney.STATUS_OVERDUE);
        updates.put("updatedAt", nowMillis);

        WriteBatch batch = db.batch();
        batch.update(journeyRef, updates);
        if (sharingEnabled && shareToken != null && shareToken.length() >= 12) {
            DocumentReference shareRef = journeyRef.collection(Constants.SUBCOLLECTION_JOURNEY_SHARES)
                    .document(shareToken);
            batch.update(shareRef, updates);
        }

        batch.commit()
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null
                                ? e.getLocalizedMessage()
                                : "Failed to update overdue status."
                ));
    }

    public void setSharingEnabled(SafeJourney journey,
                                  boolean enabled,
                                  long nowMillis,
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
        if (journey == null || journey.getJourneyId() == null) {
            callback.onError("Invalid Safe Journey.");
            return;
        }

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference journeyRef = db.collection(Constants.COLLECTION_SAFE_JOURNEYS)
                .document(journey.getJourneyId());

        Map<String, Object> updates = new HashMap<>();
        updates.put("ownerUid", uid);
        updates.put("sharingEnabled", enabled);
        updates.put("updatedAt", nowMillis);

        WriteBatch batch = db.batch();
        batch.update(journeyRef, updates);
        if (journey.getShareToken() != null && journey.getShareToken().length() >= 12) {
            DocumentReference shareRef = journeyRef.collection(Constants.SUBCOLLECTION_JOURNEY_SHARES)
                    .document(journey.getShareToken());
            if (enabled) {
                journey.setSharingEnabled(true);
                journey.setUpdatedAt(nowMillis);
                batch.set(shareRef, journey.toSharedView());
            } else {
                batch.update(shareRef, updates);
            }
        }

        batch.commit()
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null
                                ? e.getLocalizedMessage()
                                : "Failed to update sharing access."
                ));
    }

    public void completeJourney(String journeyId,
                                String shareToken,
                                String finalStatus,
                                long nowMillis,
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

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference journeyRef = db.collection(Constants.COLLECTION_SAFE_JOURNEYS)
                .document(journeyId);

        Map<String, Object> updates = new HashMap<>();
        updates.put("ownerUid", uid);
        updates.put("status", finalStatus);
        updates.put("sharingEnabled", false);
        updates.put("endedAt", nowMillis);
        updates.put("updatedAt", nowMillis);

        WriteBatch batch = db.batch();
        batch.update(journeyRef, updates);
        if (shareToken != null && shareToken.length() >= 12) {
            DocumentReference shareRef = journeyRef.collection(Constants.SUBCOLLECTION_JOURNEY_SHARES)
                    .document(shareToken);
            batch.update(shareRef, updates);
        }

        batch.commit()
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null
                                ? e.getLocalizedMessage()
                                : "Failed to complete Safe Journey."
                ));
    }

    public void loadLatestOngoingJourney(RepositoryCallback<SafeJourney> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        String uid = SessionManager.getCurrentUserId(appContext);
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("User is not authenticated.");
            return;
        }

        FirebaseFirestore.getInstance()
                .collection(Constants.COLLECTION_SAFE_JOURNEYS)
                .whereEqualTo("ownerUid", uid)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    List<SafeJourney> ongoing = new ArrayList<>();
                    for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                        SafeJourney journey = doc.toObject(SafeJourney.class);
                        if (journey != null && journey.isOngoing()) {
                            ongoing.add(journey);
                        }
                    }
                    Collections.sort(ongoing, (a, b) -> Long.compare(b.getStartedAt(), a.getStartedAt()));
                    callback.onSuccess(ongoing.isEmpty() ? null : ongoing.get(0));
                })
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null
                                ? e.getLocalizedMessage()
                                : "Failed to load active Safe Journey."
                ));
    }

    public ListenerRegistration listenToSharedJourney(String journeyId,
                                                      String shareToken,
                                                      SharedJourneyListener listener) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            listener.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return null;
        }
        if (SessionManager.getCurrentUserId(appContext) == null) {
            listener.onError("Sign in to SafeHer to view a shared Safe Journey.");
            return null;
        }
        if (journeyId == null || journeyId.trim().isEmpty()) {
            listener.onError("Enter a valid Journey ID.");
            return null;
        }
        if (shareToken == null || shareToken.trim().length() < 12) {
            listener.onError("Enter a valid Share Token.");
            return null;
        }

        return FirebaseFirestore.getInstance()
                .collection(Constants.COLLECTION_SAFE_JOURNEYS)
                .document(journeyId.trim())
                .collection(Constants.SUBCOLLECTION_JOURNEY_SHARES)
                .document(shareToken.trim())
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        listener.onError(error.getLocalizedMessage() != null
                                ? error.getLocalizedMessage()
                                : "Unable to read shared Safe Journey.");
                        return;
                    }
                    if (snapshot == null || !snapshot.exists()) {
                        listener.onError("Shared journey not found, or the Share Token is invalid.");
                        return;
                    }
                    SharedJourneyView view = snapshot.toObject(SharedJourneyView.class);
                    if (view == null) {
                        listener.onError("Invalid shared journey data.");
                        return;
                    }
                    listener.onJourneyData(view);
                });
    }
}

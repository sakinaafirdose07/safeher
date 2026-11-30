package com.example.safeher.repositories;

import android.content.Context;

import com.example.safeher.models.SosAlert;
import com.example.safeher.utils.Constants;
import com.example.safeher.utils.FirebaseConfig;
import com.example.safeher.utils.SessionManager;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * Repository for persisting and updating SOS alert records in Cloud Firestore under
 * users/{uid}/sos_alerts/{alertId}.
 */
public class SosAlertRepository {

    private final Context appContext;

    public SosAlertRepository(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static SosAlertRepository getInstance(Context context) {
        return new SosAlertRepository(context);
    }

    public void recordSosAlertForCurrentUser(SosAlert alert, RepositoryCallback<SosAlert> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        String uid = SessionManager.getCurrentUserId(appContext);
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("User is not authenticated.");
            return;
        }
        if (alert == null || alert.getMessage() == null || alert.getMessage().trim().isEmpty()) {
            callback.onError("Invalid SOS alert payload.");
            return;
        }
        if (alert.getRecipientCount() <= 0) {
            callback.onError("At least one emergency contact is required.");
            return;
        }

        DocumentReference docRef = (alert.getId() != null && !alert.getId().trim().isEmpty())
                ? FirebaseFirestore.getInstance()
                        .collection(Constants.COLLECTION_USERS)
                        .document(uid)
                        .collection(Constants.SUBCOLLECTION_SOS_ALERTS)
                        .document(alert.getId())
                : FirebaseFirestore.getInstance()
                        .collection(Constants.COLLECTION_USERS)
                        .document(uid)
                        .collection(Constants.SUBCOLLECTION_SOS_ALERTS)
                        .document();

        alert.setId(docRef.getId());
        alert.setUserId(uid);
        long now = System.currentTimeMillis();
        if (alert.getCreatedAt() <= 0L) {
            alert.setCreatedAt(now);
        }
        alert.setUpdatedAt(now);

        docRef.set(alert)
                .addOnSuccessListener(unused -> callback.onSuccess(alert))
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null
                                ? e.getLocalizedMessage()
                                : "Failed to record SOS alert in Firestore."
                ));
    }
}

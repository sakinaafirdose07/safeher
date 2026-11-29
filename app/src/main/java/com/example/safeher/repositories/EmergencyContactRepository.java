package com.example.safeher.repositories;

import android.content.Context;

import com.example.safeher.models.EmergencyContact;
import com.example.safeher.utils.Constants;
import com.example.safeher.utils.FirebaseConfig;
import com.example.safeher.utils.SessionManager;
import com.example.safeher.utils.ValidationUtils;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reusable repository for CRUD operations on emergency contacts in Firebase Cloud Firestore
 * under users/{uid}/emergency_contacts. Shared with Member 2 for SOS alerts.
 */
public class EmergencyContactRepository {

    private final Context appContext;

    public EmergencyContactRepository(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static EmergencyContactRepository getInstance(Context context) {
        return new EmergencyContactRepository(context);
    }

    public void getCurrentUserEmergencyContacts(RepositoryCallback<List<EmergencyContact>> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        String uid = SessionManager.getCurrentUserId(appContext);
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("User is not authenticated.");
            return;
        }
        getEmergencyContacts(uid, callback);
    }

    public void getEmergencyContacts(String uid, RepositoryCallback<List<EmergencyContact>> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError("Invalid user ID.");
            return;
        }

        getContactsCollection(uid)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    List<EmergencyContact> contacts = new ArrayList<>();
                    for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                        EmergencyContact contact = doc.toObject(EmergencyContact.class);
                        if (contact != null) {
                            if (contact.getId() == null || contact.getId().isEmpty()) {
                                contact.setId(doc.getId());
                            }
                            if (contact.getUserId() == null || contact.getUserId().isEmpty()) {
                                contact.setUserId(uid);
                            }
                            contacts.add(contact);
                        }
                    }
                    Collections.sort(contacts, (a, b) -> Long.compare(a.getCreatedAt(), b.getCreatedAt()));
                    callback.onSuccess(contacts);
                })
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to load emergency contacts."
                ));
    }

    public void addEmergencyContactForCurrentUser(EmergencyContact contact,
                                                  RepositoryCallback<EmergencyContact> callback) {
        String uid = SessionManager.getCurrentUserId(appContext);
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError(FirebaseConfig.isFirebaseConfigured(appContext)
                    ? "User is not authenticated." : Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        addEmergencyContact(uid, contact, callback);
    }

    public void addEmergencyContact(String uid, EmergencyContact contact,
                                    RepositoryCallback<EmergencyContact> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        String validationError = validateContact(contact);
        if (validationError != null) {
            callback.onError(validationError);
            return;
        }

        String targetDigits = ValidationUtils.extractDigits(contact.getPhoneNumber());
        getEmergencyContacts(uid, new RepositoryCallback<List<EmergencyContact>>() {
            @Override
            public void onSuccess(List<EmergencyContact> existingContacts) {
                for (EmergencyContact existing : existingContacts) {
                    if (targetDigits.equals(ValidationUtils.extractDigits(existing.getPhoneNumber()))) {
                        callback.onError("A contact with this phone number already exists.");
                        return;
                    }
                }

                DocumentReference docRef = getContactsCollection(uid).document();
                long now = System.currentTimeMillis();
                EmergencyContact newContact = new EmergencyContact(
                        docRef.getId(),
                        uid,
                        contact.getName().trim(),
                        ValidationUtils.normalizePhoneNumber(contact.getPhoneNumber()),
                        now,
                        now
                );

                docRef.set(newContact)
                        .addOnSuccessListener(unused -> callback.onSuccess(newContact))
                        .addOnFailureListener(e -> callback.onError(
                                e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to add contact."
                        ));
            }

            @Override
            public void onError(String errorMessage) {
                callback.onError(errorMessage);
            }
        });
    }

    public void updateEmergencyContactForCurrentUser(EmergencyContact contact,
                                                     RepositoryCallback<EmergencyContact> callback) {
        String uid = SessionManager.getCurrentUserId(appContext);
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError(FirebaseConfig.isFirebaseConfigured(appContext)
                    ? "User is not authenticated." : Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        updateEmergencyContact(uid, contact, callback);
    }

    public void updateEmergencyContact(String uid, EmergencyContact contact,
                                       RepositoryCallback<EmergencyContact> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        if (contact == null || contact.getId() == null || contact.getId().trim().isEmpty()) {
            callback.onError("Invalid emergency contact.");
            return;
        }
        String validationError = validateContact(contact);
        if (validationError != null) {
            callback.onError(validationError);
            return;
        }

        String targetDigits = ValidationUtils.extractDigits(contact.getPhoneNumber());
        getEmergencyContacts(uid, new RepositoryCallback<List<EmergencyContact>>() {
            @Override
            public void onSuccess(List<EmergencyContact> existingContacts) {
                for (EmergencyContact existing : existingContacts) {
                    if (!contact.getId().equals(existing.getId())
                            && targetDigits.equals(ValidationUtils.extractDigits(existing.getPhoneNumber()))) {
                        callback.onError("Another contact already uses this phone number.");
                        return;
                    }
                }

                long now = System.currentTimeMillis();
                EmergencyContact updatedContact = new EmergencyContact(
                        contact.getId(),
                        uid,
                        contact.getName().trim(),
                        ValidationUtils.normalizePhoneNumber(contact.getPhoneNumber()),
                        contact.getCreatedAt() > 0 ? contact.getCreatedAt() : now,
                        now
                );

                getContactsCollection(uid)
                        .document(contact.getId())
                        .set(updatedContact)
                        .addOnSuccessListener(unused -> callback.onSuccess(updatedContact))
                        .addOnFailureListener(e -> callback.onError(
                                e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to update contact."
                        ));
            }

            @Override
            public void onError(String errorMessage) {
                callback.onError(errorMessage);
            }
        });
    }

    public void deleteEmergencyContactForCurrentUser(String contactId, RepositoryCallback<Void> callback) {
        String uid = SessionManager.getCurrentUserId(appContext);
        if (uid == null || uid.trim().isEmpty()) {
            callback.onError(FirebaseConfig.isFirebaseConfigured(appContext)
                    ? "User is not authenticated." : Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        deleteEmergencyContact(uid, contactId, callback);
    }

    public void deleteEmergencyContact(String uid, String contactId, RepositoryCallback<Void> callback) {
        if (!FirebaseConfig.isFirebaseConfigured(appContext)) {
            callback.onError(Constants.FIREBASE_NOT_CONFIGURED_MSG);
            return;
        }
        if (uid == null || uid.trim().isEmpty() || contactId == null || contactId.trim().isEmpty()) {
            callback.onError("Invalid contact identifier.");
            return;
        }

        getContactsCollection(uid)
                .document(contactId)
                .delete()
                .addOnSuccessListener(unused -> callback.onSuccess(null))
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null ? e.getLocalizedMessage() : "Failed to delete contact."
                ));
    }

    private CollectionReference getContactsCollection(String uid) {
        return FirebaseFirestore.getInstance()
                .collection(Constants.COLLECTION_USERS)
                .document(uid)
                .collection(Constants.SUBCOLLECTION_EMERGENCY_CONTACTS);
    }

    private String validateContact(EmergencyContact contact) {
        if (contact == null) {
            return "Contact details are required.";
        }
        String nameError = ValidationUtils.validateContactName(contact.getName());
        if (nameError != null) {
            return nameError;
        }
        return ValidationUtils.validatePhoneNumber(contact.getPhoneNumber());
    }
}

package com.example.safeher.utils;

import android.content.Context;

import com.example.safeher.models.EmergencyContact;
import com.example.safeher.models.SosAlert;
import com.example.safeher.models.UserProfile;
import com.example.safeher.repositories.EmergencyContactRepository;
import com.example.safeher.repositories.RepositoryCallback;
import com.example.safeher.repositories.SosAlertRepository;
import com.example.safeher.repositories.UserRepository;
import com.example.safeher.services.LiveLocationSharingService;
import com.example.safeher.utils.SosSessionManager.SosSessionState;

import java.util.ArrayList;
import java.util.List;

/**
 * Coordinates automatic SOS dispatch from the Distress Detection module by reusing
 * Member 2's existing SOS infrastructure: {@link EmergencyContactRepository},
 * {@link SosSessionManager}, {@link SosLocationHelper}, {@link LiveLocationSharingService},
 * {@link SosSmsHelper}, and {@link SosAlertRepository}.
 */
public final class DistressSosHelper {

    private static final long LOCATION_TIMEOUT_MS = 6000L;

    public interface DispatchListener {
        void onContactsLoaded(List<EmergencyContact> contacts);

        void onNoEmergencyContacts();

        void onContactsLoadFailed(String errorMessage);

        void onAlreadyInProgress();

        void onProgressUpdate(String message);

        void onFinished(SosSessionState session);
    }

    private DistressSosHelper() {
    }

    public static void loadContactsForAutoSos(Context context, DispatchListener listener) {
        if (SosSessionManager.getInstance().isDispatchLocked()) {
            listener.onAlreadyInProgress();
            return;
        }
        EmergencyContactRepository.getInstance(context)
                .getCurrentUserEmergencyContacts(new RepositoryCallback<List<EmergencyContact>>() {
                    @Override
                    public void onSuccess(List<EmergencyContact> contacts) {
                        if (contacts == null || contacts.isEmpty()) {
                            listener.onNoEmergencyContacts();
                        } else {
                            listener.onContactsLoaded(contacts);
                        }
                    }

                    @Override
                    public void onError(String errorMessage) {
                        listener.onContactsLoadFailed(errorMessage);
                    }
                });
    }

    public static void dispatchSos(Context context,
                                   List<EmergencyContact> contacts,
                                   boolean liveSharingConsent,
                                   String triggerReason,
                                   DispatchListener listener) {
        Context appContext = context.getApplicationContext();
        if (contacts == null || contacts.isEmpty()) {
            listener.onNoEmergencyContacts();
            return;
        }
        SosSessionState session = SosSessionManager.getInstance()
                .startNewSession(contacts, liveSharingConsent);
        if (session == null) {
            listener.onAlreadyInProgress();
            return;
        }

        listener.onProgressUpdate("Obtaining current location for SOS (" + session.getSessionId() + ")...");

        UserRepository.getInstance(appContext).getCurrentUserProfile(new RepositoryCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile profile) {
                String senderName = resolveSenderName(appContext, profile);
                continueWithLocation(appContext, session, contacts, liveSharingConsent, senderName, triggerReason, listener);
            }

            @Override
            public void onError(String errorMessage) {
                String senderName = resolveSenderName(appContext, null);
                continueWithLocation(appContext, session, contacts, liveSharingConsent, senderName, triggerReason, listener);
            }
        });
    }

    private static void continueWithLocation(Context appContext,
                                             SosSessionState session,
                                             List<EmergencyContact> contacts,
                                             boolean liveSharingConsent,
                                             String senderName,
                                             String triggerReason,
                                             DispatchListener listener) {
        SosLocationHelper.fetchCurrentLocation(appContext, LOCATION_TIMEOUT_MS, locationResult -> {
            if (locationResult.isAvailable()) {
                session.setLocationAvailableResult(
                        locationResult.getLatitude(),
                        locationResult.getLongitude(),
                        locationResult.getAccuracyMeters(),
                        locationResult.getProvider()
                );
            } else {
                session.setLocationUnavailableResult(locationResult.getUnavailableReason());
            }

            listener.onProgressUpdate("Sending SOS SMS to " + contacts.size() + " contact(s)...");

            String alertMessage = buildAlertMessage(senderName, session, locationResult, triggerReason);
            session.setAlertMessage(alertMessage);

            if (liveSharingConsent
                    && SosLocationHelper.hasLocationPermission(appContext)
                    && SessionManager.getCurrentUserId(appContext) != null) {
                LiveLocationSharingService.startSharing(appContext, session, senderName);
            } else if (liveSharingConsent) {
                String reason = !SosLocationHelper.hasLocationPermission(appContext)
                        ? "Location permission denied"
                        : "User not signed in to Firebase";
                session.setLiveSharingStopped(reason);
            } else {
                session.setLiveSharingStopped("Not enabled by user");
            }

            SosSmsHelper.sendAllForSession(appContext, session, updatedSession ->
                    recordInFirestore(appContext, updatedSession, senderName, listener));
        });
    }

    private static void recordInFirestore(Context appContext,
                                          SosSessionState session,
                                          String senderName,
                                          DispatchListener listener) {
        List<String> recipientPhones = new ArrayList<>();
        for (EmergencyContact contact : session.getContacts()) {
            String phone = ValidationUtils.normalizePhoneNumber(contact.getPhoneNumber());
            if (!phone.isEmpty()) {
                recipientPhones.add(phone);
            }
        }

        int sentOrDelivered = session.getSentOrDeliveredCount();
        String status;
        if (sentOrDelivered == session.getContacts().size()) {
            status = "sms_sent";
        } else if (sentOrDelivered > 0) {
            status = "sms_partial";
        } else if (session.getUnknownCount() > 0) {
            status = "sms_uncertain";
        } else {
            status = "recorded_only_sms_failed";
        }

        SosAlert alert = new SosAlert(
                null,
                null,
                senderName,
                session.getAlertMessage(),
                session.isLocationAvailable(),
                session.getLatitude(),
                session.getLongitude(),
                session.getLocationAccuracyMeters(),
                session.getLocationProvider(),
                session.getContacts().size(),
                recipientPhones,
                sentOrDelivered,
                session.getFailedCount(),
                status,
                session.getCreatedAt()
        );
        alert.setSessionId(session.getSessionId());
        alert.setSmsDeliveredCount(session.getDeliveredCount());
        alert.setSmsUnknownCount(session.getUnknownCount());
        alert.setSmsManualActionCount(session.getManualActionCount());
        alert.setLiveSharingEnabled(session.isLiveSharingRequested());

        SosAlertRepository.getInstance(appContext).recordSosAlertForCurrentUser(
                alert,
                new RepositoryCallback<SosAlert>() {
                    @Override
                    public void onSuccess(SosAlert savedAlert) {
                        session.setFirestoreSuccess(savedAlert.getId());
                        session.setDispatchInProgress(false);
                        SosSessionManager.getInstance().notifySessionUpdated();
                        listener.onFinished(session);
                    }

                    @Override
                    public void onError(String errorMessage) {
                        session.setFirestoreFailure(errorMessage);
                        session.setDispatchInProgress(false);
                        SosSessionManager.getInstance().notifySessionUpdated();
                        listener.onFinished(session);
                    }
                }
        );
    }

    private static String buildAlertMessage(String senderName,
                                            SosSessionState session,
                                            SosLocationHelper.LocationResult locationResult,
                                            String triggerReason) {
        StringBuilder sb = new StringBuilder();
        if (!senderName.isEmpty()) {
            sb.append("EMERGENCY SOS from ").append(senderName).append("! I need immediate help.");
        } else {
            sb.append("EMERGENCY SOS! I need immediate help.");
        }
        if (triggerReason != null && !triggerReason.trim().isEmpty()) {
            sb.append("\nTrigger: ").append(triggerReason.trim());
        }
        sb.append("\nLocation: ").append(locationResult.formatForAlert());
        if (session.isLiveSharingRequested()) {
            sb.append("\nLive SOS Session: ").append(session.getSessionId())
                    .append(" | Code: ").append(session.getShareCode());
        }
        return sb.toString();
    }

    private static String resolveSenderName(Context appContext, UserProfile profile) {
        if (profile != null && profile.getFullName() != null && !profile.getFullName().trim().isEmpty()) {
            return profile.getFullName().trim();
        }
        return SessionManager.getCurrentUserDisplayName(appContext);
    }
}

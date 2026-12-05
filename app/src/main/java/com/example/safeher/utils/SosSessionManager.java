package com.example.safeher.utils;

import com.example.safeher.models.EmergencyContact;
import com.example.safeher.models.PoliceStation;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe in-memory coordinator for the active SOS session, per-recipient SMS states,
 * Firestore cloud logging status, live location-sharing state, and duplicate-tap protection.
 */
public final class SosSessionManager {

    private static final String SHARE_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final SosSessionManager INSTANCE = new SosSessionManager();

    public enum SmsRecipientStatus {
        PENDING("Pending"),
        SENDING("Sending"),
        SENT_TO_CARRIER("Sent to carrier"),
        DELIVERED("Delivered"),
        FAILED("Failed"),
        STATUS_UNKNOWN("Status unknown"),
        MANUAL_ACTION_REQUIRED("Manual action required");

        private final String label;

        SmsRecipientStatus(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public static final class RecipientSmsState {
        private final int index;
        private final String name;
        private final String phoneNumber;
        private SmsRecipientStatus status;
        private String statusDetail;
        private int attemptCount;
        private long lastUpdatedAt;

        public RecipientSmsState(int index, String name, String phoneNumber) {
            this.index = index;
            this.name = name != null && !name.trim().isEmpty() ? name.trim() : "Unnamed contact";
            this.phoneNumber = ValidationUtils.normalizePhoneNumber(phoneNumber);
            this.status = SmsRecipientStatus.PENDING;
            this.statusDetail = "";
            this.attemptCount = 0;
            this.lastUpdatedAt = System.currentTimeMillis();
        }

        public int getIndex() {
            return index;
        }

        public String getName() {
            return name;
        }

        public String getPhoneNumber() {
            return phoneNumber;
        }

        public synchronized SmsRecipientStatus getStatus() {
            return status;
        }

        public synchronized String getStatusDetail() {
            return statusDetail;
        }

        public synchronized int getAttemptCount() {
            return attemptCount;
        }

        public synchronized long getLastUpdatedAt() {
            return lastUpdatedAt;
        }

        public synchronized void markSending() {
            this.attemptCount++;
            this.status = SmsRecipientStatus.SENDING;
            this.statusDetail = "Submitting SMS to carrier...";
            this.lastUpdatedAt = System.currentTimeMillis();
        }

        public synchronized void updateStatus(SmsRecipientStatus newStatus, String detail) {
            // Never downgrade a DELIVERED confirmation back to SENT_TO_CARRIER or STATUS_UNKNOWN
            if (this.status == SmsRecipientStatus.DELIVERED
                    && (newStatus == SmsRecipientStatus.SENT_TO_CARRIER
                    || newStatus == SmsRecipientStatus.STATUS_UNKNOWN)) {
                return;
            }
            this.status = newStatus;
            this.statusDetail = detail != null ? detail : "";
            this.lastUpdatedAt = System.currentTimeMillis();
        }

        public synchronized boolean isRetryable() {
            return status == SmsRecipientStatus.FAILED;
        }

        public synchronized boolean needsManualAttention() {
            return status == SmsRecipientStatus.FAILED
                    || status == SmsRecipientStatus.MANUAL_ACTION_REQUIRED;
        }

        public synchronized boolean isSentOrDelivered() {
            return status == SmsRecipientStatus.SENT_TO_CARRIER
                    || status == SmsRecipientStatus.DELIVERED;
        }

        public synchronized boolean isUncertain() {
            return status == SmsRecipientStatus.STATUS_UNKNOWN;
        }
    }

    public static final class SosSessionState {
        private final String sessionId;
        private final String shareCode;
        private final long createdAt;
        private final List<EmergencyContact> contacts;
        private final List<RecipientSmsState> recipientStates;
        private boolean dispatchInProgress;
        private boolean retryInProgress;
        private String alertMessage = "";

        private boolean locationAvailable;
        private double latitude;
        private double longitude;
        private float locationAccuracyMeters;
        private String locationProvider = "";
        private String locationUnavailableReason = "Location not checked yet";

        private boolean firestoreRecorded;
        private String firestoreAlertId = "";
        private String firestoreError = "";

        private boolean liveSharingRequested;
        private boolean liveSharingActive;
        private double liveLatitude;
        private double liveLongitude;
        private float liveAccuracyMeters;
        private long liveLastUpdatedAt;
        private String liveSharingStatusMessage = "Not started";
        private String liveSharingError = "";

        private PoliceStation nearestPoliceStation;
        private String policeLookupStatus = "";

        public SosSessionState(String sessionId, String shareCode,
                               List<EmergencyContact> contacts, boolean liveSharingRequested) {
            this.sessionId = sessionId;
            this.shareCode = shareCode;
            this.createdAt = System.currentTimeMillis();
            this.contacts = contacts != null ? new ArrayList<>(contacts) : new ArrayList<>();
            this.recipientStates = new ArrayList<>();
            for (int i = 0; i < this.contacts.size(); i++) {
                EmergencyContact c = this.contacts.get(i);
                this.recipientStates.add(new RecipientSmsState(i, c.getName(), c.getPhoneNumber()));
            }
            this.liveSharingRequested = liveSharingRequested;
        }

        public String getSessionId() {
            return sessionId;
        }

        public String getShareCode() {
            return shareCode;
        }

        public long getCreatedAt() {
            return createdAt;
        }

        public List<EmergencyContact> getContacts() {
            return Collections.unmodifiableList(contacts);
        }

        public List<RecipientSmsState> getRecipientStates() {
            return Collections.unmodifiableList(recipientStates);
        }

        public synchronized boolean isDispatchInProgress() {
            return dispatchInProgress;
        }

        public synchronized void setDispatchInProgress(boolean dispatchInProgress) {
            this.dispatchInProgress = dispatchInProgress;
        }

        public synchronized boolean isRetryInProgress() {
            return retryInProgress;
        }

        public synchronized void setRetryInProgress(boolean retryInProgress) {
            this.retryInProgress = retryInProgress;
        }

        public synchronized String getAlertMessage() {
            return alertMessage;
        }

        public synchronized void setAlertMessage(String alertMessage) {
            this.alertMessage = alertMessage != null ? alertMessage : "";
        }

        public synchronized boolean isLocationAvailable() {
            return locationAvailable;
        }

        public synchronized double getLatitude() {
            return latitude;
        }

        public synchronized double getLongitude() {
            return longitude;
        }

        public synchronized float getLocationAccuracyMeters() {
            return locationAccuracyMeters;
        }

        public synchronized String getLocationProvider() {
            return locationProvider;
        }

        public synchronized String getLocationUnavailableReason() {
            return locationUnavailableReason;
        }

        public synchronized void setLocationAvailableResult(double latitude, double longitude,
                                                            float accuracyMeters, String provider) {
            this.locationAvailable = true;
            this.latitude = latitude;
            this.longitude = longitude;
            this.locationAccuracyMeters = accuracyMeters;
            this.locationProvider = provider != null ? provider : "";
            this.locationUnavailableReason = "";
        }

        public synchronized void setLocationUnavailableResult(String reason) {
            this.locationAvailable = false;
            this.locationUnavailableReason = reason != null ? reason : "Location unavailable";
        }

        public synchronized String getGoogleMapsLink() {
            if (!locationAvailable) {
                return "";
            }
            return String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", latitude, longitude);
        }

        public synchronized boolean isFirestoreRecorded() {
            return firestoreRecorded;
        }

        public synchronized String getFirestoreAlertId() {
            return firestoreAlertId;
        }

        public synchronized String getFirestoreError() {
            return firestoreError;
        }

        public synchronized void setFirestoreSuccess(String alertId) {
            this.firestoreRecorded = true;
            this.firestoreAlertId = alertId != null ? alertId : "";
            this.firestoreError = "";
        }

        public synchronized void setFirestoreFailure(String error) {
            this.firestoreRecorded = false;
            this.firestoreError = error != null ? error : "Failed to record SOS alert in Firestore.";
        }

        public synchronized boolean isLiveSharingRequested() {
            return liveSharingRequested;
        }

        public synchronized void setLiveSharingRequested(boolean liveSharingRequested) {
            this.liveSharingRequested = liveSharingRequested;
        }

        public synchronized boolean isLiveSharingActive() {
            return liveSharingActive;
        }

        public synchronized double getLiveLatitude() {
            return liveLatitude;
        }

        public synchronized double getLiveLongitude() {
            return liveLongitude;
        }

        public synchronized float getLiveAccuracyMeters() {
            return liveAccuracyMeters;
        }

        public synchronized long getLiveLastUpdatedAt() {
            return liveLastUpdatedAt;
        }

        public synchronized String getLiveSharingStatusMessage() {
            return liveSharingStatusMessage;
        }

        public synchronized String getLiveSharingError() {
            return liveSharingError;
        }

        public synchronized void setLiveSharingStarted(String statusMessage) {
            this.liveSharingActive = true;
            this.liveSharingStatusMessage = statusMessage != null ? statusMessage : "Live sharing active";
            this.liveSharingError = "";
        }

        public synchronized void updateLiveLocation(double lat, double lng, float accuracyMeters,
                                                      long timestamp, String statusMessage) {
            this.liveLatitude = lat;
            this.liveLongitude = lng;
            this.liveAccuracyMeters = accuracyMeters;
            this.liveLastUpdatedAt = timestamp;
            this.liveSharingStatusMessage = statusMessage != null ? statusMessage : "Live sharing active";
            this.liveSharingError = "";
        }

        public synchronized void setLiveSharingError(String error) {
            this.liveSharingError = error != null ? error : "";
        }

        public synchronized void setLiveSharingStatusMessage(String statusMessage) {
            this.liveSharingStatusMessage = statusMessage != null ? statusMessage : "";
        }

        public synchronized void setLiveSharingStopped(String statusMessage) {
            this.liveSharingActive = false;
            this.liveSharingStatusMessage = statusMessage != null ? statusMessage : "Live sharing stopped";
        }

        public synchronized PoliceStation getNearestPoliceStation() {
            return nearestPoliceStation;
        }

        public synchronized void setNearestPoliceStation(PoliceStation nearestPoliceStation) {
            this.nearestPoliceStation = nearestPoliceStation;
        }

        public synchronized String getPoliceLookupStatus() {
            return policeLookupStatus;
        }

        public synchronized void setPoliceLookupStatus(String policeLookupStatus) {
            this.policeLookupStatus = policeLookupStatus != null ? policeLookupStatus : "";
        }

        public List<RecipientSmsState> getRetryableRecipients() {
            List<RecipientSmsState> list = new ArrayList<>();
            for (RecipientSmsState state : recipientStates) {
                if (state.isRetryable()) {
                    list.add(state);
                }
            }
            return list;
        }

        public List<RecipientSmsState> getManualAttentionRecipients() {
            List<RecipientSmsState> list = new ArrayList<>();
            for (RecipientSmsState state : recipientStates) {
                if (state.needsManualAttention()) {
                    list.add(state);
                }
            }
            return list;
        }

        public int countByStatus(SmsRecipientStatus targetStatus) {
            int count = 0;
            for (RecipientSmsState state : recipientStates) {
                if (state.getStatus() == targetStatus) {
                    count++;
                }
            }
            return count;
        }

        public int getSentToCarrierOnlyCount() {
            return countByStatus(SmsRecipientStatus.SENT_TO_CARRIER);
        }

        public int getDeliveredCount() {
            return countByStatus(SmsRecipientStatus.DELIVERED);
        }

        public int getSentOrDeliveredCount() {
            return getSentToCarrierOnlyCount() + getDeliveredCount();
        }

        public int getFailedCount() {
            return countByStatus(SmsRecipientStatus.FAILED);
        }

        public int getUnknownCount() {
            return countByStatus(SmsRecipientStatus.STATUS_UNKNOWN);
        }

        public int getManualActionCount() {
            return countByStatus(SmsRecipientStatus.MANUAL_ACTION_REQUIRED);
        }

        public boolean hasAnyConfirmedSmsSuccess() {
            return getSentOrDeliveredCount() > 0;
        }

        public boolean hasAnyConfirmedOutcome() {
            return hasAnyConfirmedSmsSuccess() || firestoreRecorded;
        }

        public String buildSmsSummaryLine() {
            List<String> parts = new ArrayList<>();
            int delivered = getDeliveredCount();
            int sent = getSentToCarrierOnlyCount();
            int failed = getFailedCount();
            int unknown = getUnknownCount();
            int manual = getManualActionCount();
            int sending = countByStatus(SmsRecipientStatus.SENDING);
            int pending = countByStatus(SmsRecipientStatus.PENDING);

            if (delivered > 0) {
                parts.add(delivered + " delivered");
            }
            if (sent > 0) {
                parts.add(sent + " sent to carrier");
            }
            if (failed > 0) {
                parts.add(failed + " failed");
            }
            if (unknown > 0) {
                parts.add(unknown + " status unknown");
            }
            if (manual > 0) {
                parts.add(manual + " manual action required");
            }
            if (sending > 0) {
                parts.add(sending + " sending");
            }
            if (pending > 0) {
                parts.add(pending + " pending");
            }
            if (parts.isEmpty()) {
                return "No SMS recipients";
            }
            return String.join(", ", parts);
        }
    }

    public interface SessionListener {
        void onSessionUpdated(SosSessionState session);
    }

    private final CopyOnWriteArrayList<SessionListener> listeners = new CopyOnWriteArrayList<>();
    private SosSessionState currentSession;

    private SosSessionManager() {
    }

    public static SosSessionManager getInstance() {
        return INSTANCE;
    }

    public synchronized boolean isDispatchLocked() {
        return currentSession != null && currentSession.isDispatchInProgress();
    }

    public synchronized SosSessionState startNewSession(List<EmergencyContact> contacts,
                                                        boolean liveSharingRequested) {
        if (currentSession != null && currentSession.isDispatchInProgress()) {
            return null;
        }
        String sessionId = "SOS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.US);
        String shareCode = generateShareCode(6);
        currentSession = new SosSessionState(sessionId, shareCode, contacts, liveSharingRequested);
        currentSession.setDispatchInProgress(true);
        notifyListeners(currentSession);
        return currentSession;
    }

    public synchronized SosSessionState getCurrentSession() {
        return currentSession;
    }

    public void addListener(SessionListener listener) {
        if (listener != null) {
            listeners.addIfAbsent(listener);
        }
    }

    public void removeListener(SessionListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    public void notifySessionUpdated() {
        SosSessionState snapshot;
        synchronized (this) {
            snapshot = currentSession;
        }
        if (snapshot != null) {
            notifyListeners(snapshot);
        }
    }

    private void notifyListeners(SosSessionState session) {
        for (SessionListener listener : listeners) {
            listener.onSessionUpdated(session);
        }
    }

    private static String generateShareCode(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            int idx = SECURE_RANDOM.nextInt(SHARE_CODE_ALPHABET.length());
            sb.append(SHARE_CODE_ALPHABET.charAt(idx));
        }
        return sb.toString();
    }
}

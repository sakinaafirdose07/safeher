package com.example.safeher.utils;

import com.example.safeher.models.EmergencyContact;
import com.example.safeher.models.SafeJourney;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe in-memory coordinator and helper for Safe Journey state,
 * capability-token generation, check-in timing calculations, and share formatting.
 */
public final class SafeJourneyManager {

    public interface JourneyListener {
        void onJourneyUpdated(SafeJourney journey);
    }

    private static final String TOKEN_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final int SHARE_TOKEN_LENGTH = 16;
    private static final long CHECK_IN_WARNING_WINDOW_MS = 2L * 60L * 1000L;
    private static final long MIN_SHARE_EXPIRY_MS = 2L * 60L * 60L * 1000L;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final SafeJourneyManager INSTANCE = new SafeJourneyManager();

    private final CopyOnWriteArrayList<JourneyListener> listeners = new CopyOnWriteArrayList<>();
    private SafeJourney currentJourney;
    private String lastLocationError = "";
    private String lastSyncError = "";
    private String startSmsDispatchedJourneyId = "";
    private String arrivalSmsDispatchedJourneyId = "";
    private boolean autoSmsEnabledForCurrent = false;
    private String lastSmsStatus = "";
    private int lastSmsNotifiedCount = 0;

    private SafeJourneyManager() {
    }

    public static SafeJourneyManager getInstance() {
        return INSTANCE;
    }

    public void addListener(JourneyListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(JourneyListener listener) {
        listeners.remove(listener);
    }

    public synchronized SafeJourney getCurrentJourney() {
        return currentJourney;
    }

    public synchronized void setCurrentJourney(SafeJourney journey) {
        this.currentJourney = journey;
        if (journey == null) {
            this.lastSmsStatus = "";
            this.lastSmsNotifiedCount = 0;
            this.autoSmsEnabledForCurrent = false;
        }
        notifyListeners(journey);
    }

    public synchronized boolean claimStartSmsDispatch(String journeyId) {
        if (journeyId == null || journeyId.trim().isEmpty()
                || journeyId.equals(startSmsDispatchedJourneyId)) {
            return false;
        }
        startSmsDispatchedJourneyId = journeyId;
        return true;
    }

    public synchronized boolean claimArrivalSmsDispatch(String journeyId) {
        if (journeyId == null || journeyId.trim().isEmpty()
                || journeyId.equals(arrivalSmsDispatchedJourneyId)) {
            return false;
        }
        arrivalSmsDispatchedJourneyId = journeyId;
        return true;
    }

    public synchronized boolean isAutoSmsEnabledForCurrent() {
        return autoSmsEnabledForCurrent;
    }

    public synchronized void setAutoSmsEnabledForCurrent(boolean enabled) {
        this.autoSmsEnabledForCurrent = enabled;
        notifyListeners(currentJourney);
    }

    public synchronized String getLastSmsStatus() {
        return lastSmsStatus;
    }

    public synchronized int getLastSmsNotifiedCount() {
        return lastSmsNotifiedCount;
    }

    public synchronized void setSmsDispatchResult(String status, int notifiedCount) {
        this.lastSmsStatus = status != null ? status : "";
        this.lastSmsNotifiedCount = Math.max(0, notifiedCount);
        notifyListeners(currentJourney);
    }

    public synchronized String getLastLocationError() {
        return lastLocationError;
    }

    public synchronized void setLastLocationError(String error) {
        this.lastLocationError = error != null ? error : "";
        notifyListeners(currentJourney);
    }

    public synchronized String getLastSyncError() {
        return lastSyncError;
    }

    public synchronized void setLastSyncError(String error) {
        this.lastSyncError = error != null ? error : "";
        notifyListeners(currentJourney);
    }

    public void notifyJourneyUpdated() {
        SafeJourney snapshot;
        synchronized (this) {
            snapshot = currentJourney;
        }
        notifyListeners(snapshot);
    }

    private void notifyListeners(SafeJourney journey) {
        for (JourneyListener listener : listeners) {
            listener.onJourneyUpdated(journey);
        }
    }

    public static String generateJourneyId() {
        String hex = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.US);
        return "JRN-" + hex;
    }

    public static String generateShareToken() {
        StringBuilder sb = new StringBuilder(SHARE_TOKEN_LENGTH);
        for (int i = 0; i < SHARE_TOKEN_LENGTH; i++) {
            sb.append(TOKEN_ALPHABET.charAt(SECURE_RANDOM.nextInt(TOKEN_ALPHABET.length())));
        }
        return sb.toString();
    }

    public static long computeExpiryTimestamp(long nowMillis, int checkInDurationMinutes) {
        long durationMs = Math.max(1, checkInDurationMinutes) * 60L * 1000L;
        long shareWindowMs = Math.max(MIN_SHARE_EXPIRY_MS, durationMs * 2L);
        return nowMillis + shareWindowMs;
    }

    public static SafeJourney createNewJourney(String ownerUid,
                                               String ownerName,
                                               String destination,
                                               int checkInDurationMinutes,
                                               boolean sharingEnabled,
                                               List<EmergencyContact> selectedContacts,
                                               long nowMillis) {
        SafeJourney journey = new SafeJourney();
        journey.setJourneyId(generateJourneyId());
        journey.setOwnerUid(ownerUid != null ? ownerUid : "");
        journey.setOwnerName(ownerName != null ? ownerName : "");
        journey.setDestination(destination != null ? destination.trim() : "");
        journey.setStatus(SafeJourney.STATUS_ACTIVE);
        journey.setSharingEnabled(sharingEnabled);
        journey.setShareToken(generateShareToken());

        List<String> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        List<String> phones = new ArrayList<>();
        if (selectedContacts != null) {
            for (EmergencyContact contact : selectedContacts) {
                if (contact == null) {
                    continue;
                }
                if (contact.getId() != null && !contact.getId().trim().isEmpty()) {
                    ids.add(contact.getId().trim());
                }
                if (contact.getName() != null && !contact.getName().trim().isEmpty()) {
                    names.add(contact.getName().trim());
                }
                String normalizedPhone = ValidationUtils.normalizePhoneNumber(contact.getPhoneNumber());
                if (!normalizedPhone.isEmpty()) {
                    phones.add(normalizedPhone);
                }
            }
        }
        journey.setSelectedContactIds(ids);
        journey.setSelectedContactNames(names);
        journey.setSelectedContactPhones(phones);

        int safeMinutes = Math.max(1, checkInDurationMinutes);
        journey.setCheckInDurationMinutes(safeMinutes);
        journey.setStartedAt(nowMillis);
        journey.setLastCheckInAt(nowMillis);
        journey.setUpdatedAt(nowMillis);
        journey.setNextCheckInAt(nowMillis + safeMinutes * 60L * 1000L);
        journey.setExpiresAt(computeExpiryTimestamp(nowMillis, safeMinutes));
        journey.setEndedAt(0L);
        return journey;
    }

    public static long getRemainingCheckInMs(SafeJourney journey, long nowMillis) {
        if (journey == null || !journey.isOngoing()) {
            return 0L;
        }
        return Math.max(0L, journey.getNextCheckInAt() - nowMillis);
    }

    public static boolean isCheckInOverdue(SafeJourney journey, long nowMillis) {
        if (journey == null || !journey.isOngoing()) {
            return false;
        }
        return SafeJourney.STATUS_OVERDUE.equals(journey.getStatus())
                || nowMillis >= journey.getNextCheckInAt();
    }

    public static boolean isCheckInWarningDue(SafeJourney journey, long nowMillis) {
        if (journey == null || !journey.isOngoing() || isCheckInOverdue(journey, nowMillis)) {
            return false;
        }
        long remaining = journey.getNextCheckInAt() - nowMillis;
        long threshold = Math.min(CHECK_IN_WARNING_WINDOW_MS,
                Math.max(30_000L, (journey.getCheckInDurationMinutes() * 60L * 1000L) / 5L));
        return remaining <= threshold;
    }

    public static String formatCountdown(long remainingMs) {
        long totalSeconds = Math.max(0L, remainingMs / 1000L);
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0) {
            return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%02d:%02d", minutes, seconds);
    }

    public static String buildShareDeepLink(SafeJourney journey) {
        if (journey == null) {
            return "";
        }
        return "safeher://journey?journeyId=" + journey.getJourneyId()
                + "&token=" + journey.getShareToken();
    }

    public static String buildWebTrackingUrl(String firebaseProjectId, SafeJourney journey) {
        if (journey == null || firebaseProjectId == null || firebaseProjectId.trim().isEmpty()) {
            return "";
        }
        return "https://" + firebaseProjectId.trim() + ".web.app/track.html?journeyId="
                + journey.getJourneyId() + "&token=" + journey.getShareToken();
    }

    public static String buildShareMessage(SafeJourney journey) {
        return buildShareMessage(journey, null);
    }

    public static String buildShareMessage(SafeJourney journey, String firebaseProjectId) {
        if (journey == null) {
            return "";
        }
        String sender = journey.getOwnerName() != null && !journey.getOwnerName().trim().isEmpty()
                ? journey.getOwnerName().trim() : "SafeHer User";
        StringBuilder sb = new StringBuilder();
        sb.append("SafeHer Live Journey: ").append(sender)
                .append(" is sharing their live trip to ").append(journey.getDestination()).append(".\n");

        if (journey.getLatitude() != 0d || journey.getLongitude() != 0d) {
            sb.append(String.format(Locale.US, "Start GPS: %.6f, %.6f\n",
                    journey.getLatitude(), journey.getLongitude()));
            sb.append(String.format(Locale.US, "Start Map: https://maps.google.com/?q=%.6f,%.6f\n",
                    journey.getLatitude(), journey.getLongitude()));
        } else {
            sb.append("Start GPS: Acquiring initial fix...\n");
        }

        String webUrl = buildWebTrackingUrl(firebaseProjectId, journey);
        if (!webUrl.isEmpty()) {
            sb.append("Live Tracking Link: ").append(webUrl).append("\n");
        }
        sb.append("SafeHer App Link: ").append(buildShareDeepLink(journey));
        return sb.toString();
    }

    public static String buildArrivalMessage(SafeJourney journey) {
        if (journey == null) {
            return "SafeHer Update: I have safely arrived at my destination. Journey has been completed.";
        }
        String sender = journey.getOwnerName() != null && !journey.getOwnerName().trim().isEmpty()
                ? journey.getOwnerName().trim() : "SafeHer User";
        return String.format(Locale.US,
                "SafeHer Update: %s has safely arrived at %s. Journey has been completed.",
                sender, journey.getDestination());
    }
}

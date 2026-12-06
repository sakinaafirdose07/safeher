package com.example.safeher.models;

import java.util.ArrayList;
import java.util.List;

/**
 * Owner-only Safe Journey document stored in Firestore under safe_journeys/{journeyId}.
 */
public class SafeJourney {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_OVERDUE = "OVERDUE";
    public static final String STATUS_ARRIVED = "ARRIVED";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String STATUS_ENDED = "ENDED";

    private String journeyId;
    private String ownerUid;
    private String ownerName;
    private String destination;
    private String status;
    private boolean sharingEnabled;
    private String shareToken;
    private List<String> selectedContactIds = new ArrayList<>();
    private List<String> selectedContactNames = new ArrayList<>();
    private List<String> selectedContactPhones = new ArrayList<>();
    private double latitude;
    private double longitude;
    private float accuracyMeters;
    private String provider;
    private int checkInDurationMinutes;
    private long nextCheckInAt;
    private long lastCheckInAt;
    private long expiresAt;
    private long startedAt;
    private long updatedAt;
    private long endedAt;

    /**
     * Required empty constructor for Firestore deserialization.
     */
    public SafeJourney() {
    }

    public String getJourneyId() {
        return journeyId;
    }

    public void setJourneyId(String journeyId) {
        this.journeyId = journeyId;
    }

    public String getOwnerUid() {
        return ownerUid;
    }

    public void setOwnerUid(String ownerUid) {
        this.ownerUid = ownerUid;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public boolean isSharingEnabled() {
        return sharingEnabled;
    }

    public void setSharingEnabled(boolean sharingEnabled) {
        this.sharingEnabled = sharingEnabled;
    }

    public String getShareToken() {
        return shareToken;
    }

    public void setShareToken(String shareToken) {
        this.shareToken = shareToken;
    }

    public List<String> getSelectedContactIds() {
        return selectedContactIds;
    }

    public void setSelectedContactIds(List<String> selectedContactIds) {
        this.selectedContactIds = selectedContactIds != null ? selectedContactIds : new ArrayList<>();
    }

    public List<String> getSelectedContactNames() {
        return selectedContactNames;
    }

    public void setSelectedContactNames(List<String> selectedContactNames) {
        this.selectedContactNames = selectedContactNames != null ? selectedContactNames : new ArrayList<>();
    }

    public List<String> getSelectedContactPhones() {
        return selectedContactPhones;
    }

    public void setSelectedContactPhones(List<String> selectedContactPhones) {
        this.selectedContactPhones = selectedContactPhones != null ? selectedContactPhones : new ArrayList<>();
    }

    public double getLatitude() {
        return latitude;
    }

    public void setLatitude(double latitude) {
        this.latitude = latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public void setLongitude(double longitude) {
        this.longitude = longitude;
    }

    public float getAccuracyMeters() {
        return accuracyMeters;
    }

    public void setAccuracyMeters(float accuracyMeters) {
        this.accuracyMeters = accuracyMeters;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public int getCheckInDurationMinutes() {
        return checkInDurationMinutes;
    }

    public void setCheckInDurationMinutes(int checkInDurationMinutes) {
        this.checkInDurationMinutes = checkInDurationMinutes;
    }

    public long getNextCheckInAt() {
        return nextCheckInAt;
    }

    public void setNextCheckInAt(long nextCheckInAt) {
        this.nextCheckInAt = nextCheckInAt;
    }

    public long getLastCheckInAt() {
        return lastCheckInAt;
    }

    public void setLastCheckInAt(long lastCheckInAt) {
        this.lastCheckInAt = lastCheckInAt;
    }

    public long getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(long expiresAt) {
        this.expiresAt = expiresAt;
    }

    public long getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(long startedAt) {
        this.startedAt = startedAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }

    public long getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(long endedAt) {
        this.endedAt = endedAt;
    }

    public boolean isOngoing() {
        return STATUS_ACTIVE.equals(status) || STATUS_OVERDUE.equals(status);
    }

    public SharedJourneyView toSharedView() {
        SharedJourneyView view = new SharedJourneyView();
        view.setJourneyId(journeyId);
        view.setOwnerUid(ownerUid);
        view.setOwnerName(ownerName);
        view.setDestination(destination);
        view.setStatus(status);
        view.setSharingEnabled(sharingEnabled);
        view.setShareToken(shareToken);
        view.setLatitude(latitude);
        view.setLongitude(longitude);
        view.setAccuracyMeters(accuracyMeters);
        view.setProvider(provider);
        view.setNextCheckInAt(nextCheckInAt);
        view.setExpiresAt(expiresAt);
        view.setStartedAt(startedAt);
        view.setUpdatedAt(updatedAt);
        view.setEndedAt(endedAt);
        return view;
    }
}

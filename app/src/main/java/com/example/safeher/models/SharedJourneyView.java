package com.example.safeher.models;

/**
 * Viewer-safe projection of a shared Safe Journey stored at
 * safe_journeys/{journeyId}/shares/{shareToken}.
 * Excludes private contact lists and phone numbers.
 */
public class SharedJourneyView {

    private String journeyId;
    private String ownerUid;
    private String ownerName;
    private String destination;
    private String status;
    private boolean sharingEnabled;
    private String shareToken;
    private double latitude;
    private double longitude;
    private float accuracyMeters;
    private String provider;
    private long nextCheckInAt;
    private long expiresAt;
    private long startedAt;
    private long updatedAt;
    private long endedAt;

    /**
     * Required empty constructor for Firestore deserialization.
     */
    public SharedJourneyView() {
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

    public long getNextCheckInAt() {
        return nextCheckInAt;
    }

    public void setNextCheckInAt(long nextCheckInAt) {
        this.nextCheckInAt = nextCheckInAt;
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
}

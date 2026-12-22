package com.example.safeher.models;

/**
 * Represents a live SOS location-sharing session stored in Firestore under
 * live_sos_sessions/{sessionId}.
 */
public class LiveSosSession {
    private String sessionId;
    private String ownerUid;
    private String ownerName;
    private String shareCode;
    private boolean active;
    private double latitude;
    private double longitude;
    private float accuracyMeters;
    private String provider;
    private long startedAt;
    private long updatedAt;
    private long endedAt;

    /**
     * Required empty constructor for Firestore deserialization.
     */
    public LiveSosSession() {
    }

    public LiveSosSession(String sessionId, String ownerUid, String ownerName, String shareCode,
                          boolean active, double latitude, double longitude, float accuracyMeters,
                          String provider, long startedAt, long updatedAt, long endedAt) {
        this.sessionId = sessionId;
        this.ownerUid = ownerUid;
        this.ownerName = ownerName;
        this.shareCode = shareCode;
        this.active = active;
        this.latitude = latitude;
        this.longitude = longitude;
        this.accuracyMeters = accuracyMeters;
        this.provider = provider;
        this.startedAt = startedAt;
        this.updatedAt = updatedAt;
        this.endedAt = endedAt;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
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

    public String getShareCode() {
        return shareCode;
    }

    public void setShareCode(String shareCode) {
        this.shareCode = shareCode;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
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

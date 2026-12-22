package com.example.safeher.models;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents a client-recorded SOS emergency event stored under users/{uid}/sos_alerts/{alertId}.
 * Note: Firestore only persists the alert record; automated push/cloud SMS delivery requires
 * a server-side Cloud Function or FCM setup.
 */
public class SosAlert {
    private String id;
    private String sessionId;
    private String userId;
    private String userName;
    private String message;
    private boolean locationAvailable;
    private double latitude;
    private double longitude;
    private float locationAccuracyMeters;
    private String locationProvider;
    private int recipientCount;
    private List<String> recipientPhones = new ArrayList<>();
    private int smsSentCount;
    private int smsDeliveredCount;
    private int smsFailedCount;
    private int smsUnknownCount;
    private int smsManualActionCount;
    private boolean liveSharingEnabled;
    private String status;
    private long createdAt;
    private long updatedAt;

    /**
     * Required empty constructor for Firestore deserialization.
     */
    public SosAlert() {
    }

    public SosAlert(String id, String userId, String userName, String message,
                    boolean locationAvailable, double latitude, double longitude,
                    float locationAccuracyMeters, String locationProvider,
                    int recipientCount, List<String> recipientPhones,
                    int smsSentCount, int smsFailedCount, String status, long createdAt) {
        this.id = id;
        this.userId = userId;
        this.userName = userName;
        this.message = message;
        this.locationAvailable = locationAvailable;
        this.latitude = latitude;
        this.longitude = longitude;
        this.locationAccuracyMeters = locationAccuracyMeters;
        this.locationProvider = locationProvider;
        this.recipientCount = recipientCount;
        this.recipientPhones = recipientPhones != null ? new ArrayList<>(recipientPhones) : new ArrayList<>();
        this.smsSentCount = smsSentCount;
        this.smsFailedCount = smsFailedCount;
        this.status = status;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public boolean isLocationAvailable() {
        return locationAvailable;
    }

    public void setLocationAvailable(boolean locationAvailable) {
        this.locationAvailable = locationAvailable;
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

    public float getLocationAccuracyMeters() {
        return locationAccuracyMeters;
    }

    public void setLocationAccuracyMeters(float locationAccuracyMeters) {
        this.locationAccuracyMeters = locationAccuracyMeters;
    }

    public String getLocationProvider() {
        return locationProvider;
    }

    public void setLocationProvider(String locationProvider) {
        this.locationProvider = locationProvider;
    }

    public int getRecipientCount() {
        return recipientCount;
    }

    public void setRecipientCount(int recipientCount) {
        this.recipientCount = recipientCount;
    }

    public List<String> getRecipientPhones() {
        return recipientPhones;
    }

    public void setRecipientPhones(List<String> recipientPhones) {
        this.recipientPhones = recipientPhones != null ? new ArrayList<>(recipientPhones) : new ArrayList<>();
    }

    public int getSmsSentCount() {
        return smsSentCount;
    }

    public void setSmsSentCount(int smsSentCount) {
        this.smsSentCount = smsSentCount;
    }

    public int getSmsDeliveredCount() {
        return smsDeliveredCount;
    }

    public void setSmsDeliveredCount(int smsDeliveredCount) {
        this.smsDeliveredCount = smsDeliveredCount;
    }

    public int getSmsFailedCount() {
        return smsFailedCount;
    }

    public void setSmsFailedCount(int smsFailedCount) {
        this.smsFailedCount = smsFailedCount;
    }

    public int getSmsUnknownCount() {
        return smsUnknownCount;
    }

    public void setSmsUnknownCount(int smsUnknownCount) {
        this.smsUnknownCount = smsUnknownCount;
    }

    public int getSmsManualActionCount() {
        return smsManualActionCount;
    }

    public void setSmsManualActionCount(int smsManualActionCount) {
        this.smsManualActionCount = smsManualActionCount;
    }

    public boolean isLiveSharingEnabled() {
        return liveSharingEnabled;
    }

    public void setLiveSharingEnabled(boolean liveSharingEnabled) {
        this.liveSharingEnabled = liveSharingEnabled;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }
}

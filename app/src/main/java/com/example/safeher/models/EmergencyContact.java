package com.example.safeher.models;

/**
 * Reusable model representing a user's trusted emergency contact.
 * Stored in Cloud Firestore under users/{uid}/emergency_contacts/{contactId}.
 * Used by Member 1 for contact management and Member 2 for SOS alert dispatch.
 */
public class EmergencyContact {
    private String id;
    private String userId;
    private String name;
    private String phoneNumber;
    private long createdAt;
    private long updatedAt;

    /**
     * Required empty constructor for Firestore deserialization.
     */
    public EmergencyContact() {
    }

    public EmergencyContact(String id, String userId, String name, String phoneNumber,
                            long createdAt, long updatedAt) {
        this.id = id;
        this.userId = userId;
        this.name = name;
        this.phoneNumber = phoneNumber;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public EmergencyContact(String name, String phoneNumber) {
        this.name = name;
        this.phoneNumber = phoneNumber;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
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

package com.example.safeher.models;

/**
 * Represents a SafeHer user profile stored in Cloud Firestore under users/{uid}.
 */
public class UserProfile {
    private String uid;
    private String fullName;
    private String email;
    private String phoneNumber;
    private long createdAt;
    private long updatedAt;

    /**
     * Required empty constructor for Firestore deserialization.
     */
    public UserProfile() {
    }

    public UserProfile(String uid, String fullName, String email, String phoneNumber,
                       long createdAt, long updatedAt) {
        this.uid = uid;
        this.fullName = fullName;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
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

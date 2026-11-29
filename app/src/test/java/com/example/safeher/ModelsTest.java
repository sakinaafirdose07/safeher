package com.example.safeher;

import com.example.safeher.models.EmergencyContact;
import com.example.safeher.models.UserProfile;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Unit tests for SafeHer data models.
 */
public class ModelsTest {

    @Test
    public void userProfile_gettersAndSettersWork() {
        UserProfile profile = new UserProfile("uid123", "Priya Nair", "priya@example.com", "9876543210", 100L, 200L);
        assertEquals("uid123", profile.getUid());
        assertEquals("Priya Nair", profile.getFullName());
        assertEquals("priya@example.com", profile.getEmail());
        assertEquals("9876543210", profile.getPhoneNumber());
        assertEquals(100L, profile.getCreatedAt());
        assertEquals(200L, profile.getUpdatedAt());
    }

    @Test
    public void emergencyContact_gettersAndSettersWork() {
        EmergencyContact contact = new EmergencyContact("c1", "uid123", "Mom", "+919876543210", 10L, 20L);
        assertEquals("c1", contact.getId());
        assertEquals("uid123", contact.getUserId());
        assertEquals("Mom", contact.getName());
        assertEquals("+919876543210", contact.getPhoneNumber());
    }
}

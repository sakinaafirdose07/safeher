package com.example.safeher;

import com.example.safeher.models.EmergencyContact;
import com.example.safeher.models.LiveSosSession;
import com.example.safeher.models.PoliceStation;
import com.example.safeher.models.SosAlert;
import com.example.safeher.models.UserProfile;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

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

    @Test
    public void sosModels_gettersAndSettersWork() {
        SosAlert alert = new SosAlert(
                "a1", "uid1", "Ananya", "Help!", true, 12.97, 77.59, 10f, "gps",
                1, Collections.singletonList("+919876543210"), 1, 0, "sms_sent", 1000L
        );
        alert.setSessionId("SOS-1234");
        alert.setLiveSharingEnabled(true);
        assertEquals("SOS-1234", alert.getSessionId());
        assertTrue(alert.isLiveSharingEnabled());

        LiveSosSession live = new LiveSosSession(
                "SOS-1234", "uid1", "Ananya", "AB12CD", true,
                12.97, 77.59, 8f, "gps", 1000L, 2000L, 0L
        );
        assertTrue(live.isActive());
        assertEquals("AB12CD", live.getShareCode());

        PoliceStation station = new PoliceStation("Central Station", "Main Rd", 12.97, 77.59, 450f, "080-2222");
        assertEquals("450 m away", station.formatDistance());
        assertTrue(station.hasPhoneNumber());
    }
}

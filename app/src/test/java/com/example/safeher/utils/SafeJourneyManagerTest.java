package com.example.safeher.utils;

import com.example.safeher.models.EmergencyContact;
import com.example.safeher.models.SafeJourney;
import com.example.safeher.models.SharedJourneyView;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class SafeJourneyManagerTest {

    @Test
    public void generateIdsAndTokensAreUniqueAndValidLength() {
        String id1 = SafeJourneyManager.generateJourneyId();
        String id2 = SafeJourneyManager.generateJourneyId();
        assertTrue(id1.startsWith("JRN-"));
        assertTrue(id1.length() >= 16);
        assertNotEquals(id1, id2);

        String token1 = SafeJourneyManager.generateShareToken();
        String token2 = SafeJourneyManager.generateShareToken();
        assertTrue(token1.length() >= 12);
        assertNotEquals(token1, token2);
    }

    @Test
    public void createNewJourneyPopulatesFieldsAndSharedProjection() {
        EmergencyContact c1 = new EmergencyContact("c1", "uid1", "Mom", "+919876543210", 1L, 1L);
        long now = 1_700_000_000_000L;

        SafeJourney journey = SafeJourneyManager.createNewJourney(
                "uid1",
                "Asha",
                "  Indiranagar Metro  ",
                30,
                true,
                Arrays.asList(c1),
                now
        );

        assertEquals("uid1", journey.getOwnerUid());
        assertEquals("Asha", journey.getOwnerName());
        assertEquals("Indiranagar Metro", journey.getDestination());
        assertEquals(SafeJourney.STATUS_ACTIVE, journey.getStatus());
        assertTrue(journey.isSharingEnabled());
        assertTrue(journey.isOngoing());
        assertEquals(1, journey.getSelectedContactIds().size());
        assertEquals("Mom", journey.getSelectedContactNames().get(0));
        assertEquals(now + 30L * 60L * 1000L, journey.getNextCheckInAt());
        assertTrue(journey.getExpiresAt() > journey.getNextCheckInAt());

        journey.setLatitude(12.9784);
        journey.setLongitude(77.6408);
        SharedJourneyView shared = journey.toSharedView();
        assertEquals(journey.getJourneyId(), shared.getJourneyId());
        assertEquals(journey.getShareToken(), shared.getShareToken());
        assertEquals("Indiranagar Metro", shared.getDestination());
        assertEquals(12.9784, shared.getLatitude(), 0.00001);
        assertEquals(77.6408, shared.getLongitude(), 0.00001);
    }

    @Test
    public void checkInTimingWarningAndOverdueTransitionsWork() {
        long start = 1_000_000L;
        SafeJourney journey = SafeJourneyManager.createNewJourney(
                "uid1", "Asha", "Home", 10, true, Collections.emptyList(), start);

        // 5 minutes remaining -> not warning, not overdue
        long mid = start + 5L * 60L * 1000L;
        assertEquals(5L * 60L * 1000L, SafeJourneyManager.getRemainingCheckInMs(journey, mid));
        assertFalse(SafeJourneyManager.isCheckInWarningDue(journey, mid));
        assertFalse(SafeJourneyManager.isCheckInOverdue(journey, mid));
        assertEquals("05:00", SafeJourneyManager.formatCountdown(5L * 60L * 1000L));

        // 1 minute remaining -> warning due, not overdue
        long nearEnd = start + 9L * 60L * 1000L;
        assertTrue(SafeJourneyManager.isCheckInWarningDue(journey, nearEnd));
        assertFalse(SafeJourneyManager.isCheckInOverdue(journey, nearEnd));

        // Past deadline -> overdue, not warning
        long past = start + 10L * 60L * 1000L;
        assertEquals(0L, SafeJourneyManager.getRemainingCheckInMs(journey, past));
        assertFalse(SafeJourneyManager.isCheckInWarningDue(journey, past));
        assertTrue(SafeJourneyManager.isCheckInOverdue(journey, past));
    }

    @Test
    public void shareAndArrivalMessagesIncludeRequiredDetails() {
        SafeJourney journey = SafeJourneyManager.createNewJourney(
                "uid1", "Ume", "Hostel", 15, true, Collections.emptyList(), 1_000L);
        journey.setLatitude(12.9784);
        journey.setLongitude(77.6408);

        String deepLink = SafeJourneyManager.buildShareDeepLink(journey);
        assertTrue(deepLink.startsWith("safeher://journey?journeyId=JRN-"));
        assertTrue(deepLink.contains("&token=" + journey.getShareToken()));

        String webUrl = SafeJourneyManager.buildWebTrackingUrl("safeher-4c61a", journey);
        assertTrue(webUrl.startsWith("https://safeher-4c61a.web.app/track.html?journeyId=JRN-"));
        assertTrue(webUrl.contains("&token=" + journey.getShareToken()));

        String shareMsg = SafeJourneyManager.buildShareMessage(journey, "safeher-4c61a");
        assertTrue(shareMsg.contains("Ume"));
        assertTrue(shareMsg.contains("Hostel"));
        assertTrue(shareMsg.contains("12.978400, 77.640800"));
        assertTrue(shareMsg.contains("https://maps.google.com/?q=12.978400,77.640800"));
        assertTrue(shareMsg.contains(webUrl));
        assertTrue(shareMsg.contains(deepLink));

        String arrivalMsg = SafeJourneyManager.buildArrivalMessage(journey);
        assertEquals("SafeHer Update: Ume has safely arrived at Hostel. Journey has been completed.", arrivalMsg);
    }

    @Test
    public void duplicateSmsDispatchIsPreventedPerJourney() {
        SafeJourneyManager manager = SafeJourneyManager.getInstance();
        String id = SafeJourneyManager.generateJourneyId();
        assertTrue(manager.claimStartSmsDispatch(id));
        assertFalse(manager.claimStartSmsDispatch(id));

        assertTrue(manager.claimArrivalSmsDispatch(id));
        assertFalse(manager.claimArrivalSmsDispatch(id));
    }

    @Test
    public void smsSummaryDistinguishesSubmittedFromDelivered() {
        SafeJourneySmsHelper.SmsDispatchSummary summary =
                new SafeJourneySmsHelper.SmsDispatchSummary(2, "Submitting...");
        summary.markSubmitted();
        assertEquals(1, summary.getSubmittedCount());
        assertEquals(0, summary.getDeliveredCount());
        assertTrue(summary.getStatusMessage().contains("awaiting delivery confirmation"));

        summary.markDelivered();
        assertEquals(1, summary.getDeliveredCount());
        assertTrue(summary.getStatusMessage().contains("Delivered to 1/2"));
    }
}

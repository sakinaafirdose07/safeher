package com.example.safeher;

import com.example.safeher.models.EmergencyContact;
import com.example.safeher.utils.SosSessionManager;
import com.example.safeher.utils.SosSessionManager.RecipientSmsState;
import com.example.safeher.utils.SosSessionManager.SmsRecipientStatus;
import com.example.safeher.utils.SosSessionManager.SosSessionState;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for SOS session state management, per-recipient status tracking,
 * duplicate prevention, and selective retry/manual-attention filtering.
 */
public class SosSessionManagerTest {

    private List<EmergencyContact> fourContacts() {
        return Arrays.asList(
                new EmergencyContact("Mom", "+919876543210"),
                new EmergencyContact("Dad", "+919876543211"),
                new EmergencyContact("Sister", "+919876543212"),
                new EmergencyContact("Friend", "+919876543213")
        );
    }

    @Test
    public void singleContact_sentToCarrierThenDelivered_neverDowngrades() {
        SosSessionState state = new SosSessionState(
                "SOS-TEST01", "AB12CD",
                Collections.singletonList(new EmergencyContact("Mom", "+919876543210")),
                true
        );
        RecipientSmsState r = state.getRecipientStates().get(0);
        assertEquals(SmsRecipientStatus.PENDING, r.getStatus());

        r.markSending();
        assertEquals(SmsRecipientStatus.SENDING, r.getStatus());
        assertEquals(1, r.getAttemptCount());

        r.updateStatus(SmsRecipientStatus.SENT_TO_CARRIER, "Accepted by carrier");
        assertEquals(SmsRecipientStatus.SENT_TO_CARRIER, r.getStatus());
        assertTrue(r.isSentOrDelivered());
        assertFalse(r.isRetryable());

        r.updateStatus(SmsRecipientStatus.DELIVERED, "Delivered");
        assertEquals(SmsRecipientStatus.DELIVERED, r.getStatus());

        // Late SENT or timeout must never downgrade DELIVERED
        r.updateStatus(SmsRecipientStatus.STATUS_UNKNOWN, "Late timeout");
        assertEquals(SmsRecipientStatus.DELIVERED, r.getStatus());
    }

    @Test
    public void fourContacts_mixedStatuses_filtersRetryAndManualAttentionSafely() {
        SosSessionState state = new SosSessionState("SOS-TEST02", "XYZ123", fourContacts(), false);
        List<RecipientSmsState> list = state.getRecipientStates();

        list.get(0).updateStatus(SmsRecipientStatus.SENT_TO_CARRIER, "Sent");
        list.get(1).updateStatus(SmsRecipientStatus.SENT_TO_CARRIER, "Sent");
        list.get(2).updateStatus(SmsRecipientStatus.FAILED, "No service");
        list.get(3).updateStatus(SmsRecipientStatus.STATUS_UNKNOWN, "Callback delayed");

        assertEquals(2, state.getSentToCarrierOnlyCount());
        assertEquals(1, state.getFailedCount());
        assertEquals(1, state.getUnknownCount());
        assertEquals("2 sent to carrier, 1 failed, 1 status unknown", state.buildSmsSummaryLine());

        // Only confirmed FAILED recipient is retryable or needs manual SMS composer
        List<RecipientSmsState> retryable = state.getRetryableRecipients();
        assertEquals(1, retryable.size());
        assertEquals("Sister", retryable.get(0).getName());

        List<RecipientSmsState> manualAttention = state.getManualAttentionRecipients();
        assertEquals(1, manualAttention.size());
        assertEquals("Sister", manualAttention.get(0).getName());
        assertTrue(list.get(3).isUncertain());
    }

    @Test
    public void unconfirmedOutcome_isFalseWhenSmsAndFirestoreBothFailed() {
        SosSessionState state = new SosSessionState(
                "SOS-TEST03", "QWE456",
                Collections.singletonList(new EmergencyContact("Mom", "+919876543210")),
                false
        );
        state.getRecipientStates().get(0).updateStatus(SmsRecipientStatus.FAILED, "Radio off");
        state.setFirestoreFailure("PERMISSION_DENIED");

        assertFalse(state.hasAnyConfirmedSmsSuccess());
        assertFalse(state.hasAnyConfirmedOutcome());
    }

    @Test
    public void duplicateDispatchPrevention_locksWhileInProgress() {
        SosSessionManager manager = SosSessionManager.getInstance();
        SosSessionState existing = manager.getCurrentSession();
        if (existing != null) {
            existing.setDispatchInProgress(false);
        }

        SosSessionState first = manager.startNewSession(fourContacts(), true);
        assertNotNull(first);
        assertTrue(manager.isDispatchLocked());

        // Second tap while dispatchInProgress is true must be rejected
        SosSessionState duplicate = manager.startNewSession(fourContacts(), true);
        assertNull(duplicate);

        first.setDispatchInProgress(false);
        assertFalse(manager.isDispatchLocked());
    }

    @Test
    public void liveLocationState_updatesAndStopsCleanly() {
        SosSessionState state = new SosSessionState("SOS-TEST04", "LMN789", fourContacts(), true);
        state.setLiveSharingStarted("Active");
        assertTrue(state.isLiveSharingActive());

        state.updateLiveLocation(12.9716, 77.5946, 15f, 1700000000000L, "Updated");
        assertEquals(12.9716, state.getLiveLatitude(), 0.0001);
        assertEquals(77.5946, state.getLiveLongitude(), 0.0001);
        assertEquals(1700000000000L, state.getLiveLastUpdatedAt());

        state.setLiveSharingStopped("Stopped by user");
        assertFalse(state.isLiveSharingActive());
    }
}

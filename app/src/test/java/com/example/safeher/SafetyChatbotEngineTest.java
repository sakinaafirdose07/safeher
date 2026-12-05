package com.example.safeher;

import com.example.safeher.models.ChatMessage;
import com.example.safeher.utils.SafetyChatbotEngine;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for SafeHer's offline rule-based SafetyChatbotEngine and ChatMessage actions.
 */
public class SafetyChatbotEngineTest {

    @Test
    public void welcomeMessage_includesTopicsAndEmergencyDisclaimer() {
        String welcome = SafetyChatbotEngine.getWelcomeMessage();
        assertTrue(welcome.contains("Emergency safety steps"));
        assertTrue(welcome.contains("SOS"));
        assertTrue(welcome.contains("not an emergency service"));
    }

    @Test
    public void emergencyQuery_returnsEmergencyStepsWithoutActionButton() {
        SafetyChatbotEngine.ChatbotResponse response =
                SafetyChatbotEngine.getResponse("What should I do in an emergency?");
        assertTrue(response.getMessage().contains("Emergency Safety Steps"));
        assertTrue(response.getMessage().contains("SOS"));
        assertTrue(response.getMessage().contains("112"));
        assertTrue(response.getMessage().contains("not an emergency service"));
        assertFalse(response.hasAction());
        assertEquals(ChatMessage.ACTION_NONE, response.getActionType());
    }

    @Test
    public void trustedContactsQuery_mentionsEmergencyContactsWithoutActionButton() {
        SafetyChatbotEngine.ChatbotResponse response =
                SafetyChatbotEngine.getResponse("How do I contact my trusted family?");
        assertTrue(response.getMessage().contains("My Emergency Contacts"));
        assertTrue(response.getMessage().contains("SOS"));
        assertFalse(response.hasAction());
    }

    @Test
    public void journeySafetyQuery_returnsCommuteChecklistWithoutActionButton() {
        SafetyChatbotEngine.ChatbotResponse response =
                SafetyChatbotEngine.getResponse("Give me night journey safety tips");
        assertTrue(response.getMessage().contains("Safe Journey"));
        assertTrue(response.getMessage().contains("vehicle number"));
        assertFalse(response.hasAction());
    }

    @Test
    public void nearbyHelpQuery_returnsSafeRefugeGuidance() {
        String reply = SafetyChatbotEngine.getReply("How can I find nearby police or hospital help?");
        assertTrue(reply.contains("Finding Nearby Help"));
        assertTrue(reply.contains("police station"));
        assertTrue(reply.contains("not an emergency service"));
    }

    @Test
    public void policeStationQueries_attachNearbyPoliceAction() {
        String[] queries = {
                "Find nearby police stations.",
                "Show police stations near me.",
                "Where is the nearest police station?"
        };
        for (String query : queries) {
            SafetyChatbotEngine.ChatbotResponse response = SafetyChatbotEngine.getResponse(query);
            assertTrue("Expected action for: " + query, response.hasAction());
            assertEquals(ChatMessage.ACTION_OPEN_NEARBY_POLICE, response.getActionType());
            assertEquals(SafetyChatbotEngine.ACTION_BUTTON_FIND_POLICE, response.getActionLabel());
            assertTrue(response.getMessage().contains("Nearby Police"));
            assertTrue(response.getMessage().contains("not an emergency service"));
        }
    }

    @Test
    public void hospitalAndPharmacyQueries_doNotAttachNearbyPoliceAction() {
        SafetyChatbotEngine.ChatbotResponse hospitalResponse =
                SafetyChatbotEngine.getResponse("Find nearby hospitals.");
        assertFalse(hospitalResponse.hasAction());
        assertEquals(ChatMessage.ACTION_NONE, hospitalResponse.getActionType());
        assertTrue(hospitalResponse.getMessage().contains("does not search hospitals or pharmacies"));
        assertTrue(hospitalResponse.getMessage().contains("not an emergency service"));

        SafetyChatbotEngine.ChatbotResponse pharmacyResponse =
                SafetyChatbotEngine.getResponse("Where is the nearest pharmacy?");
        assertFalse(pharmacyResponse.hasAction());
        assertEquals(ChatMessage.ACTION_NONE, pharmacyResponse.getActionType());
        assertTrue(pharmacyResponse.getMessage().contains("does not search hospitals or pharmacies"));
    }

    @Test
    public void nearbySafePlacesQuery_returnsGuidanceWithoutPoliceActionButton() {
        SafetyChatbotEngine.ChatbotResponse response =
                SafetyChatbotEngine.getResponse("Find nearby safe places.");
        assertFalse(response.hasAction());
        assertEquals(ChatMessage.ACTION_NONE, response.getActionType());
        assertTrue(response.getMessage().contains("Finding Nearby Safe Places"));
        assertTrue(response.getMessage().contains("not an emergency service"));
    }

    @Test
    public void blankAndUnknownQueries_returnHelpfulFallbackWithDisclaimer() {
        SafetyChatbotEngine.ChatbotResponse blankReply = SafetyChatbotEngine.getResponse("   ");
        assertTrue(blankReply.getMessage().contains("Please enter a safety question"));
        assertTrue(blankReply.getMessage().contains("not an emergency service"));
        assertFalse(blankReply.hasAction());

        SafetyChatbotEngine.ChatbotResponse unknownReply =
                SafetyChatbotEngine.getResponse("tell me a random joke about space");
        assertFalse(unknownReply.getMessage().isEmpty());
        assertTrue(unknownReply.getMessage().contains("offline helper"));
        assertTrue(unknownReply.getMessage().contains("not an emergency service"));
        assertFalse(unknownReply.hasAction());
    }

    @Test
    public void chatMessage_hasActionOnlyForBotWithActionAndLabel() {
        ChatMessage botWithAction = new ChatMessage(
                "Tap below",
                ChatMessage.SENDER_BOT,
                "02:15 PM",
                ChatMessage.ACTION_OPEN_NEARBY_POLICE,
                SafetyChatbotEngine.ACTION_BUTTON_FIND_POLICE
        );
        assertTrue(botWithAction.hasAction());

        ChatMessage userWithAction = new ChatMessage(
                "Find nearby police stations",
                ChatMessage.SENDER_USER,
                "02:15 PM",
                ChatMessage.ACTION_OPEN_NEARBY_POLICE,
                SafetyChatbotEngine.ACTION_BUTTON_FIND_POLICE
        );
        assertFalse(userWithAction.hasAction());

        ChatMessage botWithoutAction = new ChatMessage("Hello", ChatMessage.SENDER_BOT, "02:15 PM");
        assertFalse(botWithoutAction.hasAction());
    }
}

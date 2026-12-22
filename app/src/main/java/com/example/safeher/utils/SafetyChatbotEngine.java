package com.example.safeher.utils;

import com.example.safeher.models.ChatMessage;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Offline, rule-based Safety Chatbot engine in pure Java.
 * Uses normalized whole-word and phrase matching to handle natural safety questions,
 * connects police-station queries to NearbyPoliceActivity, and always clarifies
 * that it is an offline helper rather than an emergency service.
 */
public final class SafetyChatbotEngine {

    public static final String ACTION_BUTTON_FIND_POLICE = "Find Nearby Police Stations";

    public static final String EMERGENCY_NOTE =
            "Note: I am an offline helper, not an emergency service—I cannot track your location, "
                    + "contact police, or send an SOS automatically from chat. "
                    + "If you are in danger, call 112 (India's emergency helpline) immediately "
                    + "or reach out to your trusted contacts directly.";

    private static final String EMERGENCY_RESPONSE =
            "Emergency Safety Steps — Act Right Away:\n"
                    + "1. Call 112 (India's national emergency helpline) immediately from your phone dialer.\n"
                    + "2. Move right away to a bright, populated place such as an open shop, hotel reception, security guard post, or busy main road.\n"
                    + "3. Call a trusted family member or friend and keep them on speakerphone while sharing your exact landmark.\n"
                    + "4. Trigger the SOS button on SafeHer's Home tab to send SMS alerts with your GPS location to saved emergency contacts, or call them directly.\n\n"
                    + EMERGENCY_NOTE;

    private static final String CONTACTS_RESPONSE =
            "Contacting Trusted People in SafeHer:\n"
                    + "• Open Safety & Settings → My Emergency Contacts (or Home → My Emergency Contacts) to view, add, or edit your trusted numbers.\n"
                    + "• Keep 2–3 reachable family members or close friends saved.\n"
                    + "• Before commuting, send a trusted contact your route, vehicle number, and expected arrival time.\n"
                    + "• Note: This chatbot cannot message or call your contacts automatically—use your phone to call them directly, or dial 112 in an emergency (and check the Home SOS screen).\n\n"
                    + EMERGENCY_NOTE;

    private static final List<SafetyRule> RULES = Collections.unmodifiableList(Arrays.asList(
            // 1. Immediate emergency / calling for help quickly
            new SafetyRule(
                    new String[]{
                            "immediate help", "urgent help", "call for help", "help quickly",
                            "quick help", "help me", "need help", "get help",
                            "in danger", "danger", "attack", "assault", "threat", "panic",
                            "kidnap", "hurt", "bleeding", "112", "100", "911",
                            "unsafe now", "in trouble", "police now"
                    },
                    EMERGENCY_RESPONSE,
                    ChatMessage.ACTION_NONE,
                    ""
            ),
            // 2. Specific emergency/trusted contacts questions (before generic "emergency")
            new SafetyRule(
                    new String[]{
                            "emergency contact", "emergency contacts",
                            "trusted contact", "trusted contacts",
                            "add contact", "manage contacts"
                    },
                    CONTACTS_RESPONSE,
                    ChatMessage.ACTION_NONE,
                    ""
            ),
            // 3. Generic emergency keyword
            new SafetyRule(
                    new String[]{"emergency"},
                    EMERGENCY_RESPONSE,
                    ChatMessage.ACTION_NONE,
                    ""
            ),
            // 2. How to activate / use SOS in SafeHer
            new SafetyRule(
                    new String[]{
                            "activate sos", "use sos", "trigger sos", "send sos",
                            "where is sos", "sos button", "how does sos", "sos"
                    },
                    "How SOS Works in SafeHer:\n"
                            + "• If you are in immediate danger right now, dial 112 directly from your phone first.\n"
                            + "• To activate SOS in SafeHer, open the Home tab and tap the red SOS button.\n"
                            + "• After loading your saved Emergency Contacts, a 5-second countdown starts (or tap \"Trigger Now\"). Once confirmed, SafeHer requests your GPS location, sends SMS alerts to your contacts, records the SOS alert in Firestore, and can share live location until you tap Stop.\n"
                            + "• You can also configure Distress Detection or Voice-Activated SOS in the Safety tab. Note that this chatbot itself cannot send SOS alerts or track your location from chat.\n\n"
                            + EMERGENCY_NOTE,
                    ChatMessage.ACTION_NONE,
                    ""
            ),
            // 3. Being followed or harassed
            new SafetyRule(
                    new String[]{
                            "following me", "follow me", "being followed", "someone is following",
                            "followed", "stalking", "stalked", "stalk", "harassed", "harassing",
                            "harassment", "harass", "chasing", "watching me", "creepy",
                            "stranger", "catcall", "eve teasing"
                    },
                    "I'm sorry you're going through this—your safety comes first. If someone is following or harassing you:\n"
                            + "1. Do not walk straight home or into an empty lane.\n"
                            + "2. Cross the street or step into an open store, pharmacy, bank, hotel lobby, or security post and let staff know you need help.\n"
                            + "3. Call a trusted contact on speakerphone and say your location aloud.\n"
                            + "4. If you feel threatened or they do not leave, call 112 immediately. You can also ask \"Find nearby police stations\" to open SafeHer's police station finder.\n\n"
                            + EMERGENCY_NOTE,
                    ChatMessage.ACTION_NONE,
                    ""
            ),
            // 4. Nearby police stations -> connects to NearbyPoliceActivity
            new SafetyRule(
                    new String[]{
                            "police station", "police stations", "nearby police",
                            "police near", "nearest police", "police", "thana"
                    },
                    "Finding Nearby Help — Police Stations:\n"
                            + "• Tap \"Find Nearby Police Stations\" below to open SafeHer's Nearby Police & 112 Help screen.\n"
                            + "• It uses your device GPS to search nearby police stations, open Google Maps directions, or help you dial 112.\n"
                            + "• If you are in immediate danger and cannot wait, call 112 right away and step into the nearest busy public building.\n\n"
                            + EMERGENCY_NOTE,
                    ChatMessage.ACTION_OPEN_NEARBY_POLICE,
                    ACTION_BUTTON_FIND_POLICE
            ),
            // 5. Hospitals & pharmacies (honest offline guidance, no false action button)
            new SafetyRule(
                    new String[]{
                            "hospital", "hospitals", "pharmacy", "pharmacies",
                            "clinic", "medical", "medicine", "doctor"
                    },
                    "Finding Medical Care (Hospitals & Pharmacies):\n"
                            + "• SafeHer's in-app Nearby Help screen currently searches nearby police stations and 112 help—it does not search hospitals or pharmacies.\n"
                            + "• For urgent medical emergencies in India, call 112 (or 108 for ambulance) immediately.\n"
                            + "• Look for the nearest 24/7 hospital emergency entrance, an open pharmacy, or ask nearby hotel/store security for the closest clinic.\n\n"
                            + EMERGENCY_NOTE,
                    ChatMessage.ACTION_NONE,
                    ""
            ),
            // 6. Feeling unsafe / scared / uneasy
            new SafetyRule(
                    new String[]{
                            "feel unsafe", "feeling unsafe", "dont feel safe", "not feel safe",
                            "not safe", "unsafe", "scared", "afraid", "frightened",
                            "uncomfortable", "anxious", "nervous"
                    },
                    "Trust your instincts—if you feel unsafe:\n"
                            + "• If you are in immediate danger: Move to a bright, crowded place and dial 112 right away.\n"
                            + "• If you feel uneasy while out: Call a trusted friend or family member and stay on the line until you are somewhere safe.\n"
                            + "• Avoid isolated shortcuts and stay near staffed shops, security desks, or main roads.\n"
                            + "• You can also ask \"Find nearby police stations\" to open SafeHer's Nearby Police & 112 screen.\n\n"
                            + EMERGENCY_NOTE,
                    ChatMessage.ACTION_NONE,
                    ""
            ),
            // 7. Being lost / unfamiliar area
            new SafetyRule(
                    new String[]{
                            "i am lost", "im lost", "lost my way", "got lost", "where am i",
                            "dont know where i am", "unfamiliar area", "lost"
                    },
                    "Stay calm—if you are lost in an unfamiliar area:\n"
                            + "1. Pause inside a well-lit, staffed place (an open shop, fuel station, metro/railway station, or hotel lobby) before checking your phone.\n"
                            + "2. Look for a street sign or shop board landmark, then check your maps app or call a trusted contact so someone knows where you are.\n"
                            + "3. Ask only uniformed security, transit staff, or store employees for directions—do not accept rides from strangers.\n"
                            + "4. If it is late or you feel unsafe, call 112 immediately, or ask \"Find nearby police stations\" to locate nearby stations.\n\n"
                            + EMERGENCY_NOTE,
                    ChatMessage.ACTION_NONE,
                    ""
            ),
            // 8. Contacting trusted people / emergency contacts (general keywords)
            new SafetyRule(
                    new String[]{
                            "contact", "contacts", "trusted",
                            "family", "friend", "friends", "parents", "mom",
                            "notify", "call someone", "share location"
                    },
                    CONTACTS_RESPONSE,
                    ChatMessage.ACTION_NONE,
                    ""
            ),
            // 9. Travelling alone / at night / journey safety
            new SafetyRule(
                    new String[]{
                            "travelling alone", "traveling alone", "travel alone",
                            "travelling at night", "traveling at night", "travel at night",
                            "night travel", "late night", "journey", "travelling",
                            "traveling", "travel", "trip", "commute", "cab", "taxi",
                            "uber", "ola", "auto", "bus", "train", "metro",
                            "night", "late", "walking", "ride", "alone"
                    },
                    "Safe Journey — Solo & Night Travel Tips:\n"
                            + "• Share your vehicle number, driver details, and route with a trusted contact before starting.\n"
                            + "• Choose well-lit main roads and busy transit stops over quiet shortcuts, especially at night.\n"
                            + "• When taking a cab or auto, verify the plate number, keep child locks off, and sit where you can exit quickly.\n"
                            + "• Keep your phone charged (carry a power bank if possible) and check in with family once you arrive.\n"
                            + "• If something feels wrong mid-trip, ask to stop in a busy lit area, call someone you trust, or dial 112.\n\n"
                            + EMERGENCY_NOTE,
                    ChatMessage.ACTION_NONE,
                    ""
            ),
            // 10. General nearby safe places
            new SafetyRule(
                    new String[]{
                            "nearby", "near me", "safe zone", "safe place", "safe places",
                            "shelter", "station", "help center"
                    },
                    "Finding Nearby Safe Places:\n"
                            + "• Look for well-lit, staffed public locations such as a police outpost, 24/7 hospital lobby, open pharmacy, fuel station, hotel reception, or metro/railway security desk.\n"
                            + "• Ask uniformed security or store staff to let you wait inside and contact help.\n"
                            + "• Want to search for police stations near you? Ask \"Find nearby police stations\" to open SafeHer's Nearby Police & 112 screen.\n\n"
                            + EMERGENCY_NOTE,
                    ChatMessage.ACTION_NONE,
                    ""
            ),
            // 11. Preparedness tips
            new SafetyRule(
                    new String[]{
                            "tip", "tips", "prepare", "prepared", "battery", "precaution",
                            "prevent", "self defense", "advice", "safety tips"
                    },
                    "Everyday Safety Preparedness Tips:\n"
                            + "• Enable your phone's built-in power-button shortcut to dial 112 quickly.\n"
                            + "• Keep emergency contacts updated in SafeHer and on your phone's lock-screen emergency info.\n"
                            + "• Carry a small power bank on late commutes and keep one ear free if using earphones.\n"
                            + "• Remember: in an actual emergency, always call 112 or your trusted contacts directly.",
                    ChatMessage.ACTION_NONE,
                    ""
            ),
            // 12. Greetings & explicit menu requests (whole-word/phrase only)
            new SafetyRule(
                    new String[]{
                            "hi", "hello", "hey", "good morning", "good afternoon",
                            "good evening", "menu", "topics", "what can you do",
                            "options", "start"
                    },
                    "Hello! I am SafeHer's offline Safety Assistant. You can ask me about:\n"
                            + "• How to call for help quickly (112) & emergency steps\n"
                            + "• Being followed, harassed, feeling unsafe, or getting lost\n"
                            + "• Travelling alone or at night\n"
                            + "• Contacting trusted emergency contacts & how SOS works\n"
                            + "• Finding nearby police stations (direct button) & safe places\n\n"
                            + EMERGENCY_NOTE,
                    ChatMessage.ACTION_NONE,
                    ""
            ),
            // 13. Politeness / closing
            new SafetyRule(
                    new String[]{
                            "thank you", "thanks", "thank", "goodbye", "bye", "okay", "ok", "got it"
                    },
                    "You're welcome—please stay safe! You can ask another safety question anytime.\n\n"
                            + EMERGENCY_NOTE,
                    ChatMessage.ACTION_NONE,
                    ""
            )
    ));

    private SafetyChatbotEngine() {
    }

    /**
     * Structured offline response containing message text and an optional action button descriptor.
     */
    public static final class ChatbotResponse {
        private final String message;
        private final String actionType;
        private final String actionLabel;

        public ChatbotResponse(String message, String actionType, String actionLabel) {
            this.message = message != null ? message : "";
            this.actionType = actionType != null ? actionType : ChatMessage.ACTION_NONE;
            this.actionLabel = actionLabel != null ? actionLabel : "";
        }

        public String getMessage() {
            return message;
        }

        public String getActionType() {
            return actionType;
        }

        public String getActionLabel() {
            return actionLabel;
        }

        public boolean hasAction() {
            return !ChatMessage.ACTION_NONE.equals(actionType)
                    && !actionLabel.trim().isEmpty();
        }
    }

    /**
     * Initial welcome message displayed when the chatbot screen opens.
     */
    public static String getWelcomeMessage() {
        return "Hi! I'm SafeHer's offline Safety Assistant.\n\n"
                + "I can share quick safety tips on:\n"
                + "• Emergency safety steps & calling 112\n"
                + "• Contacting trusted people\n"
                + "• Safe journey, solo & night travel tips\n"
                + "• Finding nearby police stations & safe places\n\n"
                + EMERGENCY_NOTE;
    }

    /**
     * Returns a structured offline response matching whole words/phrases in the user's message.
     */
    public static ChatbotResponse getResponse(String userInput) {
        if (userInput == null || userInput.trim().isEmpty()) {
            return new ChatbotResponse(
                    "Please enter a safety question or tap one of the quick topics below.\n\n"
                            + EMERGENCY_NOTE,
                    ChatMessage.ACTION_NONE,
                    ""
            );
        }

        String normalized = normalizeInput(userInput);
        if (normalized.isEmpty()) {
            return new ChatbotResponse(
                    "Please enter a safety question or tap one of the quick topics below.\n\n"
                            + EMERGENCY_NOTE,
                    ChatMessage.ACTION_NONE,
                    ""
            );
        }

        // Exact bare "help" opens the topic overview; questions like "call for help" match Rule 1 above
        if ("help".equals(normalized) || "about".equals(normalized)) {
            return new ChatbotResponse(getWelcomeMessage(), ChatMessage.ACTION_NONE, "");
        }

        String padded = " " + normalized + " ";
        for (SafetyRule rule : RULES) {
            if (rule.matches(padded)) {
                return new ChatbotResponse(rule.response, rule.actionType, rule.actionLabel);
            }
        }

        return new ChatbotResponse(
                "I'm a basic offline helper and didn't recognize that exact question. "
                        + "Try asking about \"how to call for help\", \"someone is following me\", "
                        + "\"I feel unsafe\", \"travelling at night\", \"trusted contacts\", "
                        + "or \"find nearby police stations\".\n\n"
                        + EMERGENCY_NOTE,
                ChatMessage.ACTION_NONE,
                ""
        );
    }

    /**
     * Convenience helper returning only the response text for callers and tests.
     */
    public static String getReply(String userInput) {
        return getResponse(userInput).getMessage();
    }

    private static String normalizeInput(String raw) {
        return raw.toLowerCase(Locale.ROOT)
                .replace("'", "")
                .replace("\u2019", "")
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static final class SafetyRule {
        final String[] phrases;
        final String response;
        final String actionType;
        final String actionLabel;

        SafetyRule(String[] phrases, String response, String actionType, String actionLabel) {
            this.phrases = phrases;
            this.response = response;
            this.actionType = actionType;
            this.actionLabel = actionLabel;
        }

        boolean matches(String paddedNormalizedInput) {
            for (String phrase : phrases) {
                if (paddedNormalizedInput.contains(" " + phrase + " ")) {
                    return true;
                }
            }
            return false;
        }
    }
}

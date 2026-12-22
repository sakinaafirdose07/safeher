package com.example.safeher.models;

/**
 * Immutable model representing a single message in the offline Safety Chatbot conversation,
 * optionally carrying an action button target for supported SafeHer screens.
 */
public class ChatMessage {

    public static final int SENDER_USER = 0;
    public static final int SENDER_BOT = 1;

    public static final String ACTION_NONE = "NONE";
    public static final String ACTION_OPEN_NEARBY_POLICE = "OPEN_NEARBY_POLICE";

    private final String text;
    private final int senderType;
    private final String timestamp;
    private final String actionType;
    private final String actionLabel;

    public ChatMessage(String text, int senderType, String timestamp) {
        this(text, senderType, timestamp, ACTION_NONE, "");
    }

    public ChatMessage(String text, int senderType, String timestamp,
                       String actionType, String actionLabel) {
        this.text = text != null ? text : "";
        this.senderType = senderType;
        this.timestamp = timestamp != null ? timestamp : "";
        this.actionType = actionType != null ? actionType : ACTION_NONE;
        this.actionLabel = actionLabel != null ? actionLabel : "";
    }

    public String getText() {
        return text;
    }

    public int getSenderType() {
        return senderType;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public String getActionType() {
        return actionType;
    }

    public String getActionLabel() {
        return actionLabel;
    }

    public boolean isUser() {
        return senderType == SENDER_USER;
    }

    public boolean isBot() {
        return senderType == SENDER_BOT;
    }

    public boolean hasAction() {
        return isBot()
                && !ACTION_NONE.equals(actionType)
                && !actionLabel.trim().isEmpty();
    }
}

package com.example.safeher.fragments;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ListView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.safeher.R;
import com.example.safeher.activities.NearbyPoliceActivity;
import com.example.safeher.adapters.ChatMessageAdapter;
import com.example.safeher.models.ChatMessage;
import com.example.safeher.utils.SafetyChatbotEngine;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Offline rule-based Safety Chatbot screen hosted inside SafetyFragment.
 * Supports action buttons launching NearbyPoliceActivity directly,
 * and preserves chat history across navigation and rotation.
 */
public class SafetyChatbotFragment extends Fragment {

    private static final String STATE_TEXTS = "state_chat_texts";
    private static final String STATE_SENDERS = "state_chat_senders";
    private static final String STATE_TIMES = "state_chat_times";
    private static final String STATE_ACTIONS = "state_chat_actions";
    private static final String STATE_ACTION_LABELS = "state_chat_action_labels";

    private ListView lvChatMessages;
    private EditText etChatInput;
    private ChatMessageAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_safety_chatbot, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        MaterialToolbar toolbar = view.findViewById(R.id.toolbar_chatbot);
        toolbar.setNavigationOnClickListener(v -> navigateBackToSafety());

        lvChatMessages = view.findViewById(R.id.lv_chat_messages);
        etChatInput = view.findViewById(R.id.et_chat_input);
        MaterialButton btnSend = view.findViewById(R.id.btn_send_message);

        if (adapter == null) {
            adapter = new ChatMessageAdapter(this::handleMessageAction);
            if (!restoreMessages(savedInstanceState)) {
                adapter.addMessage(new ChatMessage(
                        SafetyChatbotEngine.getWelcomeMessage(),
                        ChatMessage.SENDER_BOT,
                        currentTime()
                ));
            }
        } else {
            adapter.setOnMessageActionClickListener(this::handleMessageAction);
        }

        lvChatMessages.setAdapter(adapter);
        scrollToLatest();

        btnSend.setOnClickListener(v -> submitUserInput());

        etChatInput.setOnEditorActionListener((textView, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitUserInput();
                return true;
            }
            return false;
        });

        bindQuickTopic(view, R.id.btn_topic_emergency, "Emergency steps");
        bindQuickTopic(view, R.id.btn_topic_contacts, "Trusted contacts");
        bindQuickTopic(view, R.id.btn_topic_journey, "Journey safety");
        bindQuickTopic(view, R.id.btn_topic_nearby, "Nearby help");
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (adapter == null) {
            return;
        }
        List<ChatMessage> currentMessages = adapter.getMessages();
        ArrayList<String> texts = new ArrayList<>(currentMessages.size());
        ArrayList<Integer> senders = new ArrayList<>(currentMessages.size());
        ArrayList<String> times = new ArrayList<>(currentMessages.size());
        ArrayList<String> actions = new ArrayList<>(currentMessages.size());
        ArrayList<String> actionLabels = new ArrayList<>(currentMessages.size());

        for (ChatMessage msg : currentMessages) {
            texts.add(msg.getText());
            senders.add(msg.getSenderType());
            times.add(msg.getTimestamp());
            actions.add(msg.getActionType());
            actionLabels.add(msg.getActionLabel());
        }

        outState.putStringArrayList(STATE_TEXTS, texts);
        outState.putIntegerArrayList(STATE_SENDERS, senders);
        outState.putStringArrayList(STATE_TIMES, times);
        outState.putStringArrayList(STATE_ACTIONS, actions);
        outState.putStringArrayList(STATE_ACTION_LABELS, actionLabels);
    }

    private boolean restoreMessages(@Nullable Bundle savedInstanceState) {
        if (savedInstanceState == null) {
            return false;
        }
        ArrayList<String> texts = savedInstanceState.getStringArrayList(STATE_TEXTS);
        ArrayList<Integer> senders = savedInstanceState.getIntegerArrayList(STATE_SENDERS);
        ArrayList<String> times = savedInstanceState.getStringArrayList(STATE_TIMES);
        ArrayList<String> actions = savedInstanceState.getStringArrayList(STATE_ACTIONS);
        ArrayList<String> actionLabels = savedInstanceState.getStringArrayList(STATE_ACTION_LABELS);

        if (texts == null || senders == null || times == null
                || actions == null || actionLabels == null || texts.isEmpty()) {
            return false;
        }

        int count = texts.size();
        if (senders.size() != count || times.size() != count
                || actions.size() != count || actionLabels.size() != count) {
            return false;
        }

        List<ChatMessage> restored = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            restored.add(new ChatMessage(
                    texts.get(i),
                    senders.get(i),
                    times.get(i),
                    actions.get(i),
                    actionLabels.get(i)
            ));
        }
        adapter.submitList(restored);
        return true;
    }

    private void bindQuickTopic(View root, int buttonId, String query) {
        MaterialButton button = root.findViewById(buttonId);
        if (button != null) {
            button.setOnClickListener(v -> sendMessageAndReply(query));
        }
    }

    private void submitUserInput() {
        if (etChatInput == null) {
            return;
        }
        String text = etChatInput.getText().toString().trim();
        if (text.isEmpty()) {
            etChatInput.setError("Type a safety question");
            return;
        }
        etChatInput.setError(null);
        etChatInput.setText("");
        sendMessageAndReply(text);
    }

    private void sendMessageAndReply(String userText) {
        adapter.addMessage(new ChatMessage(userText, ChatMessage.SENDER_USER, currentTime()));
        SafetyChatbotEngine.ChatbotResponse response = SafetyChatbotEngine.getResponse(userText);
        adapter.addMessage(new ChatMessage(
                response.getMessage(),
                ChatMessage.SENDER_BOT,
                currentTime(),
                response.getActionType(),
                response.getActionLabel()
        ));
        scrollToLatest();
    }

    private void handleMessageAction(ChatMessage message) {
        if (!isAdded() || message == null) {
            return;
        }
        if (ChatMessage.ACTION_OPEN_NEARBY_POLICE.equals(message.getActionType())) {
            openNearbyPoliceScreen();
        }
    }

    private void openNearbyPoliceScreen() {
        hideKeyboard();
        Intent intent = new Intent(requireContext(), NearbyPoliceActivity.class);
        startActivity(intent);
    }

    private void scrollToLatest() {
        if (lvChatMessages != null && adapter.getCount() > 0) {
            lvChatMessages.post(() -> lvChatMessages.setSelection(adapter.getCount() - 1));
        }
    }

    private void navigateBackToSafety() {
        hideKeyboard();
        getParentFragmentManager().popBackStack();
    }

    private void hideKeyboard() {
        if (!isAdded() || etChatInput == null) {
            return;
        }
        InputMethodManager imm = (InputMethodManager) requireContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(etChatInput.getWindowToken(), 0);
        }
    }

    private String currentTime() {
        return new SimpleDateFormat("hh:mm a", Locale.getDefault()).format(new Date());
    }
}

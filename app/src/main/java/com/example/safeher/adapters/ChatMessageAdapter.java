package com.example.safeher.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import com.example.safeher.R;
import com.example.safeher.models.ChatMessage;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

/**
 * ListView adapter for displaying user and bot chat bubbles using XML item layouts,
 * including an optional Material action button beneath supported bot responses.
 */
public class ChatMessageAdapter extends BaseAdapter {

    public interface OnMessageActionClickListener {
        void onMessageActionClick(ChatMessage message);
    }

    private final List<ChatMessage> messages = new ArrayList<>();
    private OnMessageActionClickListener actionClickListener;

    public ChatMessageAdapter() {
    }

    public ChatMessageAdapter(OnMessageActionClickListener actionClickListener) {
        this.actionClickListener = actionClickListener;
    }

    public void setOnMessageActionClickListener(OnMessageActionClickListener listener) {
        this.actionClickListener = listener;
    }

    public void addMessage(ChatMessage message) {
        if (message == null) {
            return;
        }
        messages.add(message);
        notifyDataSetChanged();
    }

    public void submitList(List<ChatMessage> newMessages) {
        messages.clear();
        if (newMessages != null) {
            messages.addAll(newMessages);
        }
        notifyDataSetChanged();
    }

    public List<ChatMessage> getMessages() {
        return new ArrayList<>(messages);
    }

    @Override
    public int getCount() {
        return messages.size();
    }

    @Override
    public ChatMessage getItem(int position) {
        return messages.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public int getViewTypeCount() {
        return 2;
    }

    @Override
    public int getItemViewType(int position) {
        return getItem(position).getSenderType();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ChatMessage message = getItem(position);
        int viewType = getItemViewType(position);

        ViewHolder holder;
        if (convertView == null) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            int layoutRes = (viewType == ChatMessage.SENDER_USER)
                    ? R.layout.item_chat_message_user
                    : R.layout.item_chat_message_bot;
            convertView = inflater.inflate(layoutRes, parent, false);
            holder = new ViewHolder(
                    convertView.findViewById(R.id.tv_message_text),
                    convertView.findViewById(R.id.tv_message_time),
                    convertView.findViewById(R.id.btn_bot_action)
            );
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        holder.tvMessageText.setText(message.getText());
        holder.tvMessageTime.setText(message.getTimestamp());

        if (holder.btnBotAction != null) {
            if (message.hasAction()) {
                holder.btnBotAction.setVisibility(View.VISIBLE);
                holder.btnBotAction.setText(message.getActionLabel());
                holder.btnBotAction.setOnClickListener(v -> {
                    if (actionClickListener != null) {
                        actionClickListener.onMessageActionClick(message);
                    }
                });
            } else {
                holder.btnBotAction.setVisibility(View.GONE);
                holder.btnBotAction.setOnClickListener(null);
            }
        }

        return convertView;
    }

    private static final class ViewHolder {
        final TextView tvMessageText;
        final TextView tvMessageTime;
        final MaterialButton btnBotAction;

        ViewHolder(TextView tvMessageText, TextView tvMessageTime, MaterialButton btnBotAction) {
            this.tvMessageText = tvMessageText;
            this.tvMessageTime = tvMessageTime;
            this.btnBotAction = btnBotAction;
        }
    }
}

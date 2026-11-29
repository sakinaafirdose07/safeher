package com.example.safeher.adapters;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.safeher.R;
import com.example.safeher.models.EmergencyContact;
import com.example.safeher.utils.UiFactory;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Programmatic BaseAdapter for displaying, editing, and deleting trusted emergency contacts.
 * Uses standard Android ListView without extra third-party list dependencies.
 */
public class EmergencyContactAdapter extends BaseAdapter {

    public interface OnContactActionListener {
        void onEditContact(EmergencyContact contact);

        void onDeleteContact(EmergencyContact contact);
    }

    private final List<EmergencyContact> contacts = new ArrayList<>();
    private final OnContactActionListener listener;

    public EmergencyContactAdapter(OnContactActionListener listener) {
        this.listener = listener;
    }

    public void submitList(List<EmergencyContact> newContacts) {
        contacts.clear();
        if (newContacts != null) {
            contacts.addAll(newContacts);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return contacts.size();
    }

    @Override
    public EmergencyContact getItem(int position) {
        return contacts.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        Context context = parent.getContext();
        ViewHolder holder;
        if (convertView == null) {
            holder = createItemView(context);
            convertView = holder.root;
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        EmergencyContact contact = getItem(position);
        String name = contact.getName() != null ? contact.getName().trim() : "";
        String phone = contact.getPhoneNumber() != null ? contact.getPhoneNumber() : "";

        holder.tvName.setText(name);
        holder.tvPhone.setText(phone);
        holder.tvInitial.setText(!name.isEmpty()
                ? String.valueOf(name.charAt(0)).toUpperCase(Locale.US)
                : "?");

        holder.btnEdit.setOnClickListener(v -> {
            if (listener != null) {
                listener.onEditContact(contact);
            }
        });
        holder.btnDelete.setOnClickListener(v -> {
            if (listener != null) {
                listener.onDeleteContact(contact);
            }
        });

        return convertView;
    }

    private ViewHolder createItemView(Context context) {
        FrameLayout wrapper = new FrameLayout(context);
        int bottomMargin = UiFactory.dp(context, 10);
        wrapper.setPadding(0, 0, 0, bottomMargin);

        MaterialCardView card = UiFactory.createCard(context, 16);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = UiFactory.dp(context, 14);
        row.setPadding(pad, pad, pad, pad);

        MaterialCardView avatar = new MaterialCardView(context);
        avatar.setCardBackgroundColor(UiFactory.COLOR_PRIMARY_CONTAINER);
        avatar.setRadius(UiFactory.dp(context, 22));
        avatar.setCardElevation(0f);
        TextView tvInitial = new TextView(context);
        tvInitial.setGravity(Gravity.CENTER);
        tvInitial.setTextColor(UiFactory.COLOR_PRIMARY);
        tvInitial.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        tvInitial.setTypeface(null, Typeface.BOLD);
        avatar.addView(tvInitial, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        int avatarSize = UiFactory.dp(context, 44);
        row.addView(avatar, new LinearLayout.LayoutParams(avatarSize, avatarSize));

        LinearLayout infoCol = new LinearLayout(context);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        infoParams.setMarginStart(UiFactory.dp(context, 14));

        TextView tvName = new TextView(context);
        tvName.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvName.setTypeface(null, Typeface.BOLD);
        infoCol.addView(tvName);

        TextView tvPhone = new TextView(context);
        tvPhone.setTextColor(UiFactory.COLOR_TEXT_SECONDARY);
        tvPhone.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        infoCol.addView(tvPhone);

        row.addView(infoCol, infoParams);

        int btnSize = UiFactory.dp(context, 40);
        ImageButton btnEdit = new ImageButton(context);
        btnEdit.setImageResource(R.drawable.ic_edit);
        btnEdit.setImageTintList(ColorStateList.valueOf(UiFactory.COLOR_PRIMARY));
        btnEdit.setBackgroundColor(Color.TRANSPARENT);
        btnEdit.setContentDescription("Edit contact");
        row.addView(btnEdit, new LinearLayout.LayoutParams(btnSize, btnSize));

        ImageButton btnDelete = new ImageButton(context);
        btnDelete.setImageResource(R.drawable.ic_delete);
        btnDelete.setImageTintList(ColorStateList.valueOf(UiFactory.COLOR_SOS_RED));
        btnDelete.setBackgroundColor(Color.TRANSPARENT);
        btnDelete.setContentDescription("Delete contact");
        row.addView(btnDelete, new LinearLayout.LayoutParams(btnSize, btnSize));

        card.addView(row);
        wrapper.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return new ViewHolder(wrapper, tvInitial, tvName, tvPhone, btnEdit, btnDelete);
    }

    private static class ViewHolder {
        final View root;
        final TextView tvInitial;
        final TextView tvName;
        final TextView tvPhone;
        final ImageButton btnEdit;
        final ImageButton btnDelete;

        ViewHolder(View root, TextView tvInitial, TextView tvName, TextView tvPhone,
                   ImageButton btnEdit, ImageButton btnDelete) {
            this.root = root;
            this.tvInitial = tvInitial;
            this.tvName = tvName;
            this.tvPhone = tvPhone;
            this.btnEdit = btnEdit;
            this.btnDelete = btnDelete;
        }
    }
}

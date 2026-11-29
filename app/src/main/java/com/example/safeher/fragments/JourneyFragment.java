package com.example.safeher.fragments;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.safeher.R;
import com.example.safeher.activities.EmergencyContactsActivity;
import com.example.safeher.utils.UiFactory;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

/**
 * Programmatic placeholder screen for Member 4's Safe Journey feature.
 */
public class JourneyFragment extends Fragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Context context = requireContext();
        LinearLayout rootCol = UiFactory.createVerticalContainer(context, 20);

        rootCol.addView(UiFactory.createTitle(context, "Safe Journey"));
        rootCol.addView(UiFactory.createSubtitle(context, "Trip monitoring & check-in module"),
                UiFactory.matchWrapParams(context, 4));

        MaterialCardView card = UiFactory.createCard(context, 18);
        LinearLayout inner = new LinearLayout(context);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = UiFactory.dp(context, 24);
        inner.setPadding(pad, pad, pad, pad);

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.ic_journey);
        icon.setImageTintList(ColorStateList.valueOf(UiFactory.COLOR_SECONDARY));
        int iconSize = UiFactory.dp(context, 56);
        inner.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));

        TextView badge = new TextView(context);
        badge.setText("Member 4 Module Placeholder");
        badge.setTextColor(UiFactory.COLOR_SECONDARY);
        badge.setBackgroundColor(UiFactory.COLOR_SECONDARY_CONTAINER);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setPadding(UiFactory.dp(context, 12), UiFactory.dp(context, 4),
                UiFactory.dp(context, 12), UiFactory.dp(context, 4));
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeParams.topMargin = UiFactory.dp(context, 14);
        inner.addView(badge, badgeParams);

        TextView desc = UiFactory.createSubtitle(context,
                "Live GPS trip sharing, check-in timers, and arrival notifications with your trusted contacts will be implemented here by Member 4.");
        desc.setGravity(Gravity.CENTER);
        inner.addView(desc, UiFactory.matchWrapParams(context, 12));

        MaterialButton btnContacts = UiFactory.createOutlinedButton(
                context, "My Emergency Contacts", UiFactory.COLOR_PRIMARY);
        btnContacts.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), EmergencyContactsActivity.class)));
        inner.addView(btnContacts, UiFactory.matchWrapParams(context, 20));

        card.addView(inner);
        rootCol.addView(card, UiFactory.matchWrapParams(context, 20));

        return UiFactory.createScrollRoot(context, rootCol);
    }
}

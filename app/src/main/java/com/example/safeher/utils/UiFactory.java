package com.example.safeher.utils;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Programmatic Java UI builder helpers for SafeHer screens and components.
 * Keeps styling consistent without introducing XML screen layouts.
 */
public final class UiFactory {

    public static final int COLOR_PRIMARY = 0xFFC2185B;
    public static final int COLOR_PRIMARY_CONTAINER = 0xFFFCE4EC;
    public static final int COLOR_SECONDARY = 0xFF7B1FA2;
    public static final int COLOR_SECONDARY_CONTAINER = 0xFFF3E5F5;
    public static final int COLOR_SOS_RED = 0xFFD32F2F;
    public static final int COLOR_SOS_RED_DARK = 0xFFB71C1C;
    public static final int COLOR_SOS_RING = 0xFFFFCDD2;
    public static final int COLOR_BACKGROUND = 0xFFFFF8FA;
    public static final int COLOR_SURFACE = 0xFFFFFFFF;
    public static final int COLOR_OUTLINE = 0xFFE4D5DA;
    public static final int COLOR_TEXT_PRIMARY = 0xFF1F1A1C;
    public static final int COLOR_TEXT_SECONDARY = 0xFF6B5E63;
    public static final int COLOR_WARN_BG = 0xFFFFF3CD;
    public static final int COLOR_WARN_TEXT = 0xFF664D03;
    public static final int COLOR_WARN_STROKE = 0xFFFFDA6A;

    private UiFactory() {
    }

    public static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                context.getResources().getDisplayMetrics()
        ));
    }

    public static ScrollView createScrollRoot(Context context, LinearLayout contentContainer) {
        ScrollView scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(COLOR_BACKGROUND);
        scrollView.addView(contentContainer, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        return scrollView;
    }

    public static LinearLayout createVerticalContainer(Context context, int paddingDp) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(context, paddingDp);
        layout.setPadding(pad, pad, pad, pad);
        return layout;
    }

    public static LinearLayout.LayoutParams matchWrapParams(Context context, int topMarginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.topMargin = dp(context, topMarginDp);
        return params;
    }

    public static MaterialCardView createFirebaseBanner(Context context) {
        MaterialCardView card = new MaterialCardView(context);
        card.setCardBackgroundColor(COLOR_WARN_BG);
        card.setRadius(dp(context, 12));
        card.setCardElevation(0f);
        card.setStrokeColor(COLOR_WARN_STROKE);
        card.setStrokeWidth(dp(context, 1));

        TextView tv = new TextView(context);
        tv.setText("Firebase Not Configured: Add app/google-services.json from Firebase Console and enable Email/Password Auth + Cloud Firestore.");
        tv.setTextColor(COLOR_WARN_TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(null, Typeface.BOLD);
        int h = dp(context, 14);
        int v = dp(context, 10);
        tv.setPadding(h, v, h, v);
        card.addView(tv);
        card.setVisibility(FirebaseConfig.isFirebaseConfigured(context) ? View.GONE : View.VISIBLE);
        return card;
    }

    public static TextView createTitle(Context context, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(COLOR_TEXT_PRIMARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    public static TextView createSubtitle(Context context, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(COLOR_TEXT_SECONDARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        return tv;
    }

    public static TextView createSectionHeading(Context context, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(COLOR_TEXT_PRIMARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    public static TextInputLayout createTextInput(Context context, String hint, int inputType,
                                                  boolean passwordToggle) {
        TextInputLayout til = new TextInputLayout(context);
        til.setHint(hint);
        til.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        float radius = dp(context, 12);
        til.setBoxCornerRadii(radius, radius, radius, radius);
        if (passwordToggle) {
            til.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
        }

        TextInputEditText et = new TextInputEditText(til.getContext());
        et.setInputType(inputType);
        et.setMaxLines(1);
        til.addView(et, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        return til;
    }

    public static MaterialButton createPrimaryButton(Context context, String text) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(text);
        btn.setTextColor(Color.WHITE);
        btn.setBackgroundTintList(ColorStateList.valueOf(COLOR_PRIMARY));
        btn.setCornerRadius(dp(context, 14));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        btn.setMinimumHeight(dp(context, 50));
        return btn;
    }

    public static MaterialButton createOutlinedButton(Context context, String text, int strokeAndTextColor) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(text);
        btn.setTextColor(strokeAndTextColor);
        btn.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        btn.setStrokeColor(ColorStateList.valueOf(strokeAndTextColor));
        btn.setStrokeWidth(dp(context, 1));
        btn.setCornerRadius(dp(context, 12));
        btn.setElevation(0f);
        btn.setMinimumHeight(dp(context, 48));
        return btn;
    }

    public static MaterialButton createTextButton(Context context, String text) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(text);
        btn.setTextColor(COLOR_PRIMARY);
        btn.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        btn.setElevation(0f);
        btn.setRippleColor(ColorStateList.valueOf(COLOR_PRIMARY_CONTAINER));
        return btn;
    }

    public static MaterialCardView createCard(Context context, int radiusDp) {
        MaterialCardView card = new MaterialCardView(context);
        card.setCardBackgroundColor(COLOR_SURFACE);
        card.setRadius(dp(context, radiusDp));
        card.setCardElevation(dp(context, 1));
        card.setStrokeColor(COLOR_OUTLINE);
        card.setStrokeWidth(dp(context, 1));
        return card;
    }

    public static MaterialCardView createActionCard(Context context, int iconResId, int iconTint,
                                                    String title, String subtitle,
                                                    View.OnClickListener onClickListener) {
        MaterialCardView card = createCard(context, 16);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(onClickListener);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(context, 16);
        row.setPadding(pad, pad, pad, pad);

        ImageView icon = new ImageView(context);
        icon.setImageResource(iconResId);
        icon.setImageTintList(ColorStateList.valueOf(iconTint));
        int iconSize = dp(context, 30);
        row.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        textParams.setMarginStart(dp(context, 14));

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(COLOR_TEXT_PRIMARY);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tvTitle.setTypeface(null, Typeface.BOLD);
        textCol.addView(tvTitle);

        TextView tvSub = new TextView(context);
        tvSub.setText(subtitle);
        tvSub.setTextColor(COLOR_TEXT_SECONDARY);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        textCol.addView(tvSub);

        row.addView(textCol, textParams);
        card.addView(row);
        return card;
    }

    public static GradientDrawable createSosCircleDrawable(Context context) {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{COLOR_SOS_RED, COLOR_SOS_RED_DARK}
        );
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setStroke(dp(context, 6), COLOR_SOS_RING);
        return drawable;
    }

    public static String readInput(TextInputLayout til) {
        if (til != null && til.getEditText() != null && til.getEditText().getText() != null) {
            return til.getEditText().getText().toString();
        }
        return "";
    }

    public static void setInputText(TextInputLayout til, String value) {
        if (til != null && til.getEditText() != null) {
            til.getEditText().setText(value != null ? value : "");
        }
    }
}

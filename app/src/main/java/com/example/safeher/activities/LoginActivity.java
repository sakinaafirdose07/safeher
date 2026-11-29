package com.example.safeher.activities;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.safeher.MainActivity;
import com.example.safeher.R;
import com.example.safeher.models.UserProfile;
import com.example.safeher.repositories.AuthRepository;
import com.example.safeher.repositories.RepositoryCallback;
import com.example.safeher.utils.UiFactory;
import com.example.safeher.utils.UiUtils;
import com.example.safeher.utils.ValidationUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Programmatic Java Login screen backed by Firebase Authentication.
 */
public class LoginActivity extends AppCompatActivity {

    private TextInputLayout tilEmail;
    private TextInputLayout tilPassword;
    private MaterialButton btnLogin;
    private MaterialButton btnGoToRegister;
    private TextView tvForgotPassword;
    private ProgressBar progressBar;

    private AuthRepository authRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        authRepository = AuthRepository.getInstance(this);
        if (authRepository.isUserLoggedIn()) {
            navigateToMain();
            return;
        }

        ScrollView root = buildUi();
        setContentView(root);
        UiUtils.setupEdgeToEdge(this, root);
        setupListeners();
    }

    private ScrollView buildUi() {
        LinearLayout container = UiFactory.createVerticalContainer(this, 24);
        container.setGravity(Gravity.CENTER_VERTICAL);

        MaterialCardView banner = UiFactory.createFirebaseBanner(this);
        LinearLayout.LayoutParams bannerParams = UiFactory.matchWrapParams(this, 0);
        bannerParams.bottomMargin = UiFactory.dp(this, 16);
        container.addView(banner, bannerParams);

        // Brand Header
        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);

        MaterialCardView iconBadge = new MaterialCardView(this);
        iconBadge.setCardBackgroundColor(UiFactory.COLOR_PRIMARY_CONTAINER);
        iconBadge.setRadius(UiFactory.dp(this, 14));
        iconBadge.setCardElevation(0f);
        ImageView shieldIcon = new ImageView(this);
        shieldIcon.setImageResource(R.drawable.ic_shield);
        shieldIcon.setImageTintList(ColorStateList.valueOf(UiFactory.COLOR_PRIMARY));
        int iconPad = UiFactory.dp(this, 12);
        shieldIcon.setPadding(iconPad, iconPad, iconPad, iconPad);
        iconBadge.addView(shieldIcon);
        int badgeSize = UiFactory.dp(this, 52);
        brandRow.addView(iconBadge, new LinearLayout.LayoutParams(badgeSize, badgeSize));

        LinearLayout brandText = new LinearLayout(this);
        brandText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams btParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btParams.setMarginStart(UiFactory.dp(this, 14));

        TextView appTitle = new TextView(this);
        appTitle.setText("SafeHer");
        appTitle.setTextColor(UiFactory.COLOR_PRIMARY);
        appTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        appTitle.setTypeface(null, Typeface.BOLD);
        brandText.addView(appTitle);

        TextView tagline = new TextView(this);
        tagline.setText("Women Safety and Emergency Alert");
        tagline.setTextColor(UiFactory.COLOR_TEXT_SECONDARY);
        tagline.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        brandText.addView(tagline);
        brandRow.addView(brandText, btParams);

        LinearLayout.LayoutParams brandRowParams = UiFactory.matchWrapParams(this, 0);
        brandRowParams.bottomMargin = UiFactory.dp(this, 20);
        container.addView(brandRow, brandRowParams);

        container.addView(UiFactory.createTitle(this, "Welcome Back"));
        TextView subtitle = UiFactory.createSubtitle(this, "Sign in to access your SafeHer protection dashboard");
        LinearLayout.LayoutParams subParams = UiFactory.matchWrapParams(this, 4);
        subParams.bottomMargin = UiFactory.dp(this, 20);
        container.addView(subtitle, subParams);

        tilEmail = UiFactory.createTextInput(
                this, "Email Address",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                false);
        container.addView(tilEmail, UiFactory.matchWrapParams(this, 0));

        tilPassword = UiFactory.createTextInput(
                this, "Password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD,
                true);
        container.addView(tilPassword, UiFactory.matchWrapParams(this, 14));

        tvForgotPassword = new TextView(this);
        tvForgotPassword.setText("Forgot Password?");
        tvForgotPassword.setTextColor(UiFactory.COLOR_PRIMARY);
        tvForgotPassword.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvForgotPassword.setTypeface(null, Typeface.BOLD);
        tvForgotPassword.setPadding(0, UiFactory.dp(this, 8), 0, UiFactory.dp(this, 8));
        LinearLayout.LayoutParams forgotParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        forgotParams.gravity = Gravity.END;
        forgotParams.topMargin = UiFactory.dp(this, 8);
        container.addView(tvForgotPassword, forgotParams);

        btnLogin = UiFactory.createPrimaryButton(this, "Sign In");
        container.addView(btnLogin, UiFactory.matchWrapParams(this, 16));

        progressBar = new ProgressBar(this);
        progressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams pbParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pbParams.gravity = Gravity.CENTER_HORIZONTAL;
        pbParams.topMargin = UiFactory.dp(this, 14);
        container.addView(progressBar, pbParams);

        btnGoToRegister = UiFactory.createTextButton(this, "New to SafeHer? Create an account");
        container.addView(btnGoToRegister, UiFactory.matchWrapParams(this, 12));

        return UiFactory.createScrollRoot(this, container);
    }

    private void setupListeners() {
        btnLogin.setOnClickListener(v -> attemptLogin());
        tvForgotPassword.setOnClickListener(v ->
                startActivity(new Intent(LoginActivity.this, ForgotPasswordActivity.class)));
        btnGoToRegister.setOnClickListener(v ->
                startActivity(new Intent(LoginActivity.this, RegisterActivity.class)));
    }

    private void attemptLogin() {
        tilEmail.setError(null);
        tilPassword.setError(null);

        String email = UiFactory.readInput(tilEmail);
        String password = UiFactory.readInput(tilPassword);

        String emailError = ValidationUtils.validateEmail(email);
        if (emailError != null) {
            tilEmail.setError(emailError);
            tilEmail.requestFocus();
            return;
        }

        String passwordError = ValidationUtils.validatePassword(password);
        if (passwordError != null) {
            tilPassword.setError(passwordError);
            tilPassword.requestFocus();
            return;
        }

        setLoading(true);
        authRepository.login(email, password, new RepositoryCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile result) {
                setLoading(false);
                Toast.makeText(LoginActivity.this, "Signed in successfully", Toast.LENGTH_SHORT).show();
                navigateToMain();
            }

            @Override
            public void onError(String errorMessage) {
                setLoading(false);
                Toast.makeText(LoginActivity.this, errorMessage, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnLogin.setEnabled(!loading);
        btnGoToRegister.setEnabled(!loading);
        tvForgotPassword.setEnabled(!loading);
    }

    private void navigateToMain() {
        Intent intent = new Intent(LoginActivity.this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}

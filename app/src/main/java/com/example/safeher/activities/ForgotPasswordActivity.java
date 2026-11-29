package com.example.safeher.activities;

import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.safeher.repositories.AuthRepository;
import com.example.safeher.repositories.RepositoryCallback;
import com.example.safeher.utils.UiFactory;
import com.example.safeher.utils.UiUtils;
import com.example.safeher.utils.ValidationUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Programmatic Java Forgot Password screen backed by Firebase Authentication.
 */
public class ForgotPasswordActivity extends AppCompatActivity {

    private TextInputLayout tilEmail;
    private MaterialButton btnSendReset;
    private MaterialButton btnBackToLogin;
    private ProgressBar progressBar;

    private AuthRepository authRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        authRepository = AuthRepository.getInstance(this);

        ScrollView root = buildUi();
        setContentView(root);
        UiUtils.setupEdgeToEdge(this, root);

        btnSendReset.setOnClickListener(v -> attemptReset());
        btnBackToLogin.setOnClickListener(v -> finish());
    }

    private ScrollView buildUi() {
        LinearLayout container = UiFactory.createVerticalContainer(this, 24);

        MaterialCardView banner = UiFactory.createFirebaseBanner(this);
        LinearLayout.LayoutParams bannerParams = UiFactory.matchWrapParams(this, 0);
        bannerParams.bottomMargin = UiFactory.dp(this, 16);
        container.addView(banner, bannerParams);

        TextView title = UiFactory.createTitle(this, "Reset Password");
        container.addView(title, UiFactory.matchWrapParams(this, 12));

        TextView subtitle = UiFactory.createSubtitle(this,
                "Enter your registered email to receive a Firebase password reset link");
        LinearLayout.LayoutParams subParams = UiFactory.matchWrapParams(this, 6);
        subParams.bottomMargin = UiFactory.dp(this, 24);
        container.addView(subtitle, subParams);

        tilEmail = UiFactory.createTextInput(
                this, "Email Address",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                false);
        container.addView(tilEmail, UiFactory.matchWrapParams(this, 0));

        btnSendReset = UiFactory.createPrimaryButton(this, "Send Reset Link");
        container.addView(btnSendReset, UiFactory.matchWrapParams(this, 20));

        progressBar = new ProgressBar(this);
        progressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams pbParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pbParams.gravity = Gravity.CENTER_HORIZONTAL;
        pbParams.topMargin = UiFactory.dp(this, 14);
        container.addView(progressBar, pbParams);

        btnBackToLogin = UiFactory.createTextButton(this, "Back to Sign In");
        container.addView(btnBackToLogin, UiFactory.matchWrapParams(this, 12));

        return UiFactory.createScrollRoot(this, container);
    }

    private void attemptReset() {
        tilEmail.setError(null);
        String email = UiFactory.readInput(tilEmail);
        String emailError = ValidationUtils.validateEmail(email);
        if (emailError != null) {
            tilEmail.setError(emailError);
            tilEmail.requestFocus();
            return;
        }

        setLoading(true);
        authRepository.sendPasswordResetEmail(email, new RepositoryCallback<Void>() {
            @Override
            public void onSuccess(Void result) {
                setLoading(false);
                Toast.makeText(ForgotPasswordActivity.this,
                        "Password reset email sent. Please check your inbox.",
                        Toast.LENGTH_LONG).show();
                finish();
            }

            @Override
            public void onError(String errorMessage) {
                setLoading(false);
                Toast.makeText(ForgotPasswordActivity.this, errorMessage, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnSendReset.setEnabled(!loading);
        btnBackToLogin.setEnabled(!loading);
    }
}

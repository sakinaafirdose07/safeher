package com.example.safeher.activities;

import android.content.Intent;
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

import com.example.safeher.MainActivity;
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
 * Programmatic Java Registration screen using Firebase Authentication and Cloud Firestore.
 */
public class RegisterActivity extends AppCompatActivity {

    private TextInputLayout tilFullName;
    private TextInputLayout tilEmail;
    private TextInputLayout tilPhone;
    private TextInputLayout tilPassword;
    private TextInputLayout tilConfirmPassword;

    private MaterialButton btnRegister;
    private MaterialButton btnGoToLogin;
    private ProgressBar progressBar;

    private AuthRepository authRepository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        authRepository = AuthRepository.getInstance(this);

        ScrollView root = buildUi();
        setContentView(root);
        UiUtils.setupEdgeToEdge(this, root);

        btnRegister.setOnClickListener(v -> attemptRegister());
        btnGoToLogin.setOnClickListener(v -> finish());
    }

    private ScrollView buildUi() {
        LinearLayout container = UiFactory.createVerticalContainer(this, 24);

        MaterialCardView banner = UiFactory.createFirebaseBanner(this);
        LinearLayout.LayoutParams bannerParams = UiFactory.matchWrapParams(this, 0);
        bannerParams.bottomMargin = UiFactory.dp(this, 16);
        container.addView(banner, bannerParams);

        container.addView(UiFactory.createTitle(this, "Create Account"));
        TextView subtitle = UiFactory.createSubtitle(this, "Set up your SafeHer profile and trusted contacts");
        LinearLayout.LayoutParams subParams = UiFactory.matchWrapParams(this, 4);
        subParams.bottomMargin = UiFactory.dp(this, 20);
        container.addView(subtitle, subParams);

        tilFullName = UiFactory.createTextInput(
                this, "Full Name",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME
                        | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                false);
        container.addView(tilFullName, UiFactory.matchWrapParams(this, 0));

        tilEmail = UiFactory.createTextInput(
                this, "Email Address",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                false);
        container.addView(tilEmail, UiFactory.matchWrapParams(this, 12));

        tilPhone = UiFactory.createTextInput(
                this, "Phone Number",
                InputType.TYPE_CLASS_PHONE,
                false);
        container.addView(tilPhone, UiFactory.matchWrapParams(this, 12));

        tilPassword = UiFactory.createTextInput(
                this, "Password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD,
                true);
        container.addView(tilPassword, UiFactory.matchWrapParams(this, 12));

        tilConfirmPassword = UiFactory.createTextInput(
                this, "Confirm Password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD,
                true);
        container.addView(tilConfirmPassword, UiFactory.matchWrapParams(this, 12));

        btnRegister = UiFactory.createPrimaryButton(this, "Create Account");
        container.addView(btnRegister, UiFactory.matchWrapParams(this, 20));

        progressBar = new ProgressBar(this);
        progressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams pbParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pbParams.gravity = Gravity.CENTER_HORIZONTAL;
        pbParams.topMargin = UiFactory.dp(this, 12);
        container.addView(progressBar, pbParams);

        btnGoToLogin = UiFactory.createTextButton(this, "Already have an account? Sign In");
        container.addView(btnGoToLogin, UiFactory.matchWrapParams(this, 10));

        return UiFactory.createScrollRoot(this, container);
    }

    private void attemptRegister() {
        tilFullName.setError(null);
        tilEmail.setError(null);
        tilPhone.setError(null);
        tilPassword.setError(null);
        tilConfirmPassword.setError(null);

        String fullName = UiFactory.readInput(tilFullName);
        String email = UiFactory.readInput(tilEmail);
        String phone = UiFactory.readInput(tilPhone);
        String password = UiFactory.readInput(tilPassword);
        String confirmPassword = UiFactory.readInput(tilConfirmPassword);

        String nameError = ValidationUtils.validateFullName(fullName);
        if (nameError != null) {
            tilFullName.setError(nameError);
            tilFullName.requestFocus();
            return;
        }

        String emailError = ValidationUtils.validateEmail(email);
        if (emailError != null) {
            tilEmail.setError(emailError);
            tilEmail.requestFocus();
            return;
        }

        String phoneError = ValidationUtils.validatePhoneNumber(phone);
        if (phoneError != null) {
            tilPhone.setError(phoneError);
            tilPhone.requestFocus();
            return;
        }

        String passwordError = ValidationUtils.validatePassword(password);
        if (passwordError != null) {
            tilPassword.setError(passwordError);
            tilPassword.requestFocus();
            return;
        }

        String confirmError = ValidationUtils.validateConfirmPassword(password, confirmPassword);
        if (confirmError != null) {
            tilConfirmPassword.setError(confirmError);
            tilConfirmPassword.requestFocus();
            return;
        }

        setLoading(true);
        authRepository.register(fullName, email, phone, password, new RepositoryCallback<UserProfile>() {
            @Override
            public void onSuccess(UserProfile result) {
                setLoading(false);
                Toast.makeText(RegisterActivity.this, "Account created successfully", Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(RegisterActivity.this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            }

            @Override
            public void onError(String errorMessage) {
                setLoading(false);
                Toast.makeText(RegisterActivity.this, errorMessage, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnRegister.setEnabled(!loading);
        btnGoToLogin.setEnabled(!loading);
    }
}

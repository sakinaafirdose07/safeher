package com.example.safeher.activities;

import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.safeher.R;
import com.example.safeher.models.VehicleRecord;
import com.example.safeher.repositories.LocalSampleVehicleRepository;
import com.example.safeher.repositories.RepositoryCallback;
import com.example.safeher.repositories.VehicleVerificationRepository;
import com.example.safeher.utils.VehicleValidationUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Offline demonstration screen for Vehicle Verification.
 * Connects to {@link LocalSampleVehicleRepository} via {@link VehicleVerificationRepository}.
 */
public class VehicleVerificationActivity extends AppCompatActivity {

    private TextInputLayout tilRegistrationNumber;
    private TextInputEditText etRegistrationNumber;
    private MaterialButton btnVerifyVehicle;

    private MaterialCardView cardStatusMessage;
    private TextView tvStatusTitle;
    private TextView tvStatusBody;

    private MaterialCardView cardVehicleResult;
    private TextView tvResultDemoBadge;
    private TextView tvResultRegNumber;
    private TextView tvResultMake;
    private TextView tvResultModel;
    private TextView tvResultType;
    private TextView tvResultFuel;
    private TextView tvResultStatus;

    private VehicleVerificationRepository repository;
    private boolean isVerifying = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_vehicle_verification);

        repository = new LocalSampleVehicleRepository();

        bindViews();
        setupListeners();
    }

    private void bindViews() {
        ImageButton btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        tilRegistrationNumber = findViewById(R.id.tilRegistrationNumber);
        etRegistrationNumber = findViewById(R.id.etRegistrationNumber);
        btnVerifyVehicle = findViewById(R.id.btnVerifyVehicle);

        cardStatusMessage = findViewById(R.id.cardStatusMessage);
        tvStatusTitle = findViewById(R.id.tvStatusTitle);
        tvStatusBody = findViewById(R.id.tvStatusBody);

        cardVehicleResult = findViewById(R.id.cardVehicleResult);
        tvResultDemoBadge = findViewById(R.id.tvResultDemoBadge);
        tvResultRegNumber = findViewById(R.id.tvResultRegNumber);
        tvResultMake = findViewById(R.id.tvResultMake);
        tvResultModel = findViewById(R.id.tvResultModel);
        tvResultType = findViewById(R.id.tvResultType);
        tvResultFuel = findViewById(R.id.tvResultFuel);
        tvResultStatus = findViewById(R.id.tvResultStatus);
    }

    private void setupListeners() {
        btnVerifyVehicle.setOnClickListener(v -> attemptVerification());
        etRegistrationNumber.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptVerification();
                return true;
            }
            return false;
        });
    }

    private void attemptVerification() {
        if (isVerifying) {
            return;
        }

        String rawInput = etRegistrationNumber.getText() != null
                ? etRegistrationNumber.getText().toString()
                : "";

        String validationError = VehicleValidationUtils.validateRegistrationNumber(rawInput);
        if (validationError != null) {
            tilRegistrationNumber.setError(validationError);
            cardVehicleResult.setVisibility(View.GONE);
            showStatusMessage("Invalid Registration Format", validationError);
            return;
        }

        tilRegistrationNumber.setError(null);
        isVerifying = true;
        btnVerifyVehicle.setEnabled(false);

        repository.verifyVehicle(rawInput, new RepositoryCallback<VehicleRecord>() {
            @Override
            public void onSuccess(VehicleRecord record) {
                isVerifying = false;
                btnVerifyVehicle.setEnabled(true);
                if (record == null) {
                    cardVehicleResult.setVisibility(View.GONE);
                    showStatusMessage(
                            "No Matching Sample Record",
                            "The format is valid, but no matching demonstration record was found."
                    );
                    return;
                }
                showVehicleResult(record);
            }

            @Override
            public void onError(String errorMessage) {
                isVerifying = false;
                btnVerifyVehicle.setEnabled(true);
                cardVehicleResult.setVisibility(View.GONE);
                showStatusMessage(
                        "No Matching Sample Record",
                        errorMessage != null ? errorMessage : "No matching demonstration record found."
                );
            }
        });
    }

    private void showStatusMessage(String title, String body) {
        tvStatusTitle.setText(title);
        tvStatusBody.setText(body);
        cardStatusMessage.setVisibility(View.VISIBLE);
    }

    private void showVehicleResult(VehicleRecord record) {
        cardStatusMessage.setVisibility(View.GONE);

        tvResultDemoBadge.setText(record.isDemonstrationData()
                ? "DEMONSTRATION DATA — NOT OFFICIAL RTO RECORD"
                : "VEHICLE RECORD");
        tvResultRegNumber.setText(record.getRegistrationNumber());
        tvResultMake.setText("Make: " + record.getMake());
        tvResultModel.setText("Model: " + record.getModel());
        tvResultType.setText("Vehicle Type: " + record.getVehicleType());
        tvResultFuel.setText("Fuel Type: " + record.getFuelType());
        tvResultStatus.setText("Sample Status: " + record.getRegistrationStatus());

        cardVehicleResult.setVisibility(View.VISIBLE);
    }
}

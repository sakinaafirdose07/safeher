package com.example.safeher.activities;

import android.Manifest;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.safeher.R;
import com.example.safeher.models.PoliceStation;
import com.example.safeher.utils.EmergencyNavigationHelper;
import com.example.safeher.utils.PoliceStationHelper;
import com.example.safeher.utils.SosLocationHelper;
import com.example.safeher.utils.UiFactory;
import com.example.safeher.utils.UiUtils;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;
import java.util.Locale;

/**
 * Reused "Nearby Help" screen displaying nearest publicly listed police stations via
 * OpenStreetMap Overpass API, Google Maps directions, user-confirmed dialing,
 * and India's emergency 112 helpline.
 */
public class NearbyPoliceActivity extends AppCompatActivity {

    public static final String EXTRA_LAT = "extra_lat";
    public static final String EXTRA_LNG = "extra_lng";
    public static final String EXTRA_HAS_LOCATION = "extra_has_location";

    private TextView tvLocationStatus;
    private ProgressBar progressBar;
    private LinearLayout stationsContainer;
    private Double currentLat;
    private Double currentLng;
    private SosLocationHelper.LocationRequestHandle activeLocationRequest;
    private int searchGeneration = 0;

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (SosLocationHelper.hasLocationPermission(this)) {
                    fetchLocationAndSearch();
                } else {
                    showLocationUnavailable("Location permission denied. Grant location permission or search directly in Google Maps.");
                }
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout rootWrapper = new LinearLayout(this);
        rootWrapper.setOrientation(LinearLayout.VERTICAL);
        rootWrapper.setBackgroundColor(UiFactory.COLOR_BACKGROUND);

        MaterialToolbar toolbar = new MaterialToolbar(this);
        toolbar.setTitle("Nearby Police & 112 Help");
        toolbar.setTitleTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        toolbar.setBackgroundColor(UiFactory.COLOR_SURFACE);
        toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
        toolbar.setNavigationOnClickListener(v -> finish());
        rootWrapper.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout contentCol = UiFactory.createVerticalContainer(this, 16);

        // Emergency 112 card (always accessible with user confirmation)
        MaterialCardView emergencyCard = UiFactory.createCard(this, 16);
        LinearLayout emergencyInner = UiFactory.createVerticalContainer(this, 16);
        TextView emergencyTitle = UiFactory.createSectionHeading(this, "Emergency Helpline (India: 112)");
        emergencyTitle.setTextColor(UiFactory.COLOR_SOS_RED);
        emergencyInner.addView(emergencyTitle);

        TextView emergencySub = UiFactory.createSubtitle(this,
                "In immediate danger, call 112 directly. SafeHer asks for your confirmation before opening the dialer.");
        emergencySub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        emergencyInner.addView(emergencySub, UiFactory.matchWrapParams(this, 4));

        MaterialButton btnCall112 = UiFactory.createPrimaryButton(this, "Call Emergency 112");
        btnCall112.setBackgroundTintList(android.content.res.ColorStateList.valueOf(UiFactory.COLOR_SOS_RED));
        btnCall112.setOnClickListener(v -> EmergencyNavigationHelper.confirmAndDialEmergency112(this));
        emergencyInner.addView(btnCall112, UiFactory.matchWrapParams(this, 10));
        emergencyCard.addView(emergencyInner);
        contentCol.addView(emergencyCard, UiFactory.matchWrapParams(this, 0));

        // Official limitation notice
        MaterialCardView noticeCard = UiFactory.createCard(this, 14);
        noticeCard.setCardBackgroundColor(UiFactory.COLOR_WARN_BG);
        noticeCard.setStrokeColor(UiFactory.COLOR_WARN_STROKE);
        LinearLayout noticeInner = UiFactory.createVerticalContainer(this, 14);
        TextView tvNotice = new TextView(this);
        tvNotice.setText("Discovery Notice: Uses free OpenStreetMap data (no paid API key required). "
                + "Official police dispatch API integration is unavailable, so SafeHer never sends automated alerts to police numbers.");
        tvNotice.setTextColor(UiFactory.COLOR_WARN_TEXT);
        tvNotice.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        noticeInner.addView(tvNotice);
        noticeCard.addView(noticeInner);
        contentCol.addView(noticeCard, UiFactory.matchWrapParams(this, 12));

        // Location & refresh card
        MaterialCardView statusCard = UiFactory.createCard(this, 16);
        LinearLayout statusInner = UiFactory.createVerticalContainer(this, 14);
        tvLocationStatus = UiFactory.createSubtitle(this, "Checking current GPS location...");
        tvLocationStatus.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        tvLocationStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        statusInner.addView(tvLocationStatus);

        progressBar = new ProgressBar(this);
        progressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams pbParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pbParams.topMargin = UiFactory.dp(this, 8);
        statusInner.addView(progressBar, pbParams);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton btnRefresh = UiFactory.createOutlinedButton(this, "Refresh GPS", UiFactory.COLOR_PRIMARY);
        btnRefresh.setOnClickListener(v -> startDiscovery());
        LinearLayout.LayoutParams leftBtn = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        leftBtn.setMarginEnd(UiFactory.dp(this, 8));
        btnRow.addView(btnRefresh, leftBtn);

        MaterialButton btnMapsSearch = UiFactory.createOutlinedButton(this, "Google Maps", UiFactory.COLOR_SECONDARY);
        btnMapsSearch.setOnClickListener(v -> EmergencyNavigationHelper.openGoogleMapsPoliceSearch(this, currentLat, currentLng));
        btnRow.addView(btnMapsSearch, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        statusInner.addView(btnRow, UiFactory.matchWrapParams(this, 10));

        statusCard.addView(statusInner);
        contentCol.addView(statusCard, UiFactory.matchWrapParams(this, 12));

        stationsContainer = new LinearLayout(this);
        stationsContainer.setOrientation(LinearLayout.VERTICAL);
        contentCol.addView(stationsContainer, UiFactory.matchWrapParams(this, 12));

        ScrollView scroll = UiFactory.createScrollRoot(this, contentCol);
        rootWrapper.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(rootWrapper);
        UiUtils.setupEdgeToEdge(this, rootWrapper);

        if (getIntent().getBooleanExtra(EXTRA_HAS_LOCATION, false)) {
            currentLat = getIntent().getDoubleExtra(EXTRA_LAT, 0d);
            currentLng = getIntent().getDoubleExtra(EXTRA_LNG, 0d);
            queryPoliceStations(currentLat, currentLng);
        } else {
            startDiscovery();
        }
    }

    private void startDiscovery() {
        if (!SosLocationHelper.hasLocationPermission(this)) {
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
            return;
        }
        fetchLocationAndSearch();
    }

    private void fetchLocationAndSearch() {
        progressBar.setVisibility(View.VISIBLE);
        tvLocationStatus.setText("Obtaining current GPS coordinates...");
        stationsContainer.removeAllViews();

        if (activeLocationRequest != null) {
            activeLocationRequest.cancel();
        }
        activeLocationRequest = SosLocationHelper.fetchCurrentLocation(this, 7000L, result -> {
            activeLocationRequest = null;
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (!result.isAvailable()) {
                showLocationUnavailable(result.getUnavailableReason());
                return;
            }
            currentLat = result.getLatitude();
            currentLng = result.getLongitude();
            queryPoliceStations(currentLat, currentLng);
        });
    }

    private void queryPoliceStations(double lat, double lng) {
        final int requestId = ++searchGeneration;
        progressBar.setVisibility(View.VISIBLE);
        tvLocationStatus.setText(String.format(Locale.US,
                "Searching police stations within 5 km of %.5f, %.5f...", lat, lng));
        stationsContainer.removeAllViews();

        PoliceStationHelper.findNearbyPoliceStations(lat, lng, new PoliceStationHelper.PoliceSearchCallback() {
            @Override
            public void onSuccess(List<PoliceStation> stations) {
                if (isFinishing() || isDestroyed() || requestId != searchGeneration) {
                    return;
                }
                progressBar.setVisibility(View.GONE);
                if (stations.isEmpty()) {
                    tvLocationStatus.setText(String.format(Locale.US,
                            "No police stations returned by OpenStreetMap within 5 km of %.5f, %.5f. "
                                    + "Use the Google Maps button above to search nearby or Call Emergency 112.", lat, lng));
                    return;
                }
                tvLocationStatus.setText(String.format(Locale.US,
                        "Found %d nearby police station(s) around %.5f, %.5f", stations.size(), lat, lng));
                renderStations(stations);
            }

            @Override
            public void onError(String errorMessage) {
                if (isFinishing() || isDestroyed() || requestId != searchGeneration) {
                    return;
                }
                progressBar.setVisibility(View.GONE);
                stationsContainer.removeAllViews();
                tvLocationStatus.setText("Unable to load OpenStreetMap police stations: " + errorMessage);
            }
        });
    }

    private void renderStations(List<PoliceStation> stations) {
        stationsContainer.removeAllViews();
        for (PoliceStation station : stations) {
            MaterialCardView card = UiFactory.createCard(this, 16);
            LinearLayout inner = UiFactory.createVerticalContainer(this, 14);

            TextView tvName = new TextView(this);
            tvName.setText(station.getName());
            tvName.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
            tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tvName.setTypeface(null, Typeface.BOLD);
            inner.addView(tvName);

            TextView tvDist = new TextView(this);
            tvDist.setText(station.formatDistance());
            tvDist.setTextColor(UiFactory.COLOR_PRIMARY);
            tvDist.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tvDist.setTypeface(null, Typeface.BOLD);
            inner.addView(tvDist, UiFactory.matchWrapParams(this, 2));

            TextView tvAddr = UiFactory.createSubtitle(this, "Address: " + station.getAddress());
            tvAddr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            inner.addView(tvAddr, UiFactory.matchWrapParams(this, 4));

            TextView tvPhone = UiFactory.createSubtitle(this,
                    "Phone: " + (station.hasPhoneNumber() ? station.getPhoneNumber() : "Not publicly listed"));
            tvPhone.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            inner.addView(tvPhone, UiFactory.matchWrapParams(this, 2));

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);

            MaterialButton btnDirections = UiFactory.createOutlinedButton(this, "Directions", UiFactory.COLOR_PRIMARY);
            btnDirections.setOnClickListener(v ->
                    EmergencyNavigationHelper.openGoogleMapsDirections(this, station.getLatitude(), station.getLongitude()));
            LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            p1.setMarginEnd(UiFactory.dp(this, 6));
            actions.addView(btnDirections, p1);

            if (station.hasPhoneNumber()) {
                MaterialButton btnCall = UiFactory.createOutlinedButton(this, "Call", UiFactory.COLOR_SECONDARY);
                btnCall.setOnClickListener(v -> EmergencyNavigationHelper.confirmAndDialNumber(
                        this, station.getName(), station.getPhoneNumber()));
                LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                p2.setMarginEnd(UiFactory.dp(this, 6));
                actions.addView(btnCall, p2);
            }

            MaterialButton btnShare = UiFactory.createOutlinedButton(this, "Share Loc", UiFactory.COLOR_TEXT_PRIMARY);
            btnShare.setOnClickListener(v -> showStationShareDialog(station));
            actions.addView(btnShare, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            inner.addView(actions, UiFactory.matchWrapParams(this, 10));
            card.addView(inner);

            LinearLayout.LayoutParams cardParams = UiFactory.matchWrapParams(this, 0);
            cardParams.bottomMargin = UiFactory.dp(this, 10);
            stationsContainer.addView(card, cardParams);
        }
    }

    private void showStationShareDialog(PoliceStation station) {
        if (currentLat == null || currentLng == null) {
            Toast.makeText(this, "Current GPS location is unavailable to share.", Toast.LENGTH_SHORT).show();
            return;
        }
        String mapsLink = String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", currentLat, currentLng);
        String shareText = "Emergency Location Share (nearest station: " + station.getName() + ")\n"
                + "My current location: " + mapsLink;

        new MaterialAlertDialogBuilder(this)
                .setTitle("Official Police API Unavailable")
                .setMessage("SafeHer is NOT connected to an official police dispatch API and will NOT claim police have received an SOS.\n\n"
                        + "For immediate police response in India, call 112. "
                        + "You can also manually share your location text via your chosen app:\n\n" + mapsLink)
                .setPositiveButton("Share Manually", (d, w) -> {
                    Intent sendIntent = new Intent(Intent.ACTION_SEND);
                    sendIntent.setType("text/plain");
                    sendIntent.putExtra(Intent.EXTRA_TEXT, shareText);
                    startActivity(Intent.createChooser(sendIntent, "Share location manually"));
                })
                .setNeutralButton("Call 112", (d, w) -> EmergencyNavigationHelper.confirmAndDialEmergency112(this))
                .setNegativeButton("Close", null)
                .show();
    }

    private void showLocationUnavailable(String reason) {
        searchGeneration++;
        progressBar.setVisibility(View.GONE);
        tvLocationStatus.setText("Location unavailable: " + reason);
    }

    @Override
    protected void onDestroy() {
        if (activeLocationRequest != null) {
            activeLocationRequest.cancel();
            activeLocationRequest = null;
        }
        super.onDestroy();
    }
}

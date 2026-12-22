package com.example.safeher.utils;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Shared helpers for user-confirmed emergency calls (112 / station phone),
 * Google Maps navigation links, and readable timestamps.
 */
public final class EmergencyNavigationHelper {

    private EmergencyNavigationHelper() {
    }

    public static void confirmAndDialEmergency112(Context context) {
        new MaterialAlertDialogBuilder(context)
                .setTitle("Call Emergency 112?")
                .setMessage("This will open your phone dialer for India's emergency helpline (112). "
                        + "You must press Call in the dialer to place the call.")
                .setPositiveButton("Open Dialer (112)", (d, which) -> openDialer(context, "112"))
                .setNegativeButton("Cancel", null)
                .show();
    }

    public static void confirmAndDialNumber(Context context, String stationName, String phoneNumber) {
        if (phoneNumber == null || phoneNumber.trim().isEmpty()) {
            Toast.makeText(context, "No public phone number listed for this station.", Toast.LENGTH_SHORT).show();
            return;
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle("Call " + stationName + "?")
                .setMessage("Open phone dialer for " + phoneNumber.trim() + "?\n\n"
                        + "No automated call or message will be placed without your confirmation.")
                .setPositiveButton("Open Dialer", (d, which) -> openDialer(context, phoneNumber.trim()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    public static void openDialer(Context context, String phoneNumber) {
        try {
            Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phoneNumber)));
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "No phone dialer app found on this device.", Toast.LENGTH_SHORT).show();
        }
    }

    public static void openGoogleMapsUrl(Context context, String mapsUrl) {
        if (mapsUrl == null || mapsUrl.trim().isEmpty()) {
            Toast.makeText(context, "Location coordinates unavailable.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(mapsUrl));
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "No maps or browser app available.", Toast.LENGTH_SHORT).show();
        }
    }

    public static void openGoogleMapsDirections(Context context, double destLat, double destLng) {
        String url = String.format(Locale.US,
                "https://www.google.com/maps/dir/?api=1&destination=%.6f,%.6f", destLat, destLng);
        openGoogleMapsUrl(context, url);
    }

    public static void openGoogleMapsPoliceSearch(Context context, @Nullable Double lat, @Nullable Double lng) {
        String uri = (lat != null && lng != null)
                ? String.format(Locale.US, "geo:%.6f,%.6f?q=police+station", lat, lng)
                : "geo:0,0?q=police+station";
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(uri)));
        } catch (ActivityNotFoundException e) {
            openGoogleMapsUrl(context, "https://www.google.com/maps/search/police+station");
        }
    }

    public static String formatTimestamp(long epochMillis) {
        if (epochMillis <= 0L) {
            return "Not updated yet";
        }
        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault());
        return sdf.format(new Date(epochMillis));
    }
}

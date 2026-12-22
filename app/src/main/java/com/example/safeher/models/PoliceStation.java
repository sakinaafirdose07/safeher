package com.example.safeher.models;

import java.util.Locale;

/**
 * Represents a publicly listed nearby police station discovered via OpenStreetMap Overpass API.
 */
public class PoliceStation {
    private final String name;
    private final String address;
    private final double latitude;
    private final double longitude;
    private final float distanceMeters;
    private final String phoneNumber;

    public PoliceStation(String name, String address, double latitude, double longitude,
                         float distanceMeters, String phoneNumber) {
        this.name = name != null && !name.trim().isEmpty() ? name.trim() : "Police Station";
        this.address = address != null && !address.trim().isEmpty()
                ? address.trim() : "Address not listed in OpenStreetMap";
        this.latitude = latitude;
        this.longitude = longitude;
        this.distanceMeters = Math.max(0f, distanceMeters);
        this.phoneNumber = phoneNumber != null ? phoneNumber.trim() : "";
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public float getDistanceMeters() {
        return distanceMeters;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public boolean hasPhoneNumber() {
        return !phoneNumber.isEmpty();
    }

    public String formatDistance() {
        if (distanceMeters < 1000f) {
            return Math.round(distanceMeters) + " m away";
        }
        return String.format(Locale.US, "%.2f km away", distanceMeters / 1000f);
    }
}

package com.example.safeher.utils;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.location.LocationManagerCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Obtains the user's current device location via Android's LocationManager
 * with runtime permission checks, timeout handling, and cancellation support.
 */
public final class SosLocationHelper {

    private static final long MAX_RECENT_LOCATION_AGE_MS = 5L * 60L * 1000L;

    private SosLocationHelper() {
    }

    public static final class LocationResult {
        private final boolean available;
        private final double latitude;
        private final double longitude;
        private final float accuracyMeters;
        private final String provider;
        private final String unavailableReason;

        private LocationResult(boolean available, double latitude, double longitude,
                               float accuracyMeters, String provider, String unavailableReason) {
            this.available = available;
            this.latitude = latitude;
            this.longitude = longitude;
            this.accuracyMeters = accuracyMeters;
            this.provider = provider;
            this.unavailableReason = unavailableReason;
        }

        public static LocationResult success(Location location) {
            String providerName = location.getProvider() != null ? location.getProvider() : "unknown";
            return new LocationResult(
                    true,
                    location.getLatitude(),
                    location.getLongitude(),
                    location.hasAccuracy() ? location.getAccuracy() : 0f,
                    providerName,
                    ""
            );
        }

        public static LocationResult unavailable(String reason) {
            return new LocationResult(false, 0d, 0d, 0f, "", reason != null ? reason : "Location unavailable");
        }

        public boolean isAvailable() {
            return available;
        }

        public double getLatitude() {
            return latitude;
        }

        public double getLongitude() {
            return longitude;
        }

        public float getAccuracyMeters() {
            return accuracyMeters;
        }

        public String getProvider() {
            return provider;
        }

        public String getUnavailableReason() {
            return unavailableReason;
        }

        public String formatGoogleMapsLink() {
            if (!available) {
                return "";
            }
            return String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", latitude, longitude);
        }

        public String formatForAlert() {
            if (!available) {
                return "Location unavailable (" + unavailableReason + ")";
            }
            if (accuracyMeters > 0f) {
                return String.format(Locale.US, "%s (accuracy ~%dm)",
                        formatGoogleMapsLink(), Math.round(accuracyMeters));
            }
            return formatGoogleMapsLink();
        }
    }

    public interface LocationCallback {
        void onResult(LocationResult result);
    }

    public interface LocationRequestHandle {
        void cancel();
    }

    public static boolean hasLocationPermission(Context context) {
        if (context == null) {
            return false;
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission")
    public static LocationRequestHandle fetchCurrentLocation(Context context, long timeoutMs,
                                                             LocationCallback callback) {
        if (context == null) {
            callback.onResult(LocationResult.unavailable("Context unavailable"));
            return () -> {};
        }
        Context appContext = context.getApplicationContext();
        if (!hasLocationPermission(appContext)) {
            callback.onResult(LocationResult.unavailable("Location permission denied"));
            return () -> {};
        }

        LocationManager locationManager = (LocationManager) appContext.getSystemService(Context.LOCATION_SERVICE);
        if (locationManager == null) {
            callback.onResult(LocationResult.unavailable("Location service unavailable on this device"));
            return () -> {};
        }

        Location recentFallback = getBestRecentLastKnownLocation(locationManager);

        if (!LocationManagerCompat.isLocationEnabled(locationManager)) {
            if (recentFallback != null) {
                callback.onResult(LocationResult.success(recentFallback));
            } else {
                callback.onResult(LocationResult.unavailable("Device location services are turned off"));
            }
            return () -> {};
        }

        List<String> providers = getEnabledProvidersInPriorityOrder(locationManager);
        if (providers.isEmpty()) {
            if (recentFallback != null) {
                callback.onResult(LocationResult.success(recentFallback));
            } else {
                callback.onResult(LocationResult.unavailable("No active location provider available"));
            }
            return () -> {};
        }

        Handler mainHandler = new Handler(Looper.getMainLooper());
        AtomicBoolean completed = new AtomicBoolean(false);
        List<CancellationSignal> activeSignals = new ArrayList<>();
        List<LocationListener> activeListeners = new ArrayList<>();

        Runnable cleanup = () -> {
            for (CancellationSignal signal : activeSignals) {
                if (!signal.isCanceled()) {
                    signal.cancel();
                }
            }
            for (LocationListener listener : activeListeners) {
                try {
                    locationManager.removeUpdates(listener);
                } catch (SecurityException ignored) {
                }
            }
        };

        Runnable timeoutRunnable = () -> {
            if (completed.compareAndSet(false, true)) {
                cleanup.run();
                Location bestFallback = recentFallback != null
                        ? recentFallback : getBestRecentLastKnownLocation(locationManager);
                if (bestFallback != null) {
                    callback.onResult(LocationResult.success(bestFallback));
                } else {
                    callback.onResult(LocationResult.unavailable("Location fix timed out"));
                }
            }
        };
        mainHandler.postDelayed(timeoutRunnable, timeoutMs);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            for (String provider : providers) {
                CancellationSignal signal = new CancellationSignal();
                activeSignals.add(signal);
                try {
                    locationManager.getCurrentLocation(
                            provider,
                            signal,
                            ContextCompat.getMainExecutor(appContext),
                            location -> {
                                if (location != null && completed.compareAndSet(false, true)) {
                                    mainHandler.removeCallbacks(timeoutRunnable);
                                    cleanup.run();
                                    callback.onResult(LocationResult.success(location));
                                }
                            }
                    );
                } catch (SecurityException | IllegalArgumentException ignored) {
                }
            }
        } else {
            for (String provider : providers) {
                LocationListener listener = new LocationListener() {
                    @Override
                    public void onLocationChanged(@NonNull Location location) {
                        if (completed.compareAndSet(false, true)) {
                            mainHandler.removeCallbacks(timeoutRunnable);
                            cleanup.run();
                            callback.onResult(LocationResult.success(location));
                        }
                    }

                    @Override
                    public void onStatusChanged(String providerName, int status, Bundle extras) {
                    }

                    @Override
                    public void onProviderEnabled(@NonNull String providerName) {
                    }

                    @Override
                    public void onProviderDisabled(@NonNull String providerName) {
                    }
                };
                activeListeners.add(listener);
                try {
                    locationManager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper());
                } catch (SecurityException | IllegalArgumentException ignored) {
                }
            }
        }

        return () -> {
            if (completed.compareAndSet(false, true)) {
                mainHandler.removeCallbacks(timeoutRunnable);
                cleanup.run();
            }
        };
    }

    private static List<String> getEnabledProvidersInPriorityOrder(LocationManager locationManager) {
        List<String> candidates = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            candidates.add(LocationManager.FUSED_PROVIDER);
        }
        candidates.add(LocationManager.GPS_PROVIDER);
        candidates.add(LocationManager.NETWORK_PROVIDER);

        List<String> enabled = new ArrayList<>();
        for (String provider : candidates) {
            try {
                if (locationManager.isProviderEnabled(provider)) {
                    enabled.add(provider);
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return enabled;
    }

    @SuppressLint("MissingPermission")
    private static Location getBestRecentLastKnownLocation(LocationManager locationManager) {
        long now = System.currentTimeMillis();
        Location best = null;
        List<String> providers = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            providers.add(LocationManager.FUSED_PROVIDER);
        }
        providers.add(LocationManager.GPS_PROVIDER);
        providers.add(LocationManager.NETWORK_PROVIDER);
        providers.add(LocationManager.PASSIVE_PROVIDER);

        for (String provider : providers) {
            try {
                Location loc = locationManager.getLastKnownLocation(provider);
                if (loc == null) {
                    continue;
                }
                if (now - loc.getTime() > MAX_RECENT_LOCATION_AGE_MS) {
                    continue;
                }
                if (best == null || loc.getTime() > best.getTime()) {
                    best = loc;
                }
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }
        return best;
    }
}

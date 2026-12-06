package com.example.safeher.services;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.location.LocationManagerCompat;

import com.example.safeher.MainActivity;
import com.example.safeher.R;
import com.example.safeher.models.SafeJourney;
import com.example.safeher.repositories.RepositoryCallback;
import com.example.safeher.repositories.SafeJourneyRepository;
import com.example.safeher.utils.SafeJourneyManager;
import com.example.safeher.utils.SessionManager;
import com.example.safeher.utils.SosLocationHelper;

/**
 * Foreground service that streams periodic GPS location updates to Firestore and monitors
 * check-in deadlines while a Safe Journey is ongoing. Stops immediately when the journey ends.
 */
public class SafeJourneyTrackingService extends Service {

    public static final String ACTION_START_JOURNEY = "com.example.safeher.action.START_SAFE_JOURNEY";
    public static final String ACTION_STOP_JOURNEY = "com.example.safeher.action.STOP_SAFE_JOURNEY";

    private static final String CHANNEL_ID = "safeher_safe_journey_channel";
    private static final String ALERT_CHANNEL_ID = "safeher_safe_journey_alerts";
    private static final int FOREGROUND_NOTIFICATION_ID = 4301;
    private static final int CHECKIN_ALERT_NOTIFICATION_ID = 4302;
    private static final long UPDATE_INTERVAL_MS = 15000L;
    private static final float MIN_DISTANCE_METERS = 15f;
    private static final long CHECKIN_TICK_MS = 5000L;

    private LocationManager locationManager;
    private LocationListener locationListener;
    private SafeJourneyRepository repository;
    private Handler mainHandler;
    private String activeJourneyId;
    private boolean warningNotified;
    private boolean overdueNotified;

    private final Runnable checkInMonitorRunnable = new Runnable() {
        @Override
        public void run() {
            SafeJourney journey = SafeJourneyManager.getInstance().getCurrentJourney();
            if (journey == null || !journey.isOngoing()) {
                stopTrackingInternal();
                return;
            }
            long now = System.currentTimeMillis();
            if (SafeJourneyManager.isCheckInOverdue(journey, now)) {
                if (!SafeJourney.STATUS_OVERDUE.equals(journey.getStatus())) {
                    journey.setStatus(SafeJourney.STATUS_OVERDUE);
                    journey.setUpdatedAt(now);
                    SafeJourneyManager.getInstance().notifyJourneyUpdated();
                    repository.markOverdue(journey.getJourneyId(), journey.getShareToken(),
                            journey.isSharingEnabled(), now, new RepositoryCallback<Void>() {
                                @Override
                                public void onSuccess(Void result) {
                                    SafeJourneyManager.getInstance().setLastSyncError("");
                                }

                                @Override
                                public void onError(String errorMessage) {
                                    SafeJourneyManager.getInstance().setLastSyncError(errorMessage);
                                }
                            });
                }
                if (!overdueNotified) {
                    overdueNotified = true;
                    postCheckInAlertNotification(
                            "Safe Journey Check-In Overdue",
                            "Please confirm you are safe or escalate to SOS in SafeHer."
                    );
                }
            } else {
                overdueNotified = false;
                if (SafeJourneyManager.isCheckInWarningDue(journey, now)) {
                    if (!warningNotified) {
                        warningNotified = true;
                        long remainingMs = SafeJourneyManager.getRemainingCheckInMs(journey, now);
                        postCheckInAlertNotification(
                                "Safe Journey Check-In Due Soon",
                                "Check in within " + SafeJourneyManager.formatCountdown(remainingMs) + "."
                        );
                    }
                } else {
                    warningNotified = false;
                }
            }
            mainHandler.postDelayed(this, CHECKIN_TICK_MS);
        }
    };

    public static void startTracking(Context context) {
        if (context == null) {
            return;
        }
        Intent intent = new Intent(context, SafeJourneyTrackingService.class);
        intent.setAction(ACTION_START_JOURNEY);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void stopTracking(Context context) {
        if (context == null) {
            return;
        }
        Intent intent = new Intent(context, SafeJourneyTrackingService.class);
        intent.setAction(ACTION_STOP_JOURNEY);
        context.startService(intent);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        repository = SafeJourneyRepository.getInstance(this);
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        mainHandler = new Handler(Looper.getMainLooper());
        createNotificationChannels();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP_JOURNEY.equals(action)) {
            stopTrackingInternal();
            return START_NOT_STICKY;
        }

        SafeJourney journey = SafeJourneyManager.getInstance().getCurrentJourney();
        if (intent == null || !ACTION_START_JOURNEY.equals(action) || journey == null || !journey.isOngoing()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!SosLocationHelper.hasLocationPermission(this)) {
            SafeJourneyManager.getInstance().setLastLocationError(
                    "Location permission not granted; foreground GPS tracking not started.");
            stopSelf();
            return START_NOT_STICKY;
        }

        activeJourneyId = journey.getJourneyId();
        warningNotified = false;
        overdueNotified = false;

        Notification notification = buildForegroundNotification(
                "Safe Journey active to " + journey.getDestination());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                    this,
                    FOREGROUND_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            );
        } else {
            ServiceCompat.startForeground(this, FOREGROUND_NOTIFICATION_ID, notification, 0);
        }

        if (SosLocationHelper.hasLocationPermission(this)) {
            startLocationUpdates();
        } else {
            SafeJourneyManager.getInstance().setLastLocationError(
                    "Location permission not granted; live GPS updates paused.");
        }

        mainHandler.removeCallbacks(checkInMonitorRunnable);
        mainHandler.postDelayed(checkInMonitorRunnable, CHECKIN_TICK_MS);
        return START_NOT_STICKY;
    }

    @SuppressLint("MissingPermission")
    private void startLocationUpdates() {
        if (locationManager == null || !SosLocationHelper.hasLocationPermission(this)) {
            return;
        }
        if (!LocationManagerCompat.isLocationEnabled(locationManager)) {
            SafeJourneyManager.getInstance().setLastLocationError(
                    "Device location / GPS is turned off.");
            return;
        }

        removeLocationUpdates();
        locationListener = new LocationListener() {
            @Override
            public void onLocationChanged(@NonNull Location location) {
                publishLocationFix(location);
            }

            @Override
            public void onStatusChanged(String provider, int status, Bundle extras) {
            }

            @Override
            public void onProviderEnabled(@NonNull String provider) {
                SafeJourneyManager.getInstance().setLastLocationError("");
            }

            @Override
            public void onProviderDisabled(@NonNull String provider) {
                if (LocationManager.GPS_PROVIDER.equals(provider)
                        && !LocationManagerCompat.isLocationEnabled(locationManager)) {
                    SafeJourneyManager.getInstance().setLastLocationError(
                            "Device GPS was turned off.");
                }
            }
        };

        String[] providers = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? new String[]{LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}
                : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER};

        for (String provider : providers) {
            try {
                if (locationManager.isProviderEnabled(provider)) {
                    locationManager.requestLocationUpdates(
                            provider, UPDATE_INTERVAL_MS, MIN_DISTANCE_METERS, locationListener, Looper.getMainLooper());
                }
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }
    }

    private void publishLocationFix(Location location) {
        SafeJourney journey = SafeJourneyManager.getInstance().getCurrentJourney();
        if (journey == null || !journey.isOngoing() || activeJourneyId == null
                || !activeJourneyId.equals(journey.getJourneyId())) {
            return;
        }
        if (SessionManager.getCurrentUserId(this) == null) {
            return;
        }

        long now = System.currentTimeMillis();
        double lat = location.getLatitude();
        double lng = location.getLongitude();
        float acc = location.hasAccuracy() ? location.getAccuracy() : 0f;
        String provider = location.getProvider() != null ? location.getProvider() : "gps";

        journey.setLatitude(lat);
        journey.setLongitude(lng);
        journey.setAccuracyMeters(acc);
        journey.setProvider(provider);
        journey.setUpdatedAt(now);
        SafeJourneyManager.getInstance().setLastLocationError("");

        repository.updateLocation(
                journey.getJourneyId(),
                journey.getShareToken(),
                journey.isSharingEnabled(),
                lat,
                lng,
                acc,
                provider,
                now,
                new RepositoryCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        SafeJourneyManager.getInstance().setLastSyncError("");
                    }

                    @Override
                    public void onError(String errorMessage) {
                        SafeJourneyManager.getInstance().setLastSyncError(errorMessage);
                    }
                }
        );
    }

    private void stopTrackingInternal() {
        removeLocationUpdates();
        if (mainHandler != null) {
            mainHandler.removeCallbacks(checkInMonitorRunnable);
        }
        activeJourneyId = null;
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void removeLocationUpdates() {
        if (locationManager != null && locationListener != null) {
            try {
                locationManager.removeUpdates(locationListener);
            } catch (SecurityException ignored) {
            }
            locationListener = null;
        }
    }

    private Notification buildForegroundNotification(String text) {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_journey)
                .setContentTitle("SafeHer Safe Journey")
                .setContentText(text)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    private void postCheckInAlertNotification(String title, String message) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 1, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        Notification notification = new NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_journey)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build();
        try {
            nm.notify(CHECKIN_ALERT_NOTIFICATION_ID, notification);
        } catch (SecurityException ignored) {
        }
    }

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                NotificationChannel trackingChannel = new NotificationChannel(
                        CHANNEL_ID,
                        "Safe Journey Live Tracking",
                        NotificationManager.IMPORTANCE_LOW
                );
                trackingChannel.setDescription("Shown while Safe Journey live GPS tracking is active.");
                nm.createNotificationChannel(trackingChannel);

                NotificationChannel alertChannel = new NotificationChannel(
                        ALERT_CHANNEL_ID,
                        "Safe Journey Check-In Alerts",
                        NotificationManager.IMPORTANCE_HIGH
                );
                alertChannel.setDescription("Alerts when your Safe Journey check-in is due or overdue.");
                nm.createNotificationChannel(alertChannel);
            }
        }
    }

    @Override
    public void onDestroy() {
        removeLocationUpdates();
        if (mainHandler != null) {
            mainHandler.removeCallbacks(checkInMonitorRunnable);
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}

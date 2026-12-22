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
import android.os.IBinder;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.location.LocationManagerCompat;

import com.example.safeher.R;
import com.example.safeher.activities.SosResultActivity;
import com.example.safeher.models.LiveSosSession;
import com.example.safeher.repositories.LiveSosRepository;
import com.example.safeher.repositories.RepositoryCallback;
import com.example.safeher.utils.SessionManager;
import com.example.safeher.utils.SosLocationHelper;
import com.example.safeher.utils.SosSessionManager;
import com.example.safeher.utils.SosSessionManager.SosSessionState;

/**
 * Foreground service that transparently streams periodic location updates to Firestore
 * while an SOS live-sharing session is active. Stops immediately when the user stops sharing
 * or the SOS session ends.
 */
public class LiveLocationSharingService extends Service {

    public static final String ACTION_START_SHARING = "com.example.safeher.action.START_LIVE_SOS";
    public static final String ACTION_STOP_SHARING = "com.example.safeher.action.STOP_LIVE_SOS";

    public static final String EXTRA_SESSION_ID = "extra_session_id";
    public static final String EXTRA_SHARE_CODE = "extra_share_code";
    public static final String EXTRA_OWNER_NAME = "extra_owner_name";
    public static final String EXTRA_INITIAL_LAT = "extra_initial_lat";
    public static final String EXTRA_INITIAL_LNG = "extra_initial_lng";
    public static final String EXTRA_INITIAL_ACC = "extra_initial_acc";
    public static final String EXTRA_HAS_INITIAL_FIX = "extra_has_initial_fix";

    private static final String CHANNEL_ID = "safeher_live_sos_channel";
    private static final int NOTIFICATION_ID = 4201;
    private static final long UPDATE_INTERVAL_MS = 10000L;
    private static final float MIN_DISTANCE_METERS = 10f;

    private LocationManager locationManager;
    private LocationListener locationListener;
    private LiveSosRepository liveSosRepository;
    private String activeSessionId;
    private boolean sessionCreatedInFirestore;

    public static void startSharing(Context context, SosSessionState session, String ownerName) {
        if (context == null || session == null) {
            return;
        }
        Intent intent = new Intent(context, LiveLocationSharingService.class);
        intent.setAction(ACTION_START_SHARING);
        intent.putExtra(EXTRA_SESSION_ID, session.getSessionId());
        intent.putExtra(EXTRA_SHARE_CODE, session.getShareCode());
        intent.putExtra(EXTRA_OWNER_NAME, ownerName != null ? ownerName : "");
        intent.putExtra(EXTRA_HAS_INITIAL_FIX, session.isLocationAvailable());
        intent.putExtra(EXTRA_INITIAL_LAT, session.getLatitude());
        intent.putExtra(EXTRA_INITIAL_LNG, session.getLongitude());
        intent.putExtra(EXTRA_INITIAL_ACC, session.getLocationAccuracyMeters());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void stopSharing(Context context) {
        if (context == null) {
            return;
        }
        Intent intent = new Intent(context, LiveLocationSharingService.class);
        intent.setAction(ACTION_STOP_SHARING);
        context.startService(intent);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        liveSosRepository = LiveSosRepository.getInstance(this);
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_STOP_SHARING.equals(action)) {
            stopLiveSharingInternal("Live location sharing stopped by user.");
            return START_NOT_STICKY;
        }

        if (intent == null || !ACTION_START_SHARING.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!SosLocationHelper.hasLocationPermission(this)) {
            SosSessionState session = SosSessionManager.getInstance().getCurrentSession();
            if (session != null) {
                session.setLiveSharingStopped("Location permission is required for live sharing.");
                session.setLiveSharingError("Location permission denied.");
                SosSessionManager.getInstance().notifySessionUpdated();
            }
            stopSelf();
            return START_NOT_STICKY;
        }

        String sessionId = intent.getStringExtra(EXTRA_SESSION_ID);
        String shareCode = intent.getStringExtra(EXTRA_SHARE_CODE);
        String ownerName = intent.getStringExtra(EXTRA_OWNER_NAME);
        boolean hasInitialFix = intent.getBooleanExtra(EXTRA_HAS_INITIAL_FIX, false);
        double initialLat = intent.getDoubleExtra(EXTRA_INITIAL_LAT, 0d);
        double initialLng = intent.getDoubleExtra(EXTRA_INITIAL_LNG, 0d);
        float initialAcc = intent.getFloatExtra(EXTRA_INITIAL_ACC, 0f);

        if (sessionId == null || sessionId.trim().isEmpty()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        this.activeSessionId = sessionId;
        this.sessionCreatedInFirestore = false;

        Notification notification = buildNotification(
                "Live SOS location sharing active (Session " + sessionId + ")");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            );
        } else {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, 0);
        }

        SosSessionState sessionState = SosSessionManager.getInstance().getCurrentSession();
        if (sessionState != null && sessionId.equals(sessionState.getSessionId())) {
            sessionState.setLiveSharingStarted("Starting live location updates...");
            SosSessionManager.getInstance().notifySessionUpdated();
        }

        long now = System.currentTimeMillis();
        String uid = SessionManager.getCurrentUserId(this);
        LiveSosSession firestoreSession = new LiveSosSession(
                sessionId,
                uid != null ? uid : "",
                ownerName != null ? ownerName : "",
                shareCode != null ? shareCode : "",
                true,
                hasInitialFix ? initialLat : 0d,
                hasInitialFix ? initialLng : 0d,
                hasInitialFix ? initialAcc : 0f,
                hasInitialFix ? "initial" : "pending",
                now,
                now,
                0L
        );

        liveSosRepository.startOrUpdateSession(firestoreSession, new RepositoryCallback<LiveSosSession>() {
            @Override
            public void onSuccess(LiveSosSession result) {
                sessionCreatedInFirestore = true;
                SosSessionState current = SosSessionManager.getInstance().getCurrentSession();
                if (current != null && sessionId.equals(current.getSessionId())) {
                    if (hasInitialFix) {
                        current.updateLiveLocation(initialLat, initialLng, initialAcc, now,
                                "Live sharing active");
                    } else {
                        current.setLiveSharingStarted("Waiting for GPS fix...");
                    }
                    SosSessionManager.getInstance().notifySessionUpdated();
                }
                startLocationUpdates();
            }

            @Override
            public void onError(String errorMessage) {
                SosSessionState current = SosSessionManager.getInstance().getCurrentSession();
                if (current != null && sessionId.equals(current.getSessionId())) {
                    current.setLiveSharingError(errorMessage);
                    current.setLiveSharingStatusMessage("Firestore live session error: " + errorMessage);
                    SosSessionManager.getInstance().notifySessionUpdated();
                }
                // Still attempt GPS listener if network recovers, unless unauthenticated
                if (SessionManager.getCurrentUserId(LiveLocationSharingService.this) == null) {
                    stopLiveSharingInternal("Sign in required for Firestore live sharing.");
                } else {
                    startLocationUpdates();
                }
            }
        });

        return START_NOT_STICKY;
    }

    @SuppressLint("MissingPermission")
    private void startLocationUpdates() {
        if (locationManager == null || !SosLocationHelper.hasLocationPermission(this)) {
            return;
        }
        if (!LocationManagerCompat.isLocationEnabled(locationManager)) {
            SosSessionState current = SosSessionManager.getInstance().getCurrentSession();
            if (current != null && activeSessionId != null && activeSessionId.equals(current.getSessionId())) {
                current.setLiveSharingError("GPS / device location services are turned off.");
                SosSessionManager.getInstance().notifySessionUpdated();
            }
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
                SosSessionState current = SosSessionManager.getInstance().getCurrentSession();
                if (current != null && activeSessionId != null && activeSessionId.equals(current.getSessionId())) {
                    current.setLiveSharingError("");
                    SosSessionManager.getInstance().notifySessionUpdated();
                }
            }

            @Override
            public void onProviderDisabled(@NonNull String provider) {
                if (LocationManager.GPS_PROVIDER.equals(provider)
                        && !LocationManagerCompat.isLocationEnabled(locationManager)) {
                    SosSessionState current = SosSessionManager.getInstance().getCurrentSession();
                    if (current != null && activeSessionId != null && activeSessionId.equals(current.getSessionId())) {
                        current.setLiveSharingError("Device GPS was disabled.");
                        SosSessionManager.getInstance().notifySessionUpdated();
                    }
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
        if (activeSessionId == null) {
            return;
        }
        long now = System.currentTimeMillis();
        double lat = location.getLatitude();
        double lng = location.getLongitude();
        float acc = location.hasAccuracy() ? location.getAccuracy() : 0f;
        String provider = location.getProvider() != null ? location.getProvider() : "gps";

        if (!sessionCreatedInFirestore) {
            SosSessionState current = SosSessionManager.getInstance().getCurrentSession();
            String uid = SessionManager.getCurrentUserId(this);
            if (uid == null) {
                return;
            }
            LiveSosSession fullSession = new LiveSosSession(
                    activeSessionId,
                    uid,
                    "",
                    current != null ? current.getShareCode() : "",
                    true,
                    lat,
                    lng,
                    acc,
                    provider,
                    current != null ? current.getCreatedAt() : now,
                    now,
                    0L
            );
            liveSosRepository.startOrUpdateSession(fullSession, new RepositoryCallback<LiveSosSession>() {
                @Override
                public void onSuccess(LiveSosSession result) {
                    sessionCreatedInFirestore = true;
                    updateLocalLiveState(lat, lng, acc, now, "");
                }

                @Override
                public void onError(String errorMessage) {
                    updateLocalLiveState(lat, lng, acc, now, errorMessage);
                }
            });
            return;
        }

        liveSosRepository.updateLocation(activeSessionId, lat, lng, acc, provider, now,
                new RepositoryCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        updateLocalLiveState(lat, lng, acc, now, "");
                    }

                    @Override
                    public void onError(String errorMessage) {
                        updateLocalLiveState(lat, lng, acc, now, errorMessage);
                    }
                });
    }

    private void updateLocalLiveState(double lat, double lng, float acc, long timestamp, String error) {
        SosSessionState current = SosSessionManager.getInstance().getCurrentSession();
        if (current != null && activeSessionId != null && activeSessionId.equals(current.getSessionId())) {
            current.updateLiveLocation(lat, lng, acc, timestamp,
                    error.isEmpty() ? "Live sharing active" : "Location captured; cloud sync paused");
            if (!error.isEmpty()) {
                current.setLiveSharingError(error);
            }
            SosSessionManager.getInstance().notifySessionUpdated();
        }
    }

    private void stopLiveSharingInternal(String message) {
        removeLocationUpdates();
        String sessionIdToStop = activeSessionId;
        activeSessionId = null;

        SosSessionState current = SosSessionManager.getInstance().getCurrentSession();
        if (current != null && (sessionIdToStop == null || sessionIdToStop.equals(current.getSessionId()))) {
            current.setLiveSharingStopped(message);
            SosSessionManager.getInstance().notifySessionUpdated();
        }

        if (sessionIdToStop != null && sessionCreatedInFirestore) {
            liveSosRepository.stopSession(sessionIdToStop, new RepositoryCallback<Void>() {
                @Override
                public void onSuccess(Void result) {
                    finishStoppingService();
                }

                @Override
                public void onError(String errorMessage) {
                    finishStoppingService();
                }
            });
        } else {
            finishStoppingService();
        }
    }

    private void finishStoppingService() {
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

    private Notification buildNotification(String contentText) {
        Intent openIntent = new Intent(this, SosResultActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPendingIntent = PendingIntent.getActivity(
                this,
                501,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent stopIntent = new Intent(this, LiveLocationSharingService.class);
        stopIntent.setAction(ACTION_STOP_SHARING);
        PendingIntent stopPendingIntent = PendingIntent.getService(
                this,
                502,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_location)
                .setContentTitle("SafeHer SOS Live Location")
                .setContentText(contentText)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openPendingIntent)
                .addAction(0, "Stop Sharing", stopPendingIntent)
                .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "SOS Live Location Sharing",
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Shown while you are actively sharing live SOS location updates.");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    @Override
    public void onDestroy() {
        removeLocationUpdates();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}

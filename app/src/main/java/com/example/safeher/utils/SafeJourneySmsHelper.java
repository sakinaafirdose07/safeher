package com.example.safeher.utils;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.telephony.SmsManager;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Dispatches Safe Journey start and arrival SMS notifications using Android's SmsManager
 * with separate SENT (carrier submission) and DELIVERY (recipient handset) tracking.
 * Never reports an SMS as delivered merely because it was submitted to SmsManager.
 */
public final class SafeJourneySmsHelper {

    private static final long STAGGER_DELAY_MS = 250L;
    private static final long SENT_TIMEOUT_MS = 15000L;
    private static final String EXTRA_INDEX = "recipient_index";
    private static final String EXTRA_DISPATCH_ID = "dispatch_id";
    private static final AtomicInteger REQUEST_CODE_SEQ = new AtomicInteger(30000);

    private SafeJourneySmsHelper() {
    }

    public static final class SmsDispatchSummary {
        private final int totalContacts;
        private int submittedCount;
        private int deliveredCount;
        private int failedCount;
        private String statusMessage;

        public SmsDispatchSummary(int totalContacts, String initialMessage) {
            this.totalContacts = totalContacts;
            this.statusMessage = initialMessage != null ? initialMessage : "";
        }

        public synchronized void markSubmitted() {
            submittedCount++;
            refreshStatusMessage();
        }

        public synchronized void markDelivered() {
            deliveredCount++;
            refreshStatusMessage();
        }

        public synchronized void markFailed() {
            failedCount++;
            refreshStatusMessage();
        }

        public synchronized void setStatusMessage(String message) {
            this.statusMessage = message != null ? message : "";
        }

        private void refreshStatusMessage() {
            if (totalContacts <= 0) {
                statusMessage = "No valid trusted contact phone numbers.";
                return;
            }
            if (deliveredCount > 0 && deliveredCount == totalContacts) {
                statusMessage = "Delivered to " + deliveredCount + "/" + totalContacts + " contact(s).";
            } else if (deliveredCount > 0) {
                statusMessage = "Delivered to " + deliveredCount + "/" + totalContacts
                        + " contact(s); " + submittedCount + " submitted, " + failedCount + " failed.";
            } else if (submittedCount > 0 && failedCount == 0) {
                statusMessage = "Submitted to carrier for " + submittedCount + "/" + totalContacts
                        + " contact(s) (awaiting delivery confirmation).";
            } else if (submittedCount > 0) {
                statusMessage = "Submitted to " + submittedCount + "/" + totalContacts
                        + " contact(s); " + failedCount + " failed.";
            } else if (failedCount > 0) {
                statusMessage = "SMS sending failed for " + failedCount + "/" + totalContacts
                        + " contact(s). Use Share Link as fallback.";
            }
        }

        public synchronized int getTotalContacts() {
            return totalContacts;
        }

        public synchronized int getSubmittedCount() {
            return submittedCount;
        }

        public synchronized int getDeliveredCount() {
            return deliveredCount;
        }

        public synchronized int getFailedCount() {
            return failedCount;
        }

        public synchronized String getStatusMessage() {
            return statusMessage;
        }
    }

    public interface StatusListener {
        void onStatusUpdated(SmsDispatchSummary summary);
    }

    private static final class RecipientTracker {
        int sentRemaining;
        int deliveryRemaining;
        boolean anySentFailed;
        boolean anyDeliveredFailed;

        RecipientTracker(int partCount) {
            this.sentRemaining = partCount;
            this.deliveryRemaining = partCount;
        }
    }

    public static void sendJourneySms(Context context,
                                      List<String> rawPhones,
                                      String message,
                                      StatusListener listener) {
        if (context == null || listener == null) {
            return;
        }
        Context appContext = context.getApplicationContext();

        List<String> validPhones = new ArrayList<>();
        if (rawPhones != null) {
            for (String raw : rawPhones) {
                String normalized = ValidationUtils.normalizePhoneNumber(raw);
                if (ValidationUtils.validatePhoneNumber(normalized) == null && !validPhones.contains(normalized)) {
                    validPhones.add(normalized);
                }
            }
        }

        if (validPhones.isEmpty()) {
            listener.onStatusUpdated(new SmsDispatchSummary(0,
                    "No valid trusted contact phone numbers selected."));
            return;
        }

        if (!SosSmsHelper.hasSmsPermission(appContext)) {
            listener.onStatusUpdated(new SmsDispatchSummary(validPhones.size(),
                    "SEND_SMS permission not granted. Use Share Link to notify contacts manually."));
            return;
        }

        if (!SosSmsHelper.hasTelephonyHardware(appContext)) {
            listener.onStatusUpdated(new SmsDispatchSummary(validPhones.size(),
                    "No SIM / SMS telephony hardware available on this device. Use Share Link."));
            return;
        }

        SmsManager smsManager = resolveSmsManager(appContext);
        if (smsManager == null) {
            listener.onStatusUpdated(new SmsDispatchSummary(validPhones.size(),
                    "Android SmsManager is unavailable on this device."));
            return;
        }

        SmsDispatchSummary summary = new SmsDispatchSummary(
                validPhones.size(), "Submitting SMS to " + validPhones.size() + " contact(s)...");
        listener.onStatusUpdated(summary);

        Handler mainHandler = new Handler(Looper.getMainLooper());
        String dispatchId = UUID.randomUUID().toString();
        String sentAction = "com.example.safeher.JOURNEY_SMS_SENT_" + dispatchId;
        String deliveredAction = "com.example.safeher.JOURNEY_SMS_DELIVERED_" + dispatchId;

        Map<Integer, RecipientTracker> trackers = new HashMap<>();
        for (int i = 0; i < validPhones.size(); i++) {
            ArrayList<String> parts = smsManager.divideMessage(message);
            trackers.put(i, new RecipientTracker(Math.max(1, parts.size())));
        }

        AtomicInteger remainingSent = new AtomicInteger(validPhones.size());
        AtomicInteger remainingDelivered = new AtomicInteger(validPhones.size());
        AtomicBoolean receiversRegistered = new AtomicBoolean(true);

        BroadcastReceiver sentReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                if (!dispatchId.equals(intent.getStringExtra(EXTRA_DISPATCH_ID))) {
                    return;
                }
                int idx = intent.getIntExtra(EXTRA_INDEX, -1);
                RecipientTracker tracker = trackers.get(idx);
                if (tracker == null || tracker.sentRemaining <= 0) {
                    return;
                }
                if (getResultCode() != Activity.RESULT_OK) {
                    tracker.anySentFailed = true;
                }
                tracker.sentRemaining--;
                if (tracker.sentRemaining == 0) {
                    if (tracker.anySentFailed) {
                        summary.markFailed();
                    } else {
                        summary.markSubmitted();
                    }
                    listener.onStatusUpdated(summary);
                    remainingSent.decrementAndGet();
                }
            }
        };

        BroadcastReceiver deliveredReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                if (!dispatchId.equals(intent.getStringExtra(EXTRA_DISPATCH_ID))) {
                    return;
                }
                int idx = intent.getIntExtra(EXTRA_INDEX, -1);
                RecipientTracker tracker = trackers.get(idx);
                if (tracker == null || tracker.deliveryRemaining <= 0) {
                    return;
                }
                if (getResultCode() != Activity.RESULT_OK) {
                    tracker.anyDeliveredFailed = true;
                }
                tracker.deliveryRemaining--;
                if (tracker.deliveryRemaining == 0) {
                    if (!tracker.anySentFailed && !tracker.anyDeliveredFailed) {
                        summary.markDelivered();
                        listener.onStatusUpdated(summary);
                    }
                    if (remainingDelivered.decrementAndGet() <= 0 && receiversRegistered.compareAndSet(true, false)) {
                        try {
                            appContext.unregisterReceiver(this);
                            appContext.unregisterReceiver(sentReceiver);
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                }
            }
        };

        ContextCompat.registerReceiver(appContext, sentReceiver, new IntentFilter(sentAction),
                ContextCompat.RECEIVER_NOT_EXPORTED);
        ContextCompat.registerReceiver(appContext, deliveredReceiver, new IntentFilter(deliveredAction),
                ContextCompat.RECEIVER_NOT_EXPORTED);

        for (int i = 0; i < validPhones.size(); i++) {
            final int index = i;
            final String phone = validPhones.get(i);
            mainHandler.postDelayed(() -> {
                try {
                    ArrayList<String> parts = smsManager.divideMessage(message);
                    ArrayList<PendingIntent> sentIntents = new ArrayList<>(parts.size());
                    ArrayList<PendingIntent> deliveryIntents = new ArrayList<>(parts.size());

                    for (int p = 0; p < parts.size(); p++) {
                        Intent sIntent = new Intent(sentAction)
                                .setPackage(appContext.getPackageName())
                                .putExtra(EXTRA_DISPATCH_ID, dispatchId)
                                .putExtra(EXTRA_INDEX, index);
                        sentIntents.add(PendingIntent.getBroadcast(
                                appContext,
                                REQUEST_CODE_SEQ.incrementAndGet(),
                                sIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                        ));

                        Intent dIntent = new Intent(deliveredAction)
                                .setPackage(appContext.getPackageName())
                                .putExtra(EXTRA_DISPATCH_ID, dispatchId)
                                .putExtra(EXTRA_INDEX, index);
                        deliveryIntents.add(PendingIntent.getBroadcast(
                                appContext,
                                REQUEST_CODE_SEQ.incrementAndGet(),
                                dIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                        ));
                    }

                    smsManager.sendMultipartTextMessage(phone, null, parts, sentIntents, deliveryIntents);
                } catch (Exception e) {
                    RecipientTracker tracker = trackers.get(index);
                    if (tracker != null && tracker.sentRemaining > 0) {
                        tracker.sentRemaining = 0;
                        tracker.deliveryRemaining = 0;
                        tracker.anySentFailed = true;
                        summary.markFailed();
                        listener.onStatusUpdated(summary);
                    }
                }
            }, i * STAGGER_DELAY_MS);
        }

        long cleanupDelay = validPhones.size() * STAGGER_DELAY_MS + SENT_TIMEOUT_MS + 45000L;
        mainHandler.postDelayed(() -> {
            if (receiversRegistered.compareAndSet(true, false)) {
                try {
                    appContext.unregisterReceiver(sentReceiver);
                } catch (IllegalArgumentException ignored) {
                }
                try {
                    appContext.unregisterReceiver(deliveredReceiver);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }, cleanupDelay);
    }

    @SuppressWarnings("deprecation")
    private static SmsManager resolveSmsManager(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SmsManager manager = context.getSystemService(SmsManager.class);
            if (manager != null) {
                return manager;
            }
        }
        int subId = SmsManager.getDefaultSmsSubscriptionId();
        if (subId != android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            return SmsManager.getSmsManagerForSubscriptionId(subId);
        }
        return SmsManager.getDefault();
    }
}

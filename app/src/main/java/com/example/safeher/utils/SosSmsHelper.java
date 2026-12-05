package com.example.safeher.utils;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.telephony.SmsManager;

import androidx.core.content.ContextCompat;

import com.example.safeher.utils.SosSessionManager.RecipientSmsState;
import com.example.safeher.utils.SosSessionManager.SmsRecipientStatus;
import com.example.safeher.utils.SosSessionManager.SosSessionState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Dispatches SOS SMS messages individually per recipient with staggered submission,
 * unique PendingIntent request codes per recipient & part, separate SENT and DELIVERY
 * broadcast verification, timeout handling for uncertain results, and retry of confirmed
 * failures only.
 */
public final class SosSmsHelper {

    private static final long STAGGER_DELAY_MS = 300L;
    private static final long SENT_TIMEOUT_AFTER_LAST_SUBMIT_MS = 15000L;
    private static final long DELIVERY_WINDOW_MS = 60000L;

    private static final String EXTRA_RECIPIENT_INDEX = "recipient_index";
    private static final String EXTRA_ATTEMPT_ID = "attempt_id";

    private static final AtomicInteger UNIQUE_REQUEST_CODE = new AtomicInteger(10000);

    private SosSmsHelper() {
    }

    public interface DispatchCompletionCallback {
        void onComplete(SosSessionState session);
    }

    public interface SmsDispatchHandle {
        void cancel();
    }

    private static final class AttemptTracker {
        final RecipientSmsState recipientState;
        final int totalParts;
        int sentResponsesRemaining;
        int deliveredConfirmationsRemaining;
        boolean anySentFailed;
        String failureReason = "";

        AttemptTracker(RecipientSmsState recipientState, int totalParts) {
            this.recipientState = recipientState;
            this.totalParts = totalParts;
            this.sentResponsesRemaining = totalParts;
            this.deliveredConfirmationsRemaining = totalParts;
        }
    }

    public static boolean hasSmsPermission(Context context) {
        if (context == null) {
            return false;
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean hasTelephonyHardware(Context context) {
        if (context == null) {
            return false;
        }
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
    }

    /**
     * Dispatches SMS messages to all recipients in a new SOS session.
     */
    public static SmsDispatchHandle sendAllForSession(Context context,
                                                        SosSessionState session,
                                                        DispatchCompletionCallback callback) {
        if (session == null) {
            return () -> {};
        }
        return dispatchTargets(context, session, new ArrayList<>(session.getRecipientStates()), false, callback);
    }

    /**
     * Retries ONLY recipients whose status is confirmed FAILED.
     * Never resends SENT_TO_CARRIER, DELIVERED, or STATUS_UNKNOWN recipients.
     */
    public static SmsDispatchHandle retryFailedRecipients(Context context,
                                                            SosSessionState session,
                                                            DispatchCompletionCallback callback) {
        if (session == null) {
            return () -> {};
        }
        List<RecipientSmsState> failedTargets = session.getRetryableRecipients();
        if (failedTargets.isEmpty()) {
            callback.onComplete(session);
            return () -> {};
        }
        session.setRetryInProgress(true);
        SosSessionManager.getInstance().notifySessionUpdated();
        return dispatchTargets(context, session, failedTargets, true, updatedSession -> {
            updatedSession.setRetryInProgress(false);
            SosSessionManager.getInstance().notifySessionUpdated();
            callback.onComplete(updatedSession);
        });
    }

    private static SmsDispatchHandle dispatchTargets(Context context,
                                                     SosSessionState session,
                                                     List<RecipientSmsState> targets,
                                                     boolean isRetry,
                                                     DispatchCompletionCallback callback) {
        if (context == null || targets.isEmpty()) {
            callback.onComplete(session);
            return () -> {};
        }

        Context appContext = context.getApplicationContext();
        if (!hasSmsPermission(appContext)) {
            for (RecipientSmsState state : targets) {
                state.updateStatus(SmsRecipientStatus.MANUAL_ACTION_REQUIRED,
                        "SEND_SMS permission denied; send manually via SMS app.");
            }
            SosSessionManager.getInstance().notifySessionUpdated();
            callback.onComplete(session);
            return () -> {};
        }

        if (!hasTelephonyHardware(appContext)) {
            for (RecipientSmsState state : targets) {
                state.updateStatus(SmsRecipientStatus.MANUAL_ACTION_REQUIRED,
                        "Device has no SMS telephony hardware; use manual SMS.");
            }
            SosSessionManager.getInstance().notifySessionUpdated();
            callback.onComplete(session);
            return () -> {};
        }

        SmsManager smsManager = getSmsManager(appContext);
        if (smsManager == null) {
            for (RecipientSmsState state : targets) {
                state.updateStatus(SmsRecipientStatus.FAILED, "Android SmsManager is unavailable.");
            }
            SosSessionManager.getInstance().notifySessionUpdated();
            callback.onComplete(session);
            return () -> {};
        }

        String message = session.getAlertMessage();
        List<RecipientSmsState> validTargets = new ArrayList<>();
        for (RecipientSmsState state : targets) {
            if (state.getPhoneNumber().isEmpty()) {
                state.updateStatus(SmsRecipientStatus.FAILED, "Invalid or empty phone number.");
            } else if (!isRetry || state.isRetryable()) {
                validTargets.add(state);
            }
        }

        if (validTargets.isEmpty()) {
            SosSessionManager.getInstance().notifySessionUpdated();
            callback.onComplete(session);
            return () -> {};
        }

        String attemptId = session.getSessionId() + "-" + UUID.randomUUID().toString().substring(0, 6);
        String sentAction = "com.example.safeher.SOS_SMS_SENT." + attemptId;
        String deliveredAction = "com.example.safeher.SOS_SMS_DELIVERED." + attemptId;

        Map<Integer, AttemptTracker> trackers = new HashMap<>();
        for (RecipientSmsState target : validTargets) {
            ArrayList<String> parts = smsManager.divideMessage(message);
            int partCount = Math.max(1, parts.size());
            trackers.put(target.getIndex(), new AttemptTracker(target, partCount));
            target.markSending();
        }
        SosSessionManager.getInstance().notifySessionUpdated();

        Handler mainHandler = new Handler(Looper.getMainLooper());
        AtomicBoolean sentPhaseFinished = new AtomicBoolean(false);
        AtomicBoolean deliveryWindowClosed = new AtomicBoolean(false);
        AtomicInteger remainingSentTrackers = new AtomicInteger(validTargets.size());
        AtomicInteger remainingDeliveryTrackers = new AtomicInteger(validTargets.size());
        List<Runnable> scheduledSubmissions = new ArrayList<>();

        BroadcastReceiver sentReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                if (!attemptId.equals(intent.getStringExtra(EXTRA_ATTEMPT_ID))) {
                    return;
                }
                int idx = intent.getIntExtra(EXTRA_RECIPIENT_INDEX, -1);
                AttemptTracker tracker = trackers.get(idx);
                if (tracker == null || tracker.sentResponsesRemaining <= 0) {
                    return;
                }

                int resultCode = getResultCode();
                if (resultCode != Activity.RESULT_OK) {
                    tracker.anySentFailed = true;
                    tracker.failureReason = describeSmsError(resultCode);
                }

                tracker.sentResponsesRemaining--;
                if (tracker.sentResponsesRemaining == 0) {
                    if (tracker.anySentFailed) {
                        tracker.recipientState.updateStatus(
                                SmsRecipientStatus.FAILED,
                                tracker.failureReason
                        );
                    } else {
                        tracker.recipientState.updateStatus(
                                SmsRecipientStatus.SENT_TO_CARRIER,
                                "Accepted by carrier (awaiting optional delivery confirmation)"
                        );
                    }
                    SosSessionManager.getInstance().notifySessionUpdated();
                    if (remainingSentTrackers.decrementAndGet() <= 0
                            && sentPhaseFinished.compareAndSet(false, true)) {
                        mainHandler.removeCallbacksAndMessages(sentAction);
                        unregisterSafely(appContext, this);
                        callback.onComplete(session);
                    }
                }
            }
        };

        BroadcastReceiver deliveryReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                if (deliveryWindowClosed.get()
                        || !attemptId.equals(intent.getStringExtra(EXTRA_ATTEMPT_ID))) {
                    return;
                }
                int idx = intent.getIntExtra(EXTRA_RECIPIENT_INDEX, -1);
                AttemptTracker tracker = trackers.get(idx);
                if (tracker == null || tracker.deliveredConfirmationsRemaining <= 0) {
                    return;
                }
                if (getResultCode() == Activity.RESULT_OK) {
                    tracker.deliveredConfirmationsRemaining--;
                    if (tracker.deliveredConfirmationsRemaining == 0
                            && tracker.recipientState.getStatus() != SmsRecipientStatus.FAILED) {
                        tracker.recipientState.updateStatus(
                                SmsRecipientStatus.DELIVERED,
                                "Delivery confirmed by recipient carrier"
                        );
                        SosSessionManager.getInstance().notifySessionUpdated();
                        if (remainingDeliveryTrackers.decrementAndGet() <= 0
                                && deliveryWindowClosed.compareAndSet(false, true)) {
                            unregisterSafely(appContext, this);
                        }
                    }
                }
            }
        };

        IntentFilter sentFilter = new IntentFilter(sentAction);
        sentFilter.addDataScheme("safeher");
        IntentFilter deliveredFilter = new IntentFilter(deliveredAction);
        deliveredFilter.addDataScheme("safeher");

        ContextCompat.registerReceiver(
                appContext,
                sentReceiver,
                sentFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED
        );
        ContextCompat.registerReceiver(
                appContext,
                deliveryReceiver,
                deliveredFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED
        );

        Runnable sentTimeoutRunnable = () -> {
            if (sentPhaseFinished.compareAndSet(false, true)) {
                for (AttemptTracker tracker : trackers.values()) {
                    if (tracker.sentResponsesRemaining > 0) {
                        // Do NOT mark delayed/missing callbacks as FAILED or resend automatically
                        tracker.recipientState.updateStatus(
                                SmsRecipientStatus.STATUS_UNKNOWN,
                                "Carrier confirmation timed out. Do not resend automatically to avoid duplicates."
                        );
                    }
                }
                unregisterSafely(appContext, sentReceiver);
                SosSessionManager.getInstance().notifySessionUpdated();
                callback.onComplete(session);
            }
        };

        long totalStaggerWindowMs = (long) (validTargets.size() - 1) * STAGGER_DELAY_MS;
        mainHandler.postAtTime(
                sentTimeoutRunnable,
                sentAction,
                android.os.SystemClock.uptimeMillis() + totalStaggerWindowMs + SENT_TIMEOUT_AFTER_LAST_SUBMIT_MS
        );

        mainHandler.postDelayed(() -> {
            if (deliveryWindowClosed.compareAndSet(false, true)) {
                unregisterSafely(appContext, deliveryReceiver);
            }
        }, totalStaggerWindowMs + DELIVERY_WINDOW_MS);

        for (int i = 0; i < validTargets.size(); i++) {
            final RecipientSmsState target = validTargets.get(i);
            final AttemptTracker tracker = trackers.get(target.getIndex());
            long delayMs = i * STAGGER_DELAY_MS;

            Runnable submitTask = () -> {
                if (sentPhaseFinished.get() || tracker == null) {
                    return;
                }
                submitSingleRecipient(
                        appContext,
                        smsManager,
                        attemptId,
                        sentAction,
                        deliveredAction,
                        target,
                        tracker,
                        message,
                        () -> {
                            if (remainingSentTrackers.decrementAndGet() <= 0
                                    && sentPhaseFinished.compareAndSet(false, true)) {
                                mainHandler.removeCallbacksAndMessages(sentAction);
                                unregisterSafely(appContext, sentReceiver);
                                callback.onComplete(session);
                            }
                        }
                );
            };
            scheduledSubmissions.add(submitTask);
            if (delayMs == 0L) {
                submitTask.run();
            } else {
                mainHandler.postDelayed(submitTask, delayMs);
            }
        }

        return () -> {
            for (Runnable r : scheduledSubmissions) {
                mainHandler.removeCallbacks(r);
            }
            if (sentPhaseFinished.compareAndSet(false, true)) {
                mainHandler.removeCallbacksAndMessages(sentAction);
                unregisterSafely(appContext, sentReceiver);
            }
            if (deliveryWindowClosed.compareAndSet(false, true)) {
                unregisterSafely(appContext, deliveryReceiver);
            }
        };
    }

    private static void submitSingleRecipient(Context appContext,
                                              SmsManager smsManager,
                                              String attemptId,
                                              String sentAction,
                                              String deliveredAction,
                                              RecipientSmsState target,
                                              AttemptTracker tracker,
                                              String message,
                                              Runnable onImmediateTerminalFailure) {
        try {
            ArrayList<String> parts = smsManager.divideMessage(message);
            if (parts.size() <= 1) {
                PendingIntent sentPi = createPendingIntent(
                        appContext, sentAction, attemptId, target.getIndex());
                PendingIntent deliveredPi = createPendingIntent(
                        appContext, deliveredAction, attemptId, target.getIndex());
                smsManager.sendTextMessage(target.getPhoneNumber(), null, message, sentPi, deliveredPi);
            } else {
                ArrayList<PendingIntent> sentIntents = new ArrayList<>(parts.size());
                ArrayList<PendingIntent> deliveryIntents = new ArrayList<>(parts.size());
                for (int p = 0; p < parts.size(); p++) {
                    sentIntents.add(createPendingIntent(
                            appContext, sentAction, attemptId, target.getIndex()));
                    deliveryIntents.add(createPendingIntent(
                            appContext, deliveredAction, attemptId, target.getIndex()));
                }
                smsManager.sendMultipartTextMessage(
                        target.getPhoneNumber(), null, parts, sentIntents, deliveryIntents);
            }
        } catch (Exception e) {
            tracker.sentResponsesRemaining = 0;
            tracker.deliveredConfirmationsRemaining = 0;
            tracker.anySentFailed = true;
            tracker.failureReason = e.getLocalizedMessage() != null
                    ? e.getLocalizedMessage() : "Failed to submit SMS";
            target.updateStatus(SmsRecipientStatus.FAILED, tracker.failureReason);
            SosSessionManager.getInstance().notifySessionUpdated();
            onImmediateTerminalFailure.run();
        }
    }

    /**
     * Builds an SMS composer Intent ONLY for recipients that require manual attention
     * (FAILED or MANUAL_ACTION_REQUIRED). Never includes SENT_TO_CARRIER, DELIVERED,
     * or STATUS_UNKNOWN contacts to prevent duplicate SMS.
     */
    public static Intent buildSmsComposerIntentForRecipients(List<RecipientSmsState> recipientsNeedingAttention,
                                                             String message) {
        StringBuilder numbers = new StringBuilder();
        if (recipientsNeedingAttention != null) {
            for (RecipientSmsState state : recipientsNeedingAttention) {
                if (!state.needsManualAttention()) {
                    continue;
                }
                String phone = ValidationUtils.normalizePhoneNumber(state.getPhoneNumber());
                if (!phone.isEmpty()) {
                    if (numbers.length() > 0) {
                        numbers.append(";");
                    }
                    numbers.append(phone);
                }
            }
        }
        Intent intent = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + numbers));
        intent.putExtra("sms_body", message);
        return intent;
    }

    private static PendingIntent createPendingIntent(Context context, String action,
                                                     String attemptId, int recipientIndex) {
        int requestCode = UNIQUE_REQUEST_CODE.incrementAndGet();
        Intent intent = new Intent(action);
        intent.setPackage(context.getPackageName());
        intent.setData(Uri.parse("safeher://sms-callback/" + attemptId + "/" + recipientIndex + "/" + requestCode));
        intent.putExtra(EXTRA_ATTEMPT_ID, attemptId);
        intent.putExtra(EXTRA_RECIPIENT_INDEX, recipientIndex);
        return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    @SuppressWarnings("deprecation")
    private static SmsManager getSmsManager(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SmsManager manager = context.getSystemService(SmsManager.class);
            if (manager != null) {
                return manager;
            }
        }
        return SmsManager.getDefault();
    }

    private static String describeSmsError(int resultCode) {
        if (resultCode == SmsManager.RESULT_ERROR_RADIO_OFF) {
            return "Cellular radio is off (Airplane mode?)";
        } else if (resultCode == SmsManager.RESULT_ERROR_NO_SERVICE) {
            return "No cellular service / SIM unavailable";
        } else if (resultCode == SmsManager.RESULT_ERROR_NULL_PDU) {
            return "SMS PDU error";
        } else if (resultCode == SmsManager.RESULT_ERROR_LIMIT_EXCEEDED) {
            return "SMS sending queue limit exceeded";
        } else if (resultCode == SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED
                || resultCode == SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED) {
            return "Carrier blocked SMS destination";
        } else if (resultCode == SmsManager.RESULT_ERROR_GENERIC_FAILURE) {
            return "Carrier/SIM rejected or could not send SMS";
        }
        return "SMS error code " + resultCode;
    }

    private static void unregisterSafely(Context context, BroadcastReceiver receiver) {
        try {
            context.unregisterReceiver(receiver);
        } catch (IllegalArgumentException ignored) {
        }
    }
}

package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

/**
 * NotificationHelper shows the "it's too noisy here" alert.
 *
 * Android notifications need three things:
 *   1. A notification CHANNEL (Android 8+) — a category the user can
 *      switch on/off in system settings.
 *   2. Permission to post notifications (Android 13+ asks the user).
 *   3. The notification itself: a title, some text, an icon.
 */
public class NotificationHelper {

    private static final String CHANNEL_ID = "noise_alerts";
    private static final int NOTIFICATION_ID = 1001;

    // Separate channel/id for the persistent "background recording is on"
    // notification — kept apart from the loud noise-alert channel above so
    // the user can mute one without muting the other in system settings.
    private static final String BACKGROUND_CHANNEL_ID = "background_recording";
    public static final int BACKGROUND_NOTIFICATION_ID = 2001;

    public static final int PERMISSION_REQUEST_CODE = 400;

    /**
     * Android 13+ requires asking the user before showing notifications.
     * Older versions don't need to ask, so this does nothing there.
     * Call it from an Activity (e.g. when the Recording screen opens).
     */
    public static void requestPermissionIfNeeded(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !hasPermission(activity)) {
            ActivityCompat.requestPermissions(activity,
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    PERMISSION_REQUEST_CODE);
        }
    }

    private static boolean hasPermission(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true; // no permission needed on older Android
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Shows: "High noise at your location — about 82 dB(A), above your
     * 70 dB(A) limit." Tapping it opens the app.
     */
    @SuppressLint("MissingPermission") // We check the permission ourselves just below.
    public static void showHighNoiseAlert(Context context, double currentDb, int thresholdDb) {
        if (!hasPermission(context)) {
            return; // user said no to notifications — respect that
        }

        createChannelIfNeeded(context);

        // What happens when the user taps the notification: open MainActivity.
        Intent openAppIntent = new Intent(context, MainActivity.class);
        openAppIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context, 0, openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                // A built-in Android warning icon — swap for your own later.
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("High noise at your location")
                .setContentText(String.format("About %.0f dB(A), above your %d dB(A) limit.",
                        currentDb, thresholdDb))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true); // disappears once tapped

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build());
    }

    /**
     * Creates the channel (Android 8+). Creating one that already exists
     * is harmless, so we simply do it every time.
     */
    private static void createChannelIfNeeded(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Noise alerts",
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Alerts when noise at your location goes above your threshold");

            NotificationManager manager = context.getSystemService(NotificationManager.class);
            manager.createNotificationChannel(channel);
        }
    }

    // ==================== Background recording notification ====================

    /**
     * Builds the small, quiet notification BackgroundRecordingService must
     * show while it runs (Android requires every foreground service to show
     * one). IMPORTANCE_LOW means no sound or pop-up — it just sits in the
     * status bar as a reminder that monitoring is on.
     *
     * Unlike showHighNoiseAlert(), this returns the Notification object
     * instead of posting it — the service passes it to startForeground()
     * itself, which is how Android ties the notification to the service's
     * lifetime.
     */
    public static Notification buildBackgroundNotification(Context context, String contentText) {
        createBackgroundChannelIfNeeded(context);

        Intent openAppIntent = new Intent(context, MainActivity.class);
        openAppIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context, 0, openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(context, BACKGROUND_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("NoiseMap")
                .setContentText(contentText)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true) // can't be swiped away while the service is running
                .setContentIntent(pendingIntent)
                .build();
    }

    private static void createBackgroundChannelIfNeeded(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    BACKGROUND_CHANNEL_ID,
                    "Background noise monitoring",
                    NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Shown while NoiseMap is sampling ambient noise in the background");

            NotificationManager manager = context.getSystemService(NotificationManager.class);
            manager.createNotificationChannel(channel);
        }
    }
}
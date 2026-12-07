package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.app.Service;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * BackgroundRecordingService periodically samples ambient noise even while
 * the app is closed or the screen is off, so the heatmap keeps getting data
 * from this phone without the user having to manually open Recording.
 *
 * How it works:
 *   1. The "Background Recording" switch in the profile drawer turns this
 *      service on/off (see ProfileDrawerController.java).
 *   2. While running, it wakes up every 10 minutes (CYCLE_INTERVAL_MILLIS),
 *      records a short SAMPLE_DURATION_MILLIS burst of audio, averages it
 *      into one dB value using THIS user's calibration, tags it with the
 *      current GPS location, and saves it to SQLite as category "General"
 *      — exactly like a manual recording, just automatic. SyncManager then
 *      uploads it like any other reading, the moment internet is available.
 *   3. If that sample is above the user's notification threshold, it shows
 *      the same "too noisy" alert RecordingActivity shows.
 *
 * WHY A FOREGROUND SERVICE: Android aggressively kills ordinary background
 * work within seconds. A FOREGROUND service is allowed to keep running
 * as long as it shows a persistent notification explaining what it's
 * doing — that's the small "Monitoring ambient noise..." notification you
 * see while this is switched on.
 */
public class BackgroundRecordingService extends Service {

    private static final String KEY_REFERENCE_RMS = "reference_rms";
    private static final float DEFAULT_REFERENCE_RMS = 1f;
    private static final String KEY_NOTIFICATION_THRESHOLD = "notification_threshold";
    private static final int DEFAULT_NOTIFICATION_THRESHOLD = 70;

    // How often to take a sample, and how long each sample lasts.
    // Tweak these to trade battery life against how often the map gets updated.
    private static final long CYCLE_INTERVAL_MILLIS = 10 * 60 * 1000; // every 10 minutes

    // Readings saved by this service always use this category — they come
    // from automatic ambient sampling, not from the user picking a source
    // in RecordingActivity's RadioGroup (Traffic, Construction, etc).
    private static final String GENERAL_CATEGORY = "General";
    private static final long SAMPLE_DURATION_MILLIS = 5000;          // 5 seconds per sample

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Double> sampleRms = new ArrayList<>();

    private AudioRecorderHelper audioRecorderHelper;
    private DatabaseHelper databaseHelper;
    private LocationHelper locationHelper;
    private SyncManager syncManager;
    private AuthManager authManager;

    private boolean cycleRunning = false; // guards against starting a second loop

    // Keeps re-posting itself every CYCLE_INTERVAL_MILLIS for as long as
    // the service is alive.
    private final Runnable cycleRunnable = this::runOneCycle;

    @Override
    public void onCreate() {
        super.onCreate();
        audioRecorderHelper = new AudioRecorderHelper();
        databaseHelper = new DatabaseHelper(this);
        locationHelper = new LocationHelper(this);
        syncManager = new SyncManager(this);
        authManager = new AuthManager(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // startForeground() must be called within a few seconds of the
        // service starting, or Android kills it — so this happens first.
        startForeground(NotificationHelper.BACKGROUND_NOTIFICATION_ID,
                NotificationHelper.buildBackgroundNotification(this, "Monitoring ambient noise..."));

        // Don't start a second loop if one is already running — e.g. if
        // BaseActivity calls start() again on every screen open to make
        // sure the service survives the app being killed and reopened.
        if (!cycleRunning) {
            cycleRunning = true;
            handler.post(cycleRunnable); // take the first sample right away
        }

        // START_STICKY: if Android kills this service to free memory, it
        // tries to restart it automatically once resources are available.
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null; // this service only supports start/stop, not binding
    }

    @Override
    public void onDestroy() {
        cycleRunning = false;
        handler.removeCallbacks(cycleRunnable);
        if (audioRecorderHelper.isRecording()) {
            audioRecorderHelper.stop();
        }
        super.onDestroy();
    }

    // =====================================================================
    //  ONE SAMPLING CYCLE: record briefly, save a reading, repeat later
    // =====================================================================

    private void runOneCycle() {
        if (!hasRecordAudioPermission()) {
            // Permission was revoked after the switch was turned on (e.g.
            // from Settings) — stop quietly instead of crashing.
            stopSelf();
            return;
        }

        sampleRms.clear();

        SharedPreferences prefs = UserPrefs.get(this, authManager.getActiveUsername());
        float referenceRms = prefs.getFloat(KEY_REFERENCE_RMS, DEFAULT_REFERENCE_RMS);

        audioRecorderHelper.start(rms -> sampleRms.add(rms));

        // Stop the microphone after SAMPLE_DURATION_MILLIS and process
        // whatever was collected.
        handler.postDelayed(() -> finishSample(referenceRms), SAMPLE_DURATION_MILLIS);
    }

    private void finishSample(float referenceRms) {
        if (audioRecorderHelper.isRecording()) {
            audioRecorderHelper.stop();
        }

        if (!sampleRms.isEmpty()) {
            double averageRms = average(sampleRms);
            double averageDb = rmsToDb(averageRms, referenceRms);

            saveReadingWithLocation(averageDb, averageRms);
            checkThresholdAndNotify(averageDb);
        }

        // Schedule the NEXT cycle, whether or not this one found a sample.
        if (cycleRunning) {
            handler.postDelayed(cycleRunnable, CYCLE_INTERVAL_MILLIS);
        }
    }

    private void saveReadingWithLocation(double averageDb, double averageRms) {
        String username = authManager.getActiveUsername();

        if (!LocationHelper.hasLocationPermission(this)) {
            // Still save it locally, just without coordinates — same
            // fallback RecordingActivity uses when location isn't available.
            databaseHelper.insertReading(averageDb, averageRms, GENERAL_CATEGORY, "Unknown location",
                    null, null, username);
            syncManager.syncPendingReadings();
            return;
        }

        locationHelper.fetchCurrentLocation(new LocationHelper.OnLocationResultListener() {
            @Override
            public void onSuccess(double latitude, double longitude, String placeName) {
                databaseHelper.insertReading(averageDb, averageRms, GENERAL_CATEGORY, placeName,
                        latitude, longitude, username);
                syncManager.syncPendingReadings();
            }

            @Override
            public void onFailure(String message) {
                databaseHelper.insertReading(averageDb, averageRms, GENERAL_CATEGORY, "Unknown location",
                        null, null, username);
                syncManager.syncPendingReadings();
            }
        });
    }

    private void checkThresholdAndNotify(double averageDb) {
        SharedPreferences prefs = UserPrefs.get(this, authManager.getActiveUsername());
        int threshold = prefs.getInt(KEY_NOTIFICATION_THRESHOLD, DEFAULT_NOTIFICATION_THRESHOLD);
        if (averageDb > threshold) {
            NotificationHelper.showHighNoiseAlert(this, averageDb, threshold);
        }
    }

    private double average(List<Double> values) {
        double sum = 0;
        for (double v : values) {
            sum += v;
        }
        return sum / values.size();
    }

    /**
     * Same formula used everywhere else in the app:
     *     dB = 20 * log10(rms / referenceRms)     (never below 0)
     */
    private double rmsToDb(double rms, float referenceRms) {
        double safeRms = Math.max(rms, 1);
        double safeReference = Math.max(referenceRms, 1);
        return Math.max(20 * Math.log10(safeRms / safeReference), 0);
    }

    private boolean hasRecordAudioPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    // =====================================================================
    //  STATIC HELPERS — call these instead of building Intents yourself
    // =====================================================================

    /**
     * Starts the service if it isn't already running. Safe to call
     * repeatedly (e.g. every time a screen opens) — it won't start a
     * second sampling loop.
     */
    public static void start(Context context) {
        Intent intent = new Intent(context, BackgroundRecordingService.class);
        ContextCompat.startForegroundService(context, intent);
    }

    /** Stops the service. Safe to call even if it isn't running. */
    public static void stop(Context context) {
        context.stopService(new Intent(context, BackgroundRecordingService.class));
    }
}
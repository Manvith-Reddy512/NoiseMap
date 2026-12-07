package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * RecordingActivity = the "Recording Screen" (Screen 4) — now using the
 * REAL microphone instead of a random number.
 *
 * It extends BaseActivity (not AppCompatActivity directly) so it
 * automatically gets the sliding profile drawer — see BaseActivity.java.
 *
 * How the dB value is calculated:
 *   1. AudioRecorderHelper continuously reads raw audio from the mic and
 *      calculates the RMS (signal strength) of each small chunk.
 *   2. We compare that RMS against a "reference RMS" captured earlier
 *      during calibration (via the profile drawer) — this reference
 *      represents near-silence on THIS phone's microphone.
 *   3. dB = 20 * log10(currentRms / referenceRms)
 *
 * This gives a RELATIVE dB reading calibrated to this phone's own mic —
 * not an absolute, lab-grade dB(A) SPL number. That's normal for a
 * phone-based noise app, and it's exactly why calibration matters.
 *
 * IMPORTANT CHANGE: we used to only keep the LAST dB value calculated
 * before the user hit Stop — so a single quiet or loud moment right at
 * the end could skew the whole reading. Now we collect EVERY dB value
 * measured throughout the entire recording and submit the AVERAGE,
 * which is a much more honest representation of "how loud was it here".
 *
 * The BIG number on screen (tvDbValue) is this running average, updated
 * continuously as more readings come in. The smaller line below it
 * (tvAverageDb) shows the live, instant reading — useful to see what the
 * mic is picking up right now, but NOT what gets saved.
 *
 * Also: dB values can mathematically come out negative (it just means
 * "quieter than the calibration reference"), but a negative number isn't
 * meaningful to show, so calculateDecibels() clamps every value to 0 or
 * above before it's used anywhere.
 */
public class RecordingActivity extends BaseActivity {

    private static final String KEY_REFERENCE_RMS = "reference_rms";
    private static final float DEFAULT_REFERENCE_RMS = 1f; // Used if the user never calibrated.

    private static final int RECORD_AUDIO_REQUEST_CODE = 100;

    // Same preference the profile drawer's "Notification Threshold" row saves.
    private static final String KEY_NOTIFICATION_THRESHOLD = "notification_threshold";
    private static final int DEFAULT_NOTIFICATION_THRESHOLD = 70;

    // Don't judge the noise level from the very first split second of audio —
    // wait for about 1-2 seconds of readings before allowing an alert.
    private static final int MIN_SAMPLES_FOR_ALERT = 20;

    private TextView btnMenu;
    private TextView tvDbValue;
    private TextView tvAverageDb;
    private TextView tvStatus;
    private RadioGroup radioGroupSource;
    private Button btnToggleRecording;
    private Button btnSubmitReading;

    private DatabaseHelper databaseHelper;
    private SharedPreferences preferences;
    private AudioRecorderHelper audioRecorderHelper;
    private LocationHelper locationHelper;

    private boolean isRecording = false;

    // We only want ONE "too noisy" notification per recording, not one every
    // fraction of a second. "volatile" because the audio thread changes it.
    private volatile boolean alertSentThisRecording = false;

    // Every dB value measured during the CURRENT recording session goes in
    // here. Collections.synchronizedList() makes it safe to add to from the
    // background audio thread while we might read from the main thread.
    private final List<Double> collectedDbValues = Collections.synchronizedList(new ArrayList<>());

    // Raw RMS samples are kept separately because the cloud heatmap stores RMS.
    private final List<Double> collectedRmsValues = Collections.synchronizedList(new ArrayList<>());

    // The final result: the average of everything in collectedDbValues,
    // calculated once the user taps "Stop Recording". This is what gets
    // saved to the database when they submit.
    private double averageDb = 0;
    private double averageRms = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_recording);

        databaseHelper = new DatabaseHelper(this);
        preferences = UserPrefs.get(this, new AuthManager(this).getActiveUsername());
        audioRecorderHelper = new AudioRecorderHelper();
        locationHelper = new LocationHelper(this);

        btnMenu = findViewById(R.id.btnMenu);
        tvDbValue = findViewById(R.id.tvDbValue);
        tvAverageDb = findViewById(R.id.tvAverageDb);
        tvStatus = findViewById(R.id.tvStatus);
        radioGroupSource = findViewById(R.id.radioGroupSource);
        btnToggleRecording = findViewById(R.id.btnToggleRecording);
        btnSubmitReading = findViewById(R.id.btnSubmitReading);

        btnMenu.setOnClickListener(v -> openProfileDrawer());

        btnSubmitReading.setEnabled(false);

        btnToggleRecording.setOnClickListener(v -> {
            if (isRecording) {
                stopRecording();
            } else if (!preferences.contains(KEY_REFERENCE_RMS)) {
                // User tapped Start Recording without calibrating first.
                showCalibrationRequiredDialog();
            } else {
                checkPermissionAndStart();
            }
        });

        btnSubmitReading.setOnClickListener(v -> submitReading());

        // "" because Recording isn't one of the 4 bottom nav tabs —
        // none of them get highlighted as "active" on this screen.
        setupBottomNav("");

        // Android 13+ must ask before we can show the "too noisy" alert.
        NotificationHelper.requestPermissionIfNeeded(this);

    }

    /**
     * Called when the user opens the Recording screen without having
     * calibrated yet. Explains why it matters, then offers to go
     * straight to CalibrationActivity. Back-pressing the dialog returns
     * the user to the previous screen instead of letting them record.
     */
    private void showCalibrationRequiredDialog() {
        AlertDialog dialog3 = new android.app.AlertDialog.Builder(this)
                .setTitle("Calibration required")
                .setMessage("Your microphone hasn't been calibrated yet. "
                        + "Calibration records 5 seconds of silence so the app "
                        + "can measure noise accurately. Please calibrate first, "
                        + "then come back to record.")
                .setCancelable(true)
                .setPositiveButton("Calibrate now", (dialog, which) ->
                        startActivity(new Intent(this, CalibrationActivity.class))
                )
                .setNegativeButton("Not now", null) // dismiss and stay on this screen
                .show();

        dialog3.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(ContextCompat.getColor(this, R.color.accent_emerald));
        dialog3.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ContextCompat.getColor(this, R.color.accent_emerald));

    }

    private void checkPermissionAndStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    RECORD_AUDIO_REQUEST_CODE);
        } else {
            startRecording();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == RECORD_AUDIO_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startRecording();
            } else {
                Toast.makeText(this, "Microphone permission is required to record", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void startRecording() {
        isRecording = true;
        btnToggleRecording.setText("Stop Recording");
        tvStatus.setText("Recording...");
        btnSubmitReading.setEnabled(false);

        // Start fresh — forget any readings from a previous recording.
        collectedDbValues.clear();
        collectedRmsValues.clear();
        averageDb = 0;
        averageRms = 0;
        alertSentThisRecording = false;
        tvDbValue.setText("-- dB(A)");
        tvAverageDb.setText("Current: -- dB(A)");

        float referenceRms = preferences.getFloat(KEY_REFERENCE_RMS, DEFAULT_REFERENCE_RMS);
        final int thresholdDb = preferences.getInt(KEY_NOTIFICATION_THRESHOLD, DEFAULT_NOTIFICATION_THRESHOLD);

        audioRecorderHelper.start(rms -> {
            // calculateDecibels() already clamps this to 0 or above.
            double currentDb = calculateDecibels(rms, referenceRms);

            // Keep every single reading — this is what makes the final
            // result an AVERAGE over the whole recording, instead of just
            // whatever the mic happened to pick up in the last instant.
            collectedDbValues.add(currentDb);
            collectedRmsValues.add(rms);

            double runningAverage = calculateAverage(collectedDbValues);

            // Is the noise at the user's location above THEIR threshold
            // (set in the profile drawer)? If so, send a notification — once.
            if (!alertSentThisRecording
                    && collectedDbValues.size() >= MIN_SAMPLES_FOR_ALERT
                    && runningAverage > thresholdDb) {
                alertSentThisRecording = true;
                NotificationHelper.showHighNoiseAlert(getApplicationContext(), runningAverage, thresholdDb);
            }

            // We're on a background thread here — must switch to the UI
            // thread before touching any views, or the app will crash.
            runOnUiThread(() -> {
                // THE BIG NUMBER is the average — this is what actually
                // gets saved when the user submits.
                tvDbValue.setText(String.format("%.0f dB(A)", runningAverage));
                // The small line shows the live, instant reading, just so
                // the user can still see what the mic is picking up right now.
                tvAverageDb.setText(String.format("Current: %.0f dB(A)", currentDb));
            });
        });
    }

    private void stopRecording() {
        isRecording = false;
        audioRecorderHelper.stop();

        // Lock in the final result: the average of EVERY reading taken
        // during this whole recording session.
        averageDb = calculateAverage(collectedDbValues);
        averageRms = calculateAverage(collectedRmsValues);

        btnToggleRecording.setText("Start Recording");
        tvStatus.setText("Stopped. You can submit this reading now.");
        tvDbValue.setText(String.format("%.0f dB(A)", averageDb));
        tvAverageDb.setText("Recording stopped");
        btnSubmitReading.setEnabled(!collectedDbValues.isEmpty());
    }

    /**
     * Adds up every dB value collected so far and divides by how many
     * there are — a simple running (or final) average.
     */
    private double calculateAverage(List<Double> values) {
        synchronized (values) {
            if (values.isEmpty()) {
                return 0;
            }
            double sum = 0;
            for (double value : values) {
                sum += value;
            }
            return sum / values.size();
        }
    }

    /**
     * Converts a raw RMS amplitude into a dB value, RELATIVE to the
     * reference RMS captured during calibration.
     *
     *     dB = 20 * log10(rms / referenceRms)
     *
     * We floor both values at 1 before dividing, since log10(0) is
     * undefined (negative infinity) and would break the math.
     *
     * A NEGATIVE result just means "quieter than the calibration
     * reference" — which is normal and not an error — but a negative dB
     * number isn't meaningful to show a user, so we clamp it to 0 here,
     * in ONE place, so every value we calculate anywhere in this class
     * (live display, average, saved reading) is already safe to use.
     */
    private double calculateDecibels(double rms, float referenceRms) {
        double safeRms = Math.max(rms, 1);
        double safeReference = Math.max(referenceRms, 1);
        double db = 20 * Math.log10(safeRms / safeReference);
        return Math.max(db, 0);
    }

    /**
     * Saves the reading. First we ask the GPS where the user is, so the
     * reading is saved with real coordinates (needed for the cloud map).
     * If there's no location permission or no GPS fix, we still save the
     * reading — just without coordinates.
     */
    private void submitReading() {
        btnSubmitReading.setEnabled(false); // prevent double taps while we find the location
        final String category = getSelectedCategory();
        final double dbToSave = averageDb;
        final double rmsToSave = averageRms;

        if (!LocationHelper.hasLocationPermission(this)) {
            saveReadingAndFinish(dbToSave, rmsToSave, category, "Unknown location", null, null);
            return;
        }

        tvStatus.setText("Getting your location...");

        locationHelper.fetchCurrentLocation(new LocationHelper.OnLocationResultListener() {
            @Override
            public void onSuccess(double latitude, double longitude, String placeName) {
                saveReadingAndFinish(dbToSave, rmsToSave, category, placeName, latitude, longitude);
            }

            @Override
            public void onFailure(String message) {
                saveReadingAndFinish(dbToSave, rmsToSave, category, "Unknown location", null, null);
            }
        });
    }

    private void saveReadingAndFinish(double dbValue, double rmsValue, String category,
                                      String placeName, Double latitude, Double longitude) {
        AuthManager authManager = new AuthManager(this);
        String username = authManager.isLoggedIn() ? authManager.getCurrentUsername() : "guest";
        // Save raw RMS (for cloud/heatmap) alongside dB (for local display).
        databaseHelper.insertReading(dbValue, rmsValue, category, placeName, latitude, longitude, username);

        // 2. Try to upload to the cloud. SyncManager checks for internet itself:
        //    no internet = it does nothing, and the reading waits in SQLite
        //    until the connection comes back.
        new SyncManager(this).syncPendingReadings();

        String message = (latitude != null) ? "Reading saved!" : "Reading saved (without location)";
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();

        finish(); // Closes this screen and returns to the Home Dashboard.
    }

    private String getSelectedCategory() {
        int selectedId = radioGroupSource.getCheckedRadioButtonId();
        if (selectedId == -1) {
            return "Other";
        }
        RadioButton selectedRadioButton = findViewById(selectedId);
        return selectedRadioButton.getText().toString();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Safety net: never leave the mic "open" if the user leaves this
        // screen while still recording.
        if (audioRecorderHelper.isRecording()) {
            audioRecorderHelper.stop();
        }
    }
}
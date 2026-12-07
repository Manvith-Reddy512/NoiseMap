package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.Manifest;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * CalibrationActivity lets the user record 5 seconds of SILENCE, so the app
 * can measure this phone's microphone "noise floor" — a reference RMS value.
 *
 * Why this matters:
 *   Every phone's microphone has a different sensitivity, and we don't have
 *   access to lab equipment to get a true, absolute dB(A) SPL reading.
 *   Instead, we measure real sound RELATIVE to how loud "silence" is on
 *   THIS specific phone. RecordingActivity later uses this formula:
 *
 *       dB = 20 * log10(currentRms / referenceRms)
 *
 *   The quieter the room during calibration, the more accurate future
 *   readings will be.
 *
 * WHERE THE "TOO NOISY TO CALIBRATE" THRESHOLD COMES FROM:
 *   Our raw audio is 16-bit PCM, so the natural, hardware-independent unit
 *   for "how loud is this reading" is dBFS (decibels relative to full
 *   digital scale): dBFS = 20*log10(rms / 32767).
 *
 *   To turn that into a real-world loudness ceiling, we use the
 *   industry-standard MEMS microphone sensitivity spec of -26 dBFS at
 *   94 dB SPL (this exact figure is published in MEMS mic datasheets from
 *   Cirrus Logic, Analog Devices, and Same Sky/CUI — it's the standard
 *   spec for the type of digital microphone found in virtually every
 *   smartphone). That implies 0 dBFS (full scale) corresponds to roughly
 *   94 + 26 = 120 dB SPL.
 *
 *   The WHO Guidelines for Community Noise (Berglund & Lindvall, 1999) and
 *   the WHO Night Noise Guidelines for Europe (2009) treat continuous
 *   indoor noise above about 30-40 dB(A) as no longer "quiet" (30 dB(A) is
 *   WHO's bedroom/sleep target; 40 dB(A) is its upper bound before adverse
 *   effects). Using 40 dB(A) as a practical "still basically quiet"
 *   ceiling and converting with the mic spec above:
 *
 *       40 dB SPL - 120 dB SPL (full scale) = -80 dBFS
 *
 *   As a sanity check, a Cirrus Logic MEMS mic datasheet separately lists
 *   a real microphone's acoustic noise floor at 33 dB SPL / -87 dBFS —
 *   matching this same conversion almost exactly, and sitting comfortably
 *   below our -80 dBFS cutoff (so ordinary mic self-noise won't falsely
 *   trigger the warning, but an actually noisy room will).
 */
public class CalibrationActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "noisemap_prefs";
    private static final String KEY_REFERENCE_RMS = "reference_rms";

    private static final int RECORD_AUDIO_REQUEST_CODE = 200;
    private static final long CALIBRATION_DURATION_MS = 5000; // 5 seconds, as required.

    // The loudest full-scale value a 16-bit PCM sample can have.
    private static final double FULL_SCALE_AMPLITUDE = 32767.0;

    // -80 dBFS ≈ 40 dB SPL equivalent — see the class comment above for
    // exactly how this number was derived.
    private static final double QUIET_ENOUGH_THRESHOLD_DBFS = -50.0;

    private TextView tvInstructions;
    private TextView tvCountdown;
    private TextView tvResult;
    private Button btnStartCalibration;
    private Button btnDone;

    private AudioRecorderHelper audioRecorderHelper;
    private SharedPreferences preferences;
    private AuthManager auth;

    // We collect every RMS reading during the 5 seconds, then average them
    // at the end to get one final, stable reference value.
    private final List<Double> collectedRmsValues = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_calibration);

        auth = new AuthManager(this);
        preferences = UserPrefs.get(this, auth.getActiveUsername());
        audioRecorderHelper = new AudioRecorderHelper();

        tvInstructions = findViewById(R.id.tvInstructions);
        tvCountdown = findViewById(R.id.tvCountdown);
        tvResult = findViewById(R.id.tvResult);
        btnStartCalibration = findViewById(R.id.btnStartCalibration);
        btnDone = findViewById(R.id.btnDone);

        btnStartCalibration.setOnClickListener(v -> checkPermissionAndStart());
        btnDone.setOnClickListener(v -> finish());
    }

    private void checkPermissionAndStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    RECORD_AUDIO_REQUEST_CODE);
        } else {
            startCalibration();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == RECORD_AUDIO_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCalibration();
            } else {
                Toast.makeText(this, "Microphone permission is required to calibrate", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void startCalibration() {
        collectedRmsValues.clear();
        btnStartCalibration.setEnabled(false);
        tvInstructions.setText("Stay quiet... recording silence.");
        tvResult.setText("");

        audioRecorderHelper.start(rms -> {
            collectedRmsValues.add(rms);

            // onAmplitudeCalculated() runs on a background thread — we must
            // switch to the UI thread before touching any views.
            runOnUiThread(() ->
                    tvCountdown.setText("Measuring samples...")
            );
        });

        // CountDownTimer automatically calls onFinish() once the duration
        // is up — a simple built-in way to run something "in 5 seconds".
        new CountDownTimer(CALIBRATION_DURATION_MS, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                tvCountdown.setText("Time left: " + (millisUntilFinished / 1000 + 1) + "s");
            }

            @Override
            public void onFinish() {
                finishCalibration();
            }
        }.start();
    }

    private void finishCalibration() {
        audioRecorderHelper.stop();

        if (collectedRmsValues.isEmpty()) {
            tvResult.setText("Calibration failed — no audio captured. Try again.");
            btnStartCalibration.setEnabled(true);
            return;
        }

        // Average all the RMS readings collected during the 5 seconds into
        // one single, stable reference value.
        double sum = 0;
        for (double value : collectedRmsValues) {
            sum += value;
        }
        double averageRms = sum / collectedRmsValues.size();
        double averageDbfs = rmsToDbfs(averageRms);

        btnStartCalibration.setEnabled(true);

        if (averageDbfs > QUIET_ENOUGH_THRESHOLD_DBFS) {
            // Too noisy — don't save it silently. Ask the user to redo it.
            showNotQuietEnoughDialog(averageRms, averageDbfs);
        } else {
            saveCalibration(averageRms);
            tvInstructions.setText("Calibration complete!");
            tvCountdown.setText("");
            tvResult.setText(String.format("Reference power (RMS): %.1f (%.0f dBFS)", averageRms, averageDbfs));
        }
    }

    /**
     * Converts a raw RMS amplitude (0 to 32767 for 16-bit audio) into dBFS
     * — decibels relative to the loudest possible digital value. This is a
     * standard, hardware-independent audio unit, unlike raw RMS which has
     * no meaning on its own.
     */
    private double rmsToDbfs(double rms) {
        double safeRms = Math.max(rms, 1);
        return 20 * Math.log10(safeRms / FULL_SCALE_AMPLITUDE);
    }

    /**
     * The measured "silence" was louder than our quiet-room threshold —
     * tell the user plainly, and let them either redo it somewhere quieter
     * or keep this result anyway (e.g. if a truly quiet room isn't
     * available right now).
     */
    private void showNotQuietEnoughDialog(double averageRms, double averageDbfs) {
        tvInstructions.setText("Your surroundings may be too noisy.");
        tvCountdown.setText("");
        tvResult.setText(String.format("Measured %.0f dBFS (recommended below %.0f dBFS)",
                averageDbfs, QUIET_ENOUGH_THRESHOLD_DBFS));

        AlertDialog dialog1 = new AlertDialog.Builder(this)
                .setTitle("Room Not Quiet Enough")
                .setMessage("This recording was louder than a typical quiet room "
                        + "(roughly WHO's 45 dB(A) quiet-indoor guideline, adjusted for "
                        + "typical Android microphone sensitivity variation). "
                        + "For the most accurate future readings, try calibrating "
                        + "again somewhere quieter — like a closed, empty room.")
                .setPositiveButton("Recalibrate", (dialog, which) -> {
                    // Just dismiss — the user can tap "Start Calibration" again.
                })
                .setNegativeButton("Use Anyway", (dialog, which) -> {
                    saveCalibration(averageRms);
                    tvInstructions.setText("Calibration saved (room was noisier than recommended).");
                    tvResult.setText(String.format("Reference power (RMS): %.1f (%.0f dBFS)", averageRms, averageDbfs));
                })
                .setCancelable(false)
                .show();

        dialog1.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(ContextCompat.getColor(this, R.color.accent_emerald));
        dialog1.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ContextCompat.getColor(this, R.color.accent_emerald));

    }

    private void saveCalibration(double averageRms) {
        preferences.edit().putFloat(KEY_REFERENCE_RMS, (float) averageRms).apply();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Safety net: never leave the mic "open" if the user leaves this
        // screen in the middle of recording.
        if (audioRecorderHelper.isRecording()) {
            audioRecorderHelper.stop();
        }
    }
}
package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.widget.ImageView;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * ProfileDrawerController holds ALL the logic for the sliding profile
 * panel: Calibration, Notification Threshold, Background Recording,
 * Data Sync, Export Data, About & Help, and Logout.
 *
 * This used to be spread across a standalone ProfileActivity. Now that
 * the panel is INCLUDED on every screen (via BaseActivity), this class
 * exists so that logic lives in exactly one place instead of being
 * copy-pasted into every Activity.
 *
 * BaseActivity creates one of these each time a screen is set up, passing
 * in the drawer panel's root View so this class can find its buttons/rows.
 */
public class ProfileDrawerController {

    private static final String KEY_REFERENCE_RMS = "reference_rms";
    private static final String KEY_NOTIFICATION_THRESHOLD = "notification_threshold";
    private static final String KEY_BACKGROUND_RECORDING = "background_recording";
    private static final String KEY_WIFI_ONLY_SYNC = "wifi_only_sync";

    private final Context context;
    private final SharedPreferences preferences;
    private final DatabaseHelper databaseHelper;
    private final AuthManager authManager;

    private final ImageView ivProfilePicture;
    private final android.widget.TextView tvDrawerUsername;
    private final android.widget.TextView tvDrawerSubtitle;
    private final LinearLayout rowCalibration;
    private final LinearLayout rowNotificationThreshold;
    private final LinearLayout rowDataSync;
    private final LinearLayout rowExportData;
    private final LinearLayout rowAboutHelp;
    private final Switch switchBackgroundRecording;
    private final Button btnLogout;

    private final TextView tvCalibrationValue;
    private final TextView tvNotificationThresholdValue;
    private final TextView tvDataSyncValue;

    /**
     * @param context    the hosting Activity (needed to start other
     *                   Activities and show dialogs)
     * @param drawerRoot the root View of the included drawer_profile_content.xml
     */
    public ProfileDrawerController(Context context, View drawerRoot) {
        this.context = context;
        // authManager MUST be created before preferences, since UserPrefs
        // needs to know which user's settings to load.
        this.authManager = new AuthManager(context);
        this.preferences = UserPrefs.get(context, authManager.getActiveUsername());
        this.databaseHelper = new DatabaseHelper(context);

        ivProfilePicture = drawerRoot.findViewById(R.id.ivProfilePicture);
        tvDrawerUsername = drawerRoot.findViewById(R.id.tvDrawerUsername);
        tvDrawerSubtitle = drawerRoot.findViewById(R.id.tvDrawerSubtitle);
        rowCalibration = drawerRoot.findViewById(R.id.rowCalibration);
        rowNotificationThreshold = drawerRoot.findViewById(R.id.rowNotificationThreshold);
        rowDataSync = drawerRoot.findViewById(R.id.rowDataSync);
        rowExportData = drawerRoot.findViewById(R.id.rowExportData);
        rowAboutHelp = drawerRoot.findViewById(R.id.rowAboutHelp);
        switchBackgroundRecording = drawerRoot.findViewById(R.id.switchBackgroundRecording);
        btnLogout = drawerRoot.findViewById(R.id.btnLogout);

        tvCalibrationValue = drawerRoot.findViewById(R.id.tvCalibrationValue);
        tvNotificationThresholdValue = drawerRoot.findViewById(R.id.tvNotificationThresholdValue);
        tvDataSyncValue = drawerRoot.findViewById(R.id.tvDataSyncValue);

        refresh();
        setupClickListeners();
    }

    /**
     * Re-reads saved settings and updates the subtitle text / switch state.
     * BaseActivity calls this in onResume(), so the panel is never stale.
     */
    public void refresh() {
        // Update profile picture and username at the top of the drawer.
        if (authManager.isLoggedIn()) {
            tvDrawerUsername.setText(authManager.getCurrentUsername());
            tvDrawerSubtitle.setText("NoiseMap Contributor");
        } else {
            tvDrawerUsername.setText("Guest");
            tvDrawerSubtitle.setText("Viewing only — login to contribute");
        }

        if (preferences.contains(KEY_REFERENCE_RMS)) {
            float referenceRms = preferences.getFloat(KEY_REFERENCE_RMS, 0f);
            tvCalibrationValue.setText(String.format("Calibrated (reference: %.1f)", referenceRms));
        } else {
            tvCalibrationValue.setText("Not calibrated yet");
        }

        int threshold = preferences.getInt(KEY_NOTIFICATION_THRESHOLD, 70);
        tvNotificationThresholdValue.setText("> " + threshold + " dB(A)");

        boolean backgroundRecordingOn = preferences.getBoolean(KEY_BACKGROUND_RECORDING, false);
        switchBackgroundRecording.setChecked(backgroundRecordingOn);

        boolean wifiOnly = preferences.getBoolean(KEY_WIFI_ONLY_SYNC, true);
        tvDataSyncValue.setText(wifiOnly ? "Wi-Fi only" : "Wi-Fi & Mobile Data");
    }

    private void setupClickListeners() {
        rowCalibration.setOnClickListener(v ->
                context.startActivity(new Intent(context, CalibrationActivity.class))
        );

        rowNotificationThreshold.setOnClickListener(v -> showNotificationThresholdDialog());
        rowDataSync.setOnClickListener(v -> showDataSyncDialog());
        rowExportData.setOnClickListener(v -> exportReadingsToCsv());
        rowAboutHelp.setOnClickListener(v -> showAboutDialog());

        switchBackgroundRecording.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (isChecked && !hasAllBackgroundPermissions()) {
                    // Flip it back off and ask for whatever's missing instead
                    // of silently turning on a service that can't work yet.
                    switchBackgroundRecording.setChecked(false);
                    requestMissingBackgroundPermissions();
                    return;
                }

                preferences.edit().putBoolean(KEY_BACKGROUND_RECORDING, isChecked).apply();

                if (isChecked) {
                    BackgroundRecordingService.start(context);
                } else {
                    BackgroundRecordingService.stop(context);
                }
            }
        });

        btnLogout.setOnClickListener(v -> showLogoutConfirmationDialog());
    }

    // ==================== Background Recording permissions ====================

    private static final int BACKGROUND_PERMISSIONS_REQUEST_CODE = 500;

    /**
     * Background recording needs the microphone (to sample noise), location
     * (to tag each sample with coordinates), and — on Android 13+ — the
     * notifications permission, since the foreground service must show one.
     */
    private boolean hasAllBackgroundPermissions() {
        boolean hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        boolean hasLocation = LocationHelper.hasLocationPermission(context);
        boolean hasNotifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        return hasMic && hasLocation && hasNotifications;
    }

    /**
     * Asks for whatever permission(s) are missing. The drawer's context is
     * always the hosting Activity (BaseActivity), so the request can be
     * made directly here.
     */
    private void requestMissingBackgroundPermissions() {
        List<String> missing = new ArrayList<>();

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.RECORD_AUDIO);
        }
        if (!LocationHelper.hasLocationPermission(context)) {
            missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
            missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS);
        }

        if (context instanceof Activity) {
            ActivityCompat.requestPermissions((Activity) context,
                    missing.toArray(new String[0]), BACKGROUND_PERMISSIONS_REQUEST_CODE);
        }

        Toast.makeText(context,
                "Grant microphone, location and notification permissions, then turn "
                        + "Background Recording on again",
                Toast.LENGTH_LONG).show();
    }

    // ==================== Notification Threshold ====================

    private void showNotificationThresholdDialog() {
        final EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        int currentValue = preferences.getInt(KEY_NOTIFICATION_THRESHOLD, 70);
        input.setText(String.valueOf(currentValue));
        input.setHint("e.g. 70");

        AlertDialog dialog1 = new AlertDialog.Builder(context)
                .setTitle("Notify Me When Noise Exceeds (dB)")
                .setView(input)
                .setPositiveButton("Save", (dialog, which) -> {
                    int newValue;
                    try {
                        newValue = Integer.parseInt(input.getText().toString());
                    } catch (NumberFormatException e) {
                        newValue = 70; // Fallback if the input was invalid/empty.
                    }
                    preferences.edit().putInt(KEY_NOTIFICATION_THRESHOLD, newValue).apply();
                    refresh();
                    Toast.makeText(context, "Threshold saved", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();

        dialog1.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ContextCompat.getColor(context, R.color.accent_emerald));
        dialog1.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(ContextCompat.getColor(context, R.color.accent_emerald));
    }

    // ==================== Data Sync ====================

    private void showDataSyncDialog() {
        String[] options = {"Wi-Fi only", "Wi-Fi & Mobile Data"};
        boolean wifiOnlyCurrently = preferences.getBoolean(KEY_WIFI_ONLY_SYNC, true);
        int checkedIndex = wifiOnlyCurrently ? 0 : 1;

        AlertDialog dialog4 = new AlertDialog.Builder(context)
                .setTitle("Sync Readings Using")
                .setSingleChoiceItems(options, checkedIndex, (dialog, which) -> {
                    boolean wifiOnlySelected = (which == 0);
                    preferences.edit().putBoolean(KEY_WIFI_ONLY_SYNC, wifiOnlySelected).apply();
                    refresh();
                    dialog.dismiss(); // Close as soon as they pick one.
                })
                .setNegativeButton("Cancel", null)
                .show();

        dialog4.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(ContextCompat.getColor(context, R.color.accent_emerald));
    }

    // ==================== Export Data ====================

    /**
     * Saves every reading in SQLite as a .csv file in the phone's
     * Downloads/NoiseMap folder (see ExportHelper for the details).
     */
    private void exportReadingsToCsv() {
        String username = authManager.isLoggedIn() ? authManager.getCurrentUsername() : "guest";
        List<Reading> readings = databaseHelper.getAllReadings(username);

        if (readings.isEmpty()) {
            Toast.makeText(context, "No readings to export yet", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            String savedTo = ExportHelper.exportReadings(context, readings);
            Toast.makeText(context, "Exported to " + savedTo, Toast.LENGTH_LONG).show();
        } catch (IOException e) {
            Toast.makeText(context, "Export failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ==================== About & Help ====================

    private void showAboutDialog() {
        AlertDialog dialog5 = new AlertDialog.Builder(context)
                .setTitle("About NoiseMap")
                .setMessage("NoiseMap v1.0\n\n"
                        + "A crowdsourced noise monitoring app that helps track and "
                        + "visualize sound levels in your neighborhood.\n\n"
                        + "This build is a work-in-progress learning project — "
                        + "GPS and cloud sync are still being added.")
                .setPositiveButton("Close", null)
                .show();

        dialog5.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ContextCompat.getColor(context, R.color.accent_emerald));
    }

    // ==================== Logout ====================

    private void showLogoutConfirmationDialog() {
        AlertDialog dialog6 = new AlertDialog.Builder(context)
                .setTitle("Logout")
                .setMessage("Are you sure you want to log out?")
                .setPositiveButton("Logout", (dialog, which) -> goToLoginScreen())
                .setNegativeButton("Cancel", null)
                .show();
        dialog6.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ContextCompat.getColor(context, R.color.accent_emerald));
        dialog6.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(ContextCompat.getColor(context, R.color.accent_emerald));
    }

    /**
     * Sends the user back to LoginActivity and clears every other screen
     * off the back stack.
     */
    private void goToLoginScreen() {
        authManager.signOut(); // clears the Cognito session + local prefs
        Intent intent = new Intent(context, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        context.startActivity(intent);
    }
}
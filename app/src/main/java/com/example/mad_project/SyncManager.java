package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * SyncManager uploads readings to the cloud (AWS) — but ONLY when the
 * phone actually has internet.
 *
 * How the offline-first flow works:
 *   1. Every reading is saved to local SQLite immediately (works offline).
 *   2. It's marked "synced = 0" (not uploaded yet).
 *   3. Whenever we have a chance (after saving, when the home screen opens,
 *      or the moment internet comes back), syncPendingReadings() is called.
 *   4. It checks for internet. No internet? It does nothing — the readings
 *      just wait in SQLite. Internet? It uploads each one and marks it
 *      "synced = 1" so it's never sent twice.
 *
 * It also respects the "Data Sync: Wi-Fi only" choice from the profile
 * drawer: on mobile data, nothing is uploaded if Wi-Fi only is selected.
 */
public class SyncManager {

    // Same preference the profile drawer's "Data Sync" dialog saves.
    private static final String KEY_WIFI_ONLY_SYNC = "wifi_only_sync";

    private final Context appContext;
    private final ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;

    private final AuthManager authManager;

    public SyncManager(Context context) {
        // We keep the "application" context (not the Activity) because a
        // sync can still be running after the screen has closed.
        this.appContext = context.getApplicationContext();
        this.connectivityManager =
                (ConnectivityManager) appContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        this.authManager = new AuthManager(appContext);
    }

    // =====================================================================
    //  CAN WE SYNC RIGHT NOW?
    // =====================================================================

    /**
     * True only if there's real, working internet — and, if the user chose
     * "Wi-Fi only", only when connected through Wi-Fi.
     */
    public boolean canSyncNow() {
        Network network = connectivityManager.getActiveNetwork();
        if (network == null) {
            return false; // not connected to anything
        }

        NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(network);
        if (capabilities == null) {
            return false;
        }

        // VALIDATED means Android actually reached the internet — being
        // connected to a Wi-Fi router with no internet doesn't count.
        boolean hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        if (!hasInternet) {
            return false;
        }

        SharedPreferences preferences = UserPrefs.get(appContext, authManager.getActiveUsername());
        boolean wifiOnly = preferences.getBoolean(KEY_WIFI_ONLY_SYNC, true);

        if (wifiOnly) {
            return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
        }
        return true;
    }

    // =====================================================================
    //  UPLOADING
    // =====================================================================

    /**
     * Starts an upload of everything not yet synced — if internet is
     * available. Safe to call as often as you like: with no internet or
     * nothing pending, it simply does nothing.
     */
    public void syncPendingReadings() {
        // Guests cannot upload readings — they can only view the heatmap.
        if (authManager.isGuest() || !authManager.isLoggedIn()) {
            return;
        }
        if (!CloudConfig.isConfigured()) {
            return;
        }
        if (!canSyncNow()) {
            return;
        }
        // Network calls are never allowed on the main thread, so use a new thread.
        new Thread(this::uploadAllPending).start();
    }

    private void uploadAllPending() {
        // "synchronized" = only one upload runs at a time. If two start together,
        // the second waits, then finds nothing left to send.
        synchronized (SyncManager.class) {
            DatabaseHelper databaseHelper = new DatabaseHelper(appContext);
            String username = authManager.getCurrentUsername();
            List<Reading> pending = databaseHelper.getUnsyncedReadings(username);

            for (Reading reading : pending) {
                if (!canSyncNow()) {
                    break; // the connection dropped part-way — try again later
                }

                boolean success = uploadReading(reading);
                if (success) {
                    databaseHelper.markReadingSynced(reading.id);
                } else {
                    break; // something's wrong with the server/network — retry later
                }
            }
        }
    }

    /**
     * Sends ONE reading to the cloud as JSON. Returns true if the server
     * said OK.
     */
    private boolean uploadReading(Reading reading) {
        HttpURLConnection connection = null;
        try {
            JSONObject json = new JSONObject();
            // readingsID format: username_readingNumber (e.g. "ross_42")
            String readingsID = authManager.getCurrentUsername() + "_" + reading.id;
            json.put("readingsID", readingsID);
            json.put("latitude", reading.latitude);
            json.put("longitude", reading.longitude);
            // Send raw RMS — viewers convert to dB using their own calibration.
            json.put("rmsValue", reading.rmsValue);
            json.put("category", reading.category);
            json.put("placeName", reading.location);
            json.put("timestamp", reading.createdAtMillis);
            // Human-readable ISO date stored alongside the millis timestamp,
            // so DynamoDB is readable without converting epochs manually.
            String isoDate = new java.text.SimpleDateFormat(
                    "yyyy-MM-dd'T'HH:mm:ssZ",
                    java.util.Locale.US).format(new java.util.Date(reading.createdAtMillis));
            json.put("date", isoDate);
            json.put("userId", authManager.getCurrentUsername());

            connection = (HttpURLConnection) new URL(CloudConfig.READINGS_URL).openConnection();
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setDoOutput(true);

            try (OutputStream out = connection.getOutputStream()) {
                out.write(json.toString().getBytes(StandardCharsets.UTF_8));
            }

            int responseCode = connection.getResponseCode();
            return responseCode >= 200 && responseCode < 300; // 2xx = success

        } catch (Exception e) {
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    // =====================================================================
    //  AUTO-SYNC THE MOMENT INTERNET COMES BACK
    // =====================================================================

    /**
     * Starts listening for network changes. Whenever the phone gets a
     * working connection (e.g. you walk into Wi-Fi range), pending
     * readings upload automatically. Call stopWatching() when done.
     */
    public void startWatching() {
        if (networkCallback != null) {
            return; // already watching
        }

        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onCapabilitiesChanged(Network network, NetworkCapabilities capabilities) {
                // Fires when the connection changes — including when Android
                // confirms the internet really works. syncPendingReadings()
                // does its own checks, so extra calls are harmless.
                syncPendingReadings();
            }
        };
        connectivityManager.registerDefaultNetworkCallback(networkCallback);
    }

    public void stopWatching() {
        if (networkCallback != null) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback);
            } catch (IllegalArgumentException e) {
                // It was already unregistered — nothing to do.
            }
            networkCallback = null;
        }
    }
}
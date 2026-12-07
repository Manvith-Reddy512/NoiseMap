package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * CloudReadingsClient DOWNLOADS noise readings from the cloud (the
 * "get readings" Lambda behind API Gateway) so the Map screen can draw them
 * as a heatmap. SyncManager is the opposite direction: it UPLOADS them.
 *
 * Each downloaded point is turned into a Reading object, but only four
 * fields are filled in — latitude, longitude, dbValue and createdAtMillis —
 * because those are all the heatmap needs.
 */
public class CloudReadingsClient {

    /**
     * Whoever asks for readings provides one of these, and gets called back
     * on the MAIN thread, so it's safe to touch views inside it.
     */
    public interface OnReadingsListener {
        void onSuccess(List<Reading> readings);

        void onFailure(String message);
    }

    /**
     * Downloads readings taken at or after sinceMillis (0 = all of them).
     */
    public static void fetchReadings(long sinceMillis, OnReadingsListener listener) {
        Handler mainHandler = new Handler(Looper.getMainLooper());

        if (!CloudConfig.isConfigured()) {
            mainHandler.post(() -> listener.onFailure("cloud URL not set up yet"));
            return;
        }

        // Network calls are never allowed on the main thread — use a new thread.
        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(CloudConfig.READINGS_URL + "?since=" + sinceMillis);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(20000); // the server may take a few seconds to scan

                int responseCode = connection.getResponseCode();
                if (responseCode < 200 || responseCode >= 300) {
                    final String error = "server replied " + responseCode;
                    mainHandler.post(() -> listener.onFailure(error));
                    return;
                }

                // Read the whole response text.
                StringBuilder responseText = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        responseText.append(line);
                    }
                }

                // The reply looks like: {"count":2,"truncated":false,"readings":[{...},{...}]}
                JSONArray jsonReadings = new JSONObject(responseText.toString()).getJSONArray("readings");

                final List<Reading> readings = new ArrayList<>();
                for (int i = 0; i < jsonReadings.length(); i++) {
                    JSONObject item = jsonReadings.getJSONObject(i);

                    Reading reading = new Reading();
                    reading.latitude = item.getDouble("latitude");
                    reading.longitude = item.getDouble("longitude");
                    reading.rmsValue = item.getDouble("rmsValue");
                    // dbValue is left 0 here — MapActivity converts using
                    // the viewer's own calibration before drawing the heatmap.
                    reading.createdAtMillis = item.optLong("timestamp", 0);
                    readings.add(reading);
                }

                mainHandler.post(() -> listener.onSuccess(readings));

            } catch (Exception e) {
                final String error = (e.getMessage() != null) ? e.getMessage() : "network error";
                mainHandler.post(() -> listener.onFailure(error));
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }).start();
    }
}
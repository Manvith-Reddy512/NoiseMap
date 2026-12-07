package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.content.Context;
import android.content.SharedPreferences;

/**
 * UserPrefs replaces every direct call to getSharedPreferences("noisemap_prefs", ...).
 *
 * The file name is now  noisemap_prefs_<username>  (e.g. "noisemap_prefs_ross"),
 * so every user on the same phone gets their own completely separate store:
 *   - calibration reference RMS
 *   - notification threshold
 *   - background recording toggle
 *   - data sync preference
 *   - proximity radius
 *
 * Usage (replaces getSharedPreferences(PREFS_NAME, MODE_PRIVATE)):
 *
 *   AuthManager auth = new AuthManager(this);
 *   SharedPreferences prefs = UserPrefs.get(this, auth.getActiveUsername());
 */
public class UserPrefs {

    private static final String BASE_NAME = "noisemap_prefs";

    /**
     * Returns the SharedPreferences file for this specific user.
     * Passing null or an empty username returns the "guest" file so the
     * app never crashes before login.
     */
    public static SharedPreferences get(Context context, String username) {
        String name = BASE_NAME + "_" + sanitize(username);
        return context.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    /**
     * Strips characters that could make a bad file name (slashes, spaces,
     * etc.). Cognito usernames are alphanumeric + dots/hyphens/underscores,
     * so this is mainly a safety net.
     */
    private static String sanitize(String username) {
        if (username == null || username.trim().isEmpty()) {
            return "guest";
        }
        return username.trim().replaceAll("[^a-zA-Z0-9._\\-]", "_");
    }
}
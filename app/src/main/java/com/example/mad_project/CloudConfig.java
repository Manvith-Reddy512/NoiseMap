package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

/**
 * The ONE place the cloud address lives. Both SyncManager (uploads readings)
 * and CloudReadingsClient (downloads them for the heatmap) use it, so you
 * only paste your URL once.
 */
public class CloudConfig {

    // TODO: paste your API Gateway URL here (see aws_setup_steps.txt).
    // It ends in /readings, e.g.
    //   https://abc123.execute-api.ap-south-1.amazonaws.com/readings
    public static final String READINGS_URL = "PASTE_YOUR_API_GATEWAY_URL_HERE"; // AWS Console → API Gateway → your API → the Invoke URL + /readings

    /** False until you've replaced the placeholder above with a real URL. */
    public static boolean isConfigured() {
        return !READINGS_URL.startsWith("PASTE_");
    }
}


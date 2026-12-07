package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

/**
 * Reading is a simple "model" class — it just holds data for one noise
 * reading. It has no logic in it, just fields (variables).
 */
public class Reading {
    public int id;
    public double dbValue;   // relative dB — computed locally, NOT stored in cloud
    public double rmsValue;  // raw RMS amplitude — what gets stored and synced
    public String category;
    public String location;   // readable place name, e.g. "Koramangala, Bengaluru"
    public String timestamp;  // readable date/time text, shown in the History list

    // --- Added for graphs, export and cloud sync ---
    public String uuid;           // unique ID, so the cloud never stores the same reading twice
    public Double latitude;       // null if we couldn't get a GPS fix when it was recorded
    public Double longitude;      // (Double with a capital D can be null; double can't)
    public long createdAtMillis;  // exact time as a number — easy to group by hour for graphs
    public boolean synced;        // true once it has been uploaded to the cloud
    public String username;       // which user owns this reading
}
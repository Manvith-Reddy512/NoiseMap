package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * ExportHelper saves all readings as a .csv file you can open in Excel or
 * Google Sheets.
 *
 * WHERE THE FILE GOES:
 *   - Android 10 and newer: the phone's public  Downloads/NoiseMap  folder,
 *     so you can find it in any Files app. We use MediaStore for this —
 *     it's Android's official way to save a file there WITHOUT asking for
 *     any storage permission.
 *   - Android 9 and older: the app's own folder (Android/data/<package>/files/NoiseMap).
 *
 * Every export gets a new file name with the date and time in it, so
 * exporting twice never overwrites the first file.
 */
public class ExportHelper {

    /**
     * Writes the CSV and returns a short, readable description of where it
     * was saved (to show in a Toast). Throws IOException if saving fails.
     */
    public static String exportReadings(Context context, List<Reading> readings) throws IOException {
        String csv = buildCsv(readings);

        String fileName = "noisemap_export_"
                + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date())
                + ".csv";

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
            values.put(MediaStore.Downloads.MIME_TYPE, "text/csv");
            values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/NoiseMap");

            ContentResolver resolver = context.getContentResolver();
            Uri fileUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (fileUri == null) {
                throw new IOException("Couldn't create the file in Downloads");
            }

            try (OutputStream out = resolver.openOutputStream(fileUri)) {
                if (out == null) {
                    throw new IOException("Couldn't open the file for writing");
                }
                out.write(csv.getBytes(StandardCharsets.UTF_8));
            }
            return "Downloads/NoiseMap/" + fileName;

        } else {
            File folder = new File(context.getExternalFilesDir(null), "NoiseMap");
            if (!folder.exists() && !folder.mkdirs()) {
                throw new IOException("Couldn't create the NoiseMap folder");
            }

            File file = new File(folder, fileName);
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(csv.getBytes(StandardCharsets.UTF_8));
            }
            return file.getAbsolutePath();
        }
    }

    /**
     * Turns the list of readings into CSV text: one header row, then one
     * row per reading.
     */
    private static String buildCsv(List<Reading> readings) {
        StringBuilder csv = new StringBuilder();
        csv.append("Timestamp,dB,Category,Location,Latitude,Longitude,Synced to cloud\n");

        for (Reading reading : readings) {
            csv.append(escape(reading.timestamp)).append(",");
            csv.append(String.format(Locale.US, "%.1f", reading.dbValue)).append(",");
            csv.append(escape(reading.category)).append(",");
            csv.append(escape(reading.location)).append(",");
            csv.append(reading.latitude != null ? String.valueOf(reading.latitude) : "").append(",");
            csv.append(reading.longitude != null ? String.valueOf(reading.longitude) : "").append(",");
            csv.append(reading.synced ? "yes" : "no").append("\n");
        }
        return csv.toString();
    }

    /**
     * Wraps a text value in quotes so commas inside it don't break the
     * columns. Without this, a location like "Koramangala, Bengaluru"
     * would be split into two columns by Excel.
     */
    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
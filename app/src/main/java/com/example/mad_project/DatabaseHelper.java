package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.content.ContentValues;
import android.content.SharedPreferences;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * DatabaseHelper manages our local SQLite database — the "SQLite Offline
 * Storage" part of the app flow diagram.
 *
 * Every reading is ALWAYS saved here first, whether or not there's
 * internet. A separate class (SyncManager) uploads unsynced readings to
 * the cloud later, only when internet is available.
 *
 * You normally create one DatabaseHelper per Activity:
 * `new DatabaseHelper(this)`.
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "noisemap.db";

    // Version 2 added: uuid, latitude, longitude, created_at, synced.
    private static final int DATABASE_VERSION = 4;

    private static final String TABLE_READINGS = "readings";
    private static final String COLUMN_ID = "id";
    private static final String COLUMN_DB_VALUE = "db_value";   // kept for migration
    private static final String COLUMN_RMS_VALUE = "rms_value"; // new: raw amplitude
    private static final String COLUMN_CATEGORY = "category";
    private static final String COLUMN_LOCATION = "location";
    private static final String COLUMN_TIMESTAMP = "timestamp";
    private static final String COLUMN_UUID = "uuid";
    private static final String COLUMN_LATITUDE = "latitude";
    private static final String COLUMN_LONGITUDE = "longitude";
    private static final String COLUMN_CREATED_AT = "created_at";
    private static final String COLUMN_SYNCED = "synced";
    private static final String COLUMN_USERNAME = "username";

    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    /**
     * Runs ONE TIME, the first time the app needs the database.
     */
    @Override
    public void onCreate(SQLiteDatabase db) {
        String createTableQuery = "CREATE TABLE " + TABLE_READINGS + " (" +
                COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COLUMN_DB_VALUE + " REAL, " +
                COLUMN_RMS_VALUE + " REAL DEFAULT 0, " +
                COLUMN_CATEGORY + " TEXT, " +
                COLUMN_LOCATION + " TEXT, " +
                COLUMN_TIMESTAMP + " TEXT, " +
                COLUMN_UUID + " TEXT, " +
                COLUMN_LATITUDE + " REAL, " +
                COLUMN_LONGITUDE + " REAL, " +
                COLUMN_CREATED_AT + " INTEGER DEFAULT 0, " +
                COLUMN_SYNCED + " INTEGER DEFAULT 0, " +
                COLUMN_USERNAME + " TEXT DEFAULT 'guest')";
        db.execSQL(createTableQuery);
    }

    /**
     * Runs when DATABASE_VERSION goes up. Instead of deleting the table
     * (which would erase the user's readings), we just ADD the new columns.
     * Old readings keep their data; they simply have no coordinates, so
     * they're never uploaded to the cloud.
     */
    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE " + TABLE_READINGS + " ADD COLUMN " + COLUMN_UUID + " TEXT");
            db.execSQL("ALTER TABLE " + TABLE_READINGS + " ADD COLUMN " + COLUMN_LATITUDE + " REAL");
            db.execSQL("ALTER TABLE " + TABLE_READINGS + " ADD COLUMN " + COLUMN_LONGITUDE + " REAL");
            db.execSQL("ALTER TABLE " + TABLE_READINGS + " ADD COLUMN " + COLUMN_CREATED_AT + " INTEGER DEFAULT 0");
            db.execSQL("ALTER TABLE " + TABLE_READINGS + " ADD COLUMN " + COLUMN_SYNCED + " INTEGER DEFAULT 0");
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE " + TABLE_READINGS + " ADD COLUMN " + COLUMN_USERNAME + " TEXT DEFAULT 'guest'");
        }
        if (oldVersion < 4) {
            // Raw RMS amplitude. Old readings default to 0 (no RMS stored).
            db.execSQL("ALTER TABLE " + TABLE_READINGS + " ADD COLUMN " + COLUMN_RMS_VALUE + " REAL DEFAULT 0");
        }
    }

    /**
     * Saves one new reading. latitude/longitude may be null if the GPS
     * couldn't give us a position — the reading is still saved locally.
     */
    public void insertReading(double dbValue, double rmsValue, String category, String location,
                              Double latitude, Double longitude, String username) {
        SQLiteDatabase db = this.getWritableDatabase();

        long now = System.currentTimeMillis();
        String timestamp = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
                .format(new Date(now));

        ContentValues values = new ContentValues();
        values.put(COLUMN_DB_VALUE, dbValue);
        values.put(COLUMN_RMS_VALUE, rmsValue);
        values.put(COLUMN_CATEGORY, category);
        values.put(COLUMN_LOCATION, location);
        values.put(COLUMN_TIMESTAMP, timestamp);
        values.put(COLUMN_UUID, UUID.randomUUID().toString());
        values.put(COLUMN_CREATED_AT, now);
        values.put(COLUMN_SYNCED, 0);
        values.put(COLUMN_USERNAME, (username != null) ? username : "guest");

        if (latitude != null && longitude != null) {
            values.put(COLUMN_LATITUDE, latitude);
            values.put(COLUMN_LONGITUDE, longitude);
        } else {
            values.putNull(COLUMN_LATITUDE);
            values.putNull(COLUMN_LONGITUDE);
        }

        db.insert(TABLE_READINGS, null, values);
        db.close();
    }

    /**
     * Returns every saved reading, newest first.
     */
    /**
     * Returns every reading saved by this username, newest first.
     * Guests see readings saved under "guest".
     */
    public List<Reading> getAllReadings(String username) {
        String where = COLUMN_USERNAME + " = ?";
        return queryReadings(where, new String[]{username != null ? username : "guest"}, COLUMN_ID + " DESC");
    }

    /**
     * Returns readings that still need uploading: not synced yet AND with
     * GPS coordinates (the cloud map needs to know where a reading is).
     * Oldest first, so they reach the cloud in the order they were taken.
     */
    public List<Reading> getUnsyncedReadings(String username) {
        String where = COLUMN_SYNCED + " = 0 AND " + COLUMN_LATITUDE + " IS NOT NULL AND "
                + COLUMN_UUID + " IS NOT NULL AND " + COLUMN_USERNAME + " = ?";
        return queryReadings(where, new String[]{username != null ? username : "guest"}, COLUMN_ID + " ASC");
    }

    /**
     * Marks a reading as uploaded, so we never send it twice.
     */
    public void markReadingSynced(int readingId) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_SYNCED, 1);
        db.update(TABLE_READINGS, values, COLUMN_ID + " = ?", new String[]{String.valueOf(readingId)});
        db.close();
    }

    /**
     * Returns the most recently saved reading, or null if there are none yet.
     */
    public Reading getLatestReading(String username) {
        List<Reading> all = getAllReadings(username);
        if (all.isEmpty()) {
            return null;
        }
        return all.get(0);
    }

    // ---------------------------------------------------------------------
    // Shared helper: runs a SELECT and turns each row into a Reading object.
    // ---------------------------------------------------------------------
    private List<Reading> queryReadings(String where, String[] whereArgs, String orderBy) {
        List<Reading> readingList = new ArrayList<>();

        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_READINGS, null, where, whereArgs, null, null, orderBy);

        if (cursor.moveToFirst()) {
            do {
                Reading reading = new Reading();
                reading.id = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_ID));
                reading.dbValue = cursor.getDouble(cursor.getColumnIndexOrThrow(COLUMN_DB_VALUE));
                int rmsIndex = cursor.getColumnIndex(COLUMN_RMS_VALUE);
                reading.rmsValue = (rmsIndex >= 0 && !cursor.isNull(rmsIndex))
                        ? cursor.getDouble(rmsIndex) : 0;
                reading.category = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_CATEGORY));
                reading.location = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_LOCATION));
                reading.timestamp = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TIMESTAMP));
                reading.uuid = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_UUID));
                reading.createdAtMillis = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_CREATED_AT));
                reading.synced = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_SYNCED)) == 1;
                int userIndex = cursor.getColumnIndex(COLUMN_USERNAME);
                if (userIndex >= 0) {
                    reading.username = cursor.getString(userIndex);
                }

                // Latitude/longitude can be NULL in the database, so check first.
                int latIndex = cursor.getColumnIndexOrThrow(COLUMN_LATITUDE);
                int lngIndex = cursor.getColumnIndexOrThrow(COLUMN_LONGITUDE);
                if (!cursor.isNull(latIndex) && !cursor.isNull(lngIndex)) {
                    reading.latitude = cursor.getDouble(latIndex);
                    reading.longitude = cursor.getDouble(lngIndex);
                }

                readingList.add(reading);
            } while (cursor.moveToNext());
        }
        cursor.close();
        db.close();

        return readingList;
    }
}
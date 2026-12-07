package com.example.mad_project;
// Package name matches your project (com.example.mad_project).

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;

import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Polygon;
import com.google.android.gms.maps.model.PolygonOptions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * HeatmapHelper draws the noise heatmap as a grid of HEXAGONS on a Google Map.
 *
 * Both the small preview on the home screen and the full map screen use this
 * same class, so they always show the same data the same way.
 *
 * How it works, step by step:
 *   1. load()   downloads readings from the cloud (CloudReadingsClient). If that
 *               fails it falls back to this user's own readings from SQLite.
 *   2. Each reading's raw RMS is converted into dB using the VIEWER's own
 *      calibration, so the numbers match THEIR phone's silence level.
 *   3. render() drops every reading into a hexagon cell. All readings that land
 *      in the same cell (the same REAL-WORLD region) are AVERAGED into one dB value.
 *   4. Each cell is drawn as a hexagon polygon:
 *        - COLOUR  = the average dB   (green = quiet ... red = loud)
 *        - OPACITY = fixed alpha of 0.4
 *
 * IMPORTANT: each hexagon covers a FIXED real-world area (hexRadiusMeters,
 * set once in the constructor) — NOT a fixed size on screen. So a reading
 * always belongs to the same region, and its average never changes just
 * because you zoomed in or out. Zooming only makes the same hexagons look
 * bigger or smaller on screen, exactly like any other map overlay — it
 * never reshuffles which readings are grouped together.
 *
 * Why not Google's Heatmap Utility? It only draws blurry circles — it can't
 * draw hexagons. So we draw the hexagons ourselves as Polygons, which the
 * normal Maps SDK already supports.
 */
public class HeatmapHelper {

    private static final String KEY_REFERENCE_RMS = "reference_rms";
    private static final float DEFAULT_REFERENCE_RMS = 1f; // used if the user never calibrated

    // The colour scale, tuned for the 0-35 dB range most readings fall in.
    // At or below GREEN_DB a hexagon is fully blue (very quiet); at or above
    // RED_DB it is fully red (loud); it blends through green and yellow/orange
    // in between so that small dB differences within this narrow band are
    // still visually distinguishable.
    private static final double GREEN_DB = 0;
    private static final double RED_DB = 80;

    private static final double EARTH_RADIUS_METERS = 6378137.0;
    private static final double MAX_MERCATOR = Math.PI * EARTH_RADIUS_METERS; // edge of the map

    /**
     * Called (on the main thread) once the readings are loaded and drawn.
     *   readingCount — how many readings are on the map
     *   sourceLabel  — "cloud" or "this phone only"
     *   errorMessage — null normally; if the cloud download failed and we fell
     *                  back to local data, this says why
     */
    public interface OnLoadedListener {
        void onLoaded(int readingCount, String sourceLabel, String errorMessage);
    }

    /** One reading, already converted to dB and to map coordinates. */
    private static class Point {
        double db;
        double mercatorX;
        double mercatorY;
    }

    /** One hexagon: the running total of the readings that fall inside it. */
    private static class Cell {
        int q;
        int r;
        double dbSum;
        int count;
    }

    /** What we remember about a drawn hexagon, so tapping it can show details. */
    private static class CellInfo {
        final double averageDb;
        final int count;

        CellInfo(double averageDb, int count) {
            this.averageDb = averageDb;
            this.count = count;
        }
    }

    private final Context context;
    private final GoogleMap map;
    private final DatabaseHelper databaseHelper;
    private final double hexRadiusMeters;
    private final boolean interactive;

    private List<Point> points = new ArrayList<>();
    private final List<Polygon> polygons = new ArrayList<>();

    private int latestRequestId = 0; // if a newer load starts, older answers are ignored
    private boolean released = false;

    /**
     * @param hexRadiusMeters how big each hexagon's REAL-WORLD region is
     *                        (centre to corner, in metres) — e.g. 150 for a
     *                        tight neighbourhood-level grid, 400-500 for a
     *                        wider city-level grid. This never changes with
     *                        zoom, so the same reading always lands in the
     *                        same region.
     * @param interactive     true = tapping a hexagon shows its average and
     *                        reading count (full map). false = hexagons
     *                        ignore taps (preview).
     */
    public HeatmapHelper(Context context, GoogleMap map, double hexRadiusMeters, boolean interactive) {
        this.context = context;
        this.map = map;
        this.hexRadiusMeters = hexRadiusMeters;
        this.interactive = interactive;
        this.databaseHelper = new DatabaseHelper(context);

        if (interactive) {
            map.setOnPolygonClickListener(polygon -> {
                Object tag = polygon.getTag();
                if (tag instanceof CellInfo) {
                    CellInfo info = (CellInfo) tag;
                    String readings = (info.count == 1) ? "1 reading" : info.count + " readings";
                    Toast.makeText(context,
                            String.format(Locale.US, "%.0f dB average · %s here", info.averageDb, readings),
                            Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    /** True if the current user has done a calibration. */
    public static boolean isViewerCalibrated(Context context) {
        SharedPreferences prefs = UserPrefs.get(context, new AuthManager(context).getActiveUsername());
        return prefs.contains(KEY_REFERENCE_RMS);
    }

    // =====================================================================
    //  LOADING
    // =====================================================================

    /**
     * Loads readings taken at or after sinceMillis (0 = all) and draws them.
     */
    public void load(long sinceMillis, OnLoadedListener listener) {
        final int requestId = ++latestRequestId;

        CloudReadingsClient.fetchReadings(sinceMillis, new CloudReadingsClient.OnReadingsListener() {
            @Override
            public void onSuccess(List<Reading> cloudReadings) {
                if (released || requestId != latestRequestId) {
                    return;
                }

                // Cloud readings + this user's readings still waiting to upload,
                // so a reading you just recorded shows up straight away.
                List<Reading> all = new ArrayList<>(cloudReadings);
                String username = new AuthManager(context).getActiveUsername();
                for (Reading pending : databaseHelper.getUnsyncedReadings(username)) {
                    if (pending.createdAtMillis >= sinceMillis) {
                        all.add(pending);
                    }
                }

                points = toPoints(all);
                render();
                listener.onLoaded(points.size(), "cloud", null);
            }

            @Override
            public void onFailure(String message) {
                if (released || requestId != latestRequestId) {
                    return;
                }

                points = toPoints(readingsFromThisPhone(sinceMillis));
                render();
                listener.onLoaded(points.size(), "this phone only", message);
            }
        });
    }

    /**
     * Call from the Activity's onDestroy() so late answers are ignored.
     */
    public void release() {
        released = true;
        clearPolygons();
    }

    /**
     * Every reading saved on this phone, for the current user, that has a GPS
     * position and falls inside the chosen time range.
     */
    private List<Reading> readingsFromThisPhone(long sinceMillis) {
        String username = new AuthManager(context).getActiveUsername();

        List<Reading> result = new ArrayList<>();
        for (Reading reading : databaseHelper.getAllReadings(username)) {
            if (reading.latitude != null && reading.createdAtMillis >= sinceMillis) {
                result.add(reading);
            }
        }
        return result;
    }

    // =====================================================================
    //  READING -> dB -> MAP COORDINATES
    // =====================================================================

    /**
     * Converts readings to dB using the VIEWER's own calibration, and works
     * out each one's position on the flat (Mercator) map.
     */
    private List<Point> toPoints(List<Reading> readings) {
        // The viewer's own silence level, saved when THEY calibrated.
        SharedPreferences prefs = UserPrefs.get(context, new AuthManager(context).getActiveUsername());
        float referenceRms = prefs.getFloat(KEY_REFERENCE_RMS, DEFAULT_REFERENCE_RMS);

        List<Point> result = new ArrayList<>();
        for (Reading reading : readings) {
            if (reading.latitude == null || reading.longitude == null) {
                continue;
            }
            if (reading.latitude < -90 || reading.latitude > 90
                    || reading.longitude < -180 || reading.longitude > 180) {
                continue;
            }

            Point point = new Point();
            point.db = toDb(reading, referenceRms);
            point.mercatorX = lngToMercatorX(reading.longitude);
            point.mercatorY = latToMercatorY(reading.latitude);
            result.add(point);
        }
        return result;
    }

    /**
     * Turns one stored reading into a dB value using the viewer's calibration:
     *
     *     dB = 20 * log10(rms / referenceRms)     (never below 0)
     *
     * Readings saved before we started storing RMS only have a dB value, which
     * is already in dB, so it's used as it is.
     */
    private double toDb(Reading reading, float referenceRms) {
        if (reading.rmsValue > 0) {
            double safeRms = Math.max(reading.rmsValue, 1);
            double safeReference = Math.max(referenceRms, 1);
            return Math.max(20 * Math.log10(safeRms / safeReference), 0);
        }
        return reading.dbValue;
    }

    // =====================================================================
    //  DRAWING THE HEXAGONS
    // =====================================================================

    /**
     * Averages the readings into hexagon cells and draws every cell.
     * Safe to call any time; it redraws from scratch.
     */
    public void render() {
        if (released) {
            return;
        }

        clearPolygons();
        if (points.isEmpty()) {
            return;
        }

        // Fixed real-world size — the same for every render, regardless of zoom.
        double size = hexRadiusMeters;

        // Put every reading into its hexagon and add up its dB.
        Map<Long, Cell> cells = new HashMap<>();
        for (Point point : points) {
            int[] cellCoordinates = pointToHex(point.mercatorX, point.mercatorY, size);
            long key = ((long) cellCoordinates[0] << 32) | (cellCoordinates[1] & 0xFFFFFFFFL);

            Cell cell = cells.get(key);
            if (cell == null) {
                cell = new Cell();
                cell.q = cellCoordinates[0];
                cell.r = cellCoordinates[1];
                cells.put(key, cell);
            }
            cell.dbSum += point.db;
            cell.count++;
        }

        // Draw one hexagon per cell, coloured by that cell's AVERAGE dB.
        for (Cell cell : cells.values()) {
            drawHexagon(cell, size);
        }
    }

    private void drawHexagon(Cell cell, double size) {
        double averageDb = cell.dbSum / cell.count;

        // The centre of this hexagon on the flat map.
        double centerX = size * Math.sqrt(3) * (cell.q + cell.r / 2.0);
        double centerY = size * 1.5 * cell.r;

        // Its 6 corners (a "pointy-top" hexagon: one corner points up).
        List<LatLng> corners = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            double angle = Math.toRadians(60 * i - 30);
            double cornerX = centerX + size * Math.cos(angle);
            double cornerY = centerY + size * Math.sin(angle);
            corners.add(mercatorToLatLng(cornerX, cornerY));
        }

        int baseColor = colorForDb(averageDb);
        int fillColor = ColorUtils.setAlphaComponent(baseColor, Math.round(0.7f * 255));

        Polygon polygon = map.addPolygon(new PolygonOptions()
                .addAll(corners)
                .fillColor(fillColor)
                .strokeColor(baseColor)
                .strokeWidth(1.5f)
                .clickable(interactive));
        polygon.setTag(new CellInfo(averageDb, cell.count));
        polygons.add(polygon);
    }

    private void clearPolygons() {
        for (Polygon polygon : polygons) {
            polygon.remove();
        }
        polygons.clear();
    }

    /**
     * Blue (quiet) -> green -> yellow -> red (loud), using the GREEN_DB /
     * RED_DB limits at the top of this file. Same colours as the legend bar.
     *
     * Four stops instead of three because the real data range (0-35 dB) is
     * narrow: a 3-stop green->yellow->red scale compresses most real-world
     * readings into "shades of green", which makes quiet areas hard to tell
     * apart. Splitting the range into three segments instead of two roughly
     * doubles the colour resolution per dB.
     */
    private int colorForDb(double db) {
        double t = (db - GREEN_DB) / (RED_DB - GREEN_DB);
        t = Math.max(0, Math.min(1, t));

        int blue = Color.parseColor("#2979FF");
        int green = Color.parseColor("#00C853");
        int yellow = Color.parseColor("#FFEB3B");
        int red = Color.parseColor("#F44336");

        if (t < 1.0 / 3.0) {
            return ColorUtils.blendARGB(blue, green, (float) (t * 3));
        } else if (t < 2.0 / 3.0) {
            return ColorUtils.blendARGB(green, yellow, (float) ((t - 1.0 / 3.0) * 3));
        }
        return ColorUtils.blendARGB(yellow, red, (float) ((t - 2.0 / 3.0) * 3));
    }

    // =====================================================================
    //  HEXAGON GRID MATHS
    //
    //  We do the grid in "Mercator" units (metres on the flat map). That is
    //  the same flattening Google Maps uses, so hexagons come out regular
    //  and the same size everywhere on screen.
    // =====================================================================

    /**
     * Finds which hexagon a point falls in. The answer is the hexagon's
     * (q, r) grid position. Hexagons are "pointy-top" with the given size
     * (centre to corner).
     */
    private static int[] pointToHex(double x, double y, double size) {
        // Turn the point into fractional hex grid coordinates...
        double q = (Math.sqrt(3) / 3.0 * x - 1.0 / 3.0 * y) / size;
        double r = (2.0 / 3.0 * y) / size;

        // ...then round to the nearest whole hexagon ("cube rounding": a
        // hexagon grid has three axes, and rounding all three then fixing
        // the one that drifted the most gives the right hexagon).
        double cubeX = q;
        double cubeZ = r;
        double cubeY = -cubeX - cubeZ;

        long roundedX = Math.round(cubeX);
        long roundedY = Math.round(cubeY);
        long roundedZ = Math.round(cubeZ);

        double diffX = Math.abs(roundedX - cubeX);
        double diffY = Math.abs(roundedY - cubeY);
        double diffZ = Math.abs(roundedZ - cubeZ);

        if (diffX > diffY && diffX > diffZ) {
            roundedX = -roundedY - roundedZ;
        } else if (diffY > diffZ) {
            roundedY = -roundedX - roundedZ;
        } else {
            roundedZ = -roundedX - roundedY;
        }

        return new int[]{(int) roundedX, (int) roundedZ};
    }

    private static double lngToMercatorX(double longitude) {
        return Math.toRadians(longitude) * EARTH_RADIUS_METERS;
    }

    private static double latToMercatorY(double latitude) {
        // The flat map can't show the very poles, so keep latitude in range.
        double clamped = Math.max(-85.0, Math.min(85.0, latitude));
        return Math.log(Math.tan(Math.PI / 4 + Math.toRadians(clamped) / 2)) * EARTH_RADIUS_METERS;
    }

    private static LatLng mercatorToLatLng(double x, double y) {
        // A hexagon next to the edge of the map would have a corner past the
        // edge, which would wrap around to the other side of the world and
        // stretch the hexagon across the whole map. Keeping every corner just
        // inside the edge avoids that.
        double limit = MAX_MERCATOR * 0.99999;
        double safeX = Math.max(-limit, Math.min(limit, x));
        double safeY = Math.max(-limit, Math.min(limit, y));

        double longitude = Math.toDegrees(safeX / EARTH_RADIUS_METERS);
        double latitude = Math.toDegrees(2 * Math.atan(Math.exp(safeY / EARTH_RADIUS_METERS)) - Math.PI / 2);
        return new LatLng(latitude, longitude);
    }
}
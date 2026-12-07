package com.example.mad_project;
// Package name matches your project (com.example.mad_project).

import android.Manifest;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.model.Circle;
import com.google.android.gms.maps.model.CircleOptions;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;

import java.util.Locale;

/**
 * MainActivity = the Home Dashboard screen.
 *
 * It extends BaseActivity, so it automatically gets the sliding profile
 * drawer (☰) and the shared bottom navigation bar.
 *
 * What this screen does:
 *   1. Asks for location permission, then uses the GPS (via LocationHelper)
 *      to show where the user is.
 *   2. Shows a small Google Map preview centred on the user with a fixed
 *      10 km circle, and the last 7 days of noise readings drawn on it
 *      as a hexagon heatmap (HeatmapHelper).
 *      The preview can't be moved or zoomed. Tapping it opens the full
 *      heatmap screen (MapActivity).
 *   3. Shows the user's most recent reading in the "Last Recorded" card.
 *   4. Opens RecordingActivity when "Start Recording" is tapped — but only
 *      for logged-in users. Guests get a message instead.
 */
public class MainActivity extends BaseActivity implements OnMapReadyCallback {

    private static final int LOCATION_PERMISSION_REQUEST_CODE = 300;

    // The preview always shows a 10 km circle around the user.
    private static final double PREVIEW_RADIUS_METERS = 10_000;

    // The preview heatmap shows the last 7 days (the "week" period).
    private static final long WEEK_MILLIS = 7L * 24 * 60 * 60 * 1000;

    // --- Views ---
    private TextView tvLocationHeader;
    private TextView tvCurrentCoordinates;
    private TextView tvLastRecordedValue;
    private TextView tvLastRecordedLevel;
    private TextView tvPreviewStatus;
    private Button btnStartRecording;
    private TextView btnMenu;
    private LinearLayout cardLocation;
    private MapView mapPreview;

    // --- Helpers ---
    private DatabaseHelper databaseHelper;
    private LocationHelper locationHelper;
    private SyncManager syncManager;
    private AuthManager authManager;

    // --- Map + location state ---
    private GoogleMap googleMap;          // available once onMapReady() runs
    private HeatmapHelper heatmapHelper;  // draws the heatmap on googleMap
    private LatLng currentLatLng;         // available once the GPS answers
    private Marker locationMarker;
    private Circle radiusCircle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        databaseHelper = new DatabaseHelper(this);
        locationHelper = new LocationHelper(this);
        syncManager = new SyncManager(this);
        authManager = new AuthManager(this);

        findViews();
        setupClickListeners();

        // A MapView must be told about the Activity's lifecycle. This is the
        // first of several calls (see onStart, onResume, ... at the bottom).
        mapPreview.onCreate(savedInstanceState);
        mapPreview.getMapAsync(this); // onMapReady() runs once the map has loaded

        // "home" tells the shared nav bar to highlight the Home tab.
        setupBottomNav("home");

        requestLocation();
    }

    private void findViews() {
        tvLocationHeader = findViewById(R.id.tvLocationHeader);
        tvCurrentCoordinates = findViewById(R.id.tvCurrentCoordinates);
        tvLastRecordedValue = findViewById(R.id.tvLastRecordedValue);
        tvLastRecordedLevel = findViewById(R.id.tvLastRecordedLevel);
        tvPreviewStatus = findViewById(R.id.tvPreviewStatus);
        btnStartRecording = findViewById(R.id.btnStartRecording);
        btnMenu = findViewById(R.id.btnMenu);
        cardLocation = findViewById(R.id.cardLocation);
        mapPreview = findViewById(R.id.mapPreview);
    }

    private void setupClickListeners() {
        // Guests can't record. We only DIM the button — we don't disable it.
        // (A disabled button ignores taps completely, so the message below
        // would never show.)
        btnStartRecording.setAlpha(authManager.isLoggedIn() ? 1.0f : 0.5f);

        btnStartRecording.setOnClickListener(v -> {
            if (authManager.isLoggedIn()) {
                startActivity(new Intent(MainActivity.this, RecordingActivity.class));
            } else {
                Toast.makeText(this,
                        "Guests can only view the heatmap. Please log in to record readings.",
                        Toast.LENGTH_LONG).show();
            }
        });

        btnMenu.setOnClickListener(v -> openProfileDrawer());

        // Tapping the location card asks the GPS for a fresh position.
        cardLocation.setOnClickListener(v -> requestLocation());
    }

    // =====================================================================
    //  GPS LOCATION
    // =====================================================================

    private void requestLocation() {
        if (LocationHelper.hasLocationPermission(this)) {
            fetchLocation();
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    LOCATION_PERMISSION_REQUEST_CODE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
            if (LocationHelper.hasLocationPermission(this)) {
                fetchLocation();
            } else {
                tvLocationHeader.setText("Location unavailable");
                tvCurrentCoordinates.setText("Location permission was denied");
                Toast.makeText(this, "Allow location access to see where you are", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void fetchLocation() {
        tvLocationHeader.setText("Locating...");

        locationHelper.fetchCurrentLocation(new LocationHelper.OnLocationResultListener() {
            @Override
            public void onSuccess(double latitude, double longitude, String placeName) {
                tvLocationHeader.setText(placeName);
                tvCurrentCoordinates.setText(formatCoordinates(latitude, longitude));

                currentLatLng = new LatLng(latitude, longitude);
                updatePreviewLocation();
            }

            @Override
            public void onFailure(String message) {
                tvLocationHeader.setText("Location unavailable");
                tvCurrentCoordinates.setText(message);
            }
        });
    }

    /**
     * Turns 12.9352, 77.6245 into "12.9352° N, 77.6245° E".
     */
    private String formatCoordinates(double latitude, double longitude) {
        String northSouth = (latitude >= 0) ? "N" : "S";
        String eastWest = (longitude >= 0) ? "E" : "W";
        return String.format(Locale.US, "%.4f° %s, %.4f° %s",
                Math.abs(latitude), northSouth, Math.abs(longitude), eastWest);
    }

    // =====================================================================
    //  HEATMAP PREVIEW
    // =====================================================================

    /**
     * Called by Google Maps once the map has finished loading.
     */
    @Override
    public void onMapReady(GoogleMap map) {
        googleMap = map;

        // It's only a preview: switch off panning, zooming, rotating and the
        // little toolbar. That also stops it "stealing" scrolls from the page.
        googleMap.getUiSettings().setAllGesturesEnabled(false);
        googleMap.getUiSettings().setZoomControlsEnabled(false);
        googleMap.getUiSettings().setMapToolbarEnabled(false);
        googleMap.getUiSettings().setMyLocationButtonEnabled(false);

        // Tapping the map (or its marker) opens the full heatmap screen.
        googleMap.setOnMapClickListener(latLng -> openFullMap());
        googleMap.setOnMarkerClickListener(marker -> {
            openFullMap();
            return true;
        });

        // 150 = each hexagon covers a fixed ~150m-radius real-world region
        // (same region no matter how far you zoom in/out);
        // false = the preview's hexagons ignore taps (the map itself opens MapActivity).
        heatmapHelper = new HeatmapHelper(this, googleMap, 150, false);
        loadPreviewHeatmap();

        // If the GPS answered before the map was ready, place it now.
        updatePreviewLocation();
    }

    private void openFullMap() {
        startActivity(new Intent(MainActivity.this, MapActivity.class));
    }

    /**
     * Downloads the readings and draws them on the preview.
     */
    private void loadPreviewHeatmap() {
        if (heatmapHelper == null) {
            return; // the map isn't ready yet — onMapReady() will call this
        }

        tvPreviewStatus.setText("Loading heatmap...");

        // Only readings from the last 7 days.
        long since = System.currentTimeMillis() - WEEK_MILLIS;
        heatmapHelper.load(since, (readingCount, sourceLabel, errorMessage) -> {
            String hint = " · tap the map to open the full heatmap";
            if (readingCount == 0) {
                tvPreviewStatus.setText("No readings this week" + hint);
            } else {
                tvPreviewStatus.setText(readingCount + " readings this week (" + sourceLabel + ")" + hint);
            }
        });
    }

    /**
     * Puts the marker and the 10 km circle on the user's position and zooms
     * the camera so the whole circle fits. Does nothing until BOTH the map
     * and the GPS location are ready.
     */
    private void updatePreviewLocation() {
        if (googleMap == null || currentLatLng == null) {
            return;
        }

        // We never call googleMap.clear() here — it would also wipe the
        // heatmap layer. Instead we create the marker and circle once, then
        // just move them.
        if (locationMarker == null) {
            locationMarker = googleMap.addMarker(new MarkerOptions()
                    .position(currentLatLng)
                    .title("You are here"));
        } else {
            locationMarker.setPosition(currentLatLng);
        }

        if (radiusCircle == null) {
            int purple = ContextCompat.getColor(this, R.color.primary_purple);
            radiusCircle = googleMap.addCircle(new CircleOptions()
                    .center(currentLatLng)
                    .radius(PREVIEW_RADIUS_METERS)
                    .strokeColor(purple)
                    .strokeWidth(3f)); // outline only, so the heatmap stays visible
        } else {
            radiusCircle.setCenter(currentLatLng);
        }

        // A box that just fits the circle:
        //   1 degree of latitude is always about 111,320 metres.
        //   1 degree of longitude gets shorter further from the equator.
        double latOffset = PREVIEW_RADIUS_METERS / 111320.0;
        double lngOffset = PREVIEW_RADIUS_METERS
                / (111320.0 * Math.cos(Math.toRadians(currentLatLng.latitude)));

        LatLngBounds bounds = new LatLngBounds(
                new LatLng(currentLatLng.latitude - latOffset, currentLatLng.longitude - lngOffset),
                new LatLng(currentLatLng.latitude + latOffset, currentLatLng.longitude + lngOffset));

        // We give the map's size explicitly so this also works if the map
        // hasn't finished being laid out on screen yet.
        float density = getResources().getDisplayMetrics().density;
        int width = (mapPreview.getWidth() > 0)
                ? mapPreview.getWidth()
                : getResources().getDisplayMetrics().widthPixels;
        int height = (mapPreview.getHeight() > 0)
                ? mapPreview.getHeight()
                : (int) (220 * density);

        googleMap.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, width, height, 20));
        // No need to redraw the heatmap here — hexagon regions are a fixed
        // real-world size, so zooming the camera never changes them.
    }

    // =====================================================================
    //  LAST RECORDED READING (from SQLite)
    // =====================================================================

    private void loadLastRecordedData() {
        Reading latest = databaseHelper.getLatestReading(authManager.getActiveUsername());

        if (latest == null) {
            tvLastRecordedValue.setText("No readings yet");
            tvLastRecordedLevel.setText("");
        } else {
            tvLastRecordedValue.setText(String.format("%.0f dB(A)", latest.dbValue));
            tvLastRecordedLevel.setText(getNoiseLevelLabel(latest.dbValue));
        }
    }

    private String getNoiseLevelLabel(double dbValue) {
        if (dbValue < 50) {
            return "Quiet";
        } else if (dbValue < 70) {
            return "Moderate";
        } else {
            return "Loud";
        }
    }

    // =====================================================================
    //  LIFECYCLE
    //  A MapView doesn't know when the Activity starts, pauses, etc. unless
    //  we tell it — skipping these causes blank maps or crashes.
    // =====================================================================

    @Override
    protected void onStart() {
        super.onStart();
        mapPreview.onStart();

        // Upload anything still waiting in SQLite (does nothing without
        // internet or for guests), and keep listening for internet returning.
        syncManager.syncPendingReadings();
        syncManager.startWatching();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapPreview.onResume();

        // Refresh the "Last Recorded" card and the heatmap every time this
        // screen becomes visible again — e.g. right after a new recording.
        loadLastRecordedData();
        loadPreviewHeatmap();
    }

    @Override
    protected void onPause() {
        mapPreview.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        mapPreview.onStop();
        syncManager.stopWatching();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (heatmapHelper != null) {
            heatmapHelper.release();
        }
        mapPreview.onDestroy();
        super.onDestroy();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        mapPreview.onLowMemory();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        mapPreview.onSaveInstanceState(outState);
    }
}
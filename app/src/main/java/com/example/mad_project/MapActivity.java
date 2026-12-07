package com.example.mad_project;
// Package name matches your project (com.example.mad_project).

import android.Manifest;
import android.annotation.SuppressLint;
import android.location.Address;
import android.location.Geocoder;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.model.LatLng;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * MapActivity = the full "Noise Heatmap" screen.
 *
 * Shows the COMPLETE world map (zoomed out to fit the whole world; the user
 * can then pan and zoom anywhere) with the noise heatmap on top: green where
 * readings are quiet, through yellow, to red where they're loud.
 *
 * The heatmap is a grid of HEXAGONS drawn by HeatmapHelper — the same class
 * the home screen's preview uses. It downloads everyone's readings from the
 * cloud, converts them to dB using THIS viewer's own calibration, and
 * averages the readings that fall in the same hexagon.
 *
 * The Day / Week / Month filter chooses which readings are included.
 * Zoom in and the hexagons get smaller (so the averages get more local);
 * tap a hexagon to see its average dB and how many readings it holds.
 */
public class MapActivity extends BaseActivity implements OnMapReadyCallback {

    private static final int LOCATION_PERMISSION_REQUEST_CODE = 301;

    // The three time periods. Readings inside the chosen period that land in the
    // same hexagon are averaged together.
    private static final String[] TIME_RANGE_LABELS = {
            "Day (last 24 hours)", "Week (last 7 days)", "Month (last 30 days)"};
    private static final int DEFAULT_PERIOD_INDEX = 1; // Week — same as the home preview
    private static final long ONE_DAY_MILLIS = 24L * 60 * 60 * 1000;

    private TextView btnMenu;
    private TextView btnRefreshHeatmap;
    private TextView tvHeatmapStatus;
    private Spinner spinnerTimeRange;
    private MapView mapWorld;
    private EditText etSearchLocation;

    private GoogleMap googleMap;
    private HeatmapHelper heatmapHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_map);

        btnMenu = findViewById(R.id.btnMenu);
        btnRefreshHeatmap = findViewById(R.id.btnRefreshHeatmap);
        tvHeatmapStatus = findViewById(R.id.tvHeatmapStatus);
        spinnerTimeRange = findViewById(R.id.spinnerTimeRange);
        mapWorld = findViewById(R.id.mapWorld);
        etSearchLocation = findViewById(R.id.etSearchLocation);

        btnMenu.setOnClickListener(v -> openProfileDrawer());
        btnRefreshHeatmap.setOnClickListener(v -> loadHeatmap());
        setupSearchBar();

        // "map" tells the shared nav bar to highlight the Map tab.
        setupBottomNav("map");

        setupTimeRangeSpinner();

        // A MapView must be told about the Activity's lifecycle (see the
        // methods at the bottom of this file).
        mapWorld.onCreate(savedInstanceState);
        mapWorld.getMapAsync(this); // onMapReady() runs once the map has loaded
    }

    @Override
    public void onMapReady(GoogleMap map) {
        googleMap = map;

        googleMap.getUiSettings().setZoomControlsEnabled(true);
        googleMap.getUiSettings().setCompassEnabled(true);

        showWholeWorld();
        enableMyLocationIfAllowed();

        // 150 = each hexagon covers a fixed ~150m-radius real-world region
        // (same regions as the home screen preview, and unaffected by zoom);
        // true = tapping a hexagon shows its details.
        heatmapHelper = new HeatmapHelper(this, googleMap, 150, true);
        loadHeatmap(); // the map is ready, so we can finally draw on it
    }

    // =====================================================================
    //  HEATMAP
    // =====================================================================

    private void loadHeatmap() {
        if (heatmapHelper == null) {
            return; // the spinner fires once at startup, before the map exists
        }

        tvHeatmapStatus.setText("Loading readings...");

        heatmapHelper.load(getSinceMillis(), (readingCount, sourceLabel, errorMessage) -> {
            if (readingCount == 0) {
                tvHeatmapStatus.setText("No readings for this period");
            } else {
                String status = readingCount + " readings (" + sourceLabel + ") · tap a hexagon";
                // dB is worked out from YOUR calibration, so without one the
                // numbers are only rough.
                if (!HeatmapHelper.isViewerCalibrated(this)) {
                    status += " · calibrate for accurate dB";
                }
                tvHeatmapStatus.setText(status);
            }

            // errorMessage is only set if the cloud failed and we fell back
            // to this phone's own readings.
            if (errorMessage != null) {
                Toast.makeText(this,
                        "Couldn't load cloud readings (" + errorMessage
                                + "). Showing this phone's readings.",
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void setupTimeRangeSpinner() {
        // Custom layouts instead of the Android defaults, so the text
        // colour matches the app theme (see item_spinner_selected.xml and
        // item_spinner_dropdown.xml).
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, R.layout.item_spinner_selected, TIME_RANGE_LABELS);
        adapter.setDropDownViewResource(R.layout.item_spinner_dropdown);
        spinnerTimeRange.setAdapter(adapter);
        spinnerTimeRange.setSelection(DEFAULT_PERIOD_INDEX, false); // start on Week

        spinnerTimeRange.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                loadHeatmap(); // does nothing until the map is ready
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    /**
     * Turns the selected period into a "since" time in milliseconds:
     * only readings taken at or after this moment are shown.
     */
    private long getSinceMillis() {
        int selected = spinnerTimeRange.getSelectedItemPosition();
        long now = System.currentTimeMillis();
        if (selected == 0) {
            return now - ONE_DAY_MILLIS;       // Day
        } else if (selected == 2) {
            return now - 30 * ONE_DAY_MILLIS;  // Month
        }
        return now - 7 * ONE_DAY_MILLIS;       // Week
    }

    // =====================================================================
    //  SEARCH BAR (zoom to a typed place name — no filtering of readings)
    // =====================================================================

    private void setupSearchBar() {
        etSearchLocation.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                String query = etSearchLocation.getText().toString().trim();
                if (!query.isEmpty()) {
                    searchAndZoom(query);
                }
                return true;
            }
            return false;
        });
    }

    /**
     * Geocodes a typed place name and pans/zooms the camera there.
     * Doesn't touch the heatmap data — whatever hexagons already exist for
     * the current time range will simply come into view if there's data
     * for that area.
     */
    private void searchAndZoom(String query) {
        if (googleMap == null) {
            return; // map not ready yet
        }

        new Thread(() -> {
            List<Address> results = null;
            String errorMessage = null;
            try {
                Geocoder geocoder = new Geocoder(this, Locale.getDefault());
                results = geocoder.getFromLocationName(query, 1);
            } catch (IOException e) {
                errorMessage = "Search failed — check your connection";
            }

            final List<Address> finalResults = results;
            final String finalError = errorMessage;
            runOnUiThread(() -> {
                if (finalError != null) {
                    Toast.makeText(this, finalError, Toast.LENGTH_SHORT).show();
                    return;
                }
                if (finalResults == null || finalResults.isEmpty()) {
                    Toast.makeText(this, "Place not found", Toast.LENGTH_SHORT).show();
                    return;
                }
                Address place = finalResults.get(0);
                LatLng target = new LatLng(place.getLatitude(), place.getLongitude());
                googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(target, 13f));
            });
        }).start();
    }

    // =====================================================================
    //  WORLD VIEW + MY LOCATION
    // =====================================================================

    /**
     * Zooms all the way out so the whole world fits across the screen.
     *
     * Google Maps draws the world 256 dp wide at zoom 0, and each zoom level
     * doubles that, so the zoom that makes the world exactly as wide as this
     * screen is:   zoom = log2( screenWidthInDp / 256 )
     *
     * It's also used as the MINIMUM zoom, so the user can't zoom out so far
     * that the world repeats side by side.
     */
    private void showWholeWorld() {
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        double screenWidthDp = metrics.widthPixels / metrics.density;

        float worldZoom = (float) (Math.log(screenWidthDp / 256.0) / Math.log(2));
        worldZoom = Math.max(worldZoom, 0f);

        googleMap.setMinZoomPreference(worldZoom);
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(20, 0), worldZoom));
    }

    /**
     * Turns on the blue "you are here" dot and the my-location button, but
     * only if the user has allowed location. Otherwise it asks first.
     */
    private void enableMyLocationIfAllowed() {
        if (LocationHelper.hasLocationPermission(this)) {
            turnOnMyLocationLayer();
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    LOCATION_PERMISSION_REQUEST_CODE);
        }
    }

    @SuppressLint("MissingPermission") // only called after checking the permission
    private void turnOnMyLocationLayer() {
        googleMap.setMyLocationEnabled(true);
        googleMap.getUiSettings().setMyLocationButtonEnabled(true);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
            if (LocationHelper.hasLocationPermission(this) && googleMap != null) {
                turnOnMyLocationLayer();
            } else {
                Toast.makeText(this, "Allow location access to see yourself on the map",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    // =====================================================================
    //  MAPVIEW LIFECYCLE
    //  A MapView doesn't know when the Activity starts, pauses, etc. unless
    //  we tell it — skipping these causes blank maps or crashes.
    // =====================================================================

    @Override
    protected void onStart() {
        super.onStart();
        mapWorld.onStart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapWorld.onResume();
    }

    @Override
    protected void onPause() {
        mapWorld.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        mapWorld.onStop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (heatmapHelper != null) {
            heatmapHelper.release();
        }
        mapWorld.onDestroy();
        super.onDestroy();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        mapWorld.onLowMemory();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        mapWorld.onSaveInstanceState(outState);
    }
}
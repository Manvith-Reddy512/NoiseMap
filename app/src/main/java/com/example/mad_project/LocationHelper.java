package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * LocationHelper gets the phone's current GPS position.
 *
 * It uses Google's "Fused Location Provider", which automatically picks the
 * best source (GPS satellites, Wi-Fi, mobile towers) for us — we just ask
 * "where am I?" and get back a latitude and longitude.
 *
 * It also turns those numbers into a readable place name like
 * "Koramangala, Bengaluru" using Android's built-in Geocoder
 * ("reverse geocoding").
 *
 * Keeping this in its own class means MainActivity (or any other screen)
 * can get the location in just a few lines.
 */
public class LocationHelper {

    /**
     * Whoever asks for the location provides one of these, and gets called
     * back when the answer is ready (or when something went wrong).
     */
    public interface OnLocationResultListener {
        void onSuccess(double latitude, double longitude, String placeName);

        void onFailure(String message);
    }

    private final Context context;
    private final FusedLocationProviderClient fusedLocationClient;

    public LocationHelper(Context context) {
        this.context = context;
        this.fusedLocationClient = LocationServices.getFusedLocationProviderClient(context);
    }

    /**
     * Returns true if the user has already allowed location access.
     * (The Activity is responsible for ASKING for permission — this just checks.)
     */
    public static boolean hasLocationPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Asks the phone for a fresh GPS fix, then reports it through the listener.
     */
    @SuppressLint("MissingPermission") // We check the permission ourselves just below.
    public void fetchCurrentLocation(OnLocationResultListener listener) {
        if (!hasLocationPermission(context)) {
            listener.onFailure("Location permission not granted");
            return;
        }

        CancellationTokenSource cancellationTokenSource = new CancellationTokenSource();

        fusedLocationClient
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancellationTokenSource.getToken())
                .addOnSuccessListener(location -> {
                    if (location != null) {
                        findPlaceNameAndDeliver(location, listener);
                    } else {
                        // No fresh fix available — fall back to the last known one.
                        fusedLocationClient.getLastLocation().addOnSuccessListener(lastLocation -> {
                            if (lastLocation != null) {
                                findPlaceNameAndDeliver(lastLocation, listener);
                            } else {
                                listener.onFailure("Couldn't get a location. Is GPS turned on?");
                            }
                        });
                    }
                })
                .addOnFailureListener(e ->
                        listener.onFailure("Location error: " + e.getMessage())
                );
    }

    /**
     * Looks up a readable place name for the coordinates, then calls the
     * listener. The Geocoder talks to the internet, so it runs on a
     * background thread (otherwise it could freeze the screen).
     */
    private void findPlaceNameAndDeliver(Location location, OnLocationResultListener listener) {
        final double latitude = location.getLatitude();
        final double longitude = location.getLongitude();

        new Thread(() -> {
            String placeName = null;

            try {
                if (Geocoder.isPresent()) {
                    Geocoder geocoder = new Geocoder(context, Locale.getDefault());
                    List<Address> addresses = geocoder.getFromLocation(latitude, longitude, 1);

                    if (addresses != null && !addresses.isEmpty()) {
                        placeName = buildPlaceName(addresses.get(0));
                    }
                }
            } catch (IOException e) {
                // No internet / Geocoder unavailable — we'll just show a fallback name.
            }

            final String finalPlaceName = (placeName != null) ? placeName : "Current Location";

            // We're on a background thread — hop back to the main (UI) thread
            // before telling the Activity, since it will update views.
            new Handler(Looper.getMainLooper()).post(() ->
                    listener.onSuccess(latitude, longitude, finalPlaceName)
            );
        }).start();
    }

    /**
     * Picks the most useful bits of an Address, e.g. "Koramangala, Bengaluru".
     */
    private String buildPlaceName(Address address) {
        String area = address.getSubLocality(); // neighbourhood, e.g. Koramangala
        String city = address.getLocality();    // city, e.g. Bengaluru

        if (area != null && city != null) {
            return area + ", " + city;
        } else if (city != null) {
            return city;
        } else if (area != null) {
            return area;
        } else if (address.getAdminArea() != null) {
            return address.getAdminArea(); // state/region
        }
        return null;
    }
}
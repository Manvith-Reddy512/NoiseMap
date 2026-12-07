package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;

import androidx.appcompat.app.AppCompatActivity;

/**
 * SplashActivity = the Splash Screen (Screen 1).
 *
 * It just shows the logo for a short moment, then automatically moves on
 * to the Login screen. There's no button here — it happens on a timer.
 *
 * This should be set as the LAUNCHER activity in AndroidManifest.xml,
 * meaning it's the very first screen that opens when the app starts.
 */
public class SplashActivity extends AppCompatActivity {

    // How long to show the splash screen, in milliseconds. 2000ms = 2 seconds.
    private static final int SPLASH_DELAY_MS = 2000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        // Handler + postDelayed() = "run this code once, after a delay".
        new Handler().postDelayed(() -> {
            Intent intent = new Intent(SplashActivity.this, LoginActivity.class);
            startActivity(intent);

            // finish() removes SplashActivity from the back stack, so the
            // user can't press the phone's Back button and return to it.
            finish();
        }, SPLASH_DELAY_MS);
    }
}
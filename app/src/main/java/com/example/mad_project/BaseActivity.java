package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.content.Intent;
import android.content.SharedPreferences;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

/**
 * BaseActivity is a shared "shell" that every screen in the app extends
 * INSTEAD of extending AppCompatActivity directly.
 *
 * What every screen gets for free just by extending this class:
 *   1. A sliding side panel (like LinkedIn's profile drawer) containing
 *      Calibration, Notification Threshold, Data Sync, Export Data,
 *      About & Help, and Logout.
 *   2. A simple openProfileDrawer() method to call from a hamburger (☰)
 *      icon's click listener, to slide that panel into view.
 *   3. A simple setupBottomNav() method to wire up the shared bottom
 *      navigation bar (Home / Map / History / Analytics), so that logic
 *      doesn't need to be copy-pasted into every screen.
 *
 * HOW THIS WORKS (the clever part):
 *   Normally, setContentView(R.layout.activity_main) replaces the whole
 *   screen with activity_main.xml. We override setContentView() here so
 *   that instead:
 *     - activity_base_drawer.xml (a DrawerLayout + the side panel) becomes
 *       the REAL screen.
 *     - Your screen's own layout (e.g. activity_main.xml) gets inserted
 *       INSIDE it, into an empty placeholder called "contentFrame".
 *   Every subclass (MainActivity, HistoryActivity, etc.) doesn't need to
 *   know any of this — it just keeps calling setContentView() exactly
 *   like it always did.
 */
public class BaseActivity extends AppCompatActivity {

    private DrawerLayout drawerLayout;
    private ProfileDrawerController profileDrawerController;

    @Override
    public void setContentView(int layoutResID) {
        LayoutInflater inflater = LayoutInflater.from(this);

        // 1. Inflate the shared shell (DrawerLayout + side panel).
        ViewGroup shell = (ViewGroup) inflater.inflate(R.layout.activity_base_drawer, null);

        // 2. Inflate the screen-specific layout into the shell's
        //    "contentFrame" placeholder (true = attach it immediately).
        ViewGroup contentFrame = shell.findViewById(R.id.contentFrame);
        inflater.inflate(layoutResID, contentFrame, true);

        // 3. Hand the completed shell to Android as the real content view.
        super.setContentView(shell);

        // 4. Wire up the drawer and the profile panel inside it.
        drawerLayout = shell.findViewById(R.id.drawerLayout);
        View drawerPanelView = shell.findViewById(R.id.drawerPanel);
        profileDrawerController = new ProfileDrawerController(this, drawerPanelView);
    }

    /**
     * Call this from any hamburger (☰) icon's click listener to slide the
     * profile panel into view. Example, in a subclass:
     *
     *   TextView btnMenu = findViewById(R.id.btnMenu);
     *   btnMenu.setOnClickListener(v -> openProfileDrawer());
     */
    protected void openProfileDrawer() {
        drawerLayout.openDrawer(GravityCompat.START);
    }

    /**
     * Wires up the shared bottom navigation bar. This expects the current
     * screen's layout to include it via:
     *
     *   <include layout="@layout/bottom_nav.xml" />
     *
     * which provides the navHome / navMap / navHistory / navAnalytics IDs
     * this method looks for.
     *
     * Call this ONCE, right after setContentView(), passing which tab
     * should be highlighted as "active" on the current screen:
     * "home", "map", "history", "analytics" — or "" if none apply
     * (e.g. on RecordingActivity, which isn't one of the 4 tabs).
     */
    protected void setupBottomNav(String activeTab) {
        TextView navHome = findViewById(R.id.navHome);
        TextView navMap = findViewById(R.id.navMap);
        TextView navHistory = findViewById(R.id.navHistory);
        TextView navAnalytics = findViewById(R.id.navAnalytics);

        highlightTab(navHome, "home".equals(activeTab));
        highlightTab(navMap, "map".equals(activeTab));
        highlightTab(navHistory, "history".equals(activeTab));
        highlightTab(navAnalytics, "analytics".equals(activeTab));

        navHome.setOnClickListener(v -> {
            if (!"home".equals(activeTab)) {
                startActivity(new Intent(this, MainActivity.class));
                finish();
            }
        });

        navMap.setOnClickListener(v -> {
            if (!"map".equals(activeTab)) {
                startActivity(new Intent(this, MapActivity.class));
                finish();
            }
        });

        navHistory.setOnClickListener(v -> {
            if (!"history".equals(activeTab)) {
                startActivity(new Intent(this, HistoryActivity.class));
                finish();
            }
        });

        navAnalytics.setOnClickListener(v -> {
            if (!"analytics".equals(activeTab)) {
                startActivity(new Intent(this, AnalyticsActivity.class));
                finish();
            }
        });
    }

    /**
     * Colors a nav tab purple if it's the active one, grey otherwise.
     */
    private void highlightTab(TextView tab, boolean isActive) {
        tab.setTextColor(ContextCompat.getColor(this,
                isActive ? R.color.primary_purple : R.color.text_secondary));
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Refresh the panel's subtitle text every time this screen becomes
        // visible again — e.g. after calibrating and coming back.
        if (profileDrawerController != null) {
            profileDrawerController.refresh();
        }
        syncBackgroundRecordingServiceState();
    }

    /**
     * Makes sure BackgroundRecordingService is running or stopped to match
     * the CURRENT user's saved preference. Needed because:
     *   - the app might have been fully closed and reopened while the
     *     preference was "on" — this restarts the service.
     *   - a different user might just have logged in, and THEIR saved
     *     preference (a separate UserPrefs file) might be "off".
     * Starting an already-running service, or stopping an already-stopped
     * one, is harmless — both calls are safe to make every time.
     */
    private void syncBackgroundRecordingServiceState() {
        AuthManager authManager = new AuthManager(this);
        SharedPreferences prefs = UserPrefs.get(this, authManager.getActiveUsername());
        boolean shouldBeRunning = prefs.getBoolean("background_recording", false);

        if (shouldBeRunning) {
            BackgroundRecordingService.start(this);
        } else {
            BackgroundRecordingService.stop(this);
        }
    }

    /**
     * Lets the phone's Back button close the drawer first if it's open,
     * instead of immediately leaving the screen — matches how LinkedIn
     * and most other apps behave.
     */
    @Override
    public void onBackPressed() {
        if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START);
        } else {
            super.onBackPressed();
        }
    }
}
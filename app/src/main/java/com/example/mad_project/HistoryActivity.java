package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/**
 * HistoryActivity = "History / My Contributions" (Screen 8).
 *
 * Extends BaseActivity (not AppCompatActivity directly) so it
 * automatically gets the sliding profile drawer — see BaseActivity.java.
 *
 * Shows every saved reading from SQLite using a RecyclerView (instead of
 * a plain ListView). The 3 pieces that make a RecyclerView work are:
 *   1. RecyclerView (in activity_history.xml) - the scrolling container
 *   2. LayoutManager - decides HOW items are arranged (here: a simple vertical list)
 *   3. Adapter - decides WHAT data goes into each row (see ReadingAdapter.java)
 */
public class HistoryActivity extends BaseActivity {

    private TextView btnMenu;
    private RecyclerView recyclerViewReadings;
    private TextView tvEmptyState;

    private DatabaseHelper databaseHelper;
    private ReadingAdapter readingAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        btnMenu = findViewById(R.id.btnMenu);
        recyclerViewReadings = findViewById(R.id.recyclerViewReadings);
        tvEmptyState = findViewById(R.id.tvEmptyState);

        btnMenu.setOnClickListener(v -> openProfileDrawer());

        databaseHelper = new DatabaseHelper(this);

        // Arrange items in a simple top-to-bottom vertical list.
        recyclerViewReadings.setLayoutManager(new LinearLayoutManager(this));

        // Start with an empty list — loadReadings() below will fill it in.
        AuthManager authManager = new AuthManager(this);
        String username = authManager.isLoggedIn() ? authManager.getCurrentUsername() : "guest";
        readingAdapter = new ReadingAdapter(databaseHelper.getAllReadings(username));
        recyclerViewReadings.setAdapter(readingAdapter);

        loadReadings();

        // "history" tells the shared nav bar to highlight the History tab.
        setupBottomNav("history");
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Reload every time this screen becomes visible again, in case a
        // new reading was added since we last looked (e.g. from Recording).
        loadReadings();
    }

    private void loadReadings() {
        AuthManager authManager = new AuthManager(this);
        String username = authManager.isLoggedIn() ? authManager.getCurrentUsername() : "guest";
        List<Reading> readings = databaseHelper.getAllReadings(username);

        // Give the adapter the fresh data so it can redraw the list.
        readingAdapter.updateReadings(readings);

        // Show the "empty state" text instead of the list when there's no data.
        if (readings.isEmpty()) {
            recyclerViewReadings.setVisibility(View.GONE);
            tvEmptyState.setVisibility(View.VISIBLE);
        } else {
            recyclerViewReadings.setVisibility(View.VISIBLE);
            tvEmptyState.setVisibility(View.GONE);
        }
    }
}
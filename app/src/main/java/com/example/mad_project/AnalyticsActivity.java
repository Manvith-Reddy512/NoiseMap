package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.formatter.ValueFormatter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AnalyticsActivity — a bar chart showing how many recordings were made for
 * each noise source category (Traffic, Construction, Industrial,
 * Festival/Crowd, Other).
 *
 * One bar per category, y-axis = count, x-axis labels = category names.
 * Uses MPAndroidChart's BarChart, which is already a dependency.
 */
public class AnalyticsActivity extends BaseActivity {

    // The five categories from RecordingActivity's RadioGroup, in display order.
    private static final String[] CATEGORIES = {
            "Traffic", "Construction", "Industrial", "Festival/Crowd", "Other"
    };

    private TextView btnMenu;
    private TextView tvTotalReadings;
    private TextView tvNoData;
    private BarChart barChart;

    private DatabaseHelper databaseHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_analytics);

        btnMenu = findViewById(R.id.btnMenu);
        tvTotalReadings = findViewById(R.id.tvTotalReadings);
        tvNoData = findViewById(R.id.tvNoData);
        barChart = findViewById(R.id.barChart);

        databaseHelper = new DatabaseHelper(this);

        btnMenu.setOnClickListener(v -> openProfileDrawer());
        setupBottomNav("analytics");

        styleChart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadAnalytics();
    }

    // =====================================================================
    //  DATA
    // =====================================================================

    private void loadAnalytics() {
        String username = new AuthManager(this).getActiveUsername();
        List<Reading> readings = databaseHelper.getAllReadings(username);

        if (readings.isEmpty()) {
            tvTotalReadings.setText("Total Readings: 0");
            tvNoData.setVisibility(View.VISIBLE);
            barChart.setVisibility(View.GONE);
            return;
        }

        tvNoData.setVisibility(View.GONE);
        barChart.setVisibility(View.VISIBLE);
        tvTotalReadings.setText("Total Readings: " + readings.size());

        // Count readings per category.
        Map<String, Integer> counts = new HashMap<>();
        for (String cat : CATEGORIES) {
            counts.put(cat, 0);
        }
        for (Reading reading : readings) {
            String cat = (reading.category != null && !reading.category.isEmpty())
                    ? reading.category : "Other";
            if (!counts.containsKey(cat)) cat = "Other";
            counts.put(cat, counts.get(cat) + 1);
        }

        // Build one BarEntry per category.
        // The x value is just the position (0, 1, 2 …).
        // The y value is the count.
        List<BarEntry> entries = new ArrayList<>();
        for (int i = 0; i < CATEGORIES.length; i++) {
            entries.add(new BarEntry(i, counts.get(CATEGORIES[i])));
        }

        BarDataSet dataSet = new BarDataSet(entries, "");
        dataSet.setColors(
                Color.parseColor("#5B3FE0"), // Traffic    — primary purple
                Color.parseColor("#E8A33D"), // Construction — orange
                Color.parseColor("#2196F3"), // Industrial — blue
                Color.parseColor("#4CAF50"), // Festival   — green
                Color.parseColor("#9E9E9E")  // Other      — grey
        );
        dataSet.setValueTextSize(12f);
        dataSet.setValueTextColor(Color.DKGRAY);

        // Show whole numbers on the bars, not 65.0
        dataSet.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                return String.valueOf((int) value);
            }
        });

        BarData barData = new BarData(dataSet);
        barData.setBarWidth(0.6f);

        barChart.setData(barData);
        barChart.invalidate(); // redraw
    }

    // =====================================================================
    //  CHART STYLING
    // =====================================================================

    /**
     * Applies styling once at startup so loadAnalytics() only needs to
     * worry about the data.
     */
    private void styleChart() {
        // No description label at the bottom right
        barChart.getDescription().setEnabled(false);

        // No legend (the bar colours are already self-explanatory with labels)
        barChart.getLegend().setEnabled(false);

        // Disable pinch-zoom and double-tap — this is a static summary chart
        barChart.setScaleEnabled(false);
        barChart.setDoubleTapToZoomEnabled(false);

        // Extra space at the top so bar values don't get clipped
        barChart.setExtraTopOffset(10f);

        // ---- X axis (category names at the bottom) ----
        XAxis xAxis = barChart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setGranularity(1f);
        xAxis.setDrawGridLines(false);
        xAxis.setValueFormatter(new IndexAxisValueFormatter(CATEGORIES));
        // Rotate labels so they fit without overlapping
        xAxis.setLabelRotationAngle(-30f);
        xAxis.setTextSize(11f);

        // ---- Left Y axis (the count) ----
        YAxis leftAxis = barChart.getAxisLeft();
        leftAxis.setAxisMinimum(0f);
        leftAxis.setGranularity(1f); // whole numbers only
        leftAxis.setDrawGridLines(true);

        // ---- Right Y axis — hide it ----
        barChart.getAxisRight().setEnabled(false);

        barChart.animateY(500);
    }
}
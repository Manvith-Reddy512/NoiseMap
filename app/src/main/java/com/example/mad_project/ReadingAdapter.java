package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/**
 * ReadingAdapter connects our list of Reading objects to the RecyclerView.
 *
 * A RecyclerView needs 3 things from an Adapter:
 *   1. onCreateViewHolder() - "here's what one row looks like" (inflates item_reading.xml)
 *   2. onBindViewHolder()   - "here's what data goes into row number X"
 *   3. getItemCount()       - "here's how many rows there are in total"
 *
 * It reuses row views as you scroll instead of creating a brand new one
 * every time — that's what makes RecyclerView faster than a plain ListView.
 */
public class ReadingAdapter extends RecyclerView.Adapter<ReadingAdapter.ReadingViewHolder> {

    private List<Reading> readingList;

    public ReadingAdapter(List<Reading> readingList) {
        this.readingList = readingList;
    }

    /**
     * Call this whenever the underlying data changes (e.g. a new reading
     * was added) so the RecyclerView knows to redraw itself.
     */
    public void updateReadings(List<Reading> newReadingList) {
        this.readingList = newReadingList;
        notifyDataSetChanged(); // Tells the RecyclerView "please refresh everything".
    }

    @NonNull
    @Override
    public ReadingViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // "Inflating" means turning the XML file into an actual View object.
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_reading, parent, false);
        return new ReadingViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ReadingViewHolder holder, int position) {
        // Get the Reading object for this particular row...
        Reading reading = readingList.get(position);

        // ...and put its data into the row's TextViews.
        holder.tvItemDbValue.setText(String.format("%.0f dB(A)", reading.dbValue));
        holder.tvItemCategory.setText(reading.category);
        holder.tvItemLocationAndTime.setText(reading.location + " | " + reading.timestamp);
    }

    @Override
    public int getItemCount() {
        return readingList.size();
    }

    /**
     * A ViewHolder just "holds" references to the views inside one row,
     * so we don't have to call findViewById() over and over while scrolling.
     */
    static class ReadingViewHolder extends RecyclerView.ViewHolder {
        TextView tvItemDbValue;
        TextView tvItemCategory;
        TextView tvItemLocationAndTime;

        public ReadingViewHolder(@NonNull View itemView) {
            super(itemView);
            tvItemDbValue = itemView.findViewById(R.id.tvItemDbValue);
            tvItemCategory = itemView.findViewById(R.id.tvItemCategory);
            tvItemLocationAndTime = itemView.findViewById(R.id.tvItemLocationAndTime);
        }
    }
}
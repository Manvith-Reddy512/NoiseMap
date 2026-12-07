package com.example.mad_project;
// TODO: change "com.example.noisemap" above to match YOUR project's package name.

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

/**
 * AudioRecorderHelper wraps Android's low-level AudioRecord API so both
 * RecordingActivity and CalibrationActivity can share the same mic-reading
 * code instead of duplicating it.
 *
 * What it does:
 *   1. Opens the microphone using AudioRecord (the raw, unprocessed audio API).
 *   2. On a background thread, continuously reads small chunks of audio samples.
 *   3. For each chunk, calculates the RMS (Root Mean Square) — a single
 *      number representing how "loud" that chunk of signal is.
 *   4. Reports that RMS value back to whoever is listening.
 *
 * RMS explained simply: an audio sample can be positive or negative
 * (the wave goes above and below zero). Squaring each sample removes the
 * negative signs, averaging smooths out the noise, and the square root
 * brings the number back to a comparable scale. The result is a steady
 * "how strong is this signal right now" value.
 */
public class AudioRecorderHelper {

    private static final int SAMPLE_RATE = 44100; // 44.1kHz — standard audio quality.
    private static final int CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO;
    private static final int AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT;

    private AudioRecord audioRecord;
    private Thread recordingThread;
    private volatile boolean isRecording = false;

    /**
     * Whoever starts recording provides one of these, and gets called
     * repeatedly (multiple times per second) with a fresh RMS value.
     */
    public interface AmplitudeListener {
        void onAmplitudeCalculated(double rms);
    }

    private AmplitudeListener listener;

    /**
     * Starts reading from the microphone. The caller MUST have already
     * confirmed the RECORD_AUDIO permission is granted before calling this —
     * that check lives in the Activity, not here.
     */
    @SuppressLint("MissingPermission")
    public void start(AmplitudeListener listener) {
        this.listener = listener;

        int minBufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT);

        audioRecord = new AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT,
                minBufferSize
        );

        audioRecord.startRecording();
        isRecording = true;

        // Reading audio is a continuous, blocking loop — it must run on its
        // own background thread, or it would freeze the whole app's UI.
        recordingThread = new Thread(() -> readAudioLoop(minBufferSize));
        recordingThread.start();
    }

    private void readAudioLoop(int bufferSize) {
        short[] buffer = new short[bufferSize];

        while (isRecording) {
            int samplesRead = audioRecord.read(buffer, 0, bufferSize);

            if (samplesRead > 0) {
                double rms = calculateRms(buffer, samplesRead);

                if (listener != null) {
                    listener.onAmplitudeCalculated(rms);
                }
            }
        }
    }

    /**
     * RMS = sqrt( (sum of each sample squared) / number of samples )
     */
    private double calculateRms(short[] buffer, int samplesRead) {
        double sumOfSquares = 0;
        for (int i = 0; i < samplesRead; i++) {
            sumOfSquares += (double) buffer[i] * buffer[i];
        }
        return Math.sqrt(sumOfSquares / samplesRead);
    }

    /**
     * Stops recording and releases the microphone. ALWAYS call this when
     * you're done, or the mic stays "in use" and drains the battery.
     */
    public void stop() {
        isRecording = false;

        if (audioRecord != null) {
            audioRecord.stop();
            audioRecord.release();
            audioRecord = null;
        }

        recordingThread = null;
    }

    public boolean isRecording() {
        return isRecording;
    }
}
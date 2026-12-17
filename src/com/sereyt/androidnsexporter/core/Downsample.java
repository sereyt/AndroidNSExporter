package com.sereyt.androidnsexporter.core;

/** Keeps the same "at least interval apart" rule across Nightscout chunks. */
public final class Downsample {

    private final long minIntervalMs;
    private long lastKept;

    public Downsample(long minIntervalMs) {
        this.minIntervalMs = Math.max(0L, minIntervalMs);
    }

    public boolean keep(long timestampMs) {
        if (lastKept == 0L) {
            lastKept = timestampMs;
            return true;
        }
        if (Math.abs(timestampMs - lastKept) > minIntervalMs) {
            lastKept = timestampMs;
            return true;
        }
        return false;
    }
}

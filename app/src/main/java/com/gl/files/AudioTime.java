package com.gl.files;

import java.util.Locale;

/** Playback positions are milliseconds; unknown durations are non-positive. */
final class AudioTime {
    static String format(long millis) {
        long seconds = Math.max(0, millis) / 1000;
        if (seconds >= 3600) return String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    static int clamp(int position, int duration) {
        return Math.max(0, duration > 0 ? Math.min(position, duration) : position);
    }
}

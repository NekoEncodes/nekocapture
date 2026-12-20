package com.fastcapnow.app;

import java.util.Locale;

final class CaptureMath {
    static final long RESERVE = 128L * 1024 * 1024;
    private CaptureMath() {}

    static int torchLevel(int requested, int maximum) {
        if (maximum <= 1) return 0; // Do not send a manual strength key.
        return Math.max(1, Math.min(requested, maximum));
    }

    static boolean lightExpired(long start, long now, int seconds) {
        return now - start >= 1000L * Math.max(1, Math.min(seconds,300));
    }

    static float zoom(float value, float low, float high) {
        if (!Float.isFinite(value)) return 1f;
        return Math.min(high, Math.max(low, value));
    }

    static int bitrate(int width, int height, int fps) {
        long bits = (long) width * height * fps / 5;
        return (int) Math.max(2_000_000L, Math.min(80_000_000L, bits));
    }

    static long remaining(long free, int bitrate, boolean audio) {
        // Leave space for the MP4 index, other writers and bitrate variation.
        long usable = Math.max(0, free - RESERVE);
        return (long) (usable * 8.0 / ((bitrate + (audio ? 128000 : 0)) * 1.08));
    }

    static String duration(long seconds) {
        return String.format(Locale.US, "%02d:%02d:%02d",
                seconds / 3600, seconds / 60 % 60, seconds % 60);
    }
}

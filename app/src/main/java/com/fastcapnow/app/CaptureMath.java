package com.fastcapnow.app;

import java.util.Locale;

final class CaptureMath {
    static final long RESERVE = 128L * 1024 * 1024;
    private CaptureMath() {}

    // Convert a portrait preview point to normalized sensor coordinates.
    static float[] sensorPoint(float x,float y,int rotation,boolean mirror) {
        if (mirror) x = 1-x;
        switch (rotation) {
            case 90: return new float[]{y,1-x};
            case 180: return new float[]{1-x,1-y};
            case 270: return new float[]{1-y,x};
            default: return new float[]{x,y};
        }
    }

    static float tilt(float x, float y) {
        double degrees = Math.toDegrees(Math.atan2(x,y));
        return (float)(degrees - 90 * Math.round(degrees / 90));
    }

    static boolean supportsFps(long minimumNs, int fps) {
        return minimumNs >= 0 && fps > 0 && minimumNs <= 1_010_000_000L / fps;
    }

    static int orientation(int sensorDegrees,int phoneDegrees,boolean front) {
        return (sensorDegrees + (front ? -phoneDegrees : phoneDegrees) + 360) % 360;
    }

    static int measuredFps(long frames,long durationMs) {
        if (durationMs<500 || frames<=0) return 0;
        return (int)Math.round(frames*1000d/durationMs);
    }

    static int previewWidth(int width,int height,double aspect,boolean fill) {
        int fitHeight = fill ? (int)Math.ceil(height*aspect) : (int)Math.floor(height*aspect);
        return fill ? Math.max(width,fitHeight) : Math.min(width,fitHeight);
    }

    static int dragLight(int initial,float travelDp,int max) {
        if (max<=1) return 0;
        float change = Math.min(1f,Math.max(-1f,travelDp/164f));
        int delta = Math.round(change*max);
        if (initial==0 && travelDp>0) delta = Math.max(1,delta);
        return (int)Math.min(max,Math.max(0L,(long)initial+delta));
    }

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

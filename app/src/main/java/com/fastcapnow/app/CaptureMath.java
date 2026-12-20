package com.fastcapnow.app;

import java.util.Locale;

final class CaptureMath {
    static final long RESERVE = 128L * 1024 * 1024;
    private CaptureMath() {}

    static boolean rawFrameMatches(Long timestamp,long imageTime) {
        return timestamp==null || timestamp==imageTime;
    }

    // Prefer a regular 4:3 JPEG near 12 MP for the compatibility retry.
    static long rawJpegCost(int width,int height) {
        return Math.abs((long)width*height-12_000_000L)+
                Math.abs(3L*width-4L*height)*3000L;
    }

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

    static int peakDb(int amplitude) {
        if (amplitude<=0) return -60;
        double db=20*Math.log10(Math.min(32768,amplitude)/32768.0);
        return Math.max(-60,(int)Math.round(db));
    }

    static boolean aligned(float x,float y) {
        double radius=Math.hypot(x,y);
        return radius<2 ? radius<.18 : Math.abs(tilt(x,y))<1;
    }

    static final class LevelCue {
        private boolean armed;
        private long since=-1, next;

        boolean update(float x,float y,long now,boolean enabled) {
            if (!enabled) {
                armed=false;
                since=-1;
                return false;
            }
            if (!aligned(x,y)) {
                since=-1;
                double radius=Math.hypot(x,y);
                if (radius<2 ? radius>.36 : Math.abs(tilt(x,y))>2) armed=true;
                return false;
            }
            if (!armed) return false;
            if (since<0) since=now;
            if (now-since<180) return false;
            armed=false;
            since=-1;
            if (now<next) return false;
            next=now+1000;
            return true;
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

    static String route(java.util.SortedMap<Float,String> nativeStops,String primary,float target) {
        String choice = primary;
        float best = 0;
        for (java.util.Map.Entry<Float,String> e : nativeStops.entrySet()) {
            if (e.getKey()<=target*1.015f && e.getKey()>best) {
                choice = e.getValue();
                best = e.getKey();
            }
        }
        if (best<.9f && target>=1f) return primary;
        return choice;
    }

    static float lensFactor(float scale,float baseline) {
        if (!(scale>0 && baseline>0)) return 0;
        float ratio = scale/baseline;
        if (!Float.isFinite(ratio) || ratio<.25f || ratio>20f) return 0;
        for (float typical : new float[]{.5f,.6f,1f,2f,3f,5f,10f})
            if (Math.abs(ratio/typical-1)<.075f) return typical;
        return Math.round(10*ratio)/10f;
    }

    static int megapixelBadge(long pixels) {
        if (pixels>=198000000 && pixels<203000000) return 200;
        if (pixels>=49500000 && pixels<50750000) return 50;
        return Math.max(1,Math.round(pixels/1000000f));
    }

    // Keep the selected size and put common full-sensor choices ahead of crops.
    static int photoPriority(int badge,int current) {
        if (badge==current) return 4;
        if (badge==200) return 3;
        if (badge==50) return 2;
        return badge==12 ? 1 : 0;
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

    // Count only new, matched frames. A stale converged result can precede the preflash.
    static final class Metering {
        final boolean held;
        boolean precapture;
        long first=-1;
        int settled;
        Metering(boolean held) { this.held=held; }

        boolean ready(long now,boolean busy,boolean stable,boolean charging) {
            if (first<0) first=now;
            if (busy) precapture=true;
            if (busy || charging || !stable) { settled=0; return false; }
            settled++;
            long delay=held?240:precapture?0:400;
            return settled>=3 && now-first>=delay;
        }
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

    // Lens and codec may change, but an explicit selection is an exact pair.
    static int modeScore(int w,int h,int desired,int width,int height,int fps) {
        return w==width && h==height && desired==fps ? 1000 : -1;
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

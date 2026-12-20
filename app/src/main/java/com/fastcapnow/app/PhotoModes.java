package com.fastcapnow.app;

import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.os.Build;
import android.util.Size;
import java.util.*;

final class PhotoModes {
    final List<Size> sizes = new ArrayList<>();
    final Set<Size> maximumOnly = new HashSet<>();
    final Set<Size> recoveryJpeg = new HashSet<>();
    final Size normalDefault;

    PhotoModes(CameraCharacteristics c,CameraCharacteristics device) {
        StreamConfigurationMap normal = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        Comparator<Size> byArea = Comparator.comparingLong(s -> (long)s.getWidth()*s.getHeight());
        normalDefault = Collections.max(Arrays.asList(normal.getOutputSizes(ImageFormat.JPEG)),byArea);
        collect(normal,false,ImageFormat.JPEG);
        StreamConfigurationMap max=null;
        if (Build.VERSION.SDK_INT>=31 && device.getAvailableCaptureRequestKeys().contains(CaptureRequest.SENSOR_PIXEL_MODE)) {
            max=c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION);
            if (max!=null) collect(max,true,ImageFormat.JPEG);
        }
        // JPEG_R is a JPEG with a gain map. Prefer plain JPEG at identical dimensions.
        if (Build.VERSION.SDK_INT>=34) {
            collect(normal,false,ImageFormat.JPEG_R);
            if (max!=null) collect(max,true,ImageFormat.JPEG_R);
        }
        sizes.sort(byArea.reversed());
    }

    private void collect(StreamConfigurationMap map,boolean maximum,int format) {
        for (boolean slow:new boolean[]{false,true}) {
            Size[] group;
            try {
                group=slow ? map.getHighResolutionOutputSizes(format) : map.getOutputSizes(format);
            } catch (IllegalArgumentException unsupported) { continue; }
            if (group==null) continue;
            for (Size size : group) {
                if (sizes.contains(size)) continue;
                sizes.add(size);
                if (maximum) maximumOnly.add(size);
                if (format==ImageFormat.JPEG_R) recoveryJpeg.add(size);
            }
        }
    }

    static String badge(Size s) {
        long pixels = (long)s.getWidth()*s.getHeight();
        return CaptureMath.megapixelBadge(pixels)+"M";
    }

    static int mp(Size size) {
        return CaptureMath.megapixelBadge((long)size.getWidth()*size.getHeight());
    }

    // The caller inserts the current lens first, then direct cameras, then routed outputs.
    static final class Option {
        final String id;
        final Size size;
        final String kind;

        Option(String id,Size size,PhotoModes modes) {
            this.id=id;
            this.size=size;
            kind=(modes.maximumOnly.contains(size) ? " · Max sensor" : "")+
                    (modes.recoveryJpeg.contains(size) ? " · Ultra HDR JPEG" : "");
        }
    }

    static List<Option> quick(Map<String,PhotoModes> cameras,String active,Size selected) {
        Map<Integer,Option> byMp=new LinkedHashMap<>();
        for (Map.Entry<String,PhotoModes> camera:cameras.entrySet()) {
            PhotoModes modes=camera.getValue();
            for (Size size:modes.sizes) {
                int badge=mp(size);
                if (!camera.getKey().equals(active) && badge<12) continue;
                if (!byMp.containsKey(badge) || (camera.getKey().equals(active) && size.equals(selected)))
                    byMp.put(badge,new Option(camera.getKey(),size,modes));
            }
        }
        List<Option> options=new ArrayList<>(byMp.values());
        int current=mp(selected);
        options.sort(Comparator.<Option>comparingInt(o -> CaptureMath.photoPriority(mp(o.size),current))
                .thenComparingInt(o -> mp(o.size)).reversed());
        List<Option> row=options.subList(0,Math.min(4,options.size()));
        row.sort(Comparator.comparingInt((Option o) -> mp(o.size)).reversed());
        return row;
    }
}

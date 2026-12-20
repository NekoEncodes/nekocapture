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
    final Size normalDefault;

    PhotoModes(CameraCharacteristics c,boolean allowMaximum) {
        StreamConfigurationMap normal = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        Comparator<Size> byArea = Comparator.comparingLong(s -> (long)s.getWidth()*s.getHeight());
        normalDefault = Collections.max(Arrays.asList(normal.getOutputSizes(ImageFormat.JPEG)),byArea);
        collect(normal,false);
        if (allowMaximum && Build.VERSION.SDK_INT>=31 &&
                c.getAvailableCaptureRequestKeys().contains(CaptureRequest.SENSOR_PIXEL_MODE)) {
            StreamConfigurationMap max = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION);
            if (max!=null) collect(max,true);
        }
        sizes.sort(byArea.reversed());
    }

    private void collect(StreamConfigurationMap map,boolean maximum) {
        for (Size[] group : new Size[][]{map.getOutputSizes(ImageFormat.JPEG),
                map.getHighResolutionOutputSizes(ImageFormat.JPEG)}) {
            if (group==null) continue;
            for (Size size : group) {
                if (sizes.contains(size)) continue;
                sizes.add(size);
                if (maximum) maximumOnly.add(size);
            }
        }
    }

    static String badge(Size s) {
        long pixels = (long)s.getWidth()*s.getHeight();
        return CaptureMath.megapixelBadge(pixels)+"M";
    }

    List<Size> quick(Size selected) {
        List<Size> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        // Keep full sensor sizes prominent even if a widescreen crop has similar pixel count.
        for (Size size : sizes) {
            if (!size.equals(selected) && Math.abs((double)size.getWidth()/size.getHeight()-4d/3)>.02) continue;
            if (seen.add(badge(size))) result.add(size);
            if (result.size()==4) break;
        }
        if (!seen.contains(badge(selected))) {
            if (result.size()>=4) result.remove(result.size()-1);
            result.add(selected);
        }
        return result;
    }
}

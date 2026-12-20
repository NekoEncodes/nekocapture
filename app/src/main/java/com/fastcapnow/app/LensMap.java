package com.fastcapnow.app;

import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.util.SizeF;
import android.view.SurfaceHolder;
import java.util.*;

// Camera IDs are opaque. Physical children can be stream targets without being openable devices.
final class LensMap {
    final Map<String,String> names = new LinkedHashMap<>();
    final Map<String,String> parents = new HashMap<>();
    final SortedMap<Float,String> nativeStops = new TreeMap<>();
    private final Map<String,Float> fields = new LinkedHashMap<>();
    private final Set<String> logical = new HashSet<>();
    String primary;

    LensMap(CameraManager manager) throws CameraAccessException {
        Map<String,String> children = new LinkedHashMap<>();
        for (String id : manager.getCameraIdList()) {
            CameraCharacteristics c = manager.getCameraCharacteristics(id);
            if (!include(id,c)) continue;
            if (names.get(id).startsWith("Front")) continue;
            if (primary==null || (!logical.contains(primary) && logical.contains(id))) primary = id;
            for (String child : c.getPhysicalCameraIds()) children.putIfAbsent(child,id);
        }
        for (Map.Entry<String,String> entry : children.entrySet()) {
            String id = entry.getKey();
            if (names.containsKey(id)) continue;
            try {
                if (include(id,manager.getCameraCharacteristics(id))) parents.put(id,entry.getValue());
            } catch (CameraAccessException | RuntimeException ignored) {
                // Some vendors report sensor IDs without exposing their stream configurations.
            }
        }
        // Estimate the main camera near a 24 mm equivalent, not the first ID in a set.
        float baseline = 0;
        for (Map.Entry<String,Float> lens : fields.entrySet()) {
            if (logical.contains(lens.getKey())) continue;
            float scale = lens.getValue();
            if (scale>.48f && scale<.98f &&
                    (baseline==0 || Math.abs(scale-.67f)<Math.abs(baseline-.67f))) baseline = scale;
        }
        if (baseline==0 && primary!=null) baseline = fields.getOrDefault(primary,0f);
        if (baseline<=0) return;
        for (Map.Entry<String,Float> f : fields.entrySet()) {
            if (logical.contains(f.getKey())) continue;
            float factor = CaptureMath.lensFactor(f.getValue(),baseline);
            if (factor>0) nativeStops.putIfAbsent(factor,f.getKey());
        }
    }

    private boolean include(String id,CameraCharacteristics c) {
        Integer facing = c.get(CameraCharacteristics.LENS_FACING);
        if (facing==null || facing==CameraCharacteristics.LENS_FACING_EXTERNAL) return false;
        boolean rear = facing==CameraCharacteristics.LENS_FACING_BACK;
        StreamConfigurationMap map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        if (map==null || map.getOutputSizes(SurfaceHolder.class)==null ||
                map.getOutputSizes(ImageFormat.JPEG)==null) return false;
        float[] lengths = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        SizeF sensor = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        float focal = lengths==null || lengths.length==0 ? 0 : lengths[0];
        if (rear && sensor!=null && sensor.getWidth()>0 && focal>0)
            fields.put(id,focal/sensor.getWidth());
        if (!c.getPhysicalCameraIds().isEmpty()) logical.add(id);
        String detail = logical.contains(id) ? "Auto" : focal==0 ? "Fixed" :
                String.format(Locale.US,"%.2f mm",focal);
        names.put(id,(rear?"Rear ":"Front ")+id+"  ·  "+detail);
        return true;
    }

    boolean auto(String id) { return logical.contains(id); }
    float base(String id) {
        for (Map.Entry<Float,String> e : nativeStops.entrySet())
            if (id.equals(e.getValue())) return e.getKey();
        return 1f;
    }

    String best(float target) { return CaptureMath.route(nativeStops,primary,target); }
}

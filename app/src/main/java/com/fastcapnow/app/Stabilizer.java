package com.fastcapnow.app;

import android.hardware.camera2.*;
import android.os.Build;
import java.util.*;

final class Stabilizer {
    static final int OFF=0, VIDEO=1, PREVIEW=2, OPTICAL=3;
    private final boolean digital, optical;
    final Map<Integer,String> options = new LinkedHashMap<>();
    int mode;

    Stabilizer(CameraCharacteristics c,int requested) {
        int[] eis = c.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES);
        int[] ois = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION);
        List<CaptureRequest.Key<?>> keys = c.getAvailableCaptureRequestKeys();
        digital = keys.contains(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE) && eis!=null;
        optical = keys.contains(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE) && has(ois,1);
        options.put(OFF,"Off");
        if (optical) options.put(OPTICAL,"Optical");
        if (digital && has(eis,CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON))
            options.put(VIDEO,"Video");
        if (digital && Build.VERSION.SDK_INT>=33 && has(eis,CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION))
            options.put(PREVIEW,"Preview + video");
        mode = options.containsKey(requested) ? requested : OFF;
    }

    private static boolean has(int[] list,int v) {
        if (list!=null) for (int i : list) if (i==v) return true;
        return false;
    }

    String shortName() { return new String[]{"Steady","Smooth","Live","Lens"}[mode]; }

    void apply(CaptureRequest.Builder b) {
        if (digital) b.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                mode==VIDEO || mode==PREVIEW ? mode : CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF);
        if (optical && mode!=PREVIEW)
            b.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,mode==OPTICAL ?
                    CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON : CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_OFF);
    }

    static String reported(CaptureResult result) {
        Integer eis = result.get(CaptureResult.CONTROL_VIDEO_STABILIZATION_MODE);
        Integer ois = result.get(CaptureResult.LENS_OPTICAL_STABILIZATION_MODE);
        if (eis!=null && eis==PREVIEW) return "Preview + video";
        if (eis!=null && eis==VIDEO) return "EIS";
        if (ois!=null && ois==1) return "OIS";
        return eis==null && ois==null ? "Stab ?" : "Stab off";
    }
}

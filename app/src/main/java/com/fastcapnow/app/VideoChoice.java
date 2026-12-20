package com.fastcapnow.app;

import android.hardware.camera2.*;
import android.hardware.camera2.params.DynamicRangeProfiles;
import android.media.*;
import android.os.Build;
import android.util.Size;
import java.util.*;

final class VideoChoice {
    final String camera;
    final Size size;
    final int fps, score;
    final VideoModes modes;

    VideoChoice(String camera,Size size,int fps,int score,VideoModes modes) {
        this.camera=camera;
        this.size=size;
        this.fps=fps;
        this.score=score;
        this.modes=modes;
    }

    static boolean hdrSupported(CameraCharacteristics c) {
        if (Build.VERSION.SDK_INT<33) return false;
        DynamicRangeProfiles profiles=c.get(CameraCharacteristics.REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES);
        return profiles!=null && profiles.getSupportedProfiles().contains(DynamicRangeProfiles.HLG10);
    }

    static VideoChoice find(CameraManager manager,Map<String,String> cameras,String current,boolean front,
            boolean preferHevc,Size requested,int requestedRate,boolean hdr,Set<String> rejected,
            Map<String,String> reasons) {
        VideoChoice best=null;
        for (String id:cameras.keySet()) {
            if (cameras.get(id).startsWith("Front")!=front || rejected.contains(id)) continue;
            try {
                CameraCharacteristics c=manager.getCameraCharacteristics(id);
                if (hdr && !hdrSupported(c)) {
                    reasons.put(id,"No HLG video");
                    continue;
                }
                android.hardware.camera2.params.StreamConfigurationMap map=c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                Size[] outputs=map.getOutputSizes(MediaRecorder.class);
                if (outputs==null || !Arrays.asList(outputs).contains(requested)) {
                    reasons.put(id,"Size unavailable");
                    continue;
                }
                boolean advertised=false;
                for (android.util.Range<Integer> range:c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES))
                    if (range.getUpper()==requestedRate) advertised=true;
                if (!advertised) {
                    reasons.put(id,"No "+requestedRate+" fps range");
                    continue;
                }
                boolean fast=CaptureMath.supportsFps(map.getOutputMinFrameDuration(MediaRecorder.class,requested),requestedRate);
                reasons.put(id,fast?"No matching encoder":"Recorder timing too slow");
                for (boolean efficient:new boolean[]{true,false}) {
                    if (hdr && !efficient) continue;
                    VideoModes modes=new VideoModes(id,c,map,efficient,hdr);
                    if (modes.preview(requested,requestedRate)==null) {
                        reasons.put(id,"Preview timing too slow");
                        break;
                    }
                    for (Size size:modes.sizes()) {
                        for (int fps:modes.rates(size)) {
                            int score=CaptureMath.modeScore(requested.getWidth(),requested.getHeight(),requestedRate,
                                    size.getWidth(),size.getHeight(),fps);
                            if (score<0) continue;
                            reasons.put(id,modes.range(size,fps).getLower()==fps?"Fixed rate":"Variable rate");
                            if (id.equals(current)) score+=12;
                            if (c.getPhysicalCameraIds().size()>1) score+=5;
                            if (preferHevc==efficient) score+=3;
                            if (modes.range(size,fps).getLower()==fps) score+=fps==60?24:8;
                            if (best==null || score>best.score) best=new VideoChoice(id,size,fps,score,modes);
                        }
                    }
                }
            } catch (CameraAccessException | RuntimeException unavailable) {
                reasons.put(id,"Camera details unavailable");
            }
        }
        return best;
    }

    static String colorTag(java.io.File file) {
        MediaExtractor extractor=new MediaExtractor();
        try {
            extractor.setDataSource(file.getPath());
            for (int i=0;i<extractor.getTrackCount();i++) {
                MediaFormat format=extractor.getTrackFormat(i);
                if (format.containsKey(MediaFormat.KEY_COLOR_TRANSFER) &&
                        format.getInteger(MediaFormat.KEY_COLOR_TRANSFER)==MediaFormat.COLOR_TRANSFER_HLG)
                    return " · HLG";
            }
        } catch (Exception ignored) {
        } finally { extractor.release(); }
        return " · HDR unconfirmed";
    }
}

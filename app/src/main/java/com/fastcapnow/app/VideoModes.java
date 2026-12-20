package com.fastcapnow.app;

import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.CamcorderProfile;
import android.media.EncoderProfiles;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.media.MediaRecorder;
import android.util.Range;
import android.util.Size;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class VideoModes {
    private final Map<Size, Map<Integer, Range<Integer>>> options = new LinkedHashMap<>();
    private final Map<Size,Long> previews = new LinkedHashMap<>();
    private final Map<Size,Map<Integer,Integer>> bitrates = new LinkedHashMap<>();
    final boolean hevc,hdr;

    int bitrate(Size size,int fps) {
        Map<Integer,Integer> rates=bitrates.get(size);
        return rates!=null && rates.containsKey(fps) ? rates.get(fps) :
                CaptureMath.bitrate(size.getWidth(),size.getHeight(),fps);
    }

    // Consult the exact recorder profile when the generic stream timing is conservative.
    private static boolean hasUhd60(String id,boolean hevc) {
        if (android.os.Build.VERSION.SDK_INT<31) return false;
        try {
            EncoderProfiles profiles=CamcorderProfile.getAll(id,CamcorderProfile.QUALITY_2160P);
            int codec=hevc ? MediaRecorder.VideoEncoder.HEVC : MediaRecorder.VideoEncoder.H264;
            if (profiles!=null) for (EncoderProfiles.VideoProfile profile:profiles.getVideoProfiles()) {
                if (profile.getWidth()==3840 && profile.getHeight()==2160 &&
                        profile.getFrameRate()==60 && profile.getCodec()==codec) return true;
            }
        } catch (RuntimeException ignored) {
            // Some physical camera IDs have no recorder profile.
        }
        return false;
    }

    VideoModes(String id,CameraCharacteristics info, StreamConfigurationMap streams, boolean hevc) {
        this(id,info,streams,hevc,false);
    }

    VideoModes(String id,CameraCharacteristics info, StreamConfigurationMap streams, boolean hevc, boolean hdr) {
        this.hevc = hevc;
        this.hdr = hdr;
        for (Size size : streams.getOutputSizes(android.view.SurfaceHolder.class))
            previews.put(size,streams.getOutputMinFrameDuration(android.view.SurfaceHolder.class,size));
        Size[] outputs = streams.getOutputSizes(MediaRecorder.class);
        Range<Integer>[] ranges = info.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (outputs == null || ranges == null) return;
        List<MediaCodecInfo.VideoCapabilities> encoders = new ArrayList<>();
        for (MediaCodecInfo codec : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if (!codec.isEncoder()) continue;
            try {
                MediaCodecInfo.CodecCapabilities caps = codec.getCapabilitiesForType(hevc ? MediaFormat.MIMETYPE_VIDEO_HEVC : MediaFormat.MIMETYPE_VIDEO_AVC);
                if (hdr) {
                    boolean main10=false;
                    for (MediaCodecInfo.CodecProfileLevel profile:caps.profileLevels)
                        if (profile.profile==MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10) main10=true;
                    if (!main10 || !hevc) continue;
                }
                for (int format : caps.colorFormats) {
                    if (format == MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface) {
                        encoders.add(caps.getVideoCapabilities());
                        break;
                    }
                }
            } catch (IllegalArgumentException ignored) {
                // This encoder does not offer this codec.
            }
        }
        for (Size size : outputs) {
            int w = size.getWidth(), h = size.getHeight();
            if (w > 7680 || h > 4320 || w < 320) continue;
            long minimum = streams.getOutputMinFrameDuration(MediaRecorder.class, size);
            Map<Integer, Range<Integer>> rates = new LinkedHashMap<>();
            for (int fps : new int[]{30, 24, 25, 60, 15}) {
                Range<Integer> best = null;
                for (Range<Integer> range : ranges) {
                    if (range.getUpper() == fps && (best == null || range.getLower() > best.getLower()))
                        best = range;
                }
                if (best == null || preview(size,fps)==null) continue;
                if (!CaptureMath.supportsFps(minimum,fps) &&
                        !(w==3840 && h==2160 && fps==60 && !hdr && hasUhd60(id,hevc))) continue;

                for (MediaCodecInfo.VideoCapabilities encoder : encoders) {
                    if (encoder.areSizeAndRateSupported(w, h, fps)) {
                        int bits=encoder.getBitrateRange().clamp(CaptureMath.bitrate(w,h,fps));
                        bitrates.computeIfAbsent(size,key -> new LinkedHashMap<>()).put(fps,bits);
                        rates.put(fps, best);
                        break;
                    }
                }
            }
            if (!rates.isEmpty()) options.put(size, rates);
        }
    }

    Size preview(Size movie,int fps) {
        Size best = null;
        double cost = Double.MAX_VALUE;
        for (Map.Entry<Size,Long> e : previews.entrySet()) {
            Size candidate = e.getKey();
            if (!CaptureMath.supportsFps(e.getValue(),fps)) continue;
            int pixels = candidate.getWidth()*candidate.getHeight();
            double difference = Math.abs((double)candidate.getWidth()/candidate.getHeight()
                    - (double)movie.getWidth()/movie.getHeight());
            double score = difference*100 + (pixels>2073600 ? 1000 : 0)
                    + Math.abs(pixels-(fps>=60 ? 921600 : 2073600))/2073600.0;
            if (score<cost) {
                best = candidate;
                cost = score;
            }
        }
        return best;
    }

    Size bestFor(int fps) {
        Size fallback = null;
        for (Size size : sizes()) {
            if (!rates(size).contains(fps)) continue;
            if (size.getWidth()==1920 && size.getHeight()==1080) return size;
            if (fallback==null) fallback = size;
        }
        return fallback;
    }

    List<Size> sizes() {
        List<Size> result = new ArrayList<>(options.keySet());
        result.sort((a,b) -> Integer.compare(b.getWidth()*b.getHeight(), a.getWidth()*a.getHeight()));
        return result;
    }

    List<Integer> rates(Size size) { return new ArrayList<>(options.get(size).keySet()); }
    Range<Integer> range(Size size, int rate) { return options.get(size).get(rate); }

    Size preferred() {
        for (Size size : sizes()) {
            if (size.getWidth() <= 1920 && size.getHeight() <= 1080 && rates(size).contains(30)) return size;
        }
        return sizes().get(0);
    }
}

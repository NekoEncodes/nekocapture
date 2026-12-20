package com.fastcapnow.app;

import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.params.StreamConfigurationMap;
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
    private static final String AVC = MediaFormat.MIMETYPE_VIDEO_AVC;

    VideoModes(CameraCharacteristics info, StreamConfigurationMap streams) {
        Size[] outputs = streams.getOutputSizes(MediaRecorder.class);
        Range<Integer>[] ranges = info.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (outputs == null || ranges == null) return;
        List<MediaCodecInfo.VideoCapabilities> encoders = new ArrayList<>();
        for (MediaCodecInfo codec : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if (!codec.isEncoder()) continue;
            try {
                MediaCodecInfo.CodecCapabilities caps = codec.getCapabilitiesForType(AVC);
                for (int format : caps.colorFormats) {
                    if (format == MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface) {
                        encoders.add(caps.getVideoCapabilities());
                        break;
                    }
                }
            } catch (IllegalArgumentException ignored) {
                // This encoder does not offer AVC.
            }
        }
        for (Size size : outputs) {
            int w = size.getWidth(), h = size.getHeight();
            if (w > 3840 || h > 2160 || w < 320) continue;
            long minimum = streams.getOutputMinFrameDuration(MediaRecorder.class, size);
            Map<Integer, Range<Integer>> rates = new LinkedHashMap<>();
            for (int fps : new int[]{30, 24, 25, 60, 15}) {
                if (minimum * fps > 1_010_000_000L) continue;
                Range<Integer> best = null;
                for (Range<Integer> range : ranges) {
                    if (range.getUpper() == fps && (best == null || range.getLower() > best.getLower()))
                        best = range;
                }
                if (best == null) continue;
                for (MediaCodecInfo.VideoCapabilities encoder : encoders) {
                    if (encoder.areSizeAndRateSupported(w, h, fps)
                            && encoder.getBitrateRange().contains(CaptureMath.bitrate(w,h,fps))) {
                        rates.put(fps, best);
                        break;
                    }
                }
            }
            if (!rates.isEmpty()) options.put(size, rates);
        }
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

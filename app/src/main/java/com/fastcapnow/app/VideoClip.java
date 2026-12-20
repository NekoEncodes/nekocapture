package com.fastcapnow.app;

import android.media.MediaRecorder;
import android.os.SystemClock;
import android.util.Size;
import android.view.Surface;
import java.io.File;
import java.io.IOException;

final class VideoClip {
    private final MediaRecorder recorder = new MediaRecorder();
    private final File file;
    private Surface input,encoderSurface;
    private VideoLook renderer;
    private long started;
    private boolean closed,withAudio;

    VideoClip(File directory) {
        file = new File(directory, "NEKO_" + System.currentTimeMillis() + ".mp4");
    }

    void prepare(Size size, int fps, int bitrate, int orientation, boolean audio, boolean hevc, boolean hdr, Cube lut, int mix, Runnable onFailure)
            throws Exception {
        withAudio=audio;
        if (audio) recorder.setAudioSource(MediaRecorder.AudioSource.CAMCORDER);
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setVideoSize(size.getWidth(), size.getHeight());
        recorder.setVideoFrameRate(fps);
        recorder.setVideoEncodingBitRate(bitrate);
        recorder.setVideoEncoder(hevc ? MediaRecorder.VideoEncoder.HEVC : MediaRecorder.VideoEncoder.H264);
        if (hdr) {
            int level = size.getWidth()>3840 ? android.media.MediaCodecInfo.CodecProfileLevel.HEVCMainTierLevel62 :
                    android.media.MediaCodecInfo.CodecProfileLevel.HEVCMainTierLevel51;
            recorder.setVideoEncodingProfileLevel(android.media.MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10,level);
        }
        if (audio) {
            recorder.setAudioChannels(1);
            recorder.setAudioSamplingRate(48000);
            recorder.setAudioEncodingBitRate(128000);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        }
        recorder.setOrientationHint(orientation);
        recorder.setOutputFile(file);
        recorder.setOnErrorListener((r, what, extra) -> onFailure.run());
        recorder.prepare();
        encoderSurface = recorder.getSurface();
        input = encoderSurface;
        if (lut!=null && !hdr) {
            renderer = new VideoLook(onFailure);
            input = renderer.prepare(encoderSurface,size,lut,mix);
        }
    }

    File file() { return file; }

    String savedStats() {
        android.media.MediaMetadataRetriever metadata = new android.media.MediaMetadataRetriever();
        String size="";
        try {
            metadata.setDataSource(file.getPath());
            String width=metadata.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String height=metadata.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            if (width!=null && height!=null) size=" · "+width+"×"+height;
            String count = metadata.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT);
            String time = metadata.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            int average=CaptureMath.measuredFps(Long.parseLong(count),Long.parseLong(time));
            if (average>0) return size+" · "+average+" fps average";
        } catch (RuntimeException unavailable) {
            // Keep the dimensions even when the frame count is absent.
        } finally {
            try { metadata.release(); } catch (Exception ignored) {}
        }
        return size+" · frame rate unknown";
    }

    Surface surface() { return input; }
    boolean running() { return started != 0 && !closed; }
    long elapsed() { return (SystemClock.elapsedRealtime() - started) / 1000; }

    int amplitude() {
        if (!withAudio || !running()) return -1;
        try { return recorder.getMaxAmplitude(); }
        catch (RuntimeException unavailable) { return -1; }
    }

    void start() {
        recorder.start();
        if (renderer!=null) renderer.start();
        started = SystemClock.elapsedRealtime();
    }

    boolean finish() {
        if (closed) return false;
        boolean recording = running();
        closed = true;
        if (renderer!=null) renderer.close();
        boolean saved = false;
        try {
            if (recording) {
                recorder.stop();
                saved = file.length() > 0;
            }
        } catch (RuntimeException ignored) {
            // A stop before the first key frame can leave an invalid container.
        } finally {
            recorder.release();
            if (encoderSurface != null) encoderSurface.release();
            if (!saved) file.delete();
        }
        return saved;
    }
}

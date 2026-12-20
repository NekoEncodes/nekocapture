package com.fastcapnow.app;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.*;
import android.media.*;
import android.os.*;
import android.util.Size;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class CameraActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private FrameLayout frame;
    private SurfaceView view;
    private Button light, shutter;
    private SeekBar slider;
    private TextView status;
    private CameraDevice device;
    private CameraCharacteristics info;
    private CameraCaptureSession session;
    private ImageReader jpeg, raw;
    private boolean active, lit, opening;
    private int generation, strength = 1, maximum = 1, rotation;
    private Shot shot;

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(Color.rgb(12,13,17));
        root.setOnApplyWindowInsetsListener((v,i) -> {
            v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(),
                    i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
            return i;
        });
        status = new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setTextColor(0xffbff9de);
        status.setText("nekoCapture");
        root.addView(status,-1,dp(52));
        frame = new FrameLayout(this);
        root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(dp(16),0,dp(16),0);
        light = new Button(this);
        light.setText("Light off");
        light.setEnabled(false);
        light.setOnClickListener(v -> { lit = !lit; repeat(); });
        controls.addView(light);
        slider = new SeekBar(this);
        slider.setVisibility(View.GONE);
        slider.setContentDescription("Torch brightness");
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar,int progress,boolean user) {
                if (user) {
                    strength = progress + 1;
                    lit = true;
                    repeat();
                }
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        controls.addView(slider,new LinearLayout.LayoutParams(0,dp(52),1));
        root.addView(controls,-1,dp(64));
        shutter = new Button(this);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.WHITE);
        circle.setStroke(dp(5),0xff84dfb8);
        shutter.setBackground(circle);
        shutter.setContentDescription("Take photo. Hold for RAW and JPEG");
        shutter.setEnabled(false);
        shutter.setOnClickListener(v -> take(false));
        shutter.setOnLongClickListener(v -> { take(true); return true; });
        root.addView(shutter,dp(76),dp(76));
        root.addView(new Space(this),1,dp(22));
        setContentView(root);
        status.setOnClickListener(v -> { if (device == null) start(); });
        if (!allowed()) requestPermissions(new String[]{Manifest.permission.CAMERA},1);
    }

    private boolean allowed() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results) {
        super.onRequestPermissionsResult(code,names,results);
        if (allowed()) start();
        else status.setText("Allow Camera in app permissions, then return");
    }

    @Override protected void onResume() {
        super.onResume();
        active = true;
        frame.post(this::start);
    }

    @Override protected void onPause() {
        active = false;
        closeCamera();
        super.onPause();
    }

    @Override protected void onDestroy() {
        writer.shutdown();
        super.onDestroy();
    }

    private void closeCamera() {
        generation++;
        opening = lit = false;
        if (session != null) session.close();
        if (device != null) device.close();
        if (shot != null) shot.release();
        if (jpeg != null && !saving.contains(jpeg)) jpeg.close();
        if (raw != null && !saving.contains(raw)) raw.close();
        session = null;
        device = null;
        jpeg = raw = null;
        shot = null;
        view = null;
        frame.removeAllViews();
        enable(false);
    }

    private void fail() {
        closeCamera();
        status.setText("Camera unavailable · tap here to retry");
    }

    private static long area(Size s) { return (long)s.getWidth()*s.getHeight(); }

    private ImageReader reader(Size size,int format) {
        ImageReader reader = ImageReader.newInstance(size.getWidth(),size.getHeight(),format,3);
        int token = generation;
        reader.setOnImageAvailableListener(source -> {
            if (generation != token || (source != jpeg && source != raw)) return;
            Image image = source.acquireNextImage();
            if (image == null) return;
            if (shot == null || !shot.accept(image)) image.close();
            else shot.finishIfReady();
        },main);
        return reader;
    }

    private void start() {
        if (!active || !allowed() || opening || view != null || device != null || frame.getWidth()==0) return;
        opening = true;
        int token = ++generation;
        CameraManager manager = getSystemService(CameraManager.class);
        try {
            for (String id : manager.getCameraIdList()) {
                info = manager.getCameraCharacteristics(id);
                if (!Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(
                        info.get(CameraCharacteristics.LENS_FACING))) continue;
                rotation = info.get(CameraCharacteristics.SENSOR_ORIENTATION);
                maximum = strength = 1;
                if (Build.VERSION.SDK_INT >= 35) {
                    Integer max = info.get(CameraCharacteristics.FLASH_TORCH_STRENGTH_MAX_LEVEL);
                    if (max != null && max > 1 && info.getAvailableCaptureRequestKeys()
                            .contains(CaptureRequest.FLASH_STRENGTH_LEVEL)) maximum = max;
                }
                slider.setMax(maximum-1);
                slider.setProgress(0);
                slider.setVisibility(maximum>1 ? View.VISIBLE : View.GONE);
                light.setVisibility(Boolean.TRUE.equals(info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))
                        ? View.VISIBLE : View.GONE);
                android.hardware.camera2.params.StreamConfigurationMap map =
                        info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                Size photo = Collections.max(Arrays.asList(map.getOutputSizes(ImageFormat.JPEG)),
                        Comparator.comparingLong(CameraActivity::area));
                jpeg = reader(photo,ImageFormat.JPEG);
                Size[] sizes = map.getOutputSizes(ImageFormat.RAW_SENSOR);
                if (sizes != null && sizes.length>0)
                    raw = reader(Collections.max(Arrays.asList(sizes),
                            Comparator.comparingLong(CameraActivity::area)),ImageFormat.RAW_SENSOR);
                Size preview = Collections.min(Arrays.asList(map.getOutputSizes(SurfaceHolder.class)),
                        Comparator.comparingDouble(s -> Math.abs((double)s.getWidth()/s.getHeight()
                                -(double)photo.getWidth()/photo.getHeight())*100
                                + Math.abs(area(s)-1500000)/1500000.0));
                view = new SurfaceView(this);
                SurfaceHolder holder = view.getHolder();
                holder.setFixedSize(preview.getWidth(),preview.getHeight());
                holder.addCallback(new SurfaceHolder.Callback() {
                    public void surfaceCreated(SurfaceHolder h) {}
                    public void surfaceDestroyed(SurfaceHolder h) {
                        if (token == generation) main.post(() -> {
                            if (token == generation) { closeCamera(); start(); }
                        });
                    }
                    public void surfaceChanged(SurfaceHolder h,int f,int w,int height) {
                        if (token != generation || !opening) return;
                        opening = false;
                        try {
                            manager.openCamera(id,new CameraDevice.StateCallback() {
                                public void onOpened(CameraDevice camera) {
                                    if (token != generation) { camera.close(); return; }
                                    device = camera;
                                    configure(token);
                                }
                                public void onDisconnected(CameraDevice camera) {
                                    camera.close();
                                    if (token == generation) fail();
                                }
                                public void onError(CameraDevice camera,int error) {
                                    onDisconnected(camera);
                                }
                            },main);
                        } catch (Exception e) { fail(); }
                    }
                });
                double ratio = (double)preview.getHeight()/preview.getWidth();
                if (rotation%180==0) ratio = 1/ratio;
                int width = Math.min(frame.getWidth(),(int)(frame.getHeight()*ratio));
                frame.addView(view,new FrameLayout.LayoutParams(width,(int)(width/ratio),Gravity.CENTER));
                return;
            }
            fail();
        } catch (Exception e) { fail(); }
    }

    private void configure(int token) {
        List<Surface> outputs = new ArrayList<>();
        outputs.add(view.getHolder().getSurface());
        outputs.add(jpeg.getSurface());
        if (raw != null) outputs.add(raw.getSurface());
        try {
            device.createCaptureSession(outputs,new CameraCaptureSession.StateCallback() {
                public void onConfigured(CameraCaptureSession value) {
                    if (generation != token) { value.close(); return; }
                    session = value;
                    repeat();
                }
                public void onConfigureFailed(CameraCaptureSession value) {
                    value.close();
                    if (generation == token) fallback(token);
                }
            },main);
        } catch (Exception e) { fallback(token); }
    }

    private void fallback(int token) {
        if (raw == null) { fail(); return; }
        raw.close();
        raw = null;
        configure(token);
    }

    private CaptureRequest.Builder request(int template) throws CameraAccessException {
        CaptureRequest.Builder b = device.createCaptureRequest(template);
        b.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_ON);
        for (int mode : info.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES))
            if (mode == CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                b.set(CaptureRequest.CONTROL_AF_MODE,mode);
        if (light.getVisibility()==View.VISIBLE)
            b.set(CaptureRequest.FLASH_MODE,lit ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
        if (lit && maximum>1 && Build.VERSION.SDK_INT>=35)
            b.set(CaptureRequest.FLASH_STRENGTH_LEVEL,strength);
        return b;
    }

    private void enable(boolean enabled) {
        shutter.setEnabled(enabled);
        shutter.setAlpha(enabled ? 1f : .4f);
        light.setEnabled(enabled);
        slider.setEnabled(enabled);
    }

    private void repeat() {
        if (session == null) return;
        try {
            CaptureRequest.Builder b = request(CameraDevice.TEMPLATE_PREVIEW);
            b.addTarget(view.getHolder().getSurface());
            session.setRepeatingRequest(b.build(),null,main);
            enable(true);
            light.setText(lit ? "Light on" : "Light off");
            status.setText(lit && maximum>1 ? "Light   "+strength+" / "+maximum :
                    raw == null ? "JPEG" : "Tap for JPEG   ·   Hold for RAW + JPEG");
        } catch (Exception e) {
            if (lit && maximum>1) {
                maximum = 1;
                slider.setVisibility(View.GONE);
                lit = false;
                repeat();
            } else fail();
        }
    }

    private void take(boolean pair) {
        if (session == null || shot != null || saving.contains(jpeg)) return;
        if (pair && raw == null) { status.setText("RAW unavailable · tap for JPEG"); return; }
        enable(false);
        status.setText("Capturing…");
        Shot current = new Shot(pair);
        shot = current;
        try {
            CaptureRequest.Builder b = request(CameraDevice.TEMPLATE_STILL_CAPTURE);
            b.set(CaptureRequest.JPEG_ORIENTATION,rotation);
            b.addTarget(jpeg.getSurface());
            if (pair) b.addTarget(raw.getSurface());
            session.capture(b.build(),new CameraCaptureSession.CaptureCallback() {
                @Override public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest r,TotalCaptureResult result) {
                    if (shot != current) return;
                    current.result = result;
                    current.finishIfReady();
                }
                @Override public void onCaptureFailed(CameraCaptureSession s,CaptureRequest r,CaptureFailure failure) {
                    if (shot == current) fail();
                }
            },main);
            main.postDelayed(() -> { if (shot == current) fail(); },10000);
        } catch (Exception e) { fail(); }
    }

    private final class Shot {
        final boolean pair;
        Image jpg, sensor;
        TotalCaptureResult result;
        Shot(boolean pair) { this.pair = pair; }

        boolean accept(Image image) {
            if (image.getFormat()==ImageFormat.JPEG && jpg==null) jpg = image;
            else if (pair && image.getFormat()==ImageFormat.RAW_SENSOR && sensor==null) sensor = image;
            else return false;
            return true;
        }

        void release() {
            if (jpg != null) jpg.close();
            if (sensor != null) sensor.close();
        }

        void finishIfReady() {
            if (result==null || jpg==null || (pair && sensor==null)) return;
            int token = generation;
            CameraCharacteristics metadata = info;
            int orientation = rotation;
            shot = null;
            ImageReader oldJpeg = jpeg, oldRaw = raw;
            saving.add(oldJpeg);
            if (oldRaw != null) saving.add(oldRaw);
            status.setText("Saving…");
            writer.execute(() -> {
                String message;
                try {
                    save(metadata,orientation);
                    message = pair ? "Saved RAW + JPEG" : "Saved JPEG";
                } catch (Exception e) { message = "Save failed · check free space"; }
                finally { release(); }
                String label = message;
                main.post(() -> {
                    saving.remove(oldJpeg);
                    saving.remove(oldRaw);
                    if (generation != token) {
                        oldJpeg.close();
                        if (oldRaw != null) oldRaw.close();
                        return;
                    }
                    enable(true);
                    status.setText(label);
                });
            });
        }

        void save(CameraCharacteristics metadata,int orientation) throws IOException {
            File dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
            if (dir == null) throw new IOException("Pictures unavailable");
            String name = "NEKO_"+System.currentTimeMillis();
            File photo = new File(dir,name+".jpg");
            File negative = new File(dir,name+".dng");
            boolean complete = false;
            try {
                try (FileOutputStream out = new FileOutputStream(photo)) {
                    java.nio.ByteBuffer data = jpg.getPlanes()[0].getBuffer();
                    while (data.hasRemaining()) out.getChannel().write(data);
                }
                if (pair) {
                    try (DngCreator dng = new DngCreator(metadata,result);
                         FileOutputStream out = new FileOutputStream(negative)) {
                        dng.setOrientation(new int[]{1,6,3,8}[orientation/90]);
                        dng.writeImage(out,sensor);
                    }
                }
                complete = true;
            } finally {
                if (!complete) {
                    photo.delete();
                    if (pair) negative.delete();
                }
            }
        }
    }

    // Keep image buffers alive across onPause until the worker finishes writing.
    private final Set<ImageReader> saving = new HashSet<>();
}

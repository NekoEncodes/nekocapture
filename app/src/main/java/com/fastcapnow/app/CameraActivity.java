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

    private Button lens, resolution, zoom;
    private String selectedId;
    private Size selectedSize;
    private float ratioSetting = 1f;
    private final Map<String,String> cameras = new LinkedHashMap<>();
    private final List<Size> sizes = new ArrayList<>();
    private final List<Float> ratios = new ArrayList<>();

    private Button control(LinearLayout row, View.OnClickListener action) {
        Button button = new Button(this);
        button.setTextSize(13);
        button.setAllCaps(false);
        button.setEnabled(false);
        button.setOnClickListener(action);
        row.addView(button,new LinearLayout.LayoutParams(0,dp(48),1));
        return button;
    }

    private void choose(String title,String[] labels,int checked,java.util.function.IntConsumer apply) {
        int token = generation;
        new android.app.AlertDialog.Builder(this).setTitle(title)
            .setSingleChoiceItems(labels,checked,(dialog,index) -> {
                dialog.dismiss();
                if (token == generation && index != checked) apply.accept(index);
            }).setNegativeButton("Cancel",null).show();
    }

    private void restart() {
        closeCamera();
        status.setText("Opening camera…");
        frame.post(this::start);
    }

    private void chooseLens() {
        List<String> ids = new ArrayList<>(cameras.keySet());
        choose("Rear cameras",cameras.values().toArray(new String[0]),ids.indexOf(selectedId),i -> {
            selectedId = ids.get(i);
            resetLens();
            restart();
        });
    }

    private static String megapixels(Size size) {
        return String.format(Locale.US,"%.2f MP",area(size)/1000000.0);
    }

    private void chooseSize() {
        String[] labels = new String[sizes.size()];
        for (int i=0;i<labels.length;i++) {
            Size size = sizes.get(i);
            labels[i] = megapixels(size)+"  ·  "+size.getWidth()+" × "+size.getHeight();
        }
        choose("JPEG resolution",labels,sizes.indexOf(selectedSize),i -> {
            selectedSize = sizes.get(i);
            restart();
        });
    }

    private void chooseZoom() {
        String[] labels = new String[ratios.size()];
        for (int i=0;i<labels.length;i++) labels[i] = ratios.get(i)+"×";
        choose("Zoom · automatic lens selection",labels,ratios.indexOf(ratioSetting),i -> {
            setZoom(ratios.get(i));
        });
    }

    private void discover(CameraManager manager) throws CameraAccessException {
        cameras.clear();
        for (String id : manager.getCameraIdList()) {
            CameraCharacteristics c = manager.getCameraCharacteristics(id);
            if (!Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(
                    c.get(CameraCharacteristics.LENS_FACING))) continue;
            android.hardware.camera2.params.StreamConfigurationMap streams =
                    c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (streams == null || streams.getOutputSizes(ImageFormat.JPEG)==null ||
                    streams.getOutputSizes(SurfaceHolder.class)==null) continue;
            float[] focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
            String detail = c.getPhysicalCameraIds().size()>1 ? "Automatic" :
                    focal==null || focal.length==0 ? "Rear" : focal[0]+" mm";
            cameras.put(id,"Camera "+id+"  ·  "+detail);
        }
        if (!cameras.containsKey(selectedId)) {
            selectedId = cameras.keySet().iterator().next();
            resetLens();
        }
        lens.setText("Lens "+selectedId);
        lens.setVisibility(cameras.size()>1 ? View.VISIBLE : View.GONE);
    }

    private Button modeButton, settings, minus, plus;
    private TextView clock, meter;
    private View grid;
    private android.content.SharedPreferences prefs;
    private boolean video, nativeZoom;
    private Size movieSize;
    private int fps = 30, exposure, whiteBalance = CaptureRequest.CONTROL_AWB_MODE_AUTO;
    private VideoModes movies;
    private VideoClip clip;
    private CountDownTimer countdown;

    private boolean recording() { return clip != null && clip.running(); }
    private boolean audio() {
        return prefs.getBoolean("audio",false)
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
    }

    private void message(String text) {
        Toast.makeText(this,text,Toast.LENGTH_SHORT).show();
    }

    private void setZoom(float value) {
        if (!zoom.isEnabled() || ratios.size()<2) return;
        ratioSetting = CaptureMath.zoom(value,ratios.get(0),ratios.get(ratios.size()-1));
        zoom.setText(String.format(Locale.US,"%.2f×",ratioSetting));
        repeat();
    }

    private void addGestures() {
        ScaleGestureDetector detector = new ScaleGestureDetector(this,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector gesture) {
                setZoom(ratioSetting * gesture.getScaleFactor());
                return true;
            }
        });
        frame.setOnTouchListener((v,event) -> {
            detector.onTouchEvent(event);
            return true;
        });
    }

    private void attachGrid(int width,int height) {
        grid = new View(this) {
            private final Paint paint = new Paint();
            @Override protected void onDraw(Canvas canvas) {
                paint.setColor(0x90ffffff);
                for (int i=1;i<=2;i++) {
                    float x = getWidth()*i/3f, y = getHeight()*i/3f;
                    canvas.drawLine(x,0,x,getHeight(),paint);
                    canvas.drawLine(0,y,getWidth(),y,paint);
                }
            }
        };
        grid.setVisibility(prefs.getBoolean("grid",false) ? View.VISIBLE : View.GONE);
        frame.addView(grid,new FrameLayout.LayoutParams(width,height,Gravity.CENTER));
    }

    private void updateButtons() {
        boolean running = recording();
        modeButton.setText(video ? "Photo" : "Video");
        modeButton.setContentDescription(video ? "Switch to photo" : "Switch to video");
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(running ? GradientDrawable.RECTANGLE : GradientDrawable.OVAL);
        if (running) shape.setCornerRadius(dp(16));
        shape.setColor(video ? 0xffed495b : Color.WHITE);
        shape.setStroke(dp(4),video ? Color.WHITE : 0xff84dfb8);
        shutter.setBackground(shape);
        shutter.setText(running ? "STOP" : video ? "REC" : "");
        shutter.setContentDescription(running ? "Stop recording" :
                video ? "Start recording" : "Take photo. Hold for RAW and JPEG");
    }

    private long lightStarted;
    private int reportedMax;
    private int failedFrames;

    private boolean hot() {
        return Build.VERSION.SDK_INT >= 29 &&
                getSystemService(PowerManager.class).getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_MODERATE;
    }

    private void toggleLight(boolean on) {
        if (on && hot()) {
            message("Light unavailable while phone is warm");
            on = false;
        }
        if (on && !lit) lightStarted = SystemClock.elapsedRealtime();
        lit = on;
        if (!lit) {
            strength = 1;
            slider.setProgress(0);
        }
        repeat();
    }

    private void checkLight() {
        if (!lit) return;
        boolean warm = hot();
        if (!warm && !CaptureMath.lightExpired(lightStarted,SystemClock.elapsedRealtime(),
                prefs.getInt("timeout",120))) return;
        message(warm ? "Light off · thermal limit" : "Light off · timer reached");
        toggleLight(false);
    }

    private void showCameraInfo() {
        String torch = light.getVisibility()!=View.VISIBLE ? "Unavailable" :
                maximum>1 ? "Levels 1–"+maximum : "On/off only";
        String range = ratios.get(0)+"× to "+ratios.get(ratios.size()-1)+"×";
        String details = cameras.get(selectedId)+"\nAndroid API "+Build.VERSION.SDK_INT+
            "\nTorch control   ·   "+torch+"\nCamera-reported maximum   ·   "+
            (reportedMax>0 ? Integer.toString(reportedMax) : "Unknown")+
            "\nZoom   ·   "+range+"\nThermal status   ·   "+
            (Build.VERSION.SDK_INT<29 ? "Unavailable" : hot() ? "Light locked" : "Below cutoff")+
            "\n\nTorch levels are device-defined steps. The phone controls the LED driver."+
            "\n\n"+(video ? "H.264 MP4   ·   "+movieSize+"   ·   "+movies.range(movieSize,fps)+" fps"
                    : "JPEG   ·   "+selectedSize+"\nRAW   ·   "+(raw!=null ? "Available" : "Unavailable"));
        new android.app.AlertDialog.Builder(this).setTitle("Camera info")
            .setMessage(details).setPositiveButton("Close",null).show();
    }

    private long freeBytes() {
        File dir = getExternalFilesDir(video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES);
        return dir == null ? 0 : dir.getUsableSpace();
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            if (!active) return;
            checkLight();
            long free = freeBytes();
            String time = android.text.format.DateFormat.getTimeFormat(CameraActivity.this).format(new Date());
            String space = android.text.format.Formatter.formatFileSize(CameraActivity.this,free);
            clock.setText(time+"   ·   "+space+" free");
            boolean low = free <= CaptureMath.RESERVE;
            clock.setTextColor(low ? 0xffff8080 : 0xffc5ccd6);
            if (video && movieSize != null) {
                int bitrate = CaptureMath.bitrate(movieSize.getWidth(),movieSize.getHeight(),fps);
                long left = CaptureMath.remaining(free,bitrate,audio());
                String label = recording() ? "● REC "+CaptureMath.duration(clip.elapsed()) :
                        fps+" fps  ·  "+(audio() ? "Mic on" : "Silent");
                meter.setText(label+"    ~"+CaptureMath.duration(left)+" left");
                meter.setTextColor(recording() ? 0xffff8585 : 0xffbff9de);
                if (low && recording()) endVideo("Low space");
            } else {
                meter.setText(low ? "Low storage" : "PHOTO");
                meter.setTextColor(low ? 0xffff8080 : 0xffbff9de);
            }
            main.postDelayed(this,1000);
        }
    };

    private void chooseVideoSize() {
        List<Size> choices = movies.sizes();
        String[] labels = new String[choices.size()];
        for (int i=0;i<labels.length;i++) labels[i] = choices.get(i).toString().replace("x"," × ");
        choose("Video resolution",labels,choices.indexOf(movieSize),i -> {
            movieSize = choices.get(i);
            restart();
        });
    }

    private void configureMovie() {
        List<Integer> rates = movies.rates(movieSize);
        if (!rates.contains(fps)) fps = rates.get(0);
        resolution.setText(movieSize.getHeight()+"p");
    }

    private void startVideo() {
        if (session == null || clip != null || !video) return;
        File dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (dir == null || dir.getUsableSpace() <= CaptureMath.RESERVE + 16*1024*1024) {
            message("Free more storage before recording");
            return;
        }
        enable(false);
        status.setText("Starting video…");
        int token = generation;
        try {
            VideoClip current = new VideoClip(dir);
            clip = current;
            current.prepare(movieSize,fps,rotation,audio(),() -> {
                if (clip == current) endVideo("Recorder error");
            });
            session.close();
            session = null;
            configure(token);
            main.postDelayed(() -> {
                if (clip == current && !recording()) endVideo("Video start timed out");
            },8000);
        } catch (Exception e) { endVideo("Try a smaller video size or lower frame rate"); }
    }

    private void endVideo(String reason) {
        if (clip == null && reason.isEmpty()) return;
        if (!reason.isEmpty()) message(reason);
        restart();
    }

    private void finishClip() {
        if (clip == null) return;
        VideoClip current = clip;
        clip = null;
        boolean started = current.running();
        boolean saved = current.finish();
        if (started) message(saved ? "Saved MP4 in Movies" : "Clip could not be saved");
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        updateButtons();
    }

    private void press(boolean pair) {
        if (video) {
            if (recording()) endVideo("");
            else startVideo();
            return;
        }
        if (countdown != null) {
            countdown.cancel();
            countdown = null;
            repeat();
            return;
        }
        int seconds = prefs.getInt("delay",0);
        if (seconds==0) { take(pair); return; }
        enable(false);
        shutter.setEnabled(true);
        countdown = new CountDownTimer(seconds*1000L,250) {
            public void onTick(long ms) { status.setText("Photo in "+((ms+999)/1000)+" s · tap to cancel"); }
            public void onFinish() {
                countdown = null;
                enable(true);
                take(pair);
            }
        }.start();
    }

    private boolean stabilizationAvailable() {
        int[] modes = info.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES);
        if (modes != null) for (int mode : modes)
            if (mode == CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON) return true;
        return false;
    }

    private void toggle(String key) {
        prefs.edit().putBoolean(key,!prefs.getBoolean(key,false)).apply();
    }

    private void integerChoice(String title,String key,int fallback,Integer... values) {
        String[] labels = new String[values.length];
        for (int i=0;i<labels.length;i++) labels[i] = values[i].toString();
        choose(title,labels,Arrays.asList(values).indexOf(prefs.getInt(key,fallback)),
                i -> prefs.edit().putInt(key,values[i]).apply());
    }

    private void showSettings() {
        int token = generation;
        Map<String,Runnable> actions = new LinkedHashMap<>();
        actions.put("Rear camera   ·   "+cameras.get(selectedId),this::chooseLens);
        if (video) {
            actions.put("Video size   ·   "+movieSize,this::chooseVideoSize);
            actions.put("Frame rate   ·   "+fps+" fps",() -> {
                List<Integer> rates = movies.rates(movieSize);
                String[] labels = new String[rates.size()];
                for (int i=0;i<labels.length;i++) labels[i] = rates.get(i)+" fps";
                choose("Target frame rate",labels,rates.indexOf(fps),i -> {
                    fps = rates.get(i);
                    restart();
                });
            });
            actions.put("Microphone   ·   "+(audio() ? "On" : "Off"),() -> {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},2);
                else toggle("audio");
            });
            if (stabilizationAvailable())
                actions.put("Stabilization   ·   "+(prefs.getBoolean("steady",false) ? "On" : "Off"),
                        () -> { toggle("steady"); repeat(); });
        } else {
            actions.put("JPEG size   ·   "+selectedSize,this::chooseSize);
            actions.put("JPEG quality   ·   "+prefs.getInt("quality",95)+"%",
                    () -> integerChoice("JPEG quality (%)","quality",95,80,90,95,100));
            actions.put("Self-timer   ·   "+prefs.getInt("delay",0)+" s",
                    () -> integerChoice("Delay in seconds","delay",0,0,2,5,10));
        }
        android.util.Range<Integer> range = info.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
        android.util.Rational step = info.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
        if (range != null && step != null && range.getUpper()>range.getLower()) {
            actions.put(String.format(Locale.US,"Exposure   ·   %+.2f EV",exposure*step.floatValue()),() -> {
                String[] labels = new String[range.getUpper()-range.getLower()+1];
                for (int i=0;i<labels.length;i++)
                    labels[i] = String.format(Locale.US,"%+.2f EV",(range.getLower()+i)*step.floatValue());
                choose("Exposure compensation",labels,exposure-range.getLower(),i -> {
                    exposure = range.getLower()+i;
                    repeat();
                });
            });
        }
        String[] names = {"","Auto","Incandescent","Fluorescent","Warm fluorescent",
                "Daylight","Cloudy","Twilight","Shade"};
        List<Integer> modes = new ArrayList<>();
        int[] available = info.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES);
        if (available != null) for (int id : available)
            if (id>0 && id<names.length) modes.add(id);
        if (modes.size()>1) actions.put("White balance   ·   "+names[whiteBalance],() -> {
            String[] labels = new String[modes.size()];
            for (int i=0;i<labels.length;i++) labels[i] = names[modes.get(i)];
            choose("White balance",labels,modes.indexOf(whiteBalance),i -> {
                whiteBalance = modes.get(i);
                repeat();
            });
        });
        actions.put("Thirds grid   ·   "+(prefs.getBoolean("grid",false) ? "On" : "Off"),() -> {
            toggle("grid");
            grid.setVisibility(prefs.getBoolean("grid",false) ? View.VISIBLE : View.GONE);
        });
        if (light.getVisibility()==View.VISIBLE)
            actions.put("Light timeout   ·   "+prefs.getInt("timeout",120)+" s",
                    () -> integerChoice("Light timeout in seconds","timeout",120,30,60,120,300));
        actions.put("Camera info",this::showCameraInfo);
        actions.put("Reset camera settings",() -> {
            prefs.edit().clear().apply();
            selectedId = null;
            movieSize = null;
            fps = 30;
            restart();
        });
        List<Runnable> items = new ArrayList<>(actions.values());
        new android.app.AlertDialog.Builder(this).setTitle(video ? "Video settings" : "Photo settings")
            .setItems(actions.keySet().toArray(new String[0]),(dialog,i) -> {
                if (generation == token && settings.isEnabled()) items.get(i).run();
            }).setNegativeButton("Close",null).show();
    }

    private void resetLens() {
        selectedSize = movieSize = null;
        ratioSetting = 1f;
        exposure = 0;
        whiteBalance = CaptureRequest.CONTROL_AWB_MODE_AUTO;
        movies = null;
        fps = 30;
    }

    private void configureZoom() {
        ratios.clear();
        nativeZoom = false;
        float low = 1f, high = 1f;
        if (Build.VERSION.SDK_INT>=30 && info.getAvailableCaptureRequestKeys()
                .contains(CaptureRequest.CONTROL_ZOOM_RATIO)) {
            android.util.Range<Float> bounds = info.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE);
            if (bounds != null) {
                nativeZoom = true;
                low = bounds.getLower();
                high = bounds.getUpper();
            }
        }
        if (!nativeZoom && info.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)!=null) {
            Float max = info.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
            if (max != null) high = max;
        }
        ratios.add(low);
        for (float value : new float[]{1,2,3,5,10})
            if (value>low && value<high) ratios.add(value);
        if (high>low) ratios.add(high);
        ratioSetting = CaptureMath.zoom(ratioSetting,low,high);
        for (Button button : new Button[]{minus,plus,zoom})
            button.setVisibility(high>low ? View.VISIBLE : View.GONE);
        zoom.setText(String.format(Locale.US,"%.2f×",ratioSetting));
    }

    private void applyZoom(CaptureRequest.Builder b) {
        if (ratios.size()<2) return;
        if (nativeZoom && Build.VERSION.SDK_INT>=30) {
            b.set(CaptureRequest.CONTROL_ZOOM_RATIO,ratioSetting);
        } else {
            Rect sensor = info.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
            Rect crop = new Rect(sensor);
            crop.inset((int)((sensor.width()-sensor.width()/ratioSetting)/2),
                    (int)((sensor.height()-sensor.height()/ratioSetting)/2));
            b.set(CaptureRequest.SCALER_CROP_REGION,crop);
        }
    }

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
        prefs = getSharedPreferences("camera",MODE_PRIVATE);
        clock = new TextView(this);
        clock.setGravity(Gravity.CENTER);
        clock.setTextSize(13);
        root.addView(clock,-1,dp(26));
        meter = new TextView(this);
        meter.setGravity(Gravity.CENTER);
        meter.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(meter,-1,dp(25));
        status = new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setTextColor(0xffbff9de);
        status.setText("nekoCapture");
        root.addView(status,-1,dp(30));
        LinearLayout row = new LinearLayout(this);
        lens = control(row,v -> chooseLens());
        resolution = control(row,v -> { if (video) chooseVideoSize(); else chooseSize(); });
        settings = control(row,v -> showSettings());
        settings.setText("Settings");
        root.addView(row,-1,dp(48));
        frame = new FrameLayout(this);
        root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        addGestures();
        LinearLayout scale = new LinearLayout(this);
        minus = control(scale,v -> setZoom(ratioSetting/1.25f));
        minus.setText("−");
        minus.setContentDescription("Zoom out");
        zoom = control(scale,v -> chooseZoom());
        plus = control(scale,v -> setZoom(ratioSetting*1.25f));
        plus.setText("+");
        plus.setContentDescription("Zoom in");
        root.addView(scale,-1,dp(48));
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(dp(16),0,dp(16),0);
        light = new Button(this);
        light.setText("Light off");
        light.setEnabled(false);
        light.setOnClickListener(v -> toggleLight(!lit));
        controls.addView(light);
        slider = new SeekBar(this);
        slider.setVisibility(View.GONE);
        slider.setContentDescription("Torch brightness");
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar,int progress,boolean user) {
                if (user && maximum>1) {
                    strength = CaptureMath.torchLevel(progress+1,maximum);
                    toggleLight(true);
                }
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        controls.addView(slider,new LinearLayout.LayoutParams(0,dp(52),1));
        root.addView(controls,-1,dp(52));
        shutter = new Button(this);
        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER);
        modeButton = control(bottom,v -> { video = !video; restart(); });
        shutter.setEnabled(false);
        shutter.setTextColor(Color.WHITE);
        shutter.setTextSize(12);
        shutter.setPadding(0,0,0,0);
        shutter.setOnClickListener(v -> press(false));
        shutter.setOnLongClickListener(v -> { press(true); return true; });
        bottom.addView(shutter,dp(76),dp(76));
        Button reset = control(bottom,v -> setZoom(1f));
        reset.setText("1×");
        reset.setContentDescription("Reset zoom");
        reset.setEnabled(true);
        root.addView(bottom,-1,dp(88));
        updateButtons();
        setContentView(root);
        status.setOnClickListener(v -> { if (device == null) start(); });
        if (!allowed()) requestPermissions(new String[]{Manifest.permission.CAMERA},1);
    }

    private boolean allowed() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results) {
        super.onRequestPermissionsResult(code,names,results);
        if (code==2) {
            boolean granted = checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
            prefs.edit().putBoolean("audio",granted).apply();
            message(granted ? "Microphone on" : "Microphone off · videos will be silent");
        }
        if (allowed()) start();
        else status.setText("Allow Camera in app permissions, then return");
    }

    @Override protected void onResume() {
        super.onResume();
        active = true;
        tick.run();
        frame.post(this::start);
    }

    @Override protected void onPause() {
        active = false;
        main.removeCallbacks(tick);
        closeCamera();
        super.onPause();
    }

    @Override protected void onDestroy() {
        writer.shutdown();
        super.onDestroy();
    }

    private void closeCamera() {
        generation++;
        if (countdown != null) { countdown.cancel(); countdown = null; }
        if (session != null) {
            try { session.stopRepeating(); } catch (CameraAccessException | IllegalStateException ignored) {}
        }
        opening = lit = false;
        if (session != null) session.close();
        if (device != null) device.close();
        finishClip();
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
        selectedId = null;
        resetLens();
        video = false;
        updateButtons();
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
            discover(manager);
            updateButtons();
            String id = selectedId;
            info = manager.getCameraCharacteristics(id);
            configureZoom();
            rotation = info.get(CameraCharacteristics.SENSOR_ORIENTATION);
            maximum = strength = 1;
            reportedMax = failedFrames = 0;
            if (Build.VERSION.SDK_INT >= 35) {
                Integer max = info.get(CameraCharacteristics.FLASH_TORCH_STRENGTH_MAX_LEVEL);
                reportedMax = max == null ? 0 : max;
                if (Boolean.TRUE.equals(info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))
                        && reportedMax > 1 && info.getAvailableCaptureRequestKeys()
                        .contains(CaptureRequest.FLASH_STRENGTH_LEVEL)) maximum = max;
            }
            slider.setMax(maximum-1);
            slider.setProgress(0);
            slider.setVisibility(maximum>1 ? View.VISIBLE : View.GONE);
            light.setVisibility(Boolean.TRUE.equals(info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))
                    ? View.VISIBLE : View.GONE);
            android.hardware.camera2.params.StreamConfigurationMap map =
                    info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (video) {
                if (movies == null) movies = new VideoModes(info,map);
                if (movies.sizes().isEmpty()) {
                    message("No compatible H.264 modes on this camera");
                    video = false;
                    updateButtons();
                } else {
                    if (!movies.sizes().contains(movieSize)) movieSize = movies.preferred();
                    configureMovie();
                }
            }
            if (!video) {
                Size[] normal = map.getOutputSizes(ImageFormat.JPEG);
                sizes.clear();
                sizes.addAll(Arrays.asList(normal));
                Size[] high = map.getHighResolutionOutputSizes(ImageFormat.JPEG);
                if (high != null) for (Size size : high)
                    if (!sizes.contains(size)) sizes.add(size);
                sizes.sort(Comparator.comparingLong(CameraActivity::area).reversed());
                if (!sizes.contains(selectedSize))
                    selectedSize = Collections.max(Arrays.asList(normal),Comparator.comparingLong(CameraActivity::area));
                resolution.setText(megapixels(selectedSize));
                jpeg = reader(selectedSize,ImageFormat.JPEG);
                Size[] rawSizes = map.getOutputSizes(ImageFormat.RAW_SENSOR);
                if (rawSizes != null && rawSizes.length>0)
                    raw = reader(Collections.max(Arrays.asList(rawSizes),
                            Comparator.comparingLong(CameraActivity::area)),ImageFormat.RAW_SENSOR);
            }
            Size photo = video ? movieSize : selectedSize;
            Size preview = Collections.min(Arrays.asList(map.getOutputSizes(SurfaceHolder.class)),
                    Comparator.comparingDouble(s -> Math.abs((double)s.getWidth()/s.getHeight()
                            -(double)photo.getWidth()/photo.getHeight())*100
                            + (area(s)>2073600 ? 1000 : 0) + Math.abs(area(s)-1500000)/1500000.0));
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
            attachGrid(width,(int)(width/ratio));
        } catch (Exception e) { fail(); }
    }

    private void configure(int token) {
        List<Surface> outputs = new ArrayList<>();
        outputs.add(view.getHolder().getSurface());
        if (clip != null) outputs.add(clip.surface());
        if (jpeg != null) outputs.add(jpeg.getSurface());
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
        if (clip != null) { endVideo("Video configuration rejected · try 1080p at 30 fps"); return; }
        if (raw == null) { fail(); return; }
        raw.close();
        raw = null;
        configure(token);
    }

    private CaptureRequest.Builder request(int template) throws CameraAccessException {
        CaptureRequest.Builder b = device.createCaptureRequest(template);
        applyZoom(b);
        b.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_ON);
        if (exposure != 0) b.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,exposure);
        if (whiteBalance != CaptureRequest.CONTROL_AWB_MODE_AUTO)
            b.set(CaptureRequest.CONTROL_AWB_MODE,whiteBalance);
        if (video) {
            b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,movies.range(movieSize,fps));
            if (stabilizationAvailable())
                b.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,prefs.getBoolean("steady",false)
                        ? CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                        : CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF);
        }
        int focus = video ? CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                : CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE;
        for (int mode : info.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES))
            if (mode == focus) b.set(CaptureRequest.CONTROL_AF_MODE,mode);
        if (light.getVisibility()==View.VISIBLE)
            b.set(CaptureRequest.FLASH_MODE,lit ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
        if (lit && maximum>1 && Build.VERSION.SDK_INT>=35)
            b.set(CaptureRequest.FLASH_STRENGTH_LEVEL,CaptureMath.torchLevel(strength,maximum));
        return b;
    }

    private void enable(boolean enabled) {
        boolean editable = enabled && clip == null;
        modeButton.setEnabled(editable);
        settings.setEnabled(editable);
        lens.setEnabled(editable);
        resolution.setEnabled(editable);
        minus.setEnabled(enabled);
        plus.setEnabled(enabled);
        zoom.setEnabled(enabled);
        shutter.setEnabled(enabled);
        shutter.setAlpha(enabled ? 1f : .4f);
        light.setEnabled(enabled);
        slider.setEnabled(enabled);
    }

    private final CameraCaptureSession.CaptureCallback monitor = new CameraCaptureSession.CaptureCallback() {
        @Override public void onCaptureCompleted(CameraCaptureSession source, CaptureRequest request,
                TotalCaptureResult result) {
            if (source == session) failedFrames = 0;
        }

        @Override public void onCaptureFailed(CameraCaptureSession source, CaptureRequest request,
                CaptureFailure failure) {
            if (source != session || failure.getReason()==CaptureFailure.REASON_FLUSHED) return;
            if (++failedFrames < 3) return;
            failedFrames = 0;
            if (lit) {
                message("Camera rejected frames · light off");
                toggleLight(false);
            } else fail();
        }
    };

    private void repeat() {
        if (session == null) return;
        try {
            CaptureRequest.Builder b = request(video ? CameraDevice.TEMPLATE_RECORD : CameraDevice.TEMPLATE_PREVIEW);
            b.addTarget(view.getHolder().getSurface());
            if (clip != null) b.addTarget(clip.surface());
            session.setRepeatingRequest(b.build(),monitor,main);
            if (clip != null && !recording()) {
                try { clip.start(); }
                catch (RuntimeException e) { endVideo("Could not start recorder"); return; }
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                updateButtons();
            }
            if (shot == null && !saving.contains(jpeg) && countdown == null) enable(true);
            light.setText(lit ? "Light on" : "Light off");
            status.setText(lit && maximum>1 ? "Light   "+strength+" / "+maximum :
                    video ? (recording() ? "Recording · tap STOP to save" : "Video · tap REC to start") :
                    raw == null ? "JPEG" : "Tap for JPEG   ·   Hold for RAW + JPEG");
        } catch (Exception e) {
            if (lit && maximum>1) {
                maximum = 1;
                slider.setVisibility(View.GONE);
                message("Dimming unavailable · light off");
                toggleLight(false);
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
            b.set(CaptureRequest.JPEG_QUALITY,(byte)prefs.getInt("quality",95));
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

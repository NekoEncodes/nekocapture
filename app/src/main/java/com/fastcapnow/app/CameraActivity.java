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
        button.setPadding(2,0,2,0);
        button.setMaxLines(1);
        button.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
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
        choose("Cameras",cameras.values().toArray(new String[0]),ids.indexOf(selectedId),i -> {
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
            prefs.edit().putString("photo."+selectedId,selectedSize.toString()).apply();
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
            Integer facing = c.get(CameraCharacteristics.LENS_FACING);
            if (facing==null || facing==CameraCharacteristics.LENS_FACING_EXTERNAL) continue;
            android.hardware.camera2.params.StreamConfigurationMap streams =
                    c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (streams == null || streams.getOutputSizes(ImageFormat.JPEG)==null ||
                    streams.getOutputSizes(SurfaceHolder.class)==null) continue;
            float[] focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
            String detail = c.getPhysicalCameraIds().size()>1 ? "Automatic" :
                    focal==null || focal.length==0 ? "Rear" : focal[0]+" mm";
            cameras.put(id,(facing==CameraCharacteristics.LENS_FACING_FRONT ? "Front " : "Rear ")+id+"  ·  "+detail);
        }
        if (!cameras.containsKey(selectedId)) {
            selectedId = cameras.keySet().iterator().next();
            for (String id : cameras.keySet()) if (cameras.get(id).startsWith("Rear")) { selectedId = id; break; }
            resetLens();
        }
        prefs.edit().putString("lens",selectedId).apply();
        lens.setText(cameras.get(selectedId).split("  ")[0]);
        lens.setVisibility(cameras.size()>1 ? View.VISIBLE : View.GONE);
    }

    private QuickSetup setup;
    private LevelView level;
    private OrientationEventListener orientationListener;
    private int phoneDegrees;
    private boolean front, hevc, askForAudio;
    private Button speed;
    private String lastClip = "";
    private final ExecutorService scanner = Executors.newSingleThreadExecutor();

    private int fileRotation() {
        return CaptureMath.orientation(rotation,phoneDegrees,front);
    }

    private String codecName() { return hevc ? "H.265" : "H.264"; }

    private void showSetup() {
        if (lit) toggleLight(false);
        setup.show(this::applySetup);
    }

    private void applySetup() {
        video = prefs.getBoolean("startVideo",false);
        hevc = prefs.getBoolean("hevc",false);
        fps = prefs.getInt("rate",30);
        movies = null;
        movieSize = null;
        askForAudio = prefs.getBoolean("audio",false)
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED;
        restart();
        if (active) requestSound();
    }

    private void requestSound() {
        if (askForAudio) {
            askForAudio = false;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},2);
        }
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,android.content.Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if (requestCode==QuickSetup.PICK_FOLDER) {
            setup.folderResult(resultCode,data);
            applySetup();
        }
    }

    private void chooseCodec() {
        choose("MP4 video codec",new String[]{"H.264 · AVC","H.265 · HEVC"},hevc?1:0,i -> {
            hevc = i==1;
            movieSize = null;
            fps = prefs.getInt("rate",30);
            movies = null;
            prefs.edit().putBoolean("hevc",hevc).apply();
            restart();
        });
    }

    private void chooseRate() {
        List<Integer> rates = movies.rates(movieSize);
        List<String> labels = new ArrayList<>();
        for (int rate : rates) labels.add(rate+" fps   ·   "+movies.range(movieSize,rate));
        labels.add("Find all 60 fps modes…");
        choose(movieSize+" · "+codecName(),labels.toArray(new String[0]),rates.indexOf(fps),i -> {
            if (i==rates.size()) { findSixty(); return; }
            fps = rates.get(i);
            prefs.edit().putInt("rate",fps).apply();
            restart();
        });
    }

    private void findSixty() {
        int token = generation;
        if (lit) toggleLight(false);
        enable(false);
        status.setText("Checking cameras and codecs…");
        Map<String,String> devices = new LinkedHashMap<>(cameras);
        CameraManager manager = getSystemService(CameraManager.class);
        scanner.execute(() -> {
            List<String> labels = new ArrayList<>();
            List<Runnable> modes = new ArrayList<>();
            StringBuilder report = new StringBuilder();
            for (String id : devices.keySet()) {
                try {
                    CameraCharacteristics c = manager.getCameraCharacteristics(id);
                    report.append(devices.get(id)).append("\n").append(Arrays.toString(
                            c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES))).append("\n");
                    for (boolean efficient : new boolean[]{false,true}) {
                        VideoModes candidate = new VideoModes(c,
                                c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP),efficient);
                        for (Size size : candidate.sizes()) {
                            if (!candidate.rates(size).contains(60)) continue;
                            labels.add(devices.get(id)+"\n"+size+" · "+(efficient?"H.265":"H.264")+
                                    " · "+candidate.range(size,60)+" fps");
                            modes.add(() -> {
                                if (!id.equals(selectedId)) resetLens();
                                selectedId = id;
                                movies = candidate;
                                movieSize = size;
                                hevc = efficient;
                                fps = 60;
                                prefs.edit().putInt("rate",60).putBoolean("hevc",hevc).apply();
                                restart();
                            });
                        }
                    }
                } catch (Exception unavailable) { report.append("Camera unavailable\n"); }
            }
            main.post(() -> {
                if (generation!=token || !active) return;
                enable(true);
                status.setText("Choose a video mode");
                if (modes.isEmpty()) {
                    new android.app.AlertDialog.Builder(this).setTitle("No compatible 60 fps mode")
                        .setMessage("Camera2 must expose a 60 fps range with a fast enough preview, video stream and encoder. Reported ranges\n\n"+report)
                        .setPositiveButton("Close",null).show();
                } else choose("60 fps targets",labels.toArray(new String[0]),-1,i -> modes.get(i).run());
            });
        });
    }

    private void loadMovies(android.hardware.camera2.params.StreamConfigurationMap map) {
        if (movies == null || movies.hevc!=hevc) movies = new VideoModes(info,map,hevc);
        if (movies.sizes().isEmpty() && hevc) {
            hevc = false;
            movies = new VideoModes(info,map,false);
            message("H.265 unavailable on this camera · trying H.264");
        }
        if (movies.sizes().isEmpty()) {
            message("No compatible video modes on this camera");
            video = false;
            updateButtons();
            return;
        }
        if (movieSize==null) {
            String last = prefs.getString("movie."+selectedId+"."+hevc,"");
            for (Size size : movies.sizes()) if (size.toString().equals(last)) movieSize = size;
            Size match = movies.bestFor(fps,movieSize);
            if (match!=null) movieSize = match;
        }
        if (!movies.sizes().contains(movieSize)) movieSize = movies.preferred();
        configureMovie();
        prefs.edit().putString("movie."+selectedId+"."+hevc,movieSize.toString()).apply();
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
        focusArea = null;
        ratioSetting = CaptureMath.zoom(value,ratios.get(0),ratios.get(ratios.size()-1));
        zoom.setText(String.format(Locale.US,"%.2f×",ratioSetting));
        repeat();
    }

    private android.hardware.camera2.params.MeteringRectangle[] focusArea;
    private boolean supportsRegion(CameraCharacteristics.Key<Integer> key) {
        Integer count = info.get(key);
        return count!=null && count>0;
    }

    private void focusAt(float px,float py) {
        if (session==null || !shutter.isEnabled() || countdown!=null || view==null ||
                view.getWidth()==0 || view.getHeight()==0) return;
        boolean af = supportsRegion(CameraCharacteristics.CONTROL_MAX_REGIONS_AF);
        boolean ae = supportsRegion(CameraCharacteristics.CONTROL_MAX_REGIONS_AE);
        Rect activeArray = info.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        if ((!af && !ae) || activeArray==null) { message("Touch metering unavailable"); return; }
        float x = (px-view.getLeft())/view.getWidth();
        float y = (py-view.getTop())/view.getHeight();
        if (x<0 || x>1 || y<0 || y>1) return;
        float[] point = CaptureMath.sensorPoint(x,y,rotation,front);
        float aspect = (float)view.getWidth()/view.getHeight();
        if (rotation%180!=0) aspect = 1/aspect;
        float scale = nativeZoom ? 1f : ratioSetting;
        float w = Math.min(activeArray.width(),activeArray.height()*aspect)/scale;
        float h = w/aspect;
        int side = Math.max(1,Math.round(Math.min(w,h)*.14f));
        int left = Math.round(activeArray.exactCenterX()+(point[0]-.5f)*(w-side)-side/2f);
        int top = Math.round(activeArray.exactCenterY()+(point[1]-.5f)*(h-side)-side/2f);
        focusArea = new android.hardware.camera2.params.MeteringRectangle[]{
                new android.hardware.camera2.params.MeteringRectangle(left,top,side,side,900)};
        android.hardware.camera2.params.MeteringRectangle[] chosen = focusArea;
        repeat();
        View marker = new View(this);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setStroke(dp(2),0xffa2fadb);
        marker.setBackground(ring);
        frame.addView(marker,new FrameLayout.LayoutParams(dp(54),dp(54)));
        marker.setX(px-dp(27));
        marker.setY(py-dp(27));
        marker.animate().alpha(0f).setStartDelay(700).setDuration(300)
                .withEndAction(() -> frame.removeView(marker)).start();
        main.postDelayed(() -> {
            if (focusArea==chosen) {
                focusArea = null;
                if (session!=null && shutter.isEnabled() && countdown==null) repeat();
            }
        },4000);
    }

    private void addGestures() {
        ScaleGestureDetector detector = new ScaleGestureDetector(this,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector gesture) {
                setZoom(ratioSetting * gesture.getScaleFactor());
                return true;
            }
        });
        GestureDetector taps = new GestureDetector(this,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent event) { return true; }
            @Override public boolean onSingleTapUp(MotionEvent event) {
                focusAt(event.getX(),event.getY());
                return true;
            }
        });
        frame.setOnTouchListener((v,event) -> {
            taps.onTouchEvent(event);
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
            "\n\n"+(video ? codecName()+" MP4   ·   "+movieSize+"   ·   "+movies.range(movieSize,fps)+" fps"
                    : "JPEG   ·   "+selectedSize+"\nRAW   ·   "+(raw!=null ? "Available" : "Unavailable"))+"\n\nLast video · "+(lastClip.isEmpty()?"None yet":lastClip);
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
            clock.setText(time+"   ·   "+space+" free locally");
            boolean low = free <= CaptureMath.RESERVE;
            clock.setTextColor(low ? 0xffff8080 : 0xffc5ccd6);
            if (video && movieSize != null) {
                int bitrate = CaptureMath.bitrate(movieSize.getWidth(),movieSize.getHeight(),fps);
                long left = CaptureMath.remaining(free,bitrate,audio());
                String label = recording() ? "● REC "+CaptureMath.duration(clip.elapsed()) :
                        codecName()+"  ·  "+(audio() ? "Mic on" : "Silent");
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
            fps = prefs.getInt("rate",30);
            restart();
        });
    }

    private void configureMovie() {
        List<Integer> rates = movies.rates(movieSize);
        if (!rates.contains(fps)) {
            if (fps==60) message("60 fps unavailable here · tap FPS to search");
            fps = rates.get(0);
        }
        speed.setText(fps+" fps");
        speed.setVisibility(View.VISIBLE);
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
            current.prepare(movieSize,fps,fileRotation(),audio(),hevc,() -> {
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
        if (started && !saved) message("Clip could not be saved");
        if (saved) {
            MediaDestination output = new MediaDestination(this,prefs);
            message("Finalizing MP4…");
            writer.execute(() -> {
                int average = current.averageFps();
                String label = output.publish(current.file())+
                        (average>0 ? " · "+average+" fps average" : " · frame rate unknown");
                main.post(() -> {
                    lastClip = label;
                    if (active) message(label);
                });
            });
        }
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        updateButtons();
    }

    @Override public boolean onKeyDown(int keyCode,KeyEvent event) {
        if ((keyCode==KeyEvent.KEYCODE_VOLUME_UP || keyCode==KeyEvent.KEYCODE_VOLUME_DOWN)
                && prefs.getBoolean("volume",false)) {
            if (event.getRepeatCount()==0 && shutter.isEnabled()) press(false);
            return true;
        }
        return super.onKeyDown(keyCode,event);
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
        actions.put("Setup & storage   ·   "+new MediaDestination(this,prefs).label(),this::showSetup);
        actions.put("Camera   ·   "+cameras.get(selectedId),this::chooseLens);
        if (level.available()) actions.put("Level   ·   "+(prefs.getBoolean("level",true) ? "On" : "Off"),() -> {
            prefs.edit().putBoolean("level",!prefs.getBoolean("level",true)).apply();
            level.setVisibility(prefs.getBoolean("level",true) ? View.VISIBLE : View.GONE);
        });
        actions.put("Volume shutter   ·   "+(prefs.getBoolean("volume",false) ? "On" : "Off"),
                () -> toggle("volume"));
        if (video) {
            actions.put("Video size   ·   "+movieSize,this::chooseVideoSize);
            actions.put("Video format   ·   "+codecName(),this::chooseCodec);
            actions.put("Frame rate   ·   "+fps+" fps",this::chooseRate);
            actions.put("Find all 60 fps modes",this::findSixty);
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
            video = hevc = false;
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
        fps = prefs.getInt("rate",30);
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
        setup = new QuickSetup(this,prefs);
        selectedId = prefs.getString("lens",null);
        video = prefs.getBoolean("startVideo",false);
        fps = prefs.getInt("rate",30);
        hevc = prefs.getBoolean("hevc",false);
        orientationListener = new OrientationEventListener(this) {
            @Override public void onOrientationChanged(int angle) {
                if (angle==ORIENTATION_UNKNOWN) return;
                int nearest = ((angle+45)/90*90)%360;
                int delta = Math.abs(angle-nearest);
                if (Math.min(delta,360-delta)<35) phoneDegrees = nearest;
            }
        };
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
        speed = control(row,v -> chooseRate());
        speed.setVisibility(View.GONE);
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
        orientationListener.enable();
        requestSound();
        tick.run();
        frame.post(this::start);
    }

    @Override protected void onPause() {
        active = false;
        orientationListener.disable();
        main.removeCallbacks(tick);
        closeCamera();
        super.onPause();
    }

    @Override protected void onDestroy() {
        scanner.shutdownNow();
        writer.shutdown();
        super.onDestroy();
    }

    private void closeCamera() {
        generation++;
        focusArea = null;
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
            front = info.get(CameraCharacteristics.LENS_FACING)==CameraCharacteristics.LENS_FACING_FRONT;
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
            if (video) loadMovies(map);
            if (!video) {
                speed.setVisibility(View.GONE);
                Size[] normal = map.getOutputSizes(ImageFormat.JPEG);
                sizes.clear();
                sizes.addAll(Arrays.asList(normal));
                Size[] high = map.getHighResolutionOutputSizes(ImageFormat.JPEG);
                if (high != null) for (Size size : high)
                    if (!sizes.contains(size)) sizes.add(size);
                sizes.sort(Comparator.comparingLong(CameraActivity::area).reversed());
                if (selectedSize==null) {
                    String savedSize = prefs.getString("photo."+selectedId,"");
                    for (Size size : sizes) if (size.toString().equals(savedSize)) selectedSize = size;
                }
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
            Size preview = video ? movies.preview(movieSize,fps) : Collections.min(Arrays.asList(map.getOutputSizes(SurfaceHolder.class)),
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
            level = new LevelView(this);
            level.setVisibility(prefs.getBoolean("level",true) ? View.VISIBLE : View.GONE);
            frame.addView(level,new FrameLayout.LayoutParams(width,(int)(width/ratio),Gravity.CENTER));
        } catch (Exception e) { fail(); }
    }

    private void configure(int token) {
        List<Surface> outputs = new ArrayList<>();
        outputs.add(view.getHolder().getSurface());
        if (clip != null) outputs.add(clip.surface());
        if (jpeg != null) outputs.add(jpeg.getSurface());
        if (raw != null) outputs.add(raw.getSurface());
        try {
            CameraCaptureSession.StateCallback callback = new CameraCaptureSession.StateCallback() {
                public void onConfigured(CameraCaptureSession value) {
                    if (generation != token) { value.close(); return; }
                    session = value;
                    repeat();
                    if (generation==token && !prefs.getBoolean("setup",false) && !isFinishing()) showSetup();
                }
                public void onConfigureFailed(CameraCaptureSession value) {
                    value.close();
                    if (generation == token) fallback(token);
                }
            };
            if (video) {
                List<android.hardware.camera2.params.OutputConfiguration> streams = new ArrayList<>();
                for (Surface surface : outputs)
                    streams.add(new android.hardware.camera2.params.OutputConfiguration(surface));
                android.hardware.camera2.params.SessionConfiguration config =
                        new android.hardware.camera2.params.SessionConfiguration(
                                android.hardware.camera2.params.SessionConfiguration.SESSION_REGULAR,
                                streams,getMainExecutor(),callback);
                CaptureRequest.Builder parameters = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
                parameters.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,movies.range(movieSize,fps));
                config.setSessionParameters(parameters.build());
                device.createCaptureSession(config);
            } else device.createCaptureSession(outputs,callback,main);
        } catch (Exception e) { fallback(token); }
    }

    private void fallback(int token) {
        if (clip != null) { endVideo("Video configuration rejected · try 1080p at 30 fps"); return; }
        if (video && fps==60 && movies.rates(movieSize).contains(30)) {
            fps = 30;
            message("Camera rejected 60 fps · retrying at 30");
            restart();
            return;
        }
        if (raw == null) { fail(); return; }
        raw.close();
        raw = null;
        configure(token);
    }

    private CaptureRequest.Builder request(int template) throws CameraAccessException {
        CaptureRequest.Builder b = device.createCaptureRequest(template);
        applyZoom(b);
        if (focusArea!=null) {
            if (supportsRegion(CameraCharacteristics.CONTROL_MAX_REGIONS_AF))
                b.set(CaptureRequest.CONTROL_AF_REGIONS,focusArea);
            if (supportsRegion(CameraCharacteristics.CONTROL_MAX_REGIONS_AE))
                b.set(CaptureRequest.CONTROL_AE_REGIONS,focusArea);
        }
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
        speed.setEnabled(editable);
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
            b.set(CaptureRequest.JPEG_ORIENTATION,current.orientation);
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
        final int orientation = fileRotation();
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
            if (jpg != null) { jpg.close(); jpg = null; }
            if (sensor != null) { sensor.close(); sensor = null; }
        }

        void finishIfReady() {
            if (result==null || jpg==null || (pair && sensor==null)) return;
            int token = generation;
            CameraCharacteristics metadata = info;
            MediaDestination output = new MediaDestination(CameraActivity.this,prefs);
            shot = null;
            ImageReader oldJpeg = jpeg, oldRaw = raw;
            saving.add(oldJpeg);
            if (oldRaw != null) saving.add(oldRaw);
            status.setText("Saving…");
            writer.execute(() -> {
                String message;
                try {
                    File[] files = save(metadata,orientation);
                    release();
                    message = output.publish(files);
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

        File[] save(CameraCharacteristics metadata,int orientation) throws IOException {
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
                return pair ? new File[]{photo,negative} : new File[]{photo};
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

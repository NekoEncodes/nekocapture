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
    private RecentMedia gallery;
    private TextView status;
    private CameraDevice device;
    private CameraCharacteristics info;
    private CameraCaptureSession session;
    private ImageReader jpeg, raw;
    private boolean active, lit, opening;
    private int generation, strength = 1, maximum = 1, rotation;
    private Shot shot;

    private Button lens, resolution;
    private String selectedId;
    private Size selectedSize;
    private float ratioSetting = 1f;
    private final Map<String,String> cameras = new LinkedHashMap<>();
    private final List<Size> sizes = new ArrayList<>();
    private final List<Float> ratios = new ArrayList<>();

    private Button photoTab, videoTab, framing, flip;
    private LinearLayout zoomStrip;
    private FinderArt.LightGauge gauge;
    private boolean fill;
    private double previewAspect;
    private final Map<Float,Button> stops = new LinkedHashMap<>();
    private final Runnable hideLight = () -> gauge.setVisibility(View.GONE);
    private final Runnable hideStatus = () -> status.setVisibility(View.INVISIBLE);

    private GradientDrawable pill(int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(28));
        return bg;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        return row;
    }

    private Button key(String title,String description,View.OnClickListener action) {
        Button b = new Button(this);
        b.setBackground(pill(0xad10161c));
        b.setStateListAnimator(null);
        b.setPadding(dp(5),0,dp(5),0);
        b.setAllCaps(false);
        b.setText(title);
        b.setContentDescription(description);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setSingleLine();
        b.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        b.setOnClickListener(action);
        return b;
    }

    private TextView label(int sp) {
        TextView t = new TextView(this);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(sp);
        t.setTextColor(Color.WHITE);
        t.setSingleLine();
        t.setShadowLayer(dp(3),0,1,Color.BLACK);
        return t;
    }

    private void weighted(LinearLayout row, View v, int height) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,dp(height),1);
        lp.setMargins(dp(2),0,dp(2),0);
        row.addView(v,lp);
    }

    private void buildFinder() {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT>=30) window.setDecorFitsSystemWindows(false);
        WindowManager.LayoutParams params = window.getAttributes();
        params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        window.setAttributes(params);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        frame = new FrameLayout(this);
        root.addView(frame,-1,-1);
        addGestures();
        fill = prefs.getBoolean("fill",true);
        frame.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l!=or-ol || b-t!=ob-ot) layoutPreview();
        });

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xb5000609,0x00000000,0x00000000,0x00000000,0xbe000508}));
        overlay.setOnApplyWindowInsetsListener((v,insets) -> {
            DisplayCutout cut = insets.getDisplayCutout();
            int top = cut==null ? 0 : cut.getSafeInsetTop();
            int bottom = cut==null ? 0 : cut.getSafeInsetBottom();
            v.setPadding(dp(12)+insets.getSystemWindowInsetLeft(),
                    dp(5)+Math.max(top,insets.getSystemWindowInsetTop()),
                    dp(12)+insets.getSystemWindowInsetRight(),
                    dp(12)+Math.max(bottom,insets.getSystemWindowInsetBottom()));
            return insets;
        });
        root.addView(overlay,-1,-1);
        LinearLayout header = row();
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(2),0,dp(2),dp(8));

        overlay.addView(header,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        LinearLayout infoLine = row();
        TextView brand = label(12);
        brand.setText("nekoCapture");
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        brand.setTextColor(FinderArt.MINT);
        infoLine.addView(brand,new LinearLayout.LayoutParams(0,dp(36),1));
        brand.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        lookButton = key("Looks","Color looks and LUTs",v -> openLooks());
        infoLine.addView(lookButton,dp(68),dp(34));
        clock = label(11);
        clock.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        infoLine.addView(clock,new LinearLayout.LayoutParams(0,dp(27),1));
        header.addView(infoLine,-1,dp(42));

        LinearLayout quick = row();
        lens = key("Lens","Choose camera",v -> chooseLens());
        framing = key(fill?"Full":"Fit","Switch full or fitted preview",v -> {
            fill = !fill;
            prefs.edit().putBoolean("fill",fill).apply();
            framing.setText(fill?"Full":"Fit");
            layoutPreview();
            hint(fill?"Full preview · edges cropped":"Fit · whole preview");
        });
        resolution = key("Size","Capture size",v -> showSizes());
        hdrButton = key("HDR","High dynamic range",v -> toggleHdr());
        flashButton = key("Flash","Photo flash and strength",v -> chooseFlash());
        steady = key("Off","Video stabilization",v -> chooseStabilization());
        steady.setVisibility(View.GONE);
        for (Button b : new Button[]{lens,framing,resolution,flashButton,steady,hdrButton}) {
            b.setBackground(pill(0x96101820));
            weighted(quick,b,40);
        }
        settings = key("","Settings",v -> showSettings());
        settings.setBackground(new FinderArt(FinderArt.Symbol.OPTIONS,false));

        header.addView(quick,-1,dp(48));
        telemetry = label(12);
        telemetry.setTextColor(FinderArt.MINT);
        telemetry.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(telemetry,-1,dp(22));
        meter = label(13);
        meter.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(meter,-1,dp(24));
        micMeter=new MicMeter(this);
        header.addView(micMeter,dp(260),dp(30));
        status = label(13);
        status.setTextColor(FinderArt.MINT);
        status.setBackground(pill(0xc014191e));
        status.setPadding(dp(12),0,dp(12),0);
        status.setOnClickListener(v -> { if (device == null) start(); });
        header.addView(status,-2,dp(32));
        status.setText("Opening camera…");
        status.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(android.text.Editable text) {
                main.removeCallbacks(hideStatus);
                status.setVisibility(text.length()==0 ? View.INVISIBLE : View.VISIBLE);
                if (device!=null) main.postDelayed(hideStatus,2500);
            }
        });
        LinearLayout footer = row();
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(0,dp(12),0,0);

        overlay.addView(footer,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        zoomStrip = row();
        zoomStrip.setBackground(pill(0xb012191e));
        LinearLayout zoomRow=row();
        footer.addView(zoomRow,-1,dp(52));
        FrameLayout capture = new FrameLayout(this);
        light = key("","Torch. Tap to toggle. Drag up or down to adjust.",v -> toggleLight(!lit));
        light.setBackground(new FinderArt(FinderArt.Symbol.TORCH,false));
        light.setVisibility(View.INVISIBLE);
        attachTorch();
        zoomRow.addView(light,dp(48),dp(48));
        LinearLayout.LayoutParams zoomWidth=new LinearLayout.LayoutParams(0,dp(46),1);
        zoomWidth.leftMargin=dp(8);
        zoomWidth.rightMargin=dp(8);
        zoomRow.addView(zoomStrip,zoomWidth);

        zoomRow.addView(settings,dp(48),dp(48));
        flip = key("","Switch front or rear camera",v -> flipCamera());
        flip.setBackground(new FinderArt(FinderArt.Symbol.FLIP,false));
        flip.setOnLongClickListener(v -> { chooseLens(); return true; });
        shutter = key("","Take photo",v -> press(false));
        shutter.setOnLongClickListener(v -> { press(true); return true; });
        capture.addView(shutter,new FrameLayout.LayoutParams(dp(80),dp(80),Gravity.CENTER));
        FrameLayout.LayoutParams left = new FrameLayout.LayoutParams(dp(58),dp(58),Gravity.LEFT|Gravity.CENTER_VERTICAL);
        left.leftMargin = dp(17);
        gallery=new RecentMedia(this,() -> { if (lit) toggleLight(false); });
        capture.addView(gallery.button,left);
        FrameLayout.LayoutParams right = new FrameLayout.LayoutParams(dp(58),dp(58),Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        right.rightMargin = dp(17);
        capture.addView(flip,right);
        footer.addView(capture,-1,dp(104));
        LinearLayout tabs = row();
        tabs.setBackground(pill(0xbb0c1115));
        photoTab = key("PHOTO","Photo mode",v -> changeMode(false));
        videoTab = key("VIDEO","Video mode",v -> changeMode(true));
        for (Button b : new Button[]{photoTab,videoTab}) tabs.addView(b,dp(95),dp(44));
        footer.addView(tabs,-2,dp(46));
        gauge = new FinderArt.LightGauge(this);
        FrameLayout.LayoutParams rail = new FrameLayout.LayoutParams(dp(44),dp(180),Gravity.LEFT|Gravity.BOTTOM);
        rail.leftMargin = dp(2);
        rail.bottomMargin = dp(208);
        overlay.addView(gauge,rail);
        enable(false);
        updateButtons();
        setContentView(root);
    }

    private void hint(String text) {
        status.setText(text);
    }

    private void changeMode(boolean next) {
        if (next==video || !settings.isEnabled()) return;
        rejectedRecordingLenses.clear();
        previousVideo=null;
        video = next;
        hdr = photoHdr = false;
        flashMode = 0;
        if (video) { fps=prefs.getInt("rate",30); searchPending=fps==60; }
        restart();
    }

    private void flipCamera() {
        for (String id : cameras.keySet()) {
            if (cameras.get(id).startsWith(front?"Rear":"Front")) {
                selectedId = id;
                resetLens();
                restart();
                return;
            }
        }
        chooseLens();
    }

    private void layoutPreview() {
        if (view==null || previewAspect<=0 || frame.getWidth()==0 || frame.getHeight()==0) return;
        int w = frame.getWidth(), h = frame.getHeight();
        int width = CaptureMath.previewWidth(w,h,previewAspect,fill);
        int height = (int)Math.round(width/previewAspect);
        view.setLayoutParams(new FrameLayout.LayoutParams(width,height,Gravity.CENTER));
        if (grid!=null) grid.setLayoutParams(new FrameLayout.LayoutParams(
                Math.min(width,w),Math.min(height,h),Gravity.CENTER));
    }

    private void attachTorch() {
        light.setOnLongClickListener(v -> {
            if (maximum>1) showGauge();
            else hint("On/off only on this camera");
            return true;
        });
        light.setOnTouchListener(new View.OnTouchListener() {
            float y;
            int initial;
            boolean moved,held;
            final Runnable hold = () -> {
                held = true;
                light.performLongClick();
            };
            public boolean onTouch(View v,MotionEvent event) {
                if (!v.isEnabled()) return false;
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        y = event.getRawY();
                        initial = lit ? strength : 0;
                        moved = held = false;
                        v.setPressed(true);
                        v.postDelayed(hold,230);
                        break;
                    case MotionEvent.ACTION_MOVE:
                        float travel = (y-event.getRawY())/getResources().getDisplayMetrics().density;
                        if (!moved && Math.abs(travel)<7) break;
                        moved = true;
                        v.removeCallbacks(hold);
                        if (maximum<=1) { hint("On/off only on this camera"); break; }
                        int next = CaptureMath.dragLight(initial,travel,maximum);
                        if (next!=(lit?strength:0)) {
                            strength = Math.max(1,next);
                            toggleLight(next>0);
                        }
                        showGauge();
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.removeCallbacks(hold);
                        v.setPressed(false);
                        if (!moved && !held && event.getActionMasked()==MotionEvent.ACTION_UP)
                            v.performClick();
                        main.postDelayed(hideLight,850);
                        break;
                }
                return true;
            }
        });
    }

    private void showGauge() {
        main.removeCallbacks(hideLight);
        gauge.show(lit ? strength : 0,maximum);
    }

    private void buildStops() {
        stops.clear();
        zoomStrip.removeAllViews();
        TreeSet<Float> values = new TreeSet<>();
        if (front || clip!=null || maxPixels) {
            for (float ratio : ratios) values.add(ratio*lensBase);
        } else {
            values.addAll(lenses.nativeStops.keySet());
            values.add(1f);
            if (lenses.auto(selectedId) && ratios.get(0)<1 && values.first()>=1) values.add(ratios.get(0));
            for (float n : new float[]{2,3,5,10}) {
                if (n>ratios.get(ratios.size()-1)*lensBase || values.size()>=6) continue;
                boolean near = false;
                for (float value : values) if (Math.abs(value/n-1)<.13f) near=true;
                if (!near) values.add(n);
            }
        }
        zoomStrip.setVisibility(values.size()>1 ? View.VISIBLE : View.INVISIBLE);
        for (float value : values) {
            if (stops.size()>=7 || (value>10 && stops.size()>=5)) continue;
            boolean physical = !front && lenses.nativeStops.containsKey(value) && clip==null && !maxPixels;
            Button item = key("",physical ? "Use camera "+lenses.nativeStops.get(value) :
                    String.format(Locale.US,"Zoom %.2f times",value),v -> routeZoom(value));
            item.setOnLongClickListener(v -> { chooseZoom(); return true; });
            zoomStrip.addView(item,new LinearLayout.LayoutParams(0,dp(44),1));
            stops.put(value,item);
        }
        updateStops();
        for (int i=0;i<zoomStrip.getChildCount();i++) zoomStrip.getChildAt(i).setEnabled(false);
    }

    private void updateStops() {
        float closest = 1f, best = Float.MAX_VALUE;
        for (float value : stops.keySet()) {
            float distance = Math.abs(value-ratioSetting*lensBase);
            if (distance<best) { best = distance; closest = value; }
        }
        for (Map.Entry<Float,Button> e : stops.entrySet()) {
            Button item = e.getValue();
            boolean selected = e.getKey()==closest;
            if (!selected && Boolean.FALSE.equals(item.getTag())) continue;
            float value = selected ? ratioSetting*lensBase : e.getKey();
            String number = String.format(Locale.US,"%.2f",value).replaceAll("0+$","").replaceAll("[.]$","");
            boolean direct = !front && lenses.nativeStops.containsKey(e.getKey()) && clip==null &&
                    !maxPixels && !unavailable.contains(lenses.nativeStops.get(e.getKey()));
            item.setText(number+(selected?"×":""));
            item.setContentDescription(number+"×"+(direct?" lens":" zoom"));
            if (!Boolean.valueOf(selected).equals(item.getTag())) {
                item.setTag(selected);
                item.setBackground(pill(selected ? FinderArt.MINT : Color.TRANSPARENT));
                item.setTextColor(selected ? 0xff0b2921 : Color.WHITE);
            }
        }
    }

    private String sizeName(Size size) {
        if (size.getWidth()==3840 && size.getHeight()==2160) return "4K";
        if (size.getWidth()==7680 && size.getHeight()==4320) return "8K";
        if (size.getWidth()==1920 && size.getHeight()==1080) return "1080p";
        if (size.getWidth()==1280 && size.getHeight()==720) return "720p";
        return size.getHeight()+"p";
    }

    private void chip(LinearLayout line,String title,boolean selected,Runnable action) {
        Button b = key(title,title,v -> action.run());
        b.setTextColor(selected ? 0xff09241e : Color.WHITE);
        b.setBackground(pill(selected ? FinderArt.MINT : 0x22ffffff));
        weighted(line,b,42);
    }

    private void showSizes() {
        int token = generation;
        android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = row();
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(pill(0xf0192025));
        panel.setPadding(dp(16),dp(14),dp(16),dp(14));
        TextView title = label(17);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setText(video ? "Video size" : "Photo resolution");
        panel.addView(title,-1,dp(34));
        if (video) {
            LinearLayout formats=row(), rates=row(), actions=row();
            TextView detail=label(13);
            detail.setSingleLine(false);
            detail.setMaxLines(2);
            detail.setTextColor(FinderArt.MINT);
            panel.addView(formats,-1,dp(52));
            panel.addView(rates,-1,dp(52));
            panel.addView(detail,-1,dp(58));
            panel.addView(actions,-1,dp(48));
            class Selection {
                Size size=movieSize;
                int rate=fps;
                void draw() {
                    formats.removeAllViews();
                    rates.removeAllViews();
                    for (int width:new int[]{7680,3840,1920,1280}) {
                        Size item=new Size(width,width*9/16);
                        chip(formats,sizeName(item),item.equals(size),() -> {
                            size=item;
                            if (width==7680 && rate==60) rate=30;
                            draw();
                        });
                    }
                    for (int n:new int[]{60,30,24}) chip(rates,n+" fps",n==rate,() -> {rate=n; draw();});
                    detail.setText(size+"  ·  "+rate+" fps"+(hdr?"  ·  HDR":"")+
                            "\nAuto lens and codec");
                }
            }
            Selection selection=new Selection();
            selection.draw();
            chip(actions,"All sizes",false,() -> { dialog.dismiss(); if (generation==token) chooseVideoSize(); });
            chip(actions,"Cancel",false,dialog::dismiss);
            chip(actions,"Apply",true,() -> {
                dialog.dismiss();
                if (generation==token) selectVideo(selection.size,selection.rate,hdr);
            });
        } else {
            LinearLayout megapixels=row(), options=row(), actions=row();
            panel.addView(megapixels,-1,dp(52));
            Map<String,PhotoModes> catalog=photoCatalog();
            List<PhotoModes.Option> choices=PhotoModes.quick(catalog,selectedId,selectedSize);
            Set<Integer> offered=new HashSet<>();
            for (PhotoModes.Option option:choices) {
                Size size=option.size;
                offered.add(PhotoModes.mp(size));
                String badge=PhotoModes.badge(size);
                chip(megapixels,badge,badge.equals(PhotoModes.badge(selectedSize)),() -> {
                    dialog.dismiss();
                    if (generation==token) selectPhotoOption(option);
                });
            }
            Set<String> used=new HashSet<>();
            for (Size size:sizes) {
                float aspect=(float)size.getWidth()/size.getHeight();
                String label=Math.abs(aspect-4f/3)<.01f ? "3:4" :
                        Math.abs(aspect-16f/9)<.01f ? "9:16" : Math.abs(aspect-1)<.01f ? "1:1" :
                        aspect>1.95f ? "Tall" : "";
                if (label.isEmpty() || !used.add(label)) continue;
                chip(options,label,Math.abs(aspect-(float)selectedSize.getWidth()/selectedSize.getHeight())<.01f,() -> {
                    dialog.dismiss();
                    if (generation==token) selectPhotoSize(size);
                });
            }
            if (!used.isEmpty()) panel.addView(options,-1,dp(52));
            TextView details=label(13);
            details.setTextColor(FinderArt.MINT);
            details.setText(selectedSize+"  ·  "+megapixels(selectedSize));
            panel.addView(details,-1,dp(34));
            if (!front && (!offered.contains(50) || !offered.contains(200))) {
                String missing=offered.contains(50) ? "200M" : offered.contains(200) ? "50M" : "50M or 200M";
                Button why=key("Why no "+missing+"?","Camera resolution limits",v -> {
                    dialog.dismiss();
                    if (generation==token) explainSizes(catalog,missing);
                });
                why.setTextColor(FinderArt.MINT);
                why.setBackgroundColor(Color.TRANSPARENT);
                panel.addView(why,-1,dp(44));
            }
            panel.addView(actions,-1,dp(48));
            chip(actions,"All sizes",false,() -> { dialog.dismiss(); if (token==generation) chooseSize(); });
            chip(actions,"All lenses",false,() -> { dialog.dismiss(); if (token==generation) findSensorSizes(catalog); });
            chip(actions,"Done",false,dialog::dismiss);
        }
        dialog.setContentView(panel);
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        window.setDimAmount(.22f);
        window.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        WindowManager.LayoutParams params = window.getAttributes();
        params.y = dp(80);
        window.setAttributes(params);
        dialog.show();
        window.setLayout(Math.min(dp(440),Math.max(dp(240),frame.getWidth()-dp(32))),-2);
    }

    private void choose(String title,String[] labels,int checked,java.util.function.IntConsumer apply) {
        int token = generation;
        android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = row();
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12),dp(12),dp(12),dp(18));
        panel.setBackground(pill(0xfa141b20));
        LinearLayout heading = row();
        TextView name = label(17);
        name.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setPadding(dp(12),0,0,0);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setText(title);
        weighted(heading,name,48);
        Button close = key("×","Close",v -> dialog.dismiss());
        heading.addView(close,dp(46),dp(46));
        panel.addView(heading,-1,dp(52));
        ListView list = new ListView(this);
        list.setDivider(new android.graphics.drawable.ColorDrawable(0x20ffffff));
        list.setDividerHeight(1);
        list.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,labels) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                TextView item = recycled instanceof TextView ? (TextView)recycled : label(15);
                item.setSingleLine(false);
                item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                item.setMinHeight(dp(54));
                item.setPadding(dp(12),dp(10),dp(12),dp(10));
                item.setBackground(pill(position==checked ? 0x2531e7b1 : Color.TRANSPARENT));
                item.setTextColor(position==checked ? FinderArt.MINT : Color.WHITE);
                item.setText((position==checked ? "✓   " : "")+labels[position]);
                return item;
            }
        });
        list.setOnItemClickListener((parent,view,index,id) -> {
            dialog.dismiss();
            if (token==generation && index!=checked) apply.accept(index);
        });
        if (checked>1) list.setSelection(checked-1);
        panel.addView(list,new LinearLayout.LayoutParams(-1,-2,1));
        dialog.setContentView(panel);
        dialog.setCanceledOnTouchOutside(true);
        Window window = dialog.getWindow();
        window.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        window.setDimAmount(.32f);
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        dialog.show();
        int height = Math.min((int)(frame.getHeight()*.72f),dp(88+labels.length*62));
        window.setLayout(Math.min(dp(480),frame.getWidth()-dp(16)),height);
    }

    private void restart() {
        closeCamera();
        status.setText("Opening camera…");
        frame.post(this::start);
    }

    private String friendly(String id) {
        if (!cameras.containsKey(id)) return "Rear";
        if (cameras.get(id).startsWith("Front")) return "Selfie";
        if (lenses.auto(id)) return "Auto";
        float base=lenses.base(id);
        if (base<.9f) return "Ultra wide";
        if (base<1.25f) return "Main";
        return Float.toString(base).replace(".0","")+"× Tele";
    }

    private String cameraLabel(String id) {
        String name=friendly(id);
        if ("Auto".equals(name)) return "Auto  ·  Let the phone choose";
        int count=0;
        for (String other:cameras.keySet()) {
            if (name.equals(friendly(other))) count++;
            if (id.equals(other)) break;
        }
        return name+(count>1?"  "+count:"");
    }

    private void chooseLens() {
        List<String> ids = new ArrayList<>(cameras.keySet());
        choose("Choose lens",ids.stream().map(this::cameraLabel).toArray(String[]::new),ids.indexOf(selectedId),i -> {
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

    private LensMap lenses;
    private String physicalId;
    private final Set<String> yuvRoutes = new HashSet<>();
    private boolean softwareJpeg;
    private String routeKey() { return selectedId+"@"+selectedSize; }

    private boolean retryYuv() {
        if (physicalId==null || video || softwareJpeg || selectedSize==null ||
                area(selectedSize)>16_000_000 || shot!=null) return false;
        Size[] supported = info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                .getOutputSizes(ImageFormat.YUV_420_888);
        if (supported==null || !Arrays.asList(supported).contains(selectedSize)) return false;
        if (!yuvRoutes.add(routeKey())) return false;
        message("Retrying physical camera with local JPEG encoding");
        restart();
        return true;
    }
    private float lensBase = 1;
    private PhotoModes photoModes;
    private boolean maxPixels;
    private Stabilizer stabilizer;
    private Button steady;
    private TextView telemetry;
    private long lastReading;
    private String lastPhotoLens = "";
    private final Set<String> unavailable = new HashSet<>();

    private void discover(CameraManager manager) throws CameraAccessException {
        if (lenses==null) lenses = new LensMap(manager);
        cameras.clear();
        cameras.putAll(lenses.names);
        if (!cameras.containsKey(selectedId)) {
            selectedId = lenses.primary!=null ? lenses.primary : cameras.keySet().iterator().next();
            resetLens();
        }
        physicalId = lenses.parents.containsKey(selectedId) ? selectedId : null;
        lensBase = lenses.base(selectedId);
        lens.setText(friendly(selectedId));
        lens.setVisibility(cameras.size()>1 ? View.VISIBLE : View.GONE);
        telemetry.setText("");
        lastReadingDetails="";
        lastReading = 0;
    }

    private void routeZoom(float target) {
        if (!zoomStrip.isEnabled()) return;
        if (!front && clip==null && settings.isEnabled() && !maxPixels) {
            String id = lenses.best(target);
            if (id!=null && !id.equals(selectedId) && !unavailable.contains(id)) {
                selectedId = id;
                resetLens();
                ratioSetting = Math.max(1f,target/lenses.base(id));
                if (lenses.auto(id)) ratioSetting = target;
                restart();
                return;
            }
        }
        setZoom(target/lensBase);
    }

    private void chooseStabilization() {
        if (stabilizer==null || !video || clip!=null) return;
        List<Integer> ids = new ArrayList<>(stabilizer.options.keySet());
        int token = generation;
        android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = row();
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(pill(0xf0192025));
        panel.setPadding(dp(12),dp(14),dp(12),dp(14));
        TextView title = label(16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setText("Video stabilization");
        panel.addView(title,-1,dp(32));
        LinearLayout choices = row();
        panel.addView(choices,-1,dp(54));
        for (int mode : ids) {
            String caption = new String[]{"Off","Smooth","Live","Lens"}[mode];
            chip(choices,caption,stabilizer.mode==mode,() -> {
                dialog.dismiss();
                if (token==generation && mode!=stabilizer.mode) {
                    prefs.edit().putInt("stab."+selectedId,mode).apply();
                    restart();
                }
            });
        }
        String[] descriptions = {"Off  ·  No requested correction","Smooth  ·  Stabilize recorded video",
                "Live  ·  Stabilize preview and recording","Lens  ·  Optical stabilization"};
        for (int mode : ids) {
            TextView detail = label(12);
            detail.setText(descriptions[mode]);
            if (stabilizer.mode==mode) detail.setTextColor(FinderArt.MINT);
            panel.addView(detail,-1,dp(24));
        }
        dialog.setContentView(panel);
        dialog.setCanceledOnTouchOutside(true);
        Window w = dialog.getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        w.setDimAmount(.2f);
        w.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        WindowManager.LayoutParams params = w.getAttributes();
        params.y = dp(80);
        w.setAttributes(params);
        dialog.show();
        w.setLayout(Math.min(dp(450),frame.getWidth()-dp(32)),-2);
    }

    private void selectPhotoSize(Size size) {
        selectedSize = size;
        prefs.edit().putString("photo."+selectedId,size.toString()).apply();
        restart();
    }

    private Map<String,PhotoModes> photoCatalog() {
        Map<String,PhotoModes> catalog=new LinkedHashMap<>();
        catalog.put(selectedId,photoModes);
        CameraManager manager=getSystemService(CameraManager.class);
        for (boolean routed:new boolean[]{false,true}) for (String id:cameras.keySet()) {
            if (id.equals(selectedId) || cameras.get(id).startsWith("Front")!=front ||
                    lenses.parents.containsKey(id)!=routed) continue;
            try {
                CameraCharacteristics sensor=manager.getCameraCharacteristics(id);
                CameraCharacteristics device=routed ? manager.getCameraCharacteristics(lenses.parents.get(id)) : sensor;
                catalog.put(id,new PhotoModes(sensor,device));
            } catch (CameraAccessException | RuntimeException ignored) {
                // A disconnected module must not hide the active lens's choices.
            }
        }
        return catalog;
    }

    private void selectPhotoOption(PhotoModes.Option option) {
        if (!selectedId.equals(option.id)) {
            selectedId=option.id;
            resetLens();
            message("Switching to "+cameraLabel(selectedId)+" · "+PhotoModes.badge(option.size));
        }
        selectPhotoSize(option.size);
    }

    private void findSensorSizes(Map<String,PhotoModes> catalog) {
        List<String> labels=new ArrayList<>();
        List<PhotoModes.Option> options=new ArrayList<>();
        for (Map.Entry<String,PhotoModes> entry:catalog.entrySet()) {
            Set<Integer> seen=new HashSet<>();
            for (Size size:entry.getValue().sizes) {
                int mp=PhotoModes.mp(size);
                if ((!seen.isEmpty() && mp<12) || !seen.add(mp)) continue;
                PhotoModes.Option option=new PhotoModes.Option(entry.getKey(),size,entry.getValue());
                options.add(option);
                labels.add(cameraLabel(option.id)+" · "+megapixels(size)+"\n"+size+option.kind);
            }
        }
        choose("Photo sizes by lens",labels.toArray(new String[0]),-1,i -> selectPhotoOption(options.get(i)));
    }

    private void explainSizes(Map<String,PhotoModes> catalog,String missing) {
        StringBuilder text=new StringBuilder("Android didn’t list "+missing+
                " JPEG capture for these lenses. Largest reported sizes\n");
        for (Map.Entry<String,PhotoModes> entry:catalog.entrySet()) {
            Size best=entry.getValue().sizes.get(0);
            text.append("\n").append(cameraLabel(entry.getKey())).append(" · ").append(megapixels(best));
        }
        text.append("\n\nYour phone’s camera app may offer more modes. Choose the resolution there. Its own save settings apply.");
        new android.app.AlertDialog.Builder(this).setTitle("Photo resolution").setMessage(text)
                .setNegativeButton("Close",null)
                .setPositiveButton("Open camera app",(d,i) -> {
                    try {
                        startActivity(new android.content.Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
                    } catch (android.content.ActivityNotFoundException | SecurityException e) {
                        message("Open your phone’s Camera app directly");
                    }
                }).show();
    }

    private CaptureResult sensorResult(TotalCaptureResult result) {
        if (physicalId==null) return result;
        return Build.VERSION.SDK_INT>=31 ? result.getPhysicalCameraTotalResults().get(physicalId) :
                result.getPhysicalCameraResults().get(physicalId);
    }

    private CaptureResult reportedResult(TotalCaptureResult result) {
        CaptureResult sample=sensorResult(result);
        return sample!=null ? sample : result;
    }

    private String lensReading(TotalCaptureResult result) {
        CaptureResult sample = reportedResult(result);
        String activeId = Build.VERSION.SDK_INT>=29 ?
                result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID) : null;
        String label;
        if (physicalId!=null) label = sample!=result ? "Lens "+physicalId : "Requested "+physicalId;
        else if (activeId!=null) label = "Lens "+activeId;
        else label = lenses.auto(selectedId) ? "Auto · ID unknown" : "Camera "+selectedId;
        Float focal = sample.get(CaptureResult.LENS_FOCAL_LENGTH);
        if (focal!=null && (physicalId==null || sample!=result))
            label += String.format(Locale.US,"  ·  %.1f mm",focal);
        if (!lenses.auto(selectedId) && ratioSetting>1.015f)
            label += String.format(Locale.US,"  ·  %.1f× crop",ratioSetting);
        return label;
    }

    private boolean recoverMode() {
        if (clip!=null || shot!=null) return false;
        if (hdr || photoHdr || flashMode!=0) {
            hdr=photoHdr=false;
            flashMode=0;
            message("Camera rejected this mode · HDR and flash reset");
            restart();
            return true;
        }
        if (retryYuv()) return true;
        if (maxPixels || (!video && photoModes!=null && selectedSize!=null &&
                !selectedSize.equals(photoModes.normalDefault))) {
            maxPixels = false;
            message("Camera rejected "+PhotoModes.badge(selectedSize)+" · restoring "+PhotoModes.badge(photoModes.normalDefault));
            selectPhotoSize(photoModes.normalDefault);
            return true;
        }
        if (video && stabilizer!=null && stabilizer.mode!=Stabilizer.OFF) {
            prefs.edit().putInt("stab."+selectedId,Stabilizer.OFF).apply();
            message("Stabilization rejected · retrying without it");
            restart();
            return true;
        }
        if (lenses!=null && lenses.primary!=null && selectedId!=null &&
                !selectedId.equals(lenses.primary) && !front) {
            unavailable.add(selectedId);
            message(friendly(selectedId)+" unavailable · returning to main");
            selectedId = lenses.primary;
            resetLens();
            restart();
            return true;
        }
        return false;
    }

    private QuickSetup setup;
    private LevelView level;
    private OrientationEventListener orientationListener;
    private int phoneDegrees;
    private boolean front, hevc, askForAudio;
    private Button hdrButton,flashButton,lookButton;
    private Looks looks;
    private boolean hdr,photoHdr,searchPending;
    private int flashMode,singleLevel=1,singleMax=1;
    private String lastReadingDetails="";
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
        previousVideo=null;
        hdr=photoHdr=false;
        flashMode=0;
        video = prefs.getBoolean("startVideo",false);
        hevc = prefs.getBoolean("hevc",false);
        fps = prefs.getInt("rate",30);
        movies = null;
        movieSize = null;
        searchPending=fps==60;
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
        if (requestCode==Looks.PICK && resultCode==RESULT_OK && data!=null && data.getData()!=null)
            looks.load(data.getData());
        if (requestCode==QuickSetup.PICK_FOLDER) {
            setup.folderResult(resultCode,data);
            applySetup();
        }
    }

    private void chooseCodec() {
        choose("MP4 video codec",new String[]{"H.264 · AVC","H.265 · HEVC"},hevc?1:0,i -> {
            if (hdr && i==0) { message("Turn off HDR to use H.264"); return; }
            previousVideo=null;
            hevc = i==1;
            movieSize = null;
            fps = prefs.getInt("rate",30);
            movies = null;
            prefs.edit().putBoolean("hevc",hevc).apply();
            restart();
        });
    }

    private final Set<String> triedVideo=new HashSet<>();
    private boolean restoringVideo;
    private VideoChoice previousVideo;
    private String lastScan="";
    private boolean retryRecordingLens;
    private final Set<String> rejectedRecordingLenses=new HashSet<>();

    private void selectVideo(Size requested,int rate,boolean wantHdr) {
        if (!video || clip!=null || session==null) return;
        triedVideo.clear();
        rejectedRecordingLenses.clear();
        previousVideo=new VideoChoice(selectedId,movieSize,fps,0,movies);
        searchVideo(requested,rate,wantHdr,false);
    }

    private void searchVideo(Size requested,int rate,boolean wantHdr,boolean retry) {
        int token=generation;
        searchPending=false;
        if (lit && !retry) toggleLight(false);
        enable(false);
        status.setText(retry?"Trying another lens…":"Checking lenses and video formats…");
        Map<String,String> devices=new LinkedHashMap<>(cameras);
        Set<String> rejected=new HashSet<>(triedVideo);
        String previous=selectedId;
        boolean selfie=front, efficient=hevc;
        CameraManager manager=getSystemService(CameraManager.class);
        scanner.execute(() -> {
            Map<String,String> reasons=new LinkedHashMap<>();
            VideoChoice choice=VideoChoice.find(manager,devices,previous,selfie,efficient,requested,rate,wantHdr,rejected,reasons);
            main.post(() -> {
                if (generation!=token || !active) return;
                if (!retry) {
                    StringBuilder report=new StringBuilder(sizeName(requested)+" "+rate+(wantHdr?" HDR":""));
                    for (Map.Entry<String,String> entry:reasons.entrySet()) {
                        report.append("\n").append(cameraLabel(entry.getKey())).append(" · ").append(entry.getValue());
                    }
                    lastScan=report.toString();
                }
                if (choice==null) {
                    if (retry) {
                        triedVideo.clear();
                        rejectedRecordingLenses.clear();
                        VideoChoice prior=previousVideo;
                        previousVideo=null;
                        if (prior!=null && cameras.containsKey(prior.camera) &&
                                cameras.get(prior.camera).startsWith("Front")==selfie &&
                                (!prior.size.equals(requested) || prior.fps!=rate || prior.modes.hdr!=wantHdr)) {
                            restoringVideo=true;
                            useVideo(prior);
                            message("Camera rejected "+sizeName(requested)+" "+rate+" · restored "+sizeName(movieSize)+" "+fps);
                            restart();
                        } else {
                            if (session==null) fail();
                            else { enable(true); status.setText(""); }
                            message("Camera rejected "+sizeName(requested)+" "+rate+" · choose another mode");
                        }
                        return;
                    }
                    previousVideo=null;
                    enable(true);
                    status.setText("");
                    String goal=sizeName(requested)+" · "+rate+" fps"+(wantHdr?" · HDR":"");
                    android.app.AlertDialog.Builder alert=new android.app.AlertDialog.Builder(this)
                        .setTitle(goal+" unavailable")
                        .setMessage("No matching "+(selfie?"front":"rear")+" camera and encoder found. Keeping "+
                                sizeName(movieSize)+" at "+fps+" fps. See Camera info for lens details.")
                        .setNegativeButton("Keep current",null);
                    if (requested.equals(new Size(3840,2160)) && rate==60) {
                        alert.setPositiveButton("Try 4K 30",(d,i) -> selectVideo(requested,30,wantHdr))
                             .setNeutralButton("Try 1080p 60",(d,i) -> selectVideo(new Size(1920,1080),60,wantHdr));
                    }
                    alert.show();
                    return;
                }
                useVideo(choice);
                restart();
            });
        });
    }

    private void useVideo(VideoChoice choice) {
        if (!choice.camera.equals(selectedId)) {
            VideoChoice prior=previousVideo;
            resetLens();
            previousVideo=prior;
        }
        selectedId=choice.camera;
        movies=choice.modes;
        movieSize=choice.size;
        fps=choice.fps;
        hdr=movies.hdr;
        hevc=movies.hevc;
    }

    private void loadMovies(android.hardware.camera2.params.StreamConfigurationMap map) {
        if (movies == null || movies.hevc!=hevc || movies.hdr!=hdr) movies = new VideoModes(selectedId,info,map,hevc,hdr);
        if (hdr && movies.sizes().isEmpty()) {
            hdr=false;
            movies=new VideoModes(selectedId,info,map,hevc);
            message("HDR unavailable · using standard video");
        }
        if (movies.sizes().isEmpty() && hevc) {
            hevc = false;
            movies = new VideoModes(selectedId,info,map,false);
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
            if (movieSize==null) movieSize=movies.bestFor(fps);
        }
        if (!movies.sizes().contains(movieSize)) movieSize = movies.preferred();
        configureMovie();
    }

    private Button settings;
    private TextView clock, meter;
    private MicMeter micMeter;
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
        if (!zoomStrip.isEnabled() || ratios.size()<2) return;
        float target = CaptureMath.zoom(value,ratios.get(0),ratios.get(ratios.size()-1));
        if (target==ratioSetting) return;
        focusArea = null;
        ratioSetting = target;
        updateStops();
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
            private float attempted;
            private int token;
            @Override public boolean onScaleBegin(ScaleGestureDetector gesture) {
                attempted = ratioSetting*lensBase;
                token = generation;
                return zoomStrip.isEnabled() && !ratios.isEmpty();
            }
            @Override public boolean onScale(ScaleGestureDetector gesture) {
                if (generation!=token) return false;
                float min = ratios.get(0)*lensBase, max = ratios.get(ratios.size()-1)*lensBase;
                if (!front && clip==null && !maxPixels && !lenses.nativeStops.isEmpty()) {
                    min = Math.min(min,Math.min(1f,lenses.nativeStops.firstKey()));
                    max = Math.max(max,lenses.nativeStops.lastKey());
                }
                attempted = CaptureMath.zoom(attempted*gesture.getScaleFactor(),min,max);
                setZoom(attempted/lensBase);
                return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector gesture) {
                if (token==generation) routeZoom(attempted);
            }
        });
        GestureDetector taps = new GestureDetector(this,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent event) { return true; }
            @Override public boolean onFling(MotionEvent down,MotionEvent up,float vx,float vy) {
                if (down==null || Math.abs(vx)<dp(300) || Math.abs(vx)<Math.abs(vy)*2 ||
                        Math.abs(up.getX()-down.getX())<dp(64)) return false;
                changeMode(vx<0);
                return true;
            }
            @Override public boolean onSingleTapUp(MotionEvent event) {
                focusAt(event.getX(),event.getY());
                return true;
            }
        });
        frame.setOnTouchListener(new View.OnTouchListener() {
            private boolean pinch;
            @Override public boolean onTouch(View v,MotionEvent event) {
                if (event.getActionMasked()==MotionEvent.ACTION_DOWN) pinch = false;
                if (event.getPointerCount()>1) pinch = true;
                if (!pinch) taps.onTouchEvent(event);
                detector.onTouchEvent(event);
                return true;
            }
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
        photoTab.setTextColor(video ? Color.WHITE : 0xff0b2921);
        videoTab.setTextColor(video ? 0xff0b2921 : Color.WHITE);
        photoTab.setBackground(pill(video ? Color.TRANSPARENT : FinderArt.MINT));
        videoTab.setBackground(pill(video ? FinderArt.MINT : Color.TRANSPARENT));
        shutter.setBackground(new FinderArt(running ? FinderArt.Symbol.STOP :
                video ? FinderArt.Symbol.VIDEO : FinderArt.Symbol.PHOTO,false));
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

    private static final int AUTO_FLASH=1, PULSE=2, HELD=3, TORCH=4;
    private int heldLevel=1;

    private boolean offers(CameraCharacteristics.Key<int[]> key,int wanted) {
        int[] values=info.get(key);
        if (values!=null) for (int n:values) if (n==wanted) return true;
        return false;
    }

    private Cube activeLook() {
        return !hdr && looks.enabled() ? looks.tables[looks.selected] : null;
    }

    private void refreshExtras() {
        boolean high=video?hdr:photoHdr;
        hdrButton.setTextColor(high ? FinderArt.MINT : Color.WHITE);
        hdrButton.setText(high?"HDR ✓":"HDR");
        hdrButton.setContentDescription(high?"HDR on":"HDR off");
        flashButton.setText(lit?"Torch":flashMode==AUTO_FLASH?"Auto ⚡":
                flashMode==HELD?(maximum>1?"Flash "+heldLevel:"Flash on"):
                flashMode==PULSE?(singleMax>1?"Pulse "+singleLevel:"Pulse"):"Flash");
        flashButton.setTextColor(lit || flashMode!=0 ? FinderArt.MINT : Color.WHITE);
        lookButton.setText(looks.enabled()?looks.names[looks.selected]:"Looks");
        lookButton.setTextColor(looks.enabled()?FinderArt.MINT:Color.WHITE);
    }

    private void openLooks() {
        if (hdr) { message("Turn off video HDR to use Looks"); return; }
        looks.show(view,rotation,video);
    }

    private void toggleHdr() {
        if (video) {
            if (hdr) { hdr=false; restart(); return; }
            if (looks.enabled() || looks.loading) { message("Choose Looks → Off before enabling HDR"); return; }
            if (Build.VERSION.SDK_INT<33) { message("HDR video needs Android 13 or newer"); return; }
            selectVideo(movieSize,fps,true);
            return;
        }
        if (!offers(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES,CameraMetadata.CONTROL_SCENE_MODE_HDR)) {
            message("This lens does not offer HDR photos to the app");
            return;
        }
        photoHdr=!photoHdr;
        flashMode=0;
        toggleLight(false);
    }

    private void chooseFlash() {
        int token=generation;
        android.app.Dialog dialog=new android.app.Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=row(), modes=row(), actions=row();
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(pill(0xf3151c21));
        panel.setPadding(dp(14),dp(16),dp(14),dp(12));
        TextView title=label(16), detail=label(13);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(FinderArt.MINT);
        SeekBar slider=new SeekBar(this);
        slider.setContentDescription("Light level");
        panel.addView(title,-1,dp(32));
        panel.addView(modes,-1,dp(52));
        panel.addView(detail,-1,dp(44));
        panel.addView(slider,-1,dp(48));
        panel.addView(actions,-1,dp(48));
        boolean auto=offers(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES,CameraMetadata.CONTROL_AE_MODE_ON_AUTO_FLASH);
        class Selection implements SeekBar.OnSeekBarChangeListener {
            int mode=lit?TORCH:flashMode;
            int[] levels={1,1,singleLevel,heldLevel,lit?strength:heldLevel};
            String[] names={"Off","Auto","Pulse","Flash","Torch"};
            int limit() { return mode==PULSE?singleMax:mode>=HELD?maximum:1; }
            void caption() {
                title.setText(limit()>1?names[mode]+"   "+levels[mode]+" / "+limit():"Photo light");
            }
            void draw() {
                modes.removeAllViews();
                for (int n:new int[]{0,AUTO_FLASH,HELD,PULSE,TORCH}) {
                    if (n==AUTO_FLASH && !auto) continue;
                    chip(modes,names[n],mode==n,() -> { mode=n; draw(); });
                }
                detail.setText(new String[]{"Use available light","Camera decides when to fire",
                        "Short camera flash with metering","Light stays on through the exposure",
                        "Continuous light · drag the bolt to adjust"}[mode]);
                slider.setMax(limit()-1);
                slider.setProgress(levels[mode]-1);
                slider.setVisibility(limit()>1?View.VISIBLE:View.GONE);
                caption();
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
            public void onProgressChanged(SeekBar bar,int value,boolean user) {
                if (user) { levels[mode]=value+1; caption(); }
            }
        }
        Selection choice=new Selection();
        slider.setOnSeekBarChangeListener(choice);
        choice.draw();
        chip(actions,"Cancel",false,dialog::dismiss);
        chip(actions,"Apply",true,() -> {
            dialog.dismiss();
            if (generation!=token || !settings.isEnabled()) return;
            int mode=choice.mode;
            if (mode==TORCH) { strength=choice.levels[mode]; toggleLight(true); }
            else {
                if (mode==PULSE) singleLevel=choice.levels[mode];
                if (mode==HELD) heldLevel=choice.levels[mode];
                setPhotoLight(mode);
            }
        });
        dialog.setContentView(panel);
        Window w=dialog.getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        w.setGravity(Gravity.TOP);
        w.setDimAmount(.18f);
        WindowManager.LayoutParams lp=w.getAttributes();
        lp.y=dp(90);
        w.setAttributes(lp);
        dialog.show();
        w.setLayout(Math.min(dp(440),frame.getWidth()-dp(24)),-2);
    }

    private void setPhotoLight(int mode) {
        if (mode!=0 && hot()) { message("Flash unavailable while phone is warm"); return; }
        if (mode!=0) photoHdr=false;
        flashMode=mode;
        toggleLight(false);
    }

    private void toggleLight(boolean on) {
        if (on && hot()) {
            message("Light unavailable while phone is warm");
            on = false;
        }
        if (on && !lit) lightStarted = SystemClock.elapsedRealtime();
        if (on) { flashMode=0; photoHdr=false; }
        lit = on;
        refreshExtras();
        if (!lit) {
            strength = 1;
            gauge.setVisibility(View.GONE);
        }
        repeat();
    }

    private void checkLight() {
        if (shot!=null && shot.held && shot.result==null && hot()) { cancelFlash(shot); return; }
        if (!lit) return;
        boolean warm = hot();
        if (!warm && !CaptureMath.lightExpired(lightStarted,SystemClock.elapsedRealtime(),
                prefs.getInt("timeout",120))) return;
        if (shot!=null && shot.held && shot.result==null) { cancelFlash(shot); return; }
        message(warm ? "Light off · thermal limit" : "Light off · timer reached");
        toggleLight(false);
    }

    private void showCameraInfo() {
        String torch = light.getVisibility()!=View.VISIBLE ? "Unavailable" :
                maximum>1 ? "Levels 1–"+maximum : "On/off only";
        String range = ratios.get(0)+"× to "+ratios.get(ratios.size()-1)+"×";
        String details = cameras.get(selectedId)+"\nPreview · "+lastReadingDetails+"\nFlash · "+(singleMax>1?"Levels 1–"+singleMax:"No level control")+
            "\nLast photo · "+(lastPhotoLens.isEmpty()?"None":lastPhotoLens)+
            "\nDirect lens IDs · "+lenses.nativeStops.values()+
            "\n"+"\nAndroid API "+Build.VERSION.SDK_INT+
            "\nTorch control   ·   "+torch+"\nCamera-reported maximum   ·   "+
            (reportedMax>0 ? Integer.toString(reportedMax) : "Unknown")+
            "\nZoom   ·   "+range+"\nThermal status   ·   "+
            (Build.VERSION.SDK_INT<29 ? "Unavailable" : hot() ? "Light locked" : "Below cutoff")+
            "\n\nTorch levels are device-defined steps. The phone controls the LED driver."+
            "\n\n"+(video ? codecName()+" MP4   ·   "+movieSize+"   ·   "+movies.range(movieSize,fps)+" fps"
                    : "JPEG   ·   "+selectedSize+"\nRAW   ·   "+rawReason)+"\n\nLast video · "+(lastClip.isEmpty()?"None yet":lastClip);
        if (!lastScan.isEmpty()) details+="\n\nLast video search · "+lastScan;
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
            if (video && movieSize != null && movies!=null) {
                int bitrate = movies.bitrate(movieSize,fps);
                long left = CaptureMath.remaining(free,bitrate,audio());
                String label = recording() ? "● REC "+CaptureMath.duration(clip.elapsed()) :
                        codecName()+"  ·  "+(audio() ? "Mic on" : "Silent");
                meter.setText(label+"    ~"+CaptureMath.duration(left)+" left");
                meter.setTextColor(recording() ? 0xffff8585 : 0xffbff9de);
                if (low && recording()) endVideo("Low space");
            } else {
                meter.setText(low ? "Low storage" : "");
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
            selectVideo(choices.get(i),fps,hdr);
        });
    }

    private void configureMovie() {
        List<Integer> rates = movies.rates(movieSize);
        if (!rates.contains(fps)) {
            if (fps==60 && !searchPending) message("Using "+rates.get(0)+" fps on this lens");
            fps = rates.get(0);
        }
        if (fps==60) searchPending=false;
        resolution.setText(sizeName(movieSize)+" "+fps);
        resolution.setContentDescription(sizeName(movieSize)+" at "+fps+" frames per second");
    }

    private void startVideo() {
        if (session == null || clip != null || !video || !shutter.isEnabled()) return;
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
            current.prepare(movieSize,fps,movies.bitrate(movieSize,fps),fileRotation(),audio(),hevc,hdr,activeLook(),looks.strength,() -> {
                if (clip == current) endVideo("Recorder error");
            });
            session.close();
            session = null;
            configure(token);
            main.postDelayed(() -> {
                if (clip == current && !recording()) endVideo("Video start timed out");
            },8000);
        } catch (Exception e) {
            endVideo(hdr?"HDR recording rejected · try SDR":looks.enabled()?
                    "Recording failed · try Looks off or a smaller size":"Try a smaller video size or lower frame rate");
        }
    }

    private void endVideo(String reason) {
        if (clip == null && reason.isEmpty()) return;
        if (!reason.isEmpty()) message(reason);
        restart();
    }

    private void finishClip() {
        micMeter.stop();
        if (clip == null) return;
        VideoClip current = clip;
        clip = null;
        boolean started = current.running();
        boolean saved = current.finish();
        if (started && !saved) message("Clip could not be saved");
        if (saved) {
            previousVideo=null;
            MediaDestination output = new MediaDestination(this,prefs);
            boolean checkHdr=hdr;
            message("Finalizing MP4…");
            writer.execute(() -> {
                String stats = current.savedStats();
                String color=checkHdr ? VideoChoice.colorTag(current.file()) : "";
                String label = output.publish(current.file())+color+stats;
                main.post(() -> {
                    gallery.refresh();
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
        if (looks.loading && !recording()) { message("Wait for the look to load"); return; }
        if (video) {
            if (recording()) endVideo("");
            else startVideo();
            return;
        }
        if (countdown != null) {
            countdown.cancel();
            countdown = null;
            enable(true);
            status.setText("");
            repeat();
            return;
        }
        if (pair && (raw==null || rawBlocked)) { explainRaw(); return; }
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

    private void toggle(String key) {
        prefs.edit().putBoolean(key,!prefs.getBoolean(key,false)).apply();
    }

    private void integerChoice(String title,String key,int fallback,Integer... values) {
        String[] labels = new String[values.length];
        for (int i=0;i<labels.length;i++) labels[i] = values[i].toString();
        choose(title,labels,Arrays.asList(values).indexOf(prefs.getInt(key,fallback)),
                i -> prefs.edit().putInt(key,values[i]).apply());
    }

    private void reportBug() {
        if (lit) toggleLight(false);
        String version;
        try { version=getPackageManager().getPackageInfo(getPackageName(),0).versionName; }
        catch (PackageManager.NameNotFoundException ignored) { version="unknown"; }
        final String appVersion=version;
        String mode=video ? "Video · "+movieSize+" · "+fps+" fps · "+codecName() :
                "Photo · "+selectedSize;
        String details=Build.MODEL+" · Android "+Build.VERSION.RELEASE+"\n"+
                mode+" · "+cameraLabel(selectedId)+" · HDR "+((video?hdr:photoHdr)?"on":"off");
        android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20),dp(20),dp(20),dp(18));
        scroll.addView(panel);
        TextView title = label(21);
        title.setText("Report a bug");
        title.setGravity(Gravity.START);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        panel.addView(title);
        TextView note = new TextView(this);
        note.setText("Shared with our Discord channel. Leave out private details.");
        note.setTextSize(14);
        note.setTextColor(0xffbccacc);
        note.setPadding(0,dp(6),0,dp(12));
        panel.addView(note);
        Spinner area = new Spinner(this);
        area.setContentDescription("Category");
        area.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Photo","Video","Light","Looks","Saving files","Other"}));
        area.setSelection(video ? 1 : 0);
        panel.addView(area,-1,dp(48));
        EditText body = new EditText(this);
        body.setHint("What happened?");
        body.setGravity(Gravity.TOP|Gravity.START);
        body.setTextSize(16);
        body.setTextColor(Color.WHITE);
        body.setHintTextColor(0xffa4b4b9);
        body.setInputType(android.text.InputType.TYPE_CLASS_TEXT |
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE |
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        body.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1200)});
        body.setMinLines(3);
        body.setMaxLines(6);
        body.setPadding(dp(14),dp(12),dp(14),dp(12));
        GradientDrawable field = new GradientDrawable();
        field.setCornerRadius(dp(15));
        field.setColor(0xff0c1216);
        field.setStroke(dp(1),0xff39484d);
        body.setBackground(field);
        panel.addView(body,-1,-2);
        CheckBox include = new CheckBox(this);
        include.setText("Include device & camera settings");
        include.setTextSize(14);
        include.setMinHeight(dp(48));
        include.setButtonTintList(android.content.res.ColorStateList.valueOf(FinderArt.MINT));
        panel.addView(include);
        TextView preview = new TextView(this);
        preview.setText(details);
        preview.setTextColor(0xffb5cbcb);
        preview.setVisibility(View.GONE);
        include.setOnCheckedChangeListener((v,checked) -> preview.setVisibility(checked ? View.VISIBLE : View.GONE));
        panel.addView(preview);
        TextView feedback = new TextView(this);
        feedback.setTextColor(0xffffbeaa);
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        panel.addView(feedback);
        LinearLayout buttons = row();
        Button cancel = key("Cancel","Cancel",v -> dialog.dismiss());
        Button send = key("Send","Send report",null);
        send.setBackground(pill(FinderArt.MINT));
        send.setTextColor(0xff0b2721);
        weighted(buttons,cancel,48);
        buttons.addView(new Space(this),dp(10),1);
        weighted(buttons,send,48);
        panel.addView(buttons);
        send.setOnClickListener(v -> {
            String message = body.getText().toString().trim();
            if (message.length()<8) {
                feedback.setText("Please enter at least 8 characters.");
                body.requestFocus();
                return;
            }
            final String payload;
            try {
                payload = new org.json.JSONObject().put("v",appVersion)
                        .put("area",area.getSelectedItem().toString()).put("body",message)
                        .put("setup",include.isChecked()?details:"").toString();
            } catch (org.json.JSONException invalid) {
                feedback.setText("Couldn’t prepare this report.");
                return;
            }
            feedback.setText("");
            getSystemService(android.view.inputmethod.InputMethodManager.class)
                    .hideSoftInputFromWindow(body.getWindowToken(),0);
            View[] controls = {area,body,include,cancel,send};
            for (View control:controls) control.setEnabled(false);
            dialog.setCancelable(false);
            send.setText("Sending…");
            new Thread(() -> {
                int code;
                try { code = BugReport.send(payload); }
                catch (java.io.IOException | RuntimeException unavailable) { code = 0; }
                String error = BugReport.error(code);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !dialog.isShowing()) return;
                    if (error==null) {
                        dialog.dismiss();
                        Toast.makeText(this,"Report sent. Thanks!",Toast.LENGTH_SHORT).show();
                    } else {
                        dialog.setCancelable(true);
                        for (View control:controls) control.setEnabled(true);
                        send.setText("Retry");
                        feedback.setText(error);
                    }
                });
            },"neko-report").start();
        });
        dialog.setContentView(scroll);
        dialog.setCanceledOnTouchOutside(false);
        Window window = dialog.getWindow();
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(0xff151d22);
        surface.setCornerRadius(dp(26));
        window.setBackgroundDrawable(surface);
        window.setDimAmount(.46f);
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE |
                android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        window.setLayout(Math.min(dp(440),frame.getWidth()-dp(28)),-2);
    }

    private void showSettings() {
        int token = generation;
        Map<String,Runnable> actions = new LinkedHashMap<>();
        actions.put("Setup & storage   ·   "+new MediaDestination(this,prefs).label(),this::showSetup);
        actions.put("Camera   ·   "+cameraLabel(selectedId),this::chooseLens);
        actions.put("Looks   ·   "+looks.title(),this::openLooks);
        actions.put("Preview   ·   "+(fill?"Full":"Fit"),() -> framing.performClick());
        if (level.available()) actions.put("Level   ·   "+(prefs.getBoolean("level",true) ? "On" : "Off"),() -> {
            prefs.edit().putBoolean("level",!prefs.getBoolean("level",true)).apply();
            level.setVisibility(prefs.getBoolean("level",true) ? View.VISIBLE : View.GONE);
        });
        if (level.available() && prefs.getBoolean("level",true))
            actions.put("Vibrate when level   ·   "+(prefs.getBoolean("levelBuzz",true) ? "On" : "Off"),
                    () -> prefs.edit().putBoolean("levelBuzz",!prefs.getBoolean("levelBuzz",true)).apply());
        actions.put("Volume shutter   ·   "+(prefs.getBoolean("volume",false) ? "On" : "Off"),
                () -> toggle("volume"));
        if (video) {
            actions.put("Video size   ·   "+movieSize,this::chooseVideoSize);
            actions.put("Video format   ·   "+codecName(),this::chooseCodec);
            actions.put("Size and speed   ·   "+fps+" fps",this::showSizes);
            actions.put("Microphone   ·   "+(audio() ? "On" : "Off"),() -> {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},2);
                else toggle("audio");
            });
            if (audio()) actions.put("Mic meter   ·   "+(prefs.getBoolean("micMeter",true) ? "On" : "Off"),
                    () -> prefs.edit().putBoolean("micMeter",!prefs.getBoolean("micMeter",true)).apply());
            if (stabilizer.options.size()>1)
                actions.put("Stabilization   ·   "+stabilizer.options.get(stabilizer.mode),this::chooseStabilization);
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
        actions.put("Report a bug",this::reportBug);
        actions.put("Reset camera settings",() -> {
            prefs.edit().clear().apply();
            looks.reset();
            searchPending=hdr=photoHdr=video=hevc=false;
            flashMode=0;
            fill = true;
            framing.setText("Full");
            selectedId = null;
            movieSize = null;
            fps = 30;
            restart();
        });
        List<Runnable> items = new ArrayList<>(actions.values());
        choose(video ? "Video settings" : "Photo settings",actions.keySet().toArray(new String[0]),-1,i -> {
            if (generation == token && settings.isEnabled()) items.get(i).run();
        });
    }

    private void resetLens() {
        previousVideo=null;
        hdr=photoHdr=false;
        flashMode=0;
        singleLevel=heldLevel=1;
        selectedSize = movieSize = null;
        photoModes = null;
        maxPixels = false;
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
        if (physicalId==null && Build.VERSION.SDK_INT>=30 && info.getAvailableCaptureRequestKeys()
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
        buildStops();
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
        buildFinder();
        searchPending=video && fps==60;
        looks=new Looks(this,prefs,this::refreshExtras);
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
        gallery.refresh();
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
        looks.worker.shutdown();
        gallery.close();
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
        gauge.setVisibility(View.GONE);
        light.setSelected(false);
        light.setBackground(new FinderArt(FinderArt.Symbol.TORCH,false));
        enable(false);
    }

    private void fail() {
        retryRecordingLens=false;
        closeCamera();
        selectedId = null;
        resetLens();
        video = false;
        updateButtons();
        status.setText("Camera unavailable · tap here to retry");
    }

    private static long area(Size s) { return (long)s.getWidth()*s.getHeight(); }

    private ImageReader reader(Size size,int format) {
        ImageReader reader = ImageReader.newInstance(size.getWidth(),size.getHeight(),format,maxPixels || softwareJpeg || area(size)>32000000L ? 1 : 2);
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
            String id = lenses.parents.getOrDefault(selectedId,selectedId);
            info = manager.getCameraCharacteristics(selectedId);
            photoModes = null;
            softwareJpeg = false;
            maxPixels = false;
            stabilizer = new Stabilizer(info,prefs.getInt("stab."+selectedId,
                    prefs.getBoolean("steady",false)?Stabilizer.VIDEO:Stabilizer.OFF));
            front = info.get(CameraCharacteristics.LENS_FACING)==CameraCharacteristics.LENS_FACING_FRONT;
            rotation = info.get(CameraCharacteristics.SENSOR_ORIENTATION);
            maximum = strength = singleMax = 1;
            reportedMax = failedFrames = 0;
            if (Build.VERSION.SDK_INT >= 35) {
                Integer pulse=info.get(CameraCharacteristics.FLASH_SINGLE_STRENGTH_MAX_LEVEL);
                if (pulse!=null && pulse>1 && info.getAvailableCaptureRequestKeys().contains(CaptureRequest.FLASH_STRENGTH_LEVEL))
                    singleMax=pulse;
                singleLevel=Math.min(singleLevel,singleMax);
                Integer max = info.get(CameraCharacteristics.FLASH_TORCH_STRENGTH_MAX_LEVEL);
                reportedMax = max == null ? 0 : max;
                if (Boolean.TRUE.equals(info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))
                        && reportedMax > 1 && info.getAvailableCaptureRequestKeys()
                        .contains(CaptureRequest.FLASH_STRENGTH_LEVEL)) maximum = max;
            }
            heldLevel=Math.max(1,Math.min(maximum,heldLevel));
            gauge.setVisibility(View.GONE);
            light.setVisibility(Boolean.TRUE.equals(info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))
                    ? View.VISIBLE : View.GONE);
            android.hardware.camera2.params.StreamConfigurationMap map =
                    info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (video) loadMovies(map);
            if (!video) {
                resolution.setContentDescription("Photo resolution");
                photoModes = new PhotoModes(info,physicalId==null ? info : manager.getCameraCharacteristics(id));
                sizes.clear();
                sizes.addAll(photoModes.sizes);
                if (selectedSize==null) {
                    String savedSize = prefs.getString("photo."+selectedId,"");
                    for (Size size : sizes) if (size.toString().equals(savedSize)) selectedSize = size;
                }
                if (!sizes.contains(selectedSize)) selectedSize = photoModes.normalDefault;
                maxPixels = photoModes.maximumOnly.contains(selectedSize);
                resolution.setText(PhotoModes.badge(selectedSize));
                softwareJpeg = physicalId!=null && yuvRoutes.contains(routeKey());
                int format=softwareJpeg ? ImageFormat.YUV_420_888 :
                        photoModes.recoveryJpeg.contains(selectedSize) ? ImageFormat.JPEG_R : ImageFormat.JPEG;
                jpeg = reader(selectedSize,format);
                prepareRaw(map);
            }
            configureZoom();
            steady.setVisibility(video && stabilizer.options.size()>1 ? View.VISIBLE : View.GONE);
            steady.setText(stabilizer.shortName());
            steady.setTextColor(stabilizer.mode==0 ? Color.WHITE : FinderArt.MINT);
            flashButton.setVisibility(!video && light.getVisibility()==View.VISIBLE ? View.VISIBLE : View.GONE);
            framing.setVisibility(steady.getVisibility()==View.VISIBLE || flashButton.getVisibility()==View.VISIBLE
                    ? View.GONE : View.VISIBLE);
            refreshExtras();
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
            previewAspect = ratio;
            int width = CaptureMath.previewWidth(frame.getWidth(),frame.getHeight(),ratio,fill);
            frame.addView(view,new FrameLayout.LayoutParams(width,(int)(width/ratio),Gravity.CENTER));
            attachGrid(Math.min(frame.getWidth(),width),Math.min(frame.getHeight(),(int)(width/ratio)));
            level = new LevelView(this,() -> active && session!=null && clip==null &&
                    shot==null && countdown==null && prefs.getBoolean("levelBuzz",true));
            level.setVisibility(prefs.getBoolean("level",true) ? View.VISIBLE : View.GONE);
            frame.addView(level,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        } catch (Exception e) { if (!recoverMode()) fail(); }
    }

    private final Deque<Size> rawSizes=new ArrayDeque<>();
    private String rawReason="";
    private boolean rawBlocked;
    private String rejectedRawRoute;

    private static List<Size> sensorSizes(android.hardware.camera2.params.StreamConfigurationMap map) {
        List<Size> sizes=new ArrayList<>();
        for (Size[] group:new Size[][]{map.getOutputSizes(ImageFormat.RAW_SENSOR),
                map.getHighResolutionOutputSizes(ImageFormat.RAW_SENSOR)}) {
            if (group!=null) for (Size size:group) if (!sizes.contains(size)) sizes.add(size);
        }
        sizes.sort(Comparator.comparingLong(CameraActivity::area).reversed());
        return sizes;
    }

    private void prepareRaw(android.hardware.camera2.params.StreamConfigurationMap map) {
        rawSizes.clear();
        rawBlocked=false;
        boolean rejected=routeKey().equals(rejectedRawRoute);
        rejectedRawRoute=null;
        if (rejected) {
            rawReason="Camera failed the RAW + JPEG capture.";
            return;
        }
        if (maxPixels) {
            rawReason="This resolution uses maximum sensor mode.";
            return;
        }
        rawReason="This lens lists no RAW sensor sizes.";
        try {
            rawSizes.addAll(sensorSizes(map));
            if (!rawSizes.isEmpty()) nextRawSize();
        } catch (RuntimeException e) {
            rawReason="Camera could not list RAW sizes.";
        }
    }

    private void nextRawSize() {
        rawReason="Camera rejected RAW with this JPEG and preview.";
        while (!rawSizes.isEmpty()) {
            Size size=rawSizes.removeFirst();
            try {
                raw=reader(size,ImageFormat.RAW_SENSOR);
                rawReason="Available · "+size;
                return;
            } catch (IllegalArgumentException | UnsupportedOperationException ignored) {
                // Skip a size the framework advertised but cannot allocate.
            }
        }
    }

    private void explainRaw() {
        if (lit) toggleLight(false);
        android.app.AlertDialog.Builder dialog=new android.app.AlertDialog.Builder(this)
                .setTitle("RAW + JPEG unavailable").setMessage(rawReason+" Tap the shutter for JPEG.")
                .setNegativeButton("Close",null);
        int token=generation;
        List<String> candidates=new ArrayList<>();
        candidates.add(selectedId);
        if (!front && lenses.primary!=null && !selectedId.equals(lenses.primary)) candidates.add(lenses.primary);
        for (String id:candidates) {
            try {
                CameraCharacteristics c=getSystemService(CameraManager.class).getCameraCharacteristics(id);
                android.hardware.camera2.params.StreamConfigurationMap map=c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                if (sensorSizes(map).isEmpty()) continue;
                Size best=null;
                for (Size size:map.getOutputSizes(ImageFormat.JPEG)) {
                    if (best==null || CaptureMath.rawJpegCost(size.getWidth(),size.getHeight()) <
                            CaptureMath.rawJpegCost(best.getWidth(),best.getHeight())) best=size;
                }
                if (best==null || (id.equals(selectedId) && best.equals(selectedSize))) continue;
                Size target=best;
                String option=friendly(id)+(lenses.auto(id)?" 1×":"")+" · "+PhotoModes.badge(target);
                dialog.setMessage(rawReason+" Try "+option+" and hold the shutter again. Tap for JPEG only.")
                        .setPositiveButton("Try "+option,(d,i) -> {
                            if (generation!=token || video) return;
                            selectedId=id;
                            resetLens();
                            selectedSize=target;
                            restart();
                        });
                break;
            } catch (CameraAccessException | RuntimeException ignored) {
                // Leave regular JPEG capture available.
            }
        }
        dialog.show();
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
                    triedVideo.clear();
                    restoringVideo=false;
                    if (video && clip==null && !retryRecordingLens) {
                        android.content.SharedPreferences.Editor edit=prefs.edit().putString("movie."+selectedId+"."+hevc,movieSize.toString());
                        if (previousVideo!=null) {
                            edit.putInt("rate",fps).putBoolean("hevc",hevc);
                            message(cameraLabel(selectedId)+" · "+sizeName(movieSize)+" · "+
                                    (movies.range(movieSize,fps).getLower()<fps ? "up to " : "")+fps+" fps · "+codecName());
                        }
                        edit.apply();
                    }
                    prefs.edit().putString("lens",selectedId).apply();
                    repeat();
                    if (generation!=token || isFinishing()) return;
                    if (!prefs.getBoolean("setup",false)) showSetup();
                    else if (video && clip==null && retryRecordingLens) {
                        retryRecordingLens=false;
                        triedVideo.addAll(rejectedRecordingLenses);
                        searchVideo(movieSize,fps,hdr,true);
                    } else if (video && clip==null && searchPending) selectVideo(movieSize,60,hdr);
                }
                public void onConfigureFailed(CameraCaptureSession value) {
                    value.close();
                    if (generation == token) fallback(token);
                }
            };
            if (video || physicalId!=null || maxPixels) {
                List<android.hardware.camera2.params.OutputConfiguration> streams = new ArrayList<>();
                for (Surface surface : outputs) {
                    android.hardware.camera2.params.OutputConfiguration output =
                            new android.hardware.camera2.params.OutputConfiguration(surface);
                    if (physicalId!=null) output.setPhysicalCameraId(physicalId);
                    if (video && hdr && Build.VERSION.SDK_INT>=33)
                        output.setDynamicRangeProfile(android.hardware.camera2.params.DynamicRangeProfiles.HLG10);
                    if (Build.VERSION.SDK_INT>=31 && maxPixels && surface==jpeg.getSurface())
                        output.addSensorPixelModeUsed(CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION);
                    streams.add(output);
                }
                android.hardware.camera2.params.SessionConfiguration config =
                        new android.hardware.camera2.params.SessionConfiguration(
                                android.hardware.camera2.params.SessionConfiguration.SESSION_REGULAR,
                                streams,getMainExecutor(),callback);
                if (video) {
                    CaptureRequest.Builder parameters = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
                    parameters.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,movies.range(movieSize,fps));
                    stabilizer.apply(parameters);
                    config.setSessionParameters(parameters.build());
                }
                device.createCaptureSession(config);
            } else device.createCaptureSession(outputs,callback,main);
        } catch (Exception e) { fallback(token); }
    }

    private void fallback(int token) {
        if (clip != null) {
            if (stabilizer.mode!=Stabilizer.OFF) {
                prefs.edit().putInt("stab."+selectedId,Stabilizer.OFF).apply();
                endVideo("Recording setup rejected · stabilization reset, tap REC to retry");
            } else if (!looks.enabled() && (fps==60 || hdr || movieSize.getWidth()>=7680)) {
                rejectedRecordingLenses.add(selectedId);
                retryRecordingLens=true;
                endVideo("Recording rejected · checking another lens before you retry");
            } else endVideo("Video configuration rejected · try 1080p at 30 fps");
            return;
        }
        if (video && (fps==60 || hdr || movieSize.getWidth()>=7680) &&
                !restoringVideo && triedVideo.add(selectedId)) {
            searchVideo(movieSize,fps,hdr,true);
            return;
        }
        if (raw == null) { if (!recoverMode()) fail(); return; }
        raw.close();
        raw = null;
        nextRawSize();
        configure(token);
    }

    private CaptureRequest.Builder request(int template) throws CameraAccessException {
        CaptureRequest.Builder b = device.createCaptureRequest(template);
        boolean maximumShot = maxPixels && template==CameraDevice.TEMPLATE_STILL_CAPTURE;
        if (maximumShot && Build.VERSION.SDK_INT>=31)
            b.set(CaptureRequest.SENSOR_PIXEL_MODE,CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION);
        applyZoom(b);
        if (!maximumShot && focusArea!=null) {
            if (supportsRegion(CameraCharacteristics.CONTROL_MAX_REGIONS_AF))
                b.set(CaptureRequest.CONTROL_AF_REGIONS,focusArea);
            if (supportsRegion(CameraCharacteristics.CONTROL_MAX_REGIONS_AE))
                b.set(CaptureRequest.CONTROL_AE_REGIONS,focusArea);
        }
        b.set(CaptureRequest.CONTROL_AE_MODE,!video && flashMode==AUTO_FLASH ?
                CameraMetadata.CONTROL_AE_MODE_ON_AUTO_FLASH : CameraMetadata.CONTROL_AE_MODE_ON);
        if (!video && photoHdr) {
            b.set(CaptureRequest.CONTROL_MODE,CameraMetadata.CONTROL_MODE_USE_SCENE_MODE);
            b.set(CaptureRequest.CONTROL_SCENE_MODE,CameraMetadata.CONTROL_SCENE_MODE_HDR);
        }
        if (exposure != 0) b.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,exposure);
        if (whiteBalance != CaptureRequest.CONTROL_AWB_MODE_AUTO)
            b.set(CaptureRequest.CONTROL_AWB_MODE,whiteBalance);
        if (video) {
            b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,movies.range(movieSize,fps));
            stabilizer.apply(b);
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
        photoTab.setEnabled(editable);
        videoTab.setEnabled(editable);
        flip.setEnabled(editable);
        gallery.button.setEnabled(editable);
        settings.setEnabled(editable);
        lens.setEnabled(editable);
        resolution.setEnabled(editable);
        hdrButton.setEnabled(editable);
        flashButton.setEnabled(editable);
        lookButton.setEnabled(editable);
        framing.setEnabled(editable);
        steady.setEnabled(editable);
        zoomStrip.setEnabled(enabled);
        for (int i=0;i<zoomStrip.getChildCount();i++) {
            View button = zoomStrip.getChildAt(i);
            boolean separate = !stops.containsValue(button);
            button.setEnabled(separate ? editable : enabled);
            if (separate) button.setVisibility(clip!=null ? View.GONE : View.VISIBLE);
        }
        shutter.setEnabled(enabled);
        shutter.setAlpha(enabled ? 1f : .4f);
        light.setEnabled(enabled);
    }

    private final CameraCaptureSession.CaptureCallback monitor = new CameraCaptureSession.CaptureCallback() {
        @Override public void onCaptureCompleted(CameraCaptureSession source, CaptureRequest request,
                TotalCaptureResult result) {
            if (source!=session) return;
            failedFrames = 0;
            Shot pending=shot;
            if (pending!=null && !pending.submitted && (pending.held ? request.getTag()==pending :
                    pending.trigger>=0 && result.getFrameNumber()>pending.trigger)) {
                Integer ae=result.get(CaptureResult.CONTROL_AE_STATE);
                Integer flash=result.get(CaptureResult.FLASH_STATE);
                boolean busy=ae!=null && ae==CameraMetadata.CONTROL_AE_STATE_PRECAPTURE;
                boolean ready=ae!=null && (ae==CameraMetadata.CONTROL_AE_STATE_CONVERGED ||
                        ae==CameraMetadata.CONTROL_AE_STATE_FLASH_REQUIRED || ae==CameraMetadata.CONTROL_AE_STATE_LOCKED);
                boolean charging=flash!=null && flash==CameraMetadata.FLASH_STATE_CHARGING;
                if (pending.waiting.ready(SystemClock.elapsedRealtime(),busy,ready || ae==null,charging))
                    captureStill(pending);
            }
            long now = SystemClock.elapsedRealtime();
            if (now-lastReading<350) return;
            lastReading = now;
            String line = lensReading(result);
            if (video) line += "  ·  "+Stabilizer.reported(reportedResult(result));
            lastReadingDetails=line;
            String activeId=Build.VERSION.SDK_INT>=29 ?
                    result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID) : null;
            String display=physicalId!=null && reportedResult(result)==result ? "Requested · "+friendly(selectedId) :
                    lenses.auto(selectedId) && activeId!=null ? friendly(activeId) : "";
            if (video && movies.range(movieSize,fps).getLower()<fps)
                display+=(display.isEmpty()?"":"  ·  ")+"Up to "+fps+" fps";
            if (!display.contentEquals(telemetry.getText())) telemetry.setText(display);
        }

        @Override public void onCaptureFailed(CameraCaptureSession source, CaptureRequest request,
                CaptureFailure failure) {
            if (source != session || failure.getReason()==CaptureFailure.REASON_FLUSHED) return;
            if (++failedFrames < 3) return;
            failedFrames = 0;
            if (shot!=null && shot.held) { cancelFlash(shot); return; }
            if (lit) {
                message("Camera rejected frames · light off");
                toggleLight(false);
            } else if (!recoverMode()) fail();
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
                try { clip.start(); rejectedRecordingLenses.clear(); buildStops(); }
                catch (RuntimeException e) { endVideo("Could not start recorder"); return; }
                if (audio() && prefs.getBoolean("micMeter",true)) micMeter.start(clip);
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                updateButtons();
            }
            if (!shutter.isEnabled() && shot == null && !saving.contains(jpeg) && countdown == null) enable(true);
            if (light.isSelected()!=lit) {
                light.setSelected(lit);
                light.setBackground(new FinderArt(FinderArt.Symbol.TORCH,lit));
            }
            light.setContentDescription(lit ? "Torch on, level "+strength+". Tap to turn off" :
                    "Torch off. Tap to turn on or drag vertically");
            if (status.getVisibility()==View.VISIBLE && status.getText().toString().startsWith("Opening"))
                status.setText("");
        } catch (Exception e) {
            if (lit && maximum>1) {
                maximum = 1;
                gauge.setVisibility(View.GONE);
                message("Dimming unavailable · light off");
                toggleLight(false);
            } else if (!recoverMode()) fail();
        }
    }

    private void captureError(Shot current) {
        if (shot!=current) return;
        current.release();
        shot = null;
        if (current.pair) {
            rejectedRawRoute=routeKey();
            message("RAW capture failed · hold again for options");
            restart();
            return;
        }
        if (!recoverMode()) fail();
    }

    private void take(boolean pair) {
        if (session == null || shot != null || saving.contains(jpeg) || !shutter.isEnabled()) return;
        if (pair && (raw==null || rawBlocked)) { explainRaw(); return; }
        enable(false);
        status.setText("Capturing…");
        shutter.animate().scaleX(.88f).scaleY(.88f).setDuration(70).withEndAction(() ->
                shutter.animate().scaleX(1f).scaleY(1f).setDuration(100).start()).start();
        Shot current = new Shot(pair);
        shot = current;
        if (flashMode==0 && !lit) { captureStill(current); return; }
        if (hot()) { cancelFlash(current); return; }
        try {
            CaptureRequest.Builder b=request(CameraDevice.TEMPLATE_PREVIEW);
            b.addTarget(view.getHolder().getSurface());
            if (current.held) {
                status.setText("Setting exposure…");
                b.setTag(current);
                applyHeld(b,current);
                session.setRepeatingRequest(b.build(),monitor,main);
                main.postDelayed(() -> {
                    if (shot==current && !current.submitted) cancelFlash(current);
                },2400);
                main.postDelayed(() -> {
                    if (shot==current && current.result==null) cancelFlash(current);
                },4800);
                return;
            }
            applyPulse(b);
            b.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,CameraMetadata.CONTROL_AE_PRECAPTURE_TRIGGER_START);
            session.capture(b.build(),new CameraCaptureSession.CaptureCallback() {
                @Override public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest r,TotalCaptureResult result) {
                    if (shot==current) {
                        current.trigger=result.getFrameNumber();
                        current.waiting.precapture=Integer.valueOf(CameraMetadata.CONTROL_AE_STATE_PRECAPTURE)
                                .equals(result.get(CaptureResult.CONTROL_AE_STATE));
                    }
                }
                @Override public void onCaptureFailed(CameraCaptureSession s,CaptureRequest r,CaptureFailure f) {
                    if (shot==current && !current.submitted) cancelFlash(current);
                }
            },main);
            main.postDelayed(() -> {
                if (shot==current && !current.submitted) cancelFlash(current);
            },2600);
        } catch (Exception e) { cancelFlash(current); }
    }

    private void cancelFlash(Shot current) {
        if (shot!=current) return;
        current.release();
        shot=null;
        flashMode=0;
        refreshExtras();
        message(hot()?"Phone warm · flash cancelled":"Flash unavailable · try Torch");
        restart();
    }

    private void applyHeld(CaptureRequest.Builder b,Shot current) {
        b.set(CaptureRequest.CONTROL_AE_MODE,CameraMetadata.CONTROL_AE_MODE_ON);
        b.set(CaptureRequest.FLASH_MODE,CameraMetadata.FLASH_MODE_TORCH);
        if (Build.VERSION.SDK_INT>=35 && current.power>0)
            b.set(CaptureRequest.FLASH_STRENGTH_LEVEL,current.power);
    }

    private void applyPulse(CaptureRequest.Builder b) {
        if (flashMode!=PULSE) return;
        b.set(CaptureRequest.FLASH_MODE,CameraMetadata.FLASH_MODE_SINGLE);
        if (Build.VERSION.SDK_INT>=35 && singleMax>1)
            b.set(CaptureRequest.FLASH_STRENGTH_LEVEL,CaptureMath.torchLevel(singleLevel,singleMax));
    }

    private void captureStill(Shot current) {
        if (shot!=current || current.submitted) return;
        if ((flashMode!=0 || lit) && hot()) { cancelFlash(current); return; }
        current.submitted=true;
        try {
            CaptureRequest.Builder b = request(CameraDevice.TEMPLATE_STILL_CAPTURE);
            if (current.held) applyHeld(b,current);
            else applyPulse(b);
            if (!softwareJpeg) {
                b.set(CaptureRequest.JPEG_ORIENTATION,current.orientation);
                b.set(CaptureRequest.JPEG_QUALITY,(byte)current.quality);
            }
            b.addTarget(jpeg.getSurface());
            if (current.pair) b.addTarget(raw.getSurface());
            session.capture(b.build(),new CameraCaptureSession.CaptureCallback() {
                @Override public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest r,TotalCaptureResult result) {
                    if (shot != current) return;
                    current.source = lensReading(result);
                    current.result = result;
                    if (current.pair) current.rawResult=sensorResult(result);
                    if (current.held) repeat();
                    if (shot==current) current.finishIfReady();
                }
                @Override public void onCaptureFailed(CameraCaptureSession s,CaptureRequest r,CaptureFailure failure) {
                    if (shot == current) captureError(current);
                }
            },main);
            main.postDelayed(() -> {
                if (shot!=current) return;
                if (current.pair && current.jpg!=null && current.result!=null) current.finish(true);
                else captureError(current);
            },maxPixels ? 25000 : 10000);
        } catch (Exception e) { captureError(current); }
    }

    private final class Shot {
        boolean submitted;
        long trigger=-1;
        final boolean held=flashMode==HELD || lit;
        final int power=CaptureMath.torchLevel(lit?strength:heldLevel,maximum);
        final CaptureMath.Metering waiting=new CaptureMath.Metering(held);
        final Cube look=activeLook();
        final int mix=looks.strength;
        final int orientation = fileRotation();
        final int quality = prefs.getInt("quality",95);
        String source;
        final boolean pair;
        Image jpg, sensor;
        TotalCaptureResult result;
        CaptureResult rawResult;
        String rawError;
        Shot(boolean pair) { this.pair = pair; }

        boolean accept(Image image) {
            if ((image.getFormat()==ImageFormat.JPEG || image.getFormat()==ImageFormat.JPEG_R || image.getFormat()==ImageFormat.YUV_420_888) && jpg==null) jpg = image;
            else if (pair && image.getFormat()==ImageFormat.RAW_SENSOR && sensor==null) sensor = image;
            else return false;
            return true;
        }

        void release() {
            if (jpg != null) { jpg.close(); jpg = null; }
            if (sensor != null) { sensor.close(); sensor = null; }
        }

        void finishIfReady() { finish(false); }

        void finish(boolean timedOut) {
            if (result==null || jpg==null || (pair && sensor==null && !timedOut)) return;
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
                    BitmapFactory.Options bounds = new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(files[0].getPath(),bounds);
                    String details = source+" · "+(bounds.outWidth>0 ?
                            bounds.outWidth+"×"+bounds.outHeight : "size unknown");
                    main.post(() -> lastPhotoLens = details);
                    String suffix=pair ? (rawError==null ? " · RAW + JPEG" : " · JPEG only · "+rawError) : "";
                    if (look!=null) {
                        File graded=Looks.grade(files[0],look,mix,quality);
                        if (graded!=null) {
                            files=Arrays.copyOf(files,files.length+1);
                            files[files.length-1]=graded;
                            suffix+=" · LUT copy";
                        } else suffix+=" · Original only";
                    }
                    message = output.publish(files)+suffix;
                } catch (Exception e) { message = "Save failed · check free space"; }
                finally { release(); }
                String label = message;
                main.post(() -> {
                    gallery.refresh();
                    saving.remove(oldJpeg);
                    saving.remove(oldRaw);
                    if (generation != token) {
                        oldJpeg.close();
                        if (oldRaw != null) oldRaw.close();
                        return;
                    }
                    if (rawError!=null) {
                        rawReason=rawError;
                        rawBlocked=true;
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
                if (jpg.getFormat()==ImageFormat.YUV_420_888) {
                    PhysicalJpeg.write(jpg,photo,quality,orientation);
                } else try (FileOutputStream out = new FileOutputStream(photo)) {
                    java.nio.ByteBuffer data = jpg.getPlanes()[0].getBuffer();
                    while (data.hasRemaining()) out.getChannel().write(data);
                }
                // A completed JPEG must survive missing physical metadata or DNG write errors.
                complete = true;
                if (pair) {
                    if (rawResult==null) rawError="Missing lens metadata.";
                    else if (sensor==null) rawError="RAW frame missing.";
                    else if (!CaptureMath.rawFrameMatches(rawResult.get(CaptureResult.SENSOR_TIMESTAMP),
                            sensor.getTimestamp())) rawError="RAW frame timestamp mismatch.";
                    else try (DngCreator dng=new DngCreator(metadata,rawResult);
                              FileOutputStream out=new FileOutputStream(negative)) {
                        dng.setOrientation(new int[]{1,6,3,8}[orientation/90]);
                        dng.writeImage(out,sensor);
                    } catch (IOException | RuntimeException e) {
                        negative.delete();
                        rawError=e instanceof IllegalStateException ? "Incomplete RAW metadata." :
                                e instanceof IOException ? "DNG write failed. Check storage." :
                                "Camera rejected the DNG data.";
                        if (Build.FINGERPRINT.contains("generic") || Build.MODEL.contains("sdk_gphone"))
                            android.util.Log.w("NekoRaw","Emulator DNG failure",e);
                    }
                }
                return pair && rawError==null ? new File[]{photo,negative} : new File[]{photo};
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

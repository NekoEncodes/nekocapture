package com.fastcapnow.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.*;
import android.util.AtomicFile;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;

final class Looks {
    static final int PICK=73;
    final Activity host;
    final SharedPreferences prefs;
    final AtomicFile custom;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Cube[] tables={null,Cube.preset(1),Cube.preset(2),Cube.preset(3),null};
    final String[] names={"Off","Amber","Dusk","Mono","Custom"};
    int selected,strength;
    boolean loading;
    private final Runnable refresh;

    Looks(Activity host,SharedPreferences prefs,Runnable refresh) {
        this.host=host;
        this.prefs=prefs;
        this.refresh=refresh;
        custom=new AtomicFile(new File(host.getFilesDir(),"look.cube"));
        selected=prefs.getInt("look",0);
        strength=prefs.getInt("lookMix",80);
        if (custom.getBaseFile().exists()) load(null);
        else if (selected==4) selected=0;
    }

    boolean enabled() { return selected>0 && tables[selected]!=null && strength>0; }
    String title() { return enabled()?names[selected]+" "+strength+"%":"Off"; }
    void reset() { selected=0; strength=80; refresh.run(); }

    void load(Uri uri) {
        if (loading) return;
        loading=true;
        worker.execute(() -> {
            try {
                Cube cube;
                if (uri==null) {
                    try (InputStream in=custom.openRead()) { cube=Cube.read(in); }
                } else {
                    File temp=File.createTempFile("lut",".tmp",host.getCacheDir());
                    try {
                        try (InputStream in=host.getContentResolver().openInputStream(uri);
                             FileOutputStream out=new FileOutputStream(temp)) {
                            if (in==null) throw new IOException();
                            transfer(in,out);
                        }
                        try (FileInputStream in=new FileInputStream(temp)) { cube=Cube.read(in); }
                        FileOutputStream out=custom.startWrite();
                        try (FileInputStream in=new FileInputStream(temp)) {
                            transfer(in,out);
                            custom.finishWrite(out);
                        } catch (Exception failed) { custom.failWrite(out); throw failed; }
                    } finally { temp.delete(); }
                }
                host.runOnUiThread(() -> {
                    loading=false;
                    tables[4]=cube;
                    if (uri!=null) {
                        selected=4;
                        if (strength==0) strength=80;
                        persist();
                        toast("Imported "+cube.size+"³ LUT · tap Looks to adjust");
                    }
                    refresh.run();
                });
            } catch (Exception e) {
                host.runOnUiThread(() -> {
                    loading=false;
                    if (tables[4]==null && selected==4) selected=0;
                    toast("Choose a valid 3D .cube file · up to 65³ and 16 MiB");
                    refresh.run();
                });
            }
        });
    }

    private static void transfer(InputStream in,OutputStream out) throws IOException {
        byte[] bytes=new byte[32768];
        int total=0;
        for (int n;(n=in.read(bytes))!=-1;) {
            total+=n;
            if (total>Cube.LIMIT) throw new IOException("File too large");
            out.write(bytes,0,n);
        }
    }

    private void toast(String s) { Toast.makeText(host,s,Toast.LENGTH_LONG).show(); }
    private void persist() {
        prefs.edit().putInt("look",selected).putInt("lookMix",strength).apply();
    }

    void show(SurfaceView view,int rotation,boolean video) {
        if (loading) { toast("Loading look…"); return; }
        new Panel(view,rotation,video);
    }

    private final class Panel {
        final Dialog dialog=new Dialog(host,android.R.style.Theme_Material_NoActionBar);
        final ImageView image=new ImageView(host);
        final ImageView overlay=new ImageView(host);
        final TextView caption=new TextView(host);
        final Button[] presets=new Button[tables.length];
        final SeekBar amount=new SeekBar(host);
        final int mint=0xff94f4d0;
        int choice=selected, mix=strength;
        Bitmap original;
        boolean comparing, rendering;


        int dp(int value) { return Math.round(value*host.getResources().getDisplayMetrics().density); }

        Button button(String title,View.OnClickListener action) {
            Button b=new Button(host,null,android.R.attr.borderlessButtonStyle);
            b.setText(title);
            b.setTextColor(mint);
            b.setAllCaps(false);
            b.setTextSize(15);
            b.setPadding(dp(12),0,dp(12),0);
            b.setMinWidth(dp(48));
            b.setMinimumWidth(dp(48));
            b.setOnClickListener(action);
            return b;
        }

        LinearLayout row(LinearLayout parent) {
            LinearLayout line=new LinearLayout(host);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(dp(8),0,dp(8),0);
            parent.addView(line,-1,-2);
            return line;
        }

        Panel(SurfaceView view,int rotation,boolean video) {
            LinearLayout col=new LinearLayout(host);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setBackgroundColor(0xff0b1014);
            col.setFitsSystemWindows(true);
            LinearLayout header=row(col);
            header.addView(button("Cancel",v -> dialog.dismiss()));
            TextView title=new TextView(host);
            title.setText("3D LUT");
            title.setTextSize(18);
            title.setGravity(Gravity.CENTER);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setTextColor(Color.WHITE);
            header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            header.addView(button("Apply",v -> {
                selected=choice;
                strength=mix;
                persist();
                refresh.run();
                dialog.dismiss();
            }));

            image.setBackgroundColor(Color.BLACK);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setContentDescription("LUT preview. Hold to see the original.");
            FrameLayout preview=new FrameLayout(host);
            overlay.setScaleType(ImageView.ScaleType.FIT_CENTER);
            preview.addView(image,-1,-1);
            preview.addView(overlay,-1,-1);
            col.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
            image.setOnTouchListener((v,event) -> {
                int action=event.getActionMasked();
                if (action==MotionEvent.ACTION_DOWN) comparing=true;
                if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) comparing=false;
                display();
                return true;
            });

            LinearLayout tools=row(col);
            caption.setTextColor(mint);
            caption.setTextSize(15);
            caption.setPadding(dp(8),0,0,0);
            tools.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
            tools.addView(button("Import .cube",v -> {
                try {
                    host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),PICK);
                    dialog.dismiss();
                } catch (ActivityNotFoundException missing) { toast("No file picker available"); }
            }));
            amount.setMax(100);
            amount.setProgress(mix);
            amount.setContentDescription("LUT strength");
            amount.setProgressTintList(android.content.res.ColorStateList.valueOf(mint));
            amount.setThumbTintList(android.content.res.ColorStateList.valueOf(mint));
            col.addView(amount,-1,dp(48));

            HorizontalScrollView scroll=new HorizontalScrollView(host);
            scroll.setFillViewport(true);
            scroll.setHorizontalScrollBarEnabled(false);
            LinearLayout strip=new LinearLayout(host);
            strip.setPadding(dp(8),0,dp(8),0);
            scroll.addView(strip);
            col.addView(scroll,-1,-2);
            for (int i=0;i<names.length;i++) {
                if (i==4 && tables[i]==null) continue;
                final int index=i;
                presets[i]=button(names[i],v -> { choice=index; update(); });
                LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(-2,dp(48),1);
                cell.setMargins(dp(2),0,dp(2),0);
                strip.addView(presets[i],cell);
            }
            TextView note=new TextView(host);
            note.setText("Hold preview for original  ·  "+(video?"One graded SDR video":"Original + graded JPEG"));
            note.setTextColor(0xffc1cbd0);
            note.setTextSize(13);
            note.setGravity(Gravity.CENTER);
            note.setPadding(dp(8),dp(10),dp(8),dp(14));
            col.addView(note,-1,-2);
            amount.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onStartTrackingTouch(SeekBar bar) {}
                public void onStopTrackingTouch(SeekBar bar) {}
                public void onProgressChanged(SeekBar bar,int n,boolean user) { mix=n; display(); }
            });
            dialog.setContentView(col);
            dialog.show();
            dialog.getWindow().setLayout(-1,-1);
            update();
            if (presets[choice]!=null) scroll.post(() -> scroll.scrollTo(presets[choice].getLeft()-dp(8),0));
            try {
                Rect frame=view.getHolder().getSurfaceFrame();
                // PixelCopy applies the SurfaceView transform. Only the target aspect needs rotating.
                int w=rotation%180==0 ? frame.width() : frame.height();
                int h=rotation%180==0 ? frame.height() : frame.width();
                int edge=Math.max(w,h);
                if (w<=0 || h<=0) { unavailable(); return; }
                float scale=Math.min(1f,1024f/edge);
                Bitmap sample=Bitmap.createBitmap(Math.max(1,Math.round(w*scale)),
                        Math.max(1,Math.round(h*scale)),Bitmap.Config.ARGB_8888);
                PixelCopy.request(view,sample,result -> {
                    if (!dialog.isShowing()) return;
                    if (result!=PixelCopy.SUCCESS) { unavailable(); return; }
                    original=sample;
                    image.setImageBitmap(original);
                    render();
                },new Handler(Looper.getMainLooper()));
            } catch (RuntimeException error) { unavailable(); }
        }

        void unavailable() {
            toast("Preview unavailable · reopen Looks when the camera is ready");
            dialog.dismiss();
        }

        void update() {
            for (int i=0;i<presets.length;i++) {
                Button b=presets[i];
                if (b==null) continue;
                android.graphics.drawable.GradientDrawable pill=new android.graphics.drawable.GradientDrawable();
                pill.setCornerRadius(dp(24));
                pill.setColor(i==choice ? mint : 0xff20282e);
                b.setBackground(pill);
                b.setSelected(i==choice);
                b.setTextColor(i==choice ? 0xff0b1917 : Color.WHITE);
            }
            render();
        }

        void display() {
            caption.setText(comparing || choice==0 ? "Original" : names[choice]+"  ·  "+mix+"%");
            overlay.setAlpha(comparing || choice==0 ? 0f : mix/100f);
        }

        // Grade once per preset. The compositor handles strength and hold-to-compare.
        void render() {
            overlay.setImageDrawable(null);
            display();
            if (original==null || choice==0 || rendering || worker.isShutdown()) return;
            rendering=true;
            Cube cube=tables[choice];
            worker.execute(() -> {
                int w=original.getWidth(),h=original.getHeight();
                int[] pixels=new int[w*h];
                original.getPixels(pixels,0,w,0,0,w,h);
                for (int i=0;i<pixels.length;i++) pixels[i]=cube.apply(pixels[i],100);
                Bitmap result=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
                host.runOnUiThread(() -> {
                    rendering=false;
                    if (!dialog.isShowing()) return;
                    if (tables[choice]!=cube) { render(); return; }
                    overlay.setImageBitmap(result);
                    display();
                });
            });
        }
    }

    static File grade(File input,Cube cube,int percent,int quality) {
        File result=new File(input.getParent(),input.getName().replace(".jpg","_LUT.jpg"));
        Bitmap bitmap=null;
        try {
            BitmapFactory.Options opts=new BitmapFactory.Options();
            opts.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(input.getPath(),opts);
            opts.inJustDecodeBounds=false;
            opts.inMutable=true;
            opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
            opts.inSampleSize=1;
            while ((long)opts.outWidth*opts.outHeight/opts.inSampleSize/opts.inSampleSize>16000000)
                opts.inSampleSize*=2;
            bitmap=BitmapFactory.decodeFile(input.getPath(),opts);
            if (bitmap==null) throw new IOException();
            int w=bitmap.getWidth();
            int[] strip=new int[w*32];
            for (int y=0;y<bitmap.getHeight();y+=32) {
                int h=Math.min(32,bitmap.getHeight()-y);
                bitmap.getPixels(strip,0,w,0,y,w,h);
                for (int i=0;i<w*h;i++) strip[i]=cube.apply(strip[i],percent);
                bitmap.setPixels(strip,0,w,0,y,w,h);
            }
            try (FileOutputStream out=new FileOutputStream(result)) {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG,quality,out)) throw new IOException();
            }
            ExifInterface src=new ExifInterface(input.getPath());
            ExifInterface dst=new ExifInterface(result.getPath());
            String rotation=src.getAttribute(ExifInterface.TAG_ORIENTATION);
            if (rotation!=null) { dst.setAttribute(ExifInterface.TAG_ORIENTATION,rotation); dst.saveAttributes(); }
            return result;
        } catch (Exception | OutOfMemoryError failed) {
            result.delete();
            return null;
        } finally { if (bitmap!=null) bitmap.recycle(); }
    }
}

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
        final ImageView image=new ImageView(host);
        final TextView caption=new TextView(host);
        final int[] pixels=new int[320*240];
        final Bitmap before=Bitmap.createBitmap(320,240,Bitmap.Config.ARGB_8888);
        final Bitmap after=Bitmap.createBitmap(320,240,Bitmap.Config.ARGB_8888);
        int choice=selected, mix=strength;
        boolean ready;

        Panel(SurfaceView view,int rotation,boolean video) {
            LinearLayout col=new LinearLayout(host);
            col.setOrientation(LinearLayout.VERTICAL);
            int pad=(int)(host.getResources().getDisplayMetrics().density*16);
            col.setPadding(pad,pad, pad,0);
            image.setRotation(rotation);
            if (rotation%180!=0) { image.setScaleX(.7f); image.setScaleY(.7f); }
            image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            col.addView(image,-1,pad*10);
            image.setOnTouchListener((v,event) -> {
                int action=event.getActionMasked();
                if (action==MotionEvent.ACTION_DOWN) image.setImageBitmap(before);
                if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) image.setImageBitmap(after);
                return true;
            });
            Spinner spinner=new Spinner(host);
            String[] choices=tables[4]==null ? java.util.Arrays.copyOf(names,4) : names;
            spinner.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,choices));
            spinner.setSelection(choice);
            col.addView(spinner,-1,pad*3);
            col.addView(caption);
            caption.setTextColor(0xff94f4d0);
            SeekBar amount=new SeekBar(host);
            amount.setMax(100);
            amount.setProgress(mix);
            amount.setContentDescription("LUT strength");
            col.addView(amount,-1,pad*3);
            TextView note=new TextView(host);
            note.setText("Hold the sample to compare. Import replaces Custom. "+
                    (video?"The look is baked into one SDR video.":"Keeps the original and saves a graded JPEG."));
            col.addView(note);
            ScrollView scroll=new ScrollView(host);
            scroll.addView(col);
            spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                public void onNothingSelected(AdapterView<?> parent) {}
                public void onItemSelected(AdapterView<?> parent,View v,int i,long id) { choice=i; draw(); }
            });
            amount.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onStartTrackingTouch(SeekBar bar) {}
                public void onStopTrackingTouch(SeekBar bar) {}
                public void onProgressChanged(SeekBar bar,int n,boolean user) { mix=n; draw(); }
            });
            new AlertDialog.Builder(host).setTitle("Looks · 3D LUT").setView(scroll)
                .setNegativeButton("Cancel",null)
                .setNeutralButton("Import .cube",(d,i) -> {
                    try {
                        host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),PICK);
                    } catch (ActivityNotFoundException missing) { toast("No file picker available"); }
                }).setPositiveButton("Apply",(d,i) -> {
                    selected=choice; strength=mix; persist(); refresh.run();
                }).show();
            draw();
            try {
                PixelCopy.request(view,before,result -> {
                    if (result==PixelCopy.SUCCESS) {
                        before.getPixels(pixels,0,320,0,0,320,240);
                        ready=true;
                        draw();
                    } else image.setVisibility(View.GONE);
                },new Handler(Looper.getMainLooper()));
            } catch (RuntimeException error) { image.setVisibility(View.GONE); }
        }

        void draw() {
            caption.setText(choice==0?"Original":"Strength   "+mix+"%");
            if (!ready) return;
            int[] copy=pixels.clone();
            if (choice!=0) for (int i=0;i<copy.length;i++) copy[i]=tables[choice].apply(copy[i],mix);
            after.setPixels(copy,0,320,0,0,320,240);
            image.setImageBitmap(after);
            image.invalidate();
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

package com.fastcapnow.app;

import android.app.Activity;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Only index captures from this app. Keep references, never a second library of photos. */
final class RecentMedia {
    private static final int LIMIT=60;
    private static final String STORE="camera-recents";
    private final Activity host;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    final ImageButton button;
    private final List<String> entries=new ArrayList<>();
    private int request;
    private List<String> earlier;


    RecentMedia(Activity host,Runnable beforeOpen) {
        this.host=host;
        button=new ImageButton(host);
        button.setScaleType(ImageView.ScaleType.CENTER_CROP);
        button.setContentDescription("Open gallery");
        GradientDrawable circle=new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0xcf14191f);
        button.setBackground(circle);
        button.setClipToOutline(true);
        GradientDrawable rim=new GradientDrawable();
        rim.setShape(GradientDrawable.OVAL);
        rim.setColor(Color.TRANSPARENT);
        rim.setStroke(Math.max(2,dp(1)),0x99ffffff);
        button.setForeground(rim);
        placeholder();
        button.setOnClickListener(v -> {
            beforeOpen.run();
            if (launch(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,Intent.CATEGORY_APP_GALLERY))) return;
            if (!entries.isEmpty()) {
                String entry=entries.get(0);
                Uri uri=Uri.parse(entry.substring(1));
                if ("content".equals(uri.getScheme()) && launch(new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri,entry.startsWith("V")?"video/mp4":"image/jpeg")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))) return;
            }
            if (!launch(new Intent(Intent.ACTION_VIEW,MediaStore.Images.Media.EXTERNAL_CONTENT_URI)))
                Toast.makeText(host,"No gallery app available",Toast.LENGTH_SHORT).show();
        });
    }

    private boolean launch(Intent intent) {
        try { host.startActivity(intent); return true; }
        catch (ActivityNotFoundException | SecurityException unavailable) { return false; }
    }

    private int dp(int n) { return Math.round(n*host.getResources().getDisplayMetrics().density); }

    private void placeholder() {
        button.setPadding(dp(14),dp(14),dp(14),dp(14));
        button.setImageResource(android.R.drawable.ic_menu_gallery);
    }

    private static List<String> saved(Context context) {
        String text=context.getSharedPreferences(STORE,0).getString("items","");
        return text.isEmpty()?new ArrayList<>():new ArrayList<>(Arrays.asList(text.split("\n")));
    }

    // Called serially after a verified export, or on the surviving local copy.
    static synchronized void remember(Context context,File[] files,List<Uri> exported) {
        List<String> list=saved(context);
        for (int i=0;i<files.length;i++) {
            boolean video=files[i].getName().endsWith(".mp4");
            if (!video && !files[i].getName().endsWith(".jpg")) continue;
            Uri uri=exported==null?Uri.fromFile(files[i]):exported.get(i);
            String entry=(video?"V":"P")+uri;
            list.remove(entry);
            list.add(0,entry);
        }
        context.getSharedPreferences(STORE,0).edit().putString("items",
                android.text.TextUtils.join("\n",list.subList(0,Math.min(LIMIT,list.size())))).apply();
    }

    // Find captures from earlier app versions without requesting library access.
    private List<String> previous() {
        TreeMap<String,String> items=new TreeMap<>(Collections.reverseOrder());
        for (boolean video:new boolean[]{false,true}) {
            String type=video?Environment.DIRECTORY_MOVIES:Environment.DIRECTORY_PICTURES;
            String suffix=video?".mp4":".jpg", prefix=video?"V":"P";
            File dir=host.getExternalFilesDir(type);
            File[] files=dir==null?null:dir.listFiles();
            if (files!=null) for (File f:files) {
                if (f.getName().startsWith("NEKO_") && f.getName().endsWith(suffix))
                    items.put(f.getName(),prefix+Uri.fromFile(f));
            }
            if (Build.VERSION.SDK_INT<30) continue;
            Uri base=video?MediaStore.Video.Media.EXTERNAL_CONTENT_URI:MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            try (android.database.Cursor c=host.getContentResolver().query(base,
                    new String[]{"_id","_display_name"},"owner_package_name=? AND relative_path=? AND is_pending=0",
                    new String[]{host.getPackageName(),type+"/nekoCapture/"},"date_added DESC")) {
                while (c!=null && c.moveToNext() && c.getPosition()<LIMIT) {
                    String name=c.getString(1);
                    if (name!=null && name.startsWith("NEKO_") && name.endsWith(suffix))
                        items.put(name,prefix+ContentUris.withAppendedId(base,c.getLong(0)));
                }
            } catch (RuntimeException ignored) { /* Older media may no longer be accessible. */ }
        }
        List<String> result=new ArrayList<>(items.values());
        return result.subList(0,Math.min(result.size(),LIMIT));
    }

    private Bitmap image(String entry,int max) {
        Uri uri=Uri.parse(entry.substring(1));
        try {
            if (entry.startsWith("V")) {
                MediaMetadataRetriever video=new MediaMetadataRetriever();
                try {
                    video.setDataSource(host,uri);
                    return video.getScaledFrameAtTime(-1,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,max,max);
                } finally { video.release(); }
            }
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(host.getContentResolver(),uri),(decoder,info,source) -> {
                int w=info.getSize().getWidth(), h=info.getSize().getHeight();
                float scale=Math.min(1f,(float)max/Math.max(w,h));
                decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));
            });
        } catch (Exception | OutOfMemoryError missing) { return null; }
    }

    void refresh() {
        if (worker.isShutdown()) return;
        int token=++request;
        worker.execute(() -> {
            List<String> list=saved(host);
            if (earlier==null && list.size()<LIMIT) earlier=previous();
            if (list.size()<LIMIT) for (String old:earlier) {
                if (!list.contains(old)) list.add(old);
                if (list.size()==LIMIT) break;
            }
            Bitmap thumb=null;
            while (!list.isEmpty() && !Thread.currentThread().isInterrupted()) {
                thumb=image(list.get(0),256);
                if (thumb!=null) break;
                list.remove(0);
            }
            Bitmap latest=thumb;
            host.runOnUiThread(() -> {
                if (token!=request || host.isDestroyed()) return;
                entries.clear();
                entries.addAll(list);
                if (latest==null) placeholder();
                else {
                    button.setPadding(0,0,0,0);
                    button.setImageBitmap(latest);
                }
            });
        });
    }

    void close() { request++; worker.shutdownNow(); }
}

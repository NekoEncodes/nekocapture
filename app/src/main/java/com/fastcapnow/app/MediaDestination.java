package com.fastcapnow.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import java.io.*;
import java.util.ArrayList;
import java.util.List;

// Capture into app storage first. A disconnected provider must never cost the original.
final class MediaDestination {
    static final String LOCAL = "local", GALLERY = "gallery";
    private final String target;
    private final ContentResolver resolver;
    private final Context app;

    MediaDestination(Context context, SharedPreferences prefs) {
        app=context.getApplicationContext();
        resolver = context.getContentResolver();
        target = prefs.getString("destination",LOCAL);
    }

    String label() {
        if (LOCAL.equals(target)) return "App folder";
        if (GALLERY.equals(target)) return "Gallery";
        String id = DocumentsContract.getTreeDocumentId(Uri.parse(target));
        return "Folder · "+id.substring(id.lastIndexOf('/')+1);
    }

    private Uri create(File file) throws IOException {
        boolean movie = file.getName().endsWith(".mp4");
        String mime = movie ? "video/mp4" : file.getName().endsWith(".dng") ? "image/x-adobe-dng" : "image/jpeg";
        if (GALLERY.equals(target)) {
            if (Build.VERSION.SDK_INT<29) throw new IOException("Requires Android 10");
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME,file.getName());
            values.put(MediaStore.MediaColumns.MIME_TYPE,mime);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    (movie ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES)+"/nekoCapture");
            values.put(MediaStore.MediaColumns.IS_PENDING,1);
            return resolver.insert(movie ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI :
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
        }
        Uri tree = Uri.parse(target);
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        return DocumentsContract.createDocument(resolver,parent,mime,file.getName());
    }

    private void copy(File source, Uri destination) throws IOException {
        try (InputStream in = new FileInputStream(source);
             OutputStream out = resolver.openOutputStream(destination,"w")) {
            if (out==null) throw new IOException("No output");
            byte[] buffer = new byte[128*1024];
            for (int n; (n=in.read(buffer))!=-1;) out.write(buffer,0,n);
        }
        // Verify the stored length before removing the staging file.
        try (android.content.res.AssetFileDescriptor fd = resolver.openAssetFileDescriptor(destination,"r")) {
            if (fd==null || fd.getLength()!=source.length()) throw new IOException("Cannot verify export");
        }
    }

    String publish(File... sources) {
        if (LOCAL.equals(target)) {
            RecentMedia.remember(app,sources,null);
            return "Saved in app folder";
        }
        List<Uri> created = new ArrayList<>();
        try {
            for (File source : sources) {
                Uri uri = create(source);
                if (uri==null) throw new IOException("No destination");
                created.add(uri);
                copy(source,uri);
            }
            if (GALLERY.equals(target)) {
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.MediaColumns.IS_PENDING,0);
                for (Uri uri : created)
                    if (resolver.update(uri,ready,null,null)!=1) throw new IOException("Cannot publish");
            }
        } catch (Exception error) {
            for (Uri uri : created) {
                try {
                    if (GALLERY.equals(target)) resolver.delete(uri,null,null);
                    else DocumentsContract.deleteDocument(resolver,uri);
                } catch (Exception ignored) {}
            }
            RecentMedia.remember(app,sources,null);
            return "Export failed · original in app folder";
        }
        RecentMedia.remember(app,sources,created);
        for (File source : sources) source.delete();
        return "Saved to "+label();
    }
}

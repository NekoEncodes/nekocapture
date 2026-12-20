package com.fastcapnow.app;

import android.graphics.*;
import android.media.ExifInterface;
import android.media.Image;
import java.io.*;

final class PhysicalJpeg {
    private PhysicalJpeg() {}
    static void write(Image image,File file,int quality,int degrees) throws IOException {
        int width = image.getWidth(), height = image.getHeight();
        int pixels = width*height;
        if (pixels>16_000_000 || (width&1)!=0 || (height&1)!=0)
            throw new IOException("Unsupported YUV size");
        byte[] nv21 = new byte[pixels+pixels/2];
        Image.Plane[] planes = image.getPlanes();
        for (int i=0;i<3;i++) {
            Image.Plane plane = planes[i];
            int step = i==0 ? 1 : 2;
            PlaneCopy.copy(plane.getBuffer(),plane.getRowStride(),plane.getPixelStride(),
                    width/step,height/step,nv21,i==0 ? 0 : pixels+(i==1 ? 1 : 0),step);
        }
        YuvImage yuv = new YuvImage(nv21,ImageFormat.NV21,width,height,null);
        try (FileOutputStream out = new FileOutputStream(file)) {
            if (!yuv.compressToJpeg(new Rect(0,0,width,height),quality,out))
                throw new IOException("JPEG conversion failed");
        }
        ExifInterface exif = new ExifInterface(file.getPath());
        exif.setAttribute(ExifInterface.TAG_ORIENTATION,new String[]{"1","6","3","8"}[degrees/90]);
        exif.saveAttributes();
    }
}

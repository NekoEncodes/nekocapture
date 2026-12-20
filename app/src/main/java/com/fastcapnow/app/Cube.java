package com.fastcapnow.app;

import java.io.*;
import java.util.StringTokenizer;

/** RGB cube, red changes fastest. Samples and imports are bounded independently. */
final class Cube {
    final int size;
    final float[] rgb;
    final float[] low = {0,0,0}, high = {1,1,1};
    private final float[][] coordinate = new float[3][256];
    static final int LIMIT = 16*1024*1024;

    private Cube(int n) {
        size=n;
        rgb=new float[3*n*n*n];
    }

    private Cube finish() throws IOException {
        for (int c=0;c<3;c++) {
            if (high[c]<=low[c]) throw new IOException("Invalid LUT domain");
            for (int i=0;i<256;i++)
                coordinate[c][i]=clamp((i/255f-low[c])/(high[c]-low[c]))*(size-1);
        }
        return this;
    }

    private static float number(String value) throws IOException {
        float f=Float.parseFloat(value);
        if (!Float.isFinite(f) || Math.abs(f)>65504) throw new IOException("Invalid LUT value");
        return f;
    }

    static Cube read(InputStream stream) throws IOException {
        BufferedReader reader=new BufferedReader(new InputStreamReader(stream,"UTF-8"));
        int used=0, bytes=0;
        Cube cube=null;
        float[] min={0,0,0}, max={1,1,1};
        try {
            for (String row;(row=reader.readLine())!=null;) {
                bytes+=row.length()+1;
                if (row.length()>4096 || bytes>LIMIT) throw new IOException("LUT too large");
                int comment=row.indexOf('#');
                if (comment>=0) row=row.substring(0,comment);
                StringTokenizer tokens=new StringTokenizer(row.replace("\ufeff",""));
                if (!tokens.hasMoreTokens()) continue;
                String key=tokens.nextToken();
                if (key.equals("TITLE")) continue;
                if (key.equals("LUT_3D_SIZE")) {
                    int n=Integer.parseInt(tokens.nextToken());
                    if (cube!=null || n<2 || n>65) throw new IOException("Choose one 3D cube from 2 to 65");
                    cube=new Cube(n);
                } else if (key.equals("DOMAIN_MIN") || key.equals("DOMAIN_MAX")) {
                    if (used!=0) throw new IOException("Late domain");
                    float[] domain=key.equals("DOMAIN_MIN")?min:max;
                    for (int c=0;c<3;c++) domain[c]=number(tokens.nextToken());
                } else if (key.equals("LUT_3D_INPUT_RANGE")) {
                    if (used!=0) throw new IOException("Late range");
                    java.util.Arrays.fill(min,number(tokens.nextToken()));
                    java.util.Arrays.fill(max,number(tokens.nextToken()));
                } else {
                    if (cube==null || used>=cube.rgb.length) throw new IOException("Expected a 3D .cube file");
                    cube.rgb[used++]=number(key);
                    cube.rgb[used++]=number(tokens.nextToken());
                    cube.rgb[used++]=number(tokens.nextToken());
                }
                if (tokens.hasMoreTokens()) throw new IOException("Extra LUT values");
            }
        } catch (NumberFormatException | java.util.NoSuchElementException e) {
            throw new IOException("Invalid .cube row",e);
        }
        if (cube==null || used!=cube.rgb.length) throw new IOException("Incomplete LUT");
        System.arraycopy(min,0,cube.low,0,3);
        System.arraycopy(max,0,cube.high,0,3);
        return cube.finish();
    }

    static Cube preset(int choice) {
        Cube out=new Cube(17);
        int i=0;
        for (int b=0;b<=16;b++) for (int g=0;g<=16;g++) for (int r=0;r<=16;r++) {
            float red=r/16f, green=g/16f, blue=b/16f;
            float luma=.2126f*red+.7152f*green+.0722f*blue;
            if (choice==1) {
                red=red*1.07f+.02f;
                green=green*.99f+.012f;
                blue=blue*.87f+.015f;
            } else if (choice==2) {
                red=red*.95f;
                green=green*.98f+.04f*(1-luma);
                blue=blue*.94f+.10f*(1-luma);
            } else if (choice==3) red=green=blue=(luma-.5f)*1.12f+.5f;
            out.rgb[i++]=clamp(red);
            out.rgb[i++]=clamp(green);
            out.rgb[i++]=clamp(blue);
        }
        try { return out.finish(); } catch (IOException impossible) { throw new AssertionError(impossible); }
    }

    private static float clamp(float v) { return Math.min(1,Math.max(0,v)); }
    private static float mix(float a,float b,float t) { return a+(b-a)*t; }

    int apply(int color,int percent) {
        if (percent<=0) return color;
        float x=coordinate[0][(color>>16)&255],y=coordinate[1][(color>>8)&255],z=coordinate[2][color&255];
        int r=Math.min(size-2,(int)x),g=Math.min(size-2,(int)y),b=Math.min(size-2,(int)z);
        int row=3*size,layer=row*size,offset=3*r+g*row+b*layer;
        x-=r; y-=g; z-=b;
        int result=color&0xff000000;
        for (int c=0;c<3;c++) {
            int a=offset+c,d=a+layer,shift=16-8*c;
            float v=mix(mix(mix(rgb[a],rgb[a+3],x),mix(rgb[a+row],rgb[a+row+3],x),y),
                    mix(mix(rgb[d],rgb[d+3],x),mix(rgb[d+row],rgb[d+row+3],x),y),z);
            result|=Math.round(mix((color>>shift)&255,255*clamp(v),Math.min(100,percent)/100f))<<shift;
        }
        return result;
    }
}

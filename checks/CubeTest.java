package com.fastcapnow.app;

import java.io.*;
import java.nio.charset.StandardCharsets;

public final class CubeTest {
    private static int cases;
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Case "+(cases+1));
        cases++;
    }

    private static Cube parse(String input) throws IOException {
        return Cube.read(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
    }

    private static void reject(String text) {
        try { parse(text); throw new AssertionError("Accepted invalid input"); }
        catch (IOException expected) { cases++; }
    }

    public static void main(String[] args) throws Exception {
        String rows="0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n";
        String identity="\ufeffTITLE \"Test\" # RGB\nLUT_3D_SIZE 2\n"+rows;
        Cube cube=parse(identity);
        check(cube.size==2);
        for (int color:new int[]{0,0xffffffff,0xff0000ff,0xff00ff00,0xffff0000,0x80abcdef})
            check(cube.apply(color,100)==color);
        Cube mono=Cube.preset(3);
        Cube warm=Cube.preset(1);
        Cube cool=Cube.preset(2);
        java.util.Random rng=new java.util.Random(12345);
        for (int i=0;i<100000;i++) {
            int c=rng.nextInt();
            check(cube.apply(c,100)==c);
            int gray=mono.apply(c,100);
            check((gray>>>24)==(c>>>24));
            check((gray&255)==(gray>>8&255) && (gray&255)==(gray>>16&255));
            check(warm.apply(c,0)==c && cool.apply(c,-1)==c);
        }
        check(warm.apply(0xff808080,100)!=cool.apply(0xff808080,100));
        Cube half=parse("LUT_3D_INPUT_RANGE 0 2\n"+identity);
        check(half.apply(0xff804020,100)==0xff402010);
        check(half.apply(0xff804020,50)==0xff603018);
        check(parse("DOMAIN_MIN -1 -1 -1\nDOMAIN_MAX 1 1 1\n"+identity).apply(0xff000000,100)==0xff808080);
        reject("LUT_3D_SIZE 66");
        reject("LUT_3D_SIZE 1");
        reject("LUT_3D_SIZE 2\n0 0 0");
        reject("LUT_1D_SIZE 2\n"+rows);
        reject("LUT_3D_SIZE 2\n"+identity);
        reject(identity+"0 0 0\n");
        reject(identity.replace("1 1 1","1 NaN 1"));
        reject(identity.replace("1 1 1","Infinity 0 0"));
        reject(identity.replace("1 1 1","1 1"));
        reject(identity.replace("1 1 1","1 1 1 1"));
        reject("DOMAIN_MIN 1 1 1\n"+identity);
        reject("DOMAIN_MAX 1 1 -1\n"+identity);
        StringBuilder large=new StringBuilder("LUT_3D_SIZE 65\n");
        for (int i=0;i<65*65*65;i++) large.append("1 0 0\n");
        check(parse(large.toString()).apply(0xff123456,100)==0xffff0000);
        int exact=CaptureMath.modeScore(3840,2160,60,3840,2160,60);
        int fallback=CaptureMath.modeScore(3840,2160,60,1920,1080,60);
        check(exact>0 && fallback<0);
        for (int w:new int[]{1280,1920,3840,7680})
            for (int other:new int[]{1280,1920,3840,7680})
                for (int rate:new int[]{24,30,60})
                    for (int actual:new int[]{24,30,60})
                        check((CaptureMath.modeScore(w,w*9/16,rate,other,other*9/16,actual)>0) ==
                                (w==other && rate==actual));
        check(CaptureMath.modeScore(3840,2160,60,3840,1920,60)<0);
        check(CaptureMath.modeScore(3840,2160,60,3840,2160,30)<0);
        check(CaptureMath.modeScore(7680,4320,30,3840,2160,30)<0);
        check(CaptureMath.modeScore(7680,4320,30,7680,4320,30)>0);
        check(CaptureMath.modeScore(7680,4320,60,7680,4320,30)<0);
        check(CaptureMath.modeScore(1280,720,30,1920,1080,30)<0);
        System.out.println(cases+" LUT and mode checks passed");
    }
}

package com.fastcapnow.app;

public final class CaptureMathTest {
    private static int cases;
    private static void check(boolean ok) {
        cases++;
        if (!ok) throw new AssertionError("Failed at case " + cases);
    }

    public static void main(String[] args) {
        check(CaptureMath.torchLevel(99,0)==0);
        check(CaptureMath.torchLevel(1,1)==0);
        check(CaptureMath.torchLevel(Integer.MAX_VALUE,5)==5);
        check(CaptureMath.torchLevel(Integer.MIN_VALUE,5)==1);
        for (int max=2;max<=256;max++) {
            for (int level=-3;level<=max+3;level++) {
                int applied = CaptureMath.torchLevel(level,max);
                check(applied>=1 && applied<=max);
                if (level>=1 && level<=max) check(applied==level);
            }
        }
        check(!CaptureMath.lightExpired(100,120099,120));
        check(CaptureMath.lightExpired(100,120100,120));
        check(CaptureMath.lightExpired(0,300000,9999));
        check(CaptureMath.zoom(.1f,.6f,10f)==.6f);
        check(CaptureMath.zoom(30f,1f,8f)==8f);
        check(CaptureMath.zoom(2.5f,1f,8f)==2.5f);
        check(CaptureMath.zoom(Float.NaN,1f,8f)==1f);
        check(CaptureMath.zoom(4f,1f,1f)==1f);
        check(CaptureMath.duration(0).equals("00:00:00"));
        check(CaptureMath.duration(3661).equals("01:01:01"));
        check(CaptureMath.duration(360000).equals("100:00:00"));
        check(CaptureMath.bitrate(1920,1080,30)==12441600);
        check(CaptureMath.bitrate(3840,2160,60)==80000000);
        check(CaptureMath.bitrate(320,240,15)==2000000);
        long reserve = CaptureMath.RESERVE;
        check(CaptureMath.remaining(0,8000000,false)==0);
        check(CaptureMath.remaining(reserve,8000000,true)==0);
        check(CaptureMath.remaining(reserve+1080000000L,8000000,false)==1000);
        long last = 0;
        for (long space=reserve;space<4_000_000_000_000L;space+=51_000_000L) {
            long silent = CaptureMath.remaining(space,12441600,false);
            check(silent>=last);
            check(CaptureMath.remaining(space,12441600,true)<=silent);
            check(CaptureMath.remaining(space,49766400,false)<=silent);
            last = silent;
        }
        System.out.println(cases+" checks passed");
    }
}

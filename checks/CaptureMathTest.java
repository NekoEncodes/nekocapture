package com.fastcapnow.app;

public final class CaptureMathTest {
    private static int cases;
    private static void check(boolean ok) {
        cases++;
        if (!ok) throw new AssertionError("Failed at case " + cases);
    }

    public static void main(String[] args) {
        check(CaptureMath.peakDb(0)==-60);
        check(CaptureMath.peakDb(32767)==0);
        check(CaptureMath.peakDb(16384)==-6);
        check(CaptureMath.peakDb(8192)==-12);
        check(CaptureMath.peakDb(Integer.MAX_VALUE)==0);
        for (int a=1;a<=32768;a++) check(CaptureMath.peakDb(a)>=CaptureMath.peakDb(a-1));
        CaptureMath.LevelCue cue=new CaptureMath.LevelCue();
        check(!cue.update(0,9,0,true)); // Already aligned on open.
        check(!cue.update(1,9,100,true));
        check(!cue.update(0,9,200,true));
        check(!cue.update(0,9,379,true));
        check(cue.update(0,9,380,true));
        check(!cue.update(0,9,600,true));
        check(!cue.update(1,9,640,true));
        check(!cue.update(0,9,680,true));
        check(!cue.update(0,9,900,true)); // Cooldown.
        check(!cue.update(.21f,9,2000,true));
        check(!cue.update(0,9,2300,true)); // Small wobble cannot rearm.
        check(!cue.update(.5f,0,2700,true));
        check(!cue.update(0,0,2900,true));
        check(cue.update(0,0,3100,true));
        check(!cue.update(9,1,4200,true));
        check(!cue.update(9,0,4300,true));
        check(!cue.update(9,0,4500,false)); // Recording starts.
        check(!cue.update(9,0,4900,true));
        check(!cue.update(9,1,5100,true));
        check(!cue.update(9,0,5300,true));
        check(cue.update(9,0,5500,true));
        check(CaptureMath.rawFrameMatches(123456789123L,123456789123L));
        check(!CaptureMath.rawFrameMatches(123456789123L,123456789124L));
        check(CaptureMath.rawFrameMatches(null,42L));
        check(CaptureMath.rawJpegCost(4000,3000)<CaptureMath.rawJpegCost(8000,6000));
        check(CaptureMath.rawJpegCost(4080,3060)<CaptureMath.rawJpegCost(3840,2160));
        java.util.SortedMap<Float,String> modules = new java.util.TreeMap<>();
        modules.put(.6f,"wide");
        check(CaptureMath.route(modules,"auto",1).equals("auto"));
        modules.put(1f,"main");
        modules.put(3f,"tele");
        modules.put(5f,"long");
        check(CaptureMath.route(modules,"auto",.6f).equals("wide"));
        check(CaptureMath.route(modules,"auto",2).equals("main"));
        check(CaptureMath.route(modules,"auto",3).equals("tele"));
        check(CaptureMath.route(modules,"auto",4).equals("tele"));
        check(CaptureMath.route(modules,"auto",5).equals("long"));
        check(CaptureMath.route(modules,"auto",10).equals("long"));
        byte[] dst = new byte[12];
        java.nio.ByteBuffer padded = java.nio.ByteBuffer.wrap(new byte[]{1,2,3,4,0,0,5,6,7,8});
        PlaneCopy.copy(padded,6,1,4,2,dst,0,1);
        java.nio.ByteBuffer vu = java.nio.ByteBuffer.wrap(new byte[]{9,10,11,12});
        PlaneCopy.copy(vu,4,2,2,1,dst,8,2);
        vu.position(1);
        PlaneCopy.copy(vu,4,2,2,1,dst,9,2);
        for (int i=0;i<dst.length;i++) check(dst[i]==i+1);
        check(CaptureMath.lensFactor(.39f,.66f)==.6f);
        check(CaptureMath.lensFactor(1.94f,.66f)==3);
        check(CaptureMath.lensFactor(3.24f,.66f)==5);
        check(CaptureMath.lensFactor(0,1)==0);
        check(CaptureMath.lensFactor(1,0)==0);
        check(CaptureMath.megapixelBadge(4080L*3060)==12);
        check(CaptureMath.megapixelBadge(8160L*6120)==50);
        check(CaptureMath.megapixelBadge(16320L*12240)==200);
        check(CaptureMath.megapixelBadge(8000L*6000)==48);
        check(CaptureMath.photoPriority(200,12)>CaptureMath.photoPriority(48,12));
        check(CaptureMath.photoPriority(50,12)>CaptureMath.photoPriority(37,12));
        check(CaptureMath.photoPriority(12,200)>CaptureMath.photoPriority(108,200));
        check(CaptureMath.photoPriority(9,9)>CaptureMath.photoPriority(200,9));
        check(CaptureMath.previewWidth(1080,2340,.75,true)==1755);
        check(CaptureMath.previewWidth(1080,2340,.75,false)==1080);
        check(CaptureMath.previewWidth(1440,1000,.75,true)==1440);
        check(CaptureMath.previewWidth(1440,1000,.75,false)==750);
        check(CaptureMath.dragLight(0,10,5)==1);
        check(CaptureMath.dragLight(0,170,5)==5);
        check(CaptureMath.dragLight(5,-200,5)==0);
        check(CaptureMath.dragLight(0,170,1)==0);
        for (int limit=2;limit<=128;limit++) {
            int previous = 0;
            for (int travel=-220;travel<=220;travel++) {
                int level = CaptureMath.dragLight(limit/2,travel,limit);
                check(level>=previous && level<=limit);
                previous = level;
            }
        }
        check(CaptureMath.sensorPoint(.25f,.5f,90,false)[1]==.75f);
        check(CaptureMath.sensorPoint(.25f,.5f,270,true)[1]==.75f);
        for (int angle=0;angle<360;angle+=90) {
            for (float axis : CaptureMath.sensorPoint(.5f,.5f,angle,true)) check(axis==.5f);
        }
        check(CaptureMath.supportsFps(16666667,60));
        check(!CaptureMath.supportsFps(33333333,60));
        check(CaptureMath.supportsFps(33333333,30));
        check(CaptureMath.supportsFps(0,60));
        check(!CaptureMath.supportsFps(16666667,0));
        check(CaptureMath.orientation(90,270,false)==0);
        check(CaptureMath.orientation(270,90,true)==180);
        check(CaptureMath.tilt(0,9.8f)==0);
        check(CaptureMath.tilt(-9.8f,0)==0);
        check(CaptureMath.tilt(1,9.8f)>5);
        check(CaptureMath.measuredFps(599,10000)==60);
        check(CaptureMath.measuredFps(301,10000)==30);
        check(CaptureMath.measuredFps(0,0)==0);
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
        CaptureMath.Metering hold=new CaptureMath.Metering(true);
        for (int t=0;t<240;t+=30) check(!hold.ready(t,false,true,false));
        check(hold.ready(240,false,true,false));
        check(!hold.ready(270,false,true,true));
        check(!hold.ready(300,false,true,false));
        check(!hold.ready(330,false,true,false));
        check(hold.ready(360,false,true,false));
        CaptureMath.Metering flash=new CaptureMath.Metering(false);
        check(!flash.ready(0,false,true,false));
        check(!flash.ready(45,false,true,false));
        check(!flash.ready(95,false,true,false));
        check(!flash.ready(120,true,true,false));
        check(!flash.ready(160,false,false,false));
        check(!flash.ready(200,false,true,false));
        check(!flash.ready(240,false,true,false));
        check(flash.ready(280,false,true,false));
        CaptureMath.Metering noPre=new CaptureMath.Metering(false);
        for (int t=0;t<400;t+=20) check(!noPre.ready(t,false,true,false));
        check(noPre.ready(400,false,true,false));
        System.out.println(cases+" checks passed");
    }
}

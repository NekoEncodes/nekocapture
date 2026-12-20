package com.fastcapnow.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

// One channel, matching the recorder's mono AAC track.
final class MicMeter extends View implements Runnable {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private VideoClip source;
    private int db,peak;
    private long holdUntil;

    MicMeter(Context context) {
        super(context);
        dp=getResources().getDisplayMetrics().density;
        paint.setTextSize(12*dp);
        paint.setFakeBoldText(true);
        setVisibility(GONE);
    }

    void start(VideoClip clip) {
        stop();
        source=clip;
        peak=-60;
        holdUntil=0;
        run();
    }

    void stop() {
        removeCallbacks(this);
        source=null;
        setVisibility(GONE);
    }

    @Override public void run() {
        if (source==null) return;
        int sample=source.amplitude();
        if (sample<0) { stop(); return; }
        db=CaptureMath.peakDb(sample);
        long now=SystemClock.elapsedRealtime();
        if (db>=peak || now>=holdUntil) {
            peak=db;
            holdUntil=now+650;
        }
        setContentDescription("Microphone peak "+(db<=-60?"below minus 60":db)+" dBFS");
        setVisibility(VISIBLE);
        invalidate();
        postDelayed(this,100);
    }

    @Override protected void onDraw(Canvas canvas) {
        float w=getWidth(),h=getHeight(),mid=h/2f;
        paint.setColor(0xdf0c1419);
        canvas.drawRoundRect(0,0,w,h,mid,mid,paint);
        float baseline=mid-(paint.ascent()+paint.descent())/2;
        paint.setColor(WHITE);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("MIC",12*dp,baseline,paint);
        float left=44*dp,step=(w-left-74*dp)/20;
        for (int i=0;i<20;i++) {
            int threshold=-60+i*3;
            int color=threshold>=-3 ? 0xffff6969 : threshold>=-12 ? 0xffffcc62 : FinderArt.MINT;
            paint.setColor(db>threshold?color:0xff3a464d);
            float x=left+i*step;
            canvas.drawRoundRect(x,mid-5*dp,x+step-2*dp,mid+5*dp,dp,dp,paint);
        }
        paint.setColor(WHITE);
        if (peak>-60) {
            float x=left+(peak+60)/3f*step-2*dp;
            canvas.drawRect(x-dp,mid-7*dp,x+dp,mid+7*dp,paint);
        }
        paint.setTextAlign(Paint.Align.RIGHT);
        if (db>-3) paint.setColor(0xffff8585);
        canvas.drawText((db<=-60?"<−60":Integer.toString(db))+" dBFS",w-10*dp,baseline,paint);
    }
    private static final int WHITE=0xfff5f8fa;
}

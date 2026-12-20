package com.fastcapnow.app;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;

final class FinderArt extends Drawable {
    static final int MINT = 0xff94f4d0;
    enum Symbol { TORCH, FLIP, PHOTO, VIDEO, STOP, OPTIONS }
    private final Symbol symbol;
    private final boolean active;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    FinderArt(Symbol symbol,boolean active) {
        this.symbol = symbol;
        this.active = active;
    }

    @Override public void draw(Canvas c) {
        Rect bounds = getBounds();
        float scale = Math.min(bounds.width(),bounds.height())/64f;
        c.save();
        c.translate(bounds.exactCenterX(),bounds.exactCenterY());
        c.scale(scale,scale);
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(active ? MINT : 0xb0101419);
        c.drawCircle(0,0,30,p);
        p.setColor(active ? 0xff10251e : Color.WHITE);
        p.setStrokeWidth(2.6f);
        switch (symbol) {
            case TORCH:
                Path bolt = new Path();
                bolt.moveTo(3,-16);
                bolt.lineTo(-10,2); bolt.lineTo(-1,2);
                bolt.lineTo(-4,16); bolt.lineTo(11,-3);
                bolt.lineTo(2,-3); bolt.close();
                c.drawPath(bolt,p);
                if (!active) {
                    p.setColor(0xff121818);
                    p.setStrokeWidth(5);
                    c.drawLine(-12,-12,12,12,p);
                    p.setColor(Color.WHITE);
                    p.setStrokeWidth(2);
                    c.drawLine(-12,-12,12,12,p);
                }
                break;
            case FLIP:
                p.setStyle(Paint.Style.STROKE);
                for (int i=0;i<2;i++) {
                    c.drawArc(-14,-14,14,14,196,150,false,p);
                    c.drawLine(14,-3,7,-5,p);
                    c.drawLine(14,-3,15,-10,p);
                    c.rotate(180);
                }
                break;
            case OPTIONS:
                for (int x : new int[]{-6,6}) for (int y : new int[]{-6,6})
                    c.drawCircle(x,y,3.6f,p);
                break;
            default:
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.5f);
                c.drawCircle(0,0,30,p);
                p.setStyle(Paint.Style.FILL);
                if (symbol==Symbol.PHOTO) {
                    c.drawCircle(0,0,26,p);
                } else {
                    if (symbol==Symbol.VIDEO) c.drawCircle(0,0,26,p);
                    p.setColor(0xffff515c);
                    if (symbol==Symbol.VIDEO) c.drawCircle(0,0,11,p);
                    else c.drawRoundRect(-12,-12,12,12,4,4,p);
                }
        }
        c.restore();
    }

    @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { p.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    static final class LightGauge extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float dp;
        private int level,max;
        LightGauge(Context context) {
            super(context);
            dp = getResources().getDisplayMetrics().density;
            setVisibility(GONE);
        }

        void show(int value,int maximum) {
            level = value;
            max = maximum;
            setVisibility(VISIBLE);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float x = getWidth()/2f;
            float bottom = getHeight()-18*dp;
            float y = bottom - (bottom-38*dp)*level/Math.max(1,max);
            paint.setColor(0xe00e1619);
            canvas.drawRoundRect(0,0,getWidth(),getHeight(),x,x,paint);
            paint.setColor(Color.WHITE);
            paint.setTextSize(13*dp);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(level==0 ? "Off" : String.valueOf(level),x,23*dp,paint);
            paint.setColor(0x77ffffff);
            paint.setStrokeWidth(4*dp);
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(x,38*dp,x,bottom,paint);
            paint.setColor(MINT);
            canvas.drawLine(x,y,x,bottom,paint);
            canvas.drawCircle(x,y,7*dp,paint);
        }
    }
}

package com.fastcapnow.app;

import android.content.Context;
import android.graphics.*;
import android.hardware.*;
import android.view.View;

final class LevelView extends View implements SensorEventListener {
    private final SensorManager manager;
    private final Sensor sensor;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private float x,y;
    private boolean ready;

    private final CaptureMath.LevelCue cue=new CaptureMath.LevelCue();
    private final java.util.function.BooleanSupplier canVibrate;

    LevelView(Context context,java.util.function.BooleanSupplier canVibrate) {
        super(context);
        this.canVibrate=canVibrate;
        manager = context.getSystemService(SensorManager.class);
        Sensor gravity = manager.getDefaultSensor(Sensor.TYPE_GRAVITY);
        sensor = gravity!=null ? gravity : manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        dp = getResources().getDisplayMetrics().density;
        line.setStrokeWidth(2*dp);
        line.setTextSize(13*dp);
        line.setTextAlign(Paint.Align.CENTER);
    }

    boolean available() { return sensor!=null; }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (available()) manager.registerListener(this,sensor,SensorManager.SENSOR_DELAY_UI);
    }

    @Override protected void onDetachedFromWindow() {
        manager.unregisterListener(this);
        super.onDetachedFromWindow();
    }

    @Override public void onAccuracyChanged(Sensor s,int accuracy) {}
    @Override public void onSensorChanged(SensorEvent event) {
        float weight = ready ? .24f : 1f;
        x += weight*(event.values[0]-x);
        y += weight*(event.values[1]-y);
        ready = true;
        boolean enabled=isShown() && hasWindowFocus() && canVibrate.getAsBoolean();
        if (cue.update(x,y,event.timestamp/1_000_000L,enabled))
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!ready) return;
        canvas.translate(getWidth()/2f,getHeight()/2f);
        line.setColor(0xccffffff);
        line.setShadowLayer(3*dp,0,0,Color.BLACK);
        if (Math.hypot(x,y)<2) {
            line.setStyle(Paint.Style.STROKE);
            canvas.drawCircle(0,0,15*dp,line);
            line.setStyle(Paint.Style.FILL);
            line.setColor(CaptureMath.aligned(x,y) ? 0xff94f4d0 : Color.WHITE);
            canvas.drawCircle(-x*22*dp,y*22*dp,5*dp,line);
            return;
        }
        float angle = CaptureMath.tilt(x,y);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1.3f*dp);
        line.setColor(0xbfffffff);
        canvas.drawArc(-38*dp,-38*dp,38*dp,38*dp,-25,50,false,line);
        canvas.drawArc(-38*dp,-38*dp,38*dp,38*dp,155,50,false,line);
        canvas.drawLine(-8*dp,9*dp,8*dp,9*dp,line);
        canvas.drawLine(-4*dp,14*dp,4*dp,14*dp,line);
        line.setStyle(Paint.Style.FILL);
        line.setStrokeWidth(2*dp);
        canvas.drawLine(-68*dp,0,-42*dp,0,line);
        canvas.drawLine(42*dp,0,68*dp,0,line);
        line.setColor(CaptureMath.aligned(x,y) ? 0xff94f4d0 : Color.WHITE);
        canvas.drawText(Math.round(Math.abs(angle))+"°",0,-18*dp,line);
        canvas.rotate(angle);
        canvas.drawLine(-40*dp,0,40*dp,0,line);
    }
}

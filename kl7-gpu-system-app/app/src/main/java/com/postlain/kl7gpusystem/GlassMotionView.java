package com.postlain.kl7gpusystem;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/**
 * Lightweight animated glass atmosphere shared by Console and Welcome.
 * All rendering is locally generated; no blur of the application framebuffer.
 */
public final class GlassMotionView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path ribbon = new Path();
    private long origin = SystemClock.uptimeMillis();
    private boolean motion = true;
    private boolean running = true;
    private boolean welcome = false;
    private int base = 0xff090f1b;

    public GlassMotionView(Context context) { super(context); setLayerType(View.LAYER_TYPE_HARDWARE, null); }
    public void setWelcome(boolean value) { welcome = value; invalidate(); }
    public void setMotion(boolean value) { motion = value; invalidate(); }
    public void setBaseColor(int value) { base = value; invalidate(); }
    public void stop() { running = false; }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); running = true; }
    @Override protected void onDetachedFromWindow() { running = false; super.onDetachedFromWindow(); }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final int w = getWidth(), h = getHeight();
        if (w < 1 || h < 1) return;
        float t = motion ? ((SystemClock.uptimeMillis() - origin) % 240000L) / 1000f : 0;
        canvas.drawColor(base);
        float x = w * (0.82f + 0.12f * (float)Math.sin(t * .13));
        float y = h * (0.49f + 0.10f * (float)Math.cos(t * .11));
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(x, y, w * .85f,
                new int[]{welcome ? 0xff344c67 : 0xff263a56, 0xff141e30, base},
                new float[]{0, .45f, 1}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(new LinearGradient(0,h,w*.9f,0,
                new int[]{0x8d050b16,0x10142032,0x30263e5c,0x00000000},
                new float[]{0,.35f,.7f,1}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        for(int i=0;i<3;i++){
            float phase=t*.12f+i*.42f;
            float y0=h*(welcome?.56f:.78f)+h*(float)Math.sin(phase)*.09f+i*h*.065f;
            ribbon.reset();
            ribbon.moveTo(-w*.08f,y0+h*.2f);
            ribbon.cubicTo(w*.23f,y0-h*.30f,w*.52f,y0+h*.14f,w*1.09f,y0-h*.27f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(h*(i==0?.08f:i==1?.024f:.003f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            int alpha=i==0?28:i==1?32:96;
            paint.setShader(new LinearGradient(0,y0,w,y0-h*.13f,
                    new int[]{Color.argb(0,125,174,228),Color.argb(alpha,148,185,231),
                            Color.argb(alpha,220,238,255),0x00000000},null,Shader.TileMode.CLAMP));
            canvas.drawPath(ribbon,paint);
        }
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);
        if(running && motion && getVisibility()==VISIBLE) postInvalidateDelayed(34);
    }
}

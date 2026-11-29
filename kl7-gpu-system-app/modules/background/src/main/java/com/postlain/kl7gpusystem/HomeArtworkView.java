package com.postlain.kl7gpusystem;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

/**
 * Artwork-safe atmospheric background for installed Android apps without hero images.
 * No gigantic app icon or invented game screenshots; produces nuanced, per-title color.
 */
final class HomeArtworkView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int tint=0xff5974b1;
    private int environment=0xff345a9a;
    private float environmentPhase=0f;
    private final boolean animated;
    private boolean animationActive=true;
    void setAnimationActive(boolean enabled){if(animationActive==enabled)return;animationActive=enabled;if(enabled)invalidate();}
    private final long start=SystemClock.uptimeMillis();
    private float phase;
    HomeArtworkView(Context context,boolean animated){
        super(context);this.animated=animated;
        setLayerType(View.LAYER_TYPE_HARDWARE,null);
    }
    void setEnvironment(int color,float phase){environment=color;environmentPhase=phase;invalidate();}
    void setGame(Drawable icon,int edgeColor,boolean ignored){
        tint=edgeColor;phase=(Color.red(tint)*.008f+Color.blue(tint)*.013f);
        invalidate();
    }
    @Override protected void onDraw(Canvas canvas){
        float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
        float time=animated&&animationActive?(SystemClock.uptimeMillis()-start)/1000f:0f;
        int r=Math.round(Color.red(tint)*.38f+Color.red(environment)*.62f);
        int g=Math.round(Color.green(tint)*.38f+Color.green(environment)*.62f);
        int b=Math.round(Color.blue(tint)*.38f+Color.blue(environment)*.62f);
        int dark=Color.rgb(Math.max(4,r/15),Math.max(8,g/13),Math.max(19,b/10));
        int middle=Color.rgb(Math.max(10,r/5),Math.max(14,g/5),Math.max(30,b/4));
        paint.setShader(new LinearGradient(0,0,w,h,new int[]{0xff071020,dark,middle,0xff060b17},
            new float[]{0,.30f,.73f,1},Shader.TileMode.CLAMP));
        canvas.drawRect(0,0,w,h,paint);paint.setShader(null);
        float x=w*(.72f+.027f*(float)Math.sin(time*.12f+phase+environmentPhase));
        float y=h*(.35f+.025f*(float)Math.cos(time*.10f+phase+environmentPhase));
        int glow=Color.argb(100,Math.max(38,r),Math.max(55,g),Math.max(100,b));
        paint.setShader(new RadialGradient(x,y,w*.57f,
            new int[]{glow,0x332d406d,0x00070e20},new float[]{0,.43f,1},Shader.TileMode.CLAMP));
        canvas.drawRect(0,0,w,h,paint);paint.setShader(null);
        // Thin, understated orbital arcs bring spatial depth without pretending to be game art.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f,w*.0012f));
        paint.setShader(new LinearGradient(0,0,w,h,
            new int[]{0x008caaf0,0x2d92b4ee,0x088caaf0},null,Shader.TileMode.CLAMP));
        RectF orbit=new RectF(w*.37f,-h*.32f,w*1.18f,h*.98f);
        canvas.drawArc(orbit,196,123,false,paint);
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);
        if(animated&&animationActive&&isShown()&&hasWindowFocus())postInvalidateDelayed(66);
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);if(focused&&animationActive)invalidate();
    }
}

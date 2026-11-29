package com.postlain.kl7gpusystem;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

/** Offline adaptive hero for titles without an app banner or user-provided artwork. */
final class HomeArtworkView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Drawable icon;
    private int tint=0xff5974b1;
    private boolean showIcon;
    private final boolean animated;
    private final long start=SystemClock.uptimeMillis();
    HomeArtworkView(Context c,boolean animated){super(c);this.animated=animated;}
    void setGame(Drawable d,int color,boolean noArtwork){
        icon=d==null?null:d.getConstantState()==null?d:d.getConstantState().newDrawable().mutate();
        tint=color;showIcon=noArtwork;invalidate();
    }
    @Override protected void onDraw(Canvas c){
        float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
        float t=animated?(SystemClock.uptimeMillis()-start)/1000f:0;
        int cool=Color.rgb(Math.min(255,(Color.red(tint)+85)/2),Math.min(255,(Color.green(tint)+155)/2),Math.min(255,(Color.blue(tint)+230)/2));
        float x=w*(.77f+.015f*(float)Math.sin(t*.19f)),y=h*.44f;
        paint.setShader(new RadialGradient(x,y,w*.65f,new int[]{(cool&0xffffff)|0x99000000,0x333c5790,0x00132641},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,paint);paint.setShader(null);
        paint.setShader(new RadialGradient(x,y,w*.27f,new int[]{0x656e8fd9,0x186e8fd9,0x006e8fd9},null,Shader.TileMode.CLAMP));
        c.drawCircle(x,y,w*.27f,paint);paint.setShader(null);
        if(showIcon&&icon!=null){
            int sz=Math.max(1,(int)Math.min(w*.28f,h*.50f));
            float offset=animated?h*.012f*(float)Math.sin(t*.4f):0;
            paint.setColor(0x777d9bd0);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,w*.001f));
            c.drawCircle(x,y,sz*.67f,paint);paint.setStyle(Paint.Style.FILL);
            icon.setBounds((int)(x-sz*.5f),(int)(y-sz*.5f+offset),(int)(x+sz*.5f),(int)(y+sz*.5f+offset));icon.draw(c);
        }
        if(animated&&isShown()&&hasWindowFocus())postInvalidateDelayed(40);
    }
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)invalidate();}
}

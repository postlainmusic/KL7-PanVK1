package com.postlain.kl7gpusystem;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** Layered translucent surfaces, cached as a low-resolution atmosphere texture. */
public final class GlassMotionView extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path surface=new Path();
    private Bitmap texture;
    private boolean motion=true,running=true,welcome=false,dirty=true;
    private int base=0xff080d18;
    private long origin=SystemClock.uptimeMillis(),last=0;
    public GlassMotionView(Context c){super(c);}
    public void setWelcome(boolean v){welcome=v;dirty=true;invalidate();}
    public void setMotion(boolean v){motion=v;dirty=true;invalidate();}
    public void setBaseColor(int v){base=v;dirty=true;invalidate();}
    public void stop(){running=false;}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();running=true;dirty=true;}
    @Override protected void onDetachedFromWindow(){running=false;if(texture!=null){texture.recycle();texture=null;}super.onDetachedFromWindow();}
    private void light(Canvas c,float x,float y,float radius,int color){
        p.setShader(new RadialGradient(x,y,radius,new int[]{color,Color.TRANSPARENT},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,c.getWidth(),c.getHeight(),p);
    }
    private void render(Canvas c,float w,float h,float t){
        c.drawColor(base);
        light(c,w*.78f,h*.35f,w*.68f,0x99426791);
        light(c,w*.20f,h*.92f,w*.60f,0x803a315f);
        light(c,w*.96f,h*.88f,w*.48f,0x885f91b4);
        for(int i=0;i<4;i++){
            float y=h*(welcome?.48f:.72f)+i*h*.105f+(float)Math.sin(t*.16+i*.9)*h*.035f;
            float thickness=h*(.18f+i*.022f);
            surface.reset();surface.moveTo(-w*.15f,y+h*.22f);
            surface.cubicTo(w*.17f,y-h*.36f,w*.57f,y+h*.28f,w*1.15f,y-h*.37f);
            surface.lineTo(w*1.15f,y-h*.37f+thickness);
            surface.cubicTo(w*.57f,y+h*.28f+thickness,w*.17f,y-h*.36f+thickness,-w*.15f,y+h*.22f+thickness);
            surface.close();
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0,y-thickness,w*.65f,y+thickness,
                new int[]{0x006d9bc4,0x705b7ca5,0x14334769,0x9ba6c9e4,0x15465b89},
                new float[]{0,.22f,.48f,.79f,1},Shader.TileMode.CLAMP));
            c.drawPath(surface,p);
            p.setShader(new LinearGradient(0,y,w,y-h*.1f,new int[]{0x005c7c9c,0x65d9ecff,0x126e8ba8,0x99d7edff},null,Shader.TileMode.CLAMP));
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.1f);c.drawPath(surface,p);
            p.setStyle(Paint.Style.FILL);
        }
        p.setShader(new LinearGradient(0,0,0,h,new int[]{0x66050a14,0x00050a14,0x33050a14},null,Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,p);p.setShader(null);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);int w=getWidth(),h=getHeight();if(w<1||h<1)return;
        int tw=Math.min(960,w),th=Math.max(1,Math.round((float)h*tw/w));
        if(texture==null||texture.getWidth()!=tw||texture.getHeight()!=th){if(texture!=null)texture.recycle();texture=Bitmap.createBitmap(tw,th,Bitmap.Config.ARGB_8888);dirty=true;}
        long now=SystemClock.uptimeMillis();
        if(dirty||(motion&&now-last>=50)){render(new Canvas(texture),tw,th,motion?(now-origin)/1000f:0);last=now;dirty=false;}
        c.drawBitmap(texture,null,new Rect(0,0,w,h),p);
        if(running&&motion&&getVisibility()==VISIBLE)postInvalidateDelayed(50);
    }
}

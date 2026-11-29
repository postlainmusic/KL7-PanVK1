package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.media.*;
import android.os.Handler;
import android.os.SystemClock;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.*;
import java.lang.ref.WeakReference;

/**
 * Single-owner console boot. No account picker, authentication, or particles.
 * Procedural glass is drawn independently from the fixed master-P silhouette.
 */
public final class WelcomeExperience {
    private WelcomeExperience() {}
    private enum Phase { LOGO, WARNING, WELCOME, LEAVING }
    private static WeakReference<Boot> current=new WeakReference<>(null);

    public static void show(Activity activity, Handler handler, boolean sound,
                            Runnable bootChime, Runnable enterHome) {
        Boot boot=new Boot(activity,handler,sound,bootChime,enterHome);
        current=new WeakReference<>(boot);
        boot.start();
    }

    /** Intercept controller/keyboard before the Activity's tab-navigation handlers. */
    public static boolean handleKey(KeyEvent event) {
        Boot boot=current.get();
        if(boot==null || boot.finished)return false;
        int key=event.getKeyCode();
        if(key==KeyEvent.KEYCODE_VOLUME_UP || key==KeyEvent.KEYCODE_VOLUME_DOWN
           || key==KeyEvent.KEYCODE_VOLUME_MUTE || key==KeyEvent.KEYCODE_POWER)return false;
        if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0)boot.enter();
        return true;
    }

    public static boolean active(){Boot boot=current.get();return boot!=null&&!boot.finished;}
    public static void cancel(){
        Boot boot=current.get();
        if(boot!=null){boot.finished=true;boot.sky.stop();boot.mark.stop();boot.audio.stopNow();}
        current.clear();
    }

    private static final class Boot {
        final Activity activity; final Handler handler; final boolean sound;
        final Runnable bootChime,enterHome;
        final FrameLayout scene;
        final SilkGlass sky;
        final MetallicMark mark;
        final TextView brand,console,greeting,prompt,warning;
        final WelcomeSoundscape audio=new WelcomeSoundscape();
        final PathInterpolator ease=new PathInterpolator(.22f,1f,.36f,1f);
        Phase phase=Phase.LOGO;
        boolean finished=false;
        Boot(Activity a,Handler h,boolean s,Runnable chime,Runnable done){
            activity=a;handler=h;sound=s;bootChime=chime;enterHome=done;
            scene=new FrameLayout(a);
            scene.setBackgroundColor(0xff02050c);
            sky=new SilkGlass(a);
            sky.setAlpha(1f);
            scene.addView(sky,new FrameLayout.LayoutParams(-1,-1));
            int w=a.getResources().getDisplayMetrics().widthPixels;
            int ht=a.getResources().getDisplayMetrics().heightPixels;
            float unit=Math.min(w/1536f,ht/864f);

            mark=new MetallicMark(a);
            FrameLayout.LayoutParams mp=new FrameLayout.LayoutParams(Math.round(510*unit),Math.round(310*unit),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
            mp.topMargin=Math.round(150*unit);scene.addView(mark,mp);mark.setAlpha(0f);

            brand=label(a,"POSTLAIN",40*unit,0.65f);
            addTop(brand,scene,448*unit,76*unit);
            console=label(a,"C O N S O L E",19*unit,0.25f);
            addTop(console,scene,517*unit,48*unit);
            greeting=label(a,"Welcome back",23*unit,0.12f);
            addTop(greeting,scene,605*unit,45*unit);
            prompt=label(a,"Press any button or tap to continue",20*unit,0.06f);
            FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(-1,Math.round(55*unit),Gravity.BOTTOM);
            pp.bottomMargin=Math.round(57*unit);
            scene.addView(prompt,pp);
            warning=label(a,"Photosensitivity warning\nVisual effects may affect people sensitive to flashing lights.",28*unit,0.02f);
            warning.setPadding(Math.round(105*unit),0,Math.round(105*unit),0);
            scene.addView(warning,new FrameLayout.LayoutParams(-1,-1));
            for(View v:new View[]{brand,console,greeting,prompt,warning})v.setAlpha(0f);
            prompt.setTextColor(0xffa9bad6);
            greeting.setTextColor(0xffc4d7ee);
            scene.setFocusable(true);
            scene.setFocusableInTouchMode(true);
            scene.setOnTouchListener((v,event)->{
                if(event.getActionMasked()==MotionEvent.ACTION_DOWN)enter();
                return true;
            });
            scene.setOnKeyListener((v,key,event)->{
                if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0)enter();
                return true;
            });
        }
        private static TextView label(Activity activity,String s,float px,float spacing){
            TextView v=new TextView(activity);
            v.setText(s);v.setTextColor(0xffe8f0ff);
            v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.max(1,px));
            v.setGravity(Gravity.CENTER);v.setIncludeFontPadding(false);
            v.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));
            v.setLetterSpacing(spacing);v.setSingleLine(false);return v;
        }
        private static void addTop(View view,FrameLayout parent,float y,float height){
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,Math.round(height),Gravity.TOP);
            lp.topMargin=Math.round(y);parent.addView(view,lp);
        }
        boolean alive(){return !finished && !activity.isFinishing() && !activity.isDestroyed();}
        void start(){
            activity.setContentView(scene);scene.requestFocus();
            phase=Phase.WELCOME;
            activity.setVolumeControlStream(AudioManager.STREAM_MUSIC);
            for(View v:new View[]{mark,brand,console,greeting,prompt})
                v.animate().alpha(1f).setDuration(950).setInterpolator(ease).start();
            if(sound){audio.start();audio.confirm();}
        }
        void enter(){
            if(!alive())return;
            finished=true;phase=Phase.LEAVING;
            if(sound){audio.confirm();audio.fadeOut(handler);}
            try{
                // MainActivity rebuilds Home while this scene is still visible.
                enterHome.run();
                ViewGroup host=activity.findViewById(android.R.id.content);
                if(host==null){cleanup();return;}
                ViewGroup parent=(ViewGroup)scene.getParent();
                if(parent!=null)parent.removeView(scene);
                host.addView(scene,new ViewGroup.LayoutParams(-1,-1));
                scene.bringToFront();
                scene.animate().alpha(0f).scaleX(1.012f).scaleY(1.012f)
                    .setDuration(650).setInterpolator(ease)
                    .withEndAction(()->{host.removeView(scene);cleanup();}).start();
            }catch(RuntimeException error){cleanup();throw error;}
            current.clear();
        }
        void cleanup(){sky.stop();mark.stop();audio.stopNow();}
    }

    /**
     * Animated layered glass silk: translucent body, secondary crease, Fresnel-like
     * rim highlights and a slow moving specular reflection. No random particle field.
     */
    private static final class SilkGlass extends View {
        final Paint p=new Paint(3);
        final long begin=SystemClock.uptimeMillis();
        boolean running=true;
        android.graphics.RuntimeShader shader;
        SilkGlass(Activity a){
            super(a);
            if(android.os.Build.VERSION.SDK_INT>=33)try{
                shader=new android.graphics.RuntimeShader(
                    "uniform float2 resolution; uniform float time;"+
                    "float bell(float x,float w){return exp(-x*x/(w*w));}"+
                    "float3 sheet(float2 p,float y,float width,float phase,float3 tint){"+
                    "float d=p.y-y; float q=d/width;"+
                    "float light=0.18+0.82*bell(p.x-(0.5+0.28*sin(time*0.19+phase)),0.18);"+
                    "float body=smoothstep(0.0,0.035,q)*(1.0-smoothstep(0.65,1.0,q));"+
                    "float fold=bell(q-0.15,0.23);"+
                    "return tint*(body*(0.10+0.28*fold)*light+bell(d,0.055)*0.23*light+bell(d,0.009)*0.55*light)+float3(0.72,0.82,1.0)*bell(d,0.0025)*light*0.85; }"+
                    "half4 main(float2 xy){float2 p=xy/resolution; float x=p.x; float t=time*0.15;"+
                    "float3 c=float3(0.025,0.045,0.085)+float3(0.025,0.045,0.09)*bell(p.y-0.55,0.46);"+
                    "float y0=0.26-0.72*x+0.12*sin(x*8.0+t)*sin(x*3.14159);"+
                    "float y1=0.69+0.13*sin(x*4.5+t*0.7)-0.18*x*x;"+
                    "float y2=0.66+0.23*sin(x*3.2+0.2+t*0.5)-0.25*x*x;"+
                    "float y3=1.13-0.36*x+0.06*sin(x*5.0-t);"+
                    "c+=sheet(p,y0,0.20,0.0,float3(0.38,0.48,0.98));"+
                    "c+=sheet(p,y1,0.19,1.2,float3(0.44,0.40,1.0));"+
                    "c+=sheet(p,y2,0.14,2.2,float3(0.32,0.55,1.0));"+
                    "c+=sheet(p,y3,0.18,3.0,float3(0.48,0.39,0.95));"+
                    "float cross=bell(y1-y2,0.026)*bell(p.y-y1,0.07);"+
                    "c+=float3(0.32,0.37,0.7)*cross;"+
                    "return half4(half3(clamp(c,0.0,1.0)),1.0);}");
            }catch(RuntimeException e){android.util.Log.e("PostlainWelcome","Glass shader",e);}
        }
        void stop(){running=false;}
        @Override protected void onDraw(Canvas c){
            if(getWidth()==0||getHeight()==0)return;
            if(shader!=null){
                shader.setFloatUniform("resolution",getWidth(),getHeight());
                shader.setFloatUniform("time",(SystemClock.uptimeMillis()-begin)/1000f);
                p.setShader(shader);
            }else p.setShader(new LinearGradient(0,0,getWidth(),getHeight(),0xff091326,0xff253b69,Shader.TileMode.CLAMP));
            c.drawRect(0,0,getWidth(),getHeight(),p);
            if(running&&isAttachedToWindow())postInvalidateDelayed(33);
        }
    }

    /** Alpha-locked specular sweep preserves the exact user-approved P silhouette. */
    private static final class MetallicMark extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        final Drawable master;
        final long begin=SystemClock.uptimeMillis();
        boolean running=true;
        MetallicMark(Activity activity){super(activity);master=activity.getDrawable(R.drawable.postlain_master);}
        void stop(){running=false;}
        @Override protected void onDraw(Canvas c){
            if(master==null)return;
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            float t=(SystemClock.uptimeMillis()-begin)/1000f;
            float breath=(float)Math.sin(2*Math.PI*t/4.8);
            c.save();c.scale(1f+breath*.009f,1f+breath*.009f,w*.5f,h*.5f);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new RadialGradient(w*.5f,h*.5f,w*.56f,
                new int[]{0x346d89ee,0x14536bc0,0x00000000},null,Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h,p);p.setShader(null);
            float imageWidth=w*.90f,imageHeight=h*.88f;
            int l=Math.round((w-imageWidth)*.5f),top=Math.round((h-imageHeight)*.5f);
            int r=Math.round(l+imageWidth),bottom=Math.round(top+imageHeight);
            int layer=c.saveLayer(0,0,w,h,null);
            master.setBounds(l,top,r,bottom);master.draw(c);
            float shine=w*(.5f+.48f*(float)Math.sin(t*2*Math.PI/4.8));
            p.setShader(new LinearGradient(shine-w*.18f,0,shine+w*.18f,h*.22f,
                new int[]{0x00ffffff,0x24bddcff,0xb5ffffff,0x34b6ceff,0x00ffffff},
                null,Shader.TileMode.CLAMP));
            p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
            c.drawRect(0,0,w,h,p);
            p.setXfermode(null);p.setShader(null);
            c.restoreToCount(layer);c.restore();
            if(running && isAttachedToWindow())postInvalidateDelayed(33);
        }
    }

    /** Original four-second stereo pad with slow harmonics and independent L/R air. */
    private static final class WelcomeSoundscape {
        volatile AudioTrack ambient;
        volatile boolean stopping=false;
        final int rate=32000, frames=rate*4;
        void start(){
            new Thread(()->{
                short[] pcm=new short[frames*2];
                for(int i=0;i<frames;i++){
                    double t=(double)i/rate;
                    double breath=.78+.22*Math.cos(2*Math.PI*t/4.0);
                    double root=Math.sin(2*Math.PI*110*t)*.46
                        +Math.sin(2*Math.PI*165*t)*.24
                        +Math.sin(2*Math.PI*220*t)*.12;
                    double left=breath*(root+.16*Math.sin(2*Math.PI*55*t)+.12*Math.sin(2*Math.PI*330*t));
                    double right=breath*(root+.16*Math.sin(2*Math.PI*55*t+.24)+.12*Math.sin(2*Math.PI*330*t+1.1));
                    pcm[i*2]=(short)(Math.max(-1,Math.min(1,left))*8500);
                    pcm[i*2+1]=(short)(Math.max(-1,Math.min(1,right))*8500);
                }
                AudioTrack track=null;
                try{
                    track=new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                        .setBufferSizeInBytes(pcm.length*2).setTransferMode(AudioTrack.MODE_STATIC).build();
                    if(track.getState()!=AudioTrack.STATE_INITIALIZED){track.release();return;}
                    track.write(pcm,0,pcm.length);
                    track.setLoopPoints(0,frames,-1);
                    track.setVolume(.85f);
                    if(stopping){track.release();return;}
                    ambient=track;track.play();
                }catch(RuntimeException e){android.util.Log.e("PostlainWelcome","Ambient playback failed",e);if(track!=null)try{track.release();}catch(Exception ignored){}}
            },"POSTLAIN-Ambient-Stereo").start();
        }
        void confirm(){
            new Thread(()->{
                final int sr=32000,n=sr/3;
                short[] pcm=new short[n*2];
                for(int i=0;i<n;i++){
                    double t=(double)i/sr;
                    double env=Math.min(1,t*60)*Math.exp(-10*t);
                    double wave=(Math.sin(2*Math.PI*440*t)*.6+Math.sin(2*Math.PI*659.25*t)*.26);
                    pcm[i*2]=(short)(wave*env*6500);
                    pcm[i*2+1]=(short)(wave*env*6000);
                }
                AudioTrack track=null;
                try{
                    track=new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                        .setBufferSizeInBytes(pcm.length*2).setTransferMode(AudioTrack.MODE_STATIC).build();
                    track.write(pcm,0,pcm.length);track.play();Thread.sleep(420);
                }catch(Exception ignored){}finally{if(track!=null)try{track.release();}catch(Exception ignored){}}
            },"POSTLAIN-Confirm").start();
        }
        void fadeOut(Handler handler){
            for(int i=1;i<=9;i++){
                final float volume=.85f*(1f-i/9f);
                handler.postDelayed(()->{AudioTrack t=ambient;if(t!=null)try{t.setVolume(volume);}catch(Exception ignored){}},i*65);
            }
            handler.postDelayed(this::stopNow,650);
        }
        void stopNow(){
            stopping=true;
            AudioTrack t=ambient;ambient=null;
            if(t!=null)try{t.stop();t.release();}catch(Exception ignored){}
        }
    }
}

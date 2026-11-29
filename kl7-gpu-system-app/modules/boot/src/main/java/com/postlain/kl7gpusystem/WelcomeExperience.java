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
        final WelcomeSoundscape audio;
        final PathInterpolator ease=new PathInterpolator(.22f,1f,.36f,1f);
        Phase phase=Phase.LOGO;
        boolean finished=false;
        Boot(Activity a,Handler h,boolean s,Runnable chime,Runnable done){
            activity=a;handler=h;sound=s;bootChime=chime;enterHome=done;audio=new WelcomeSoundscape(a);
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
            activity.setVolumeControlStream(AudioManager.STREAM_MUSIC);
            phase=Phase.LOGO;
            sky.setAlpha(0f);
            FrameLayout splash=new FrameLayout(activity);
            splash.setBackgroundColor(Color.WHITE);
            ImageView icon=new ImageView(activity);
            icon.setImageResource(activity.getResources().getIdentifier("postlain_master","drawable",activity.getPackageName()));
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int size=Math.round(160*activity.getResources().getDisplayMetrics().density);
            splash.addView(icon,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
            scene.addView(splash,new FrameLayout.LayoutParams(-1,-1));
            long started=SystemClock.uptimeMillis();
            final boolean[] advanced={false};
            Runnable advance=()->{
                if(!alive()||advanced[0])return;
                advanced[0]=true;
                handler.postDelayed(()->{
                    if(!alive())return;
                    phase=Phase.WARNING;
                    sky.setAlpha(.22f);
                    splash.animate().alpha(0f).setDuration(550).withEndAction(()->scene.removeView(splash)).start();
                    warning.animate().alpha(1f).setStartDelay(350).setDuration(500).start();
                    handler.postDelayed(()->{
                        if(!alive())return;
                        warning.animate().alpha(0f).setDuration(450).start();
                        sky.animate().alpha(1f).setDuration(1100).setInterpolator(ease).start();
                    },2800);
                    handler.postDelayed(()->{
                        if(!alive())return;
                        phase=Phase.WELCOME;
                        for(View v:new View[]{mark,brand,console,greeting,prompt})
                            v.animate().alpha(1f).setDuration(950).setInterpolator(ease).start();
                    },3300);
                },Math.max(650,2000-(SystemClock.uptimeMillis()-started)));
            };
            if(sound){audio.onAmbientStarted=advance;audio.start();audio.chime();}
            else advance.run();
            handler.postDelayed(advance,4500);
        }
        void enter(){
            if(!alive() || phase!=Phase.WELCOME)return;
            phase=Phase.LEAVING;
            if(sound){audio.confirm();audio.fadeOut(handler);}
            scene.setBackgroundColor(Color.BLACK);
            float h=scene.getHeight();
            View[] items={prompt,greeting,console,brand,mark};
            for(int i=0;i<items.length;i++){
                View v=items[i];v.animate().cancel();
                v.animate().translationY(i<2?h*.20f:-h*.24f)
                    .alpha(0f).setStartDelay(i*65L).setDuration(1050)
                    .setInterpolator(ease).start();
            }
            mark.animate().scaleX(.90f).scaleY(.90f);
            android.animation.ValueAnimator exit=android.animation.ValueAnimator.ofFloat(0f,1f);
            exit.setDuration(1350);exit.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            exit.addUpdateListener(v->{sky.departure=(Float)v.getAnimatedValue();sky.invalidate();});
            exit.start();
            handler.postDelayed(()->{
                if(!alive())return;
                finished=true;sky.stop();mark.stop();
                enterHome.run();
                ViewGroup host=activity.findViewById(android.R.id.content);
                if(host!=null){
                    View curtain=new View(activity);curtain.setBackgroundColor(Color.BLACK);
                    host.addView(curtain,new ViewGroup.LayoutParams(-1,-1));
                    curtain.animate().alpha(0f).setDuration(450).setInterpolator(ease)
                        .withEndAction(()->host.removeView(curtain)).start();
                }
                cleanup();current.clear();
            },1400);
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
        float departure=0f;
        android.graphics.RuntimeShader shader;
        SilkGlass(Activity a){
            super(a);
            if(android.os.Build.VERSION.SDK_INT>=33)try{
                shader=new android.graphics.RuntimeShader(
                    "uniform float2 resolution; uniform float time; uniform float departure;"+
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
                    "y0-=departure*1.3; y1+=departure*1.2; y2+=departure*1.4; y3+=departure*1.5; c+=sheet(p,y0,0.20,0.0,float3(0.38,0.48,0.98));"+
                    "c+=sheet(p,y1,0.19,1.2,float3(0.44,0.40,1.0));"+
                    "c+=sheet(p,y2,0.14,2.2,float3(0.32,0.55,1.0));"+
                    "c+=sheet(p,y3,0.18,3.0,float3(0.48,0.39,0.95));"+
                    "float cross=bell(y1-y2,0.026)*bell(p.y-y1,0.07);"+
                    "c+=float3(0.32,0.37,0.7)*cross;"+
                    "return half4(half3(clamp(c*(1.0-departure),0.0,1.0)),1.0);}");
            }catch(RuntimeException e){android.util.Log.e("PostlainWelcome","Glass shader",e);}
        }
        void stop(){running=false;}
        @Override protected void onDraw(Canvas c){
            if(getWidth()==0||getHeight()==0)return;
            if(shader!=null){
                shader.setFloatUniform("departure",departure);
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
        MetallicMark(Activity activity){super(activity);master=activity.getDrawable(activity.getResources().getIdentifier("postlain_master","drawable",activity.getPackageName()));}
        void stop(){running=false;}
        @Override protected void onDraw(Canvas c){
            if(master==null)return;
            float w=getWidth(),h=getHeight();
            if(w<=0||h<=0)return;
            float t=(SystemClock.uptimeMillis()-begin)/1000f;
            float breath=(float)Math.sin(2*Math.PI*t/4.8);
            c.save();c.translate(0,-h*.012f*breath);c.scale(1f+breath*.028f,1f+breath*.028f,w*.5f,h*.5f);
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
        Runnable onAmbientStarted;
        volatile boolean stopping=false;
        final java.util.ArrayList<MediaPlayer> cues=new java.util.ArrayList<>();
        final Activity activity;
        WelcomeSoundscape(Activity a){activity=a;}
        java.io.File render(int kind) throws java.io.IOException {
            boolean loop=kind==0;
            int rate=44100, seconds=loop?16:kind==1?4:1, n=rate*seconds;
            java.io.File file=new java.io.File(activity.getCacheDir(),"welcome-v6-"+kind+".wav");
            double[] notes={110,164.8125,220,277.1875,329.625,415.3125};
            if(file.isFile() && file.length()==44L+n*4L)return file;
            try(java.io.DataOutputStream out=new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(file)))){
                out.writeBytes("RIFF");le32(out,36+n*4);out.writeBytes("WAVEfmt ");le32(out,16);
                le16(out,1);le16(out,2);le32(out,rate);le32(out,rate*4);le16(out,4);le16(out,16);
                out.writeBytes("data");le32(out,n*4);
                for(int i=0;i<n;i++){
                    double t=(double)i/rate;
                    for(int ch=0;ch<2;ch++){
                        double wave=0;
                        if(loop){
                            for(int j=0;j<notes.length;j++){
                                double f=notes[j], phase=2*Math.PI*f*t;
                                double swell=.55+.45*Math.sin(2*Math.PI*t/16*(1+j%2)+j*1.7+ch*.35);
                                wave+=swell*(Math.sin(phase+.25*Math.sin(2*Math.PI*t/16+j))+ .16*Math.sin(phase*2+ch*.6))*(j<2?.095:.047);
                            }
                        }else{
                            for(int j=0;j<(kind==1?4:2);j++){
                                double f=notes[j+2]*(kind==2?2:1);
                                for(int echo=0;echo<4;echo++){
                                    double u=t-j*(kind==1?.16:.055)-echo*(.12+ch*.017);
                                    if(u<0)continue;
                                    double env=(1-Math.exp(-u*35))*Math.exp(-u*(kind==1?1.8:7))*Math.pow(.36,echo);
                                    double phase=2*Math.PI*f*u;
                                    wave+=.11*env*(Math.sin(phase+.65*Math.exp(-u*3)*Math.sin(phase*2))+.10*Math.sin(phase*3));
                                }
                            }
                            wave*=Math.min(1,(seconds-t)*5);
                        }
                        le16(out,(int)(Math.tanh(wave)*28000));
                    }
                }
            }
            return file;
        }
        static void le16(java.io.DataOutputStream o,int v)throws java.io.IOException{o.writeByte(v);o.writeByte(v>>8);}
        static void le32(java.io.DataOutputStream o,int v)throws java.io.IOException{le16(o,v);le16(o,v>>16);}
        void play(int kind){
            boolean loop=kind==0;
            new Thread(()->{
                try{
                    java.io.File file=render(kind);
                    activity.runOnUiThread(()->{
                        if(stopping)return;
                        MediaPlayer player=new MediaPlayer();
                        try{
                            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
                            player.setDataSource(file.getAbsolutePath());
                            player.setLooping(loop);
                            player.setVolume(loop?.65f:1f,loop?.65f:1f);
                            player.setOnErrorListener((mp,w,e)->{android.util.Log.e("PostlainWelcome","MediaPlayer error "+w+"/"+e);return false;});
                            player.setOnCompletionListener(mp->{if(!loop){cues.remove(mp);mp.release();}});
                            cues.add(player);
                            player.setOnPreparedListener(mp->{if(!stopping){mp.start();if(loop&&onAmbientStarted!=null)onAmbientStarted.run();}});
                            player.prepareAsync();
                        }catch(Exception e){android.util.Log.e("PostlainWelcome","Audio prepare failed",e);cues.remove(player);player.release();}
                    });
                }catch(Exception e){android.util.Log.e("PostlainWelcome","WAV generation failed",e);}
            },"POSTLAIN-WAV").start();
        }
        void start(){
            new Thread(()->{
                AudioTrack track=null;
                try{
                    final int rate=32000, frames=rate*24;
                    short[] pcm=new short[frames*2];
                    double[] hz={110,164.833333333,220,261.625,329.625,440};
                    int[] times={1,4,7,11,15,19,22};
                    double[] bells={659.25,880,523.25,783.99,587.33,987.77,659.25};
                    for(int i=0;i<frames;i++){
                        if(stopping)return;
                        double t=i/(double)rate;
                        for(int ch=0;ch<2;ch++){
                            double v=0;
                            for(int j=0;j<hz.length;j++){
                                double f=Math.round(hz[j]*24)/24.0;
                                double env=.5+.5*Math.cos(2*Math.PI*t/24*(1+j%3)+j*1.7);
                                double ph=2*Math.PI*f*t;
                                v+=(.025+.035*env)*(Math.sin(ph+.18*Math.sin(2*Math.PI*t/24+j))+ .12*Math.sin(2*ph+ch*.4));
                            }
                            for(int j=0;j<times.length;j++){
                                double u=(t-times[j]+24)%24;
                                if(u>3.8)continue;
                                double env=(1-Math.exp(-u*42))*Math.exp(-u*2.3)*Math.min(1,(3.8-u)*5);
                                double ph=2*Math.PI*bells[j]*u;
                                v+=.085*env*(Math.sin(ph+.7*Math.exp(-u*4)*Math.sin(ph*2.01))+.18*Math.sin(ph*2.76+ch*.5));
                            }
                            pcm[i*2+ch]=(short)(Math.tanh(v)*26000);
                        }
                    }
                    track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                        .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.length*2).build();
                    if(track.write(pcm,0,pcm.length)!=pcm.length || track.setLoopPoints(0,frames,-1)!=AudioTrack.SUCCESS)throw new IllegalStateException("Ambient buffer");
                    final AudioTrack ready=track;
                    activity.runOnUiThread(()->{
                        if(stopping){ready.release();return;}
                        ambient=ready;ready.setVolume(.65f);ready.play();
                        if(onAmbientStarted!=null)onAmbientStarted.run();
                    });
                }catch(Exception e){if(track!=null)track.release();android.util.Log.e("PostlainWelcome","Ambient audio",e);}
            },"POSTLAIN-AMBIENT").start();
        }
        void chime(){play(1);}
        void confirm(){play(2);}
        void fadeOut(Handler h){
            for(int i=1;i<=18;i++){final float v=.65f*(1-i/18f);h.postDelayed(()->{AudioTrack m=ambient;if(m!=null)try{m.setVolume(v);}catch(Exception ignored){}},i*70);}
            h.postDelayed(this::stopNow,1350);
        }
        void stopNow(){stopping=true;AudioTrack m=ambient;ambient=null;if(m!=null)m.release();for(MediaPlayer c:cues)c.release();cues.clear();}

    }
}

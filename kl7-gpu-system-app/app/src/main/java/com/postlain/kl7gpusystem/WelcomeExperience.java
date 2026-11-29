package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.os.Handler;
import android.graphics.*;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.*;
import android.media.*;


/** Single-user cold start. All artwork is procedural; the master P is shared with Home. */
public final class WelcomeExperience {
    private WelcomeExperience() {}
    private enum Phase { BOOT_LOGO, HEALTH_WARNING, WELCOME, TRANSITION_TO_HOME }
    public static void show(Activity activity, Handler handler, boolean sound, Runnable play, Runnable done) {
        new Boot(activity,handler,sound,play,done).start();
    }
    private static final class Boot {
        final Activity a; final Handler h; final boolean sound; final Runnable play,done;
        final FrameLayout scene; final Atmosphere sky; final ImageView mark; final TextView greeting,warning;
        final PathInterpolator ease=new PathInterpolator(.22f,1f,.36f,1f);
        Phase phase=Phase.BOOT_LOGO; AudioTrack ambient; boolean ended;
        Boot(Activity a,Handler h,boolean sound,Runnable play,Runnable done){
            this.a=a;this.h=h;this.sound=sound;this.play=play;this.done=done;
            scene=new FrameLayout(a);scene.setBackgroundColor(Color.BLACK);
            sky=new Atmosphere(a);sky.setAlpha(0);scene.addView(sky,new FrameLayout.LayoutParams(-1,-1));
            float u=Math.min(a.getResources().getDisplayMetrics().widthPixels/1920f,a.getResources().getDisplayMetrics().heightPixels/1080f);
            mark=new ImageView(a);mark.setImageResource(R.drawable.postlain_master);mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int size=Math.round(340*u);scene.addView(mark,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));mark.setAlpha(0);
            greeting=label("Welcome back",58*u);greeting.setLetterSpacing(.08f);
            FrameLayout.LayoutParams gp=new FrameLayout.LayoutParams(-1,Math.round(100*u),Gravity.CENTER);
            greeting.setTranslationY(205*u);scene.addView(greeting,gp);greeting.setAlpha(0);
            warning=label("Photosensitivity warning\nSome visual effects may affect people sensitive to flashing lights.",27*u);
            warning.setPadding(Math.round(100*u),0,Math.round(100*u),0);
            scene.addView(warning,new FrameLayout.LayoutParams(-1,-1));warning.setAlpha(0);
            scene.setFocusableInTouchMode(true);
            scene.setOnKeyListener((v,key,event)->{if(event.getAction()!=KeyEvent.ACTION_DOWN)return true;if(phase==Phase.WELCOME)finish();return true;});
            scene.setOnTouchListener((v,event)->{if(event.getAction()==MotionEvent.ACTION_UP&&phase==Phase.WELCOME)finish();return true;});
        }
        TextView label(String s,float px){TextView t=new TextView(a);t.setText(s);t.setTextColor(0xffe8f0ff);t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px);t.setGravity(Gravity.CENTER);t.setTypeface(Typeface.create("sans-serif-light",0));return t;}
        boolean alive(){return !a.isFinishing()&&!a.isDestroyed()&&!ended;}
        void start(){
            a.setContentView(scene);scene.requestFocus();
            mark.setScaleX(.94f);mark.setScaleY(.94f);
            mark.animate().alpha(1).scaleX(1).scaleY(1).setDuration(850).setInterpolator(ease).start();
            if(sound)h.postDelayed(()->{if(alive())play.run();},220);
            h.postDelayed(()->{if(!alive())return;sky.animate().alpha(1).setDuration(1100).start();mark.animate().alpha(0).setDuration(450).start();if(sound)startAmbient();},1250);
            h.postDelayed(()->{if(!alive())return;phase=Phase.HEALTH_WARNING;warning.animate().alpha(1).setDuration(400).start();},2300);
            h.postDelayed(()->{if(!alive())return;warning.animate().alpha(0).setDuration(400).start();},4600);
            h.postDelayed(()->{if(!alive())return;phase=Phase.WELCOME;mark.setTranslationY(-mark.getHeight()*.18f);mark.animate().alpha(1).setDuration(700).setInterpolator(ease).start();android.animation.ObjectAnimator breath=android.animation.ObjectAnimator.ofFloat(mark,"alpha",1f,.82f,1f);breath.setDuration(4200);breath.setRepeatCount(-1);breath.start();scene.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){}public void onViewDetachedFromWindow(View v){breath.cancel();}});greeting.animate().alpha(1).setDuration(700).start();},5100);
            // Wait for explicit touch or controller input.
        }
        void startAmbient(){
            try{
                int rate=22050,n=rate*4;short[] pcm=new short[n];
                for(int i=0;i<n;i++){double t=i/(double)rate;double envelope=.6+.4*Math.cos(2*Math.PI*t/4);pcm[i]=(short)(envelope*650*(Math.sin(2*Math.PI*110*t)+.5*Math.sin(2*Math.PI*165*t)+.25*Math.sin(2*Math.PI*220*t)));}
                ambient=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(n*2).build();
                ambient.write(pcm,0,n);ambient.setLoopPoints(0,n,-1);ambient.setVolume(.35f);ambient.play();
            }catch(Exception ignored){releaseAudio();}
        }
        void releaseAudio(){if(ambient!=null){try{ambient.release();}catch(Exception ignored){}ambient=null;}}
        void finish(){
            if(!alive())return;ended=true;phase=Phase.TRANSITION_TO_HOME;
            done.run();ViewGroup host=a.findViewById(android.R.id.content);
            host.addView(scene,new ViewGroup.LayoutParams(-1,-1));scene.bringToFront();
            scene.animate().alpha(0).setDuration(650).setInterpolator(ease).withEndAction(()->{sky.running=false;host.removeView(scene);releaseAudio();}).start();
            for(int i=1;i<=10;i++){final float volume=.35f*(1-i/10f);h.postDelayed(()->{if(ambient!=null)try{ambient.setVolume(volume);}catch(Exception ignored){}},i*60);}
        }
    }
    private static final class Atmosphere extends View {
        final Paint p=new Paint(3);
        final long start=android.os.SystemClock.uptimeMillis();
        boolean running=true;
        final Path edge=new Path(),glass=new Path();
        Atmosphere(Activity a){super(a);}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
            float t=(android.os.SystemClock.uptimeMillis()-start)/1000f;
            p.setStyle(Paint.Style.FILL);
            p.setShader(new RadialGradient(w*.52f,h*.48f,w*.72f,new int[]{0xff142238,0xff0b1525,0xff040810},null,Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h,p);p.setShader(null);
            ribbon(c,w,h,t,.13f,-.30f,.30f,-.25f,0);
            ribbon(c,w,h,t,.77f,.10f,.32f,-.26f,1);
            ribbon(c,w,h,t,.84f,-.16f,.17f,-.04f,2);
            ribbon(c,w,h,t,1.05f,.15f,-.08f,-.30f,3);
            if(running&&isAttachedToWindow())postInvalidateOnAnimation();
        }
        void ribbon(Canvas c,float w,float h,float t,float y,float a,float b,float end,int i){
            float drift=(float)Math.sin(t*.17+i*1.7)*.025f;
            float flex=(float)Math.sin(t*.11+i)*.045f;
            float y0=h*(y+drift),y1=h*(y+a+flex),y2=h*(y+b-flex),y3=h*(y+end+drift);
            edge.reset();edge.moveTo(-w*.08f,y0);edge.cubicTo(w*.28f,y1,w*.67f,y2,w*1.08f,y3);
            glass.set(edge);glass.lineTo(w*1.08f,y3+h*.16f);glass.cubicTo(w*.67f,y2+h*.22f,w*.28f,y1+h*.09f,-w*.08f,y0+h*.14f);glass.close();
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0,y0-h*.16f,w*.45f,y0+h*.28f,new int[]{0x005a81ce,0x385f8ad4,0x24654bba,0x00142342},null,Shader.TileMode.CLAMP));c.drawPath(glass,p);p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            for(int j=12;j>=1;j--){p.setStrokeWidth(h*.004f*j);p.setColor(Color.argb(j==1?100:3,104,143,235));c.drawPath(edge,p);}
            p.setStrokeWidth(Math.max(1,h*.0014f));
            p.setShader(new LinearGradient(0,0,w,0,new int[]{0x005b8fcf,0x707aa9ed,0xe8dceaff,0xc6b69bff,0x006a8ccc},null,Shader.TileMode.CLAMP));c.drawPath(edge,p);p.setShader(null);
            if(i>0){c.save();c.translate(0,h*.13f);p.setStrokeWidth(h*.018f);p.setColor(0x0c779ce8);c.drawPath(edge,p);c.restore();}
            p.setStyle(Paint.Style.FILL);
        }
    }
}

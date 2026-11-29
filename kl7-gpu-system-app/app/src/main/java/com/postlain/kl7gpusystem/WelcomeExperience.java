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
            sky.setAlpha(0f);
            scene.addView(sky,new FrameLayout.LayoutParams(-1,-1));
            int w=a.getResources().getDisplayMetrics().widthPixels;
            int ht=a.getResources().getDisplayMetrics().heightPixels;
            float unit=Math.min(w/1536f,ht/864f);

            mark=new MetallicMark(a);
            FrameLayout.LayoutParams mp=new FrameLayout.LayoutParams(Math.round(320*unit),Math.round(248*unit),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
            mp.topMargin=Math.round(206*unit);scene.addView(mark,mp);mark.setAlpha(0f);

            brand=label(a,"POSTLAIN",37*unit,0.42f);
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
            mark.setScaleX(.94f);mark.setScaleY(.94f);
            mark.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(900).setInterpolator(ease).start();
            if(sound)handler.postDelayed(()->{if(alive())bootChime.run();},190);
            handler.postDelayed(()->{
                if(!alive())return;
                sky.animate().alpha(1f).setDuration(1250).setInterpolator(ease).start();
                mark.animate().alpha(0f).setDuration(470).start();
                if(sound)audio.start();
            },1300);
            handler.postDelayed(()->{
                if(!alive())return;
                phase=Phase.WARNING;
                warning.animate().alpha(1f).setDuration(430).start();
            },2400);
            handler.postDelayed(()->{
                if(!alive())return;
                warning.animate().alpha(0f).setDuration(420).start();
            },4270);
            handler.postDelayed(()->{
                if(!alive())return;
                phase=Phase.WELCOME;
                mark.animate().alpha(1f).setDuration(690).setInterpolator(ease).start();
                brand.animate().alpha(1f).translationY(0).setDuration(750).setInterpolator(ease).start();
                console.animate().alpha(1f).setStartDelay(110).setDuration(650).start();
                greeting.animate().alpha(1f).setStartDelay(180).setDuration(700).start();
                prompt.animate().alpha(1f).setStartDelay(420).setDuration(700).start();
            },4820);
            // Never auto-enter Home: one owner, no profile picker, no login flow.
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
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        final Path rim=new Path(),body=new Path(),crease=new Path();
        final PathMeasure measure=new PathMeasure();
        final float[] lightPoint=new float[2];
        final long begin=SystemClock.uptimeMillis();
        boolean running=true;
        SilkGlass(Activity a){super(a);}
        void stop(){running=false;}
        @Override protected void onDraw(Canvas canvas){
            int w=getWidth(),h=getHeight();
            if(w<1||h<1)return;
            float t=(SystemClock.uptimeMillis()-begin)/1000f;
            float wf=w,hf=h;
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0,0,wf,hf,new int[]{
                0xff040815,0xff101b33,0xff0c1a30,0xff172b4d,0xff030912},
                new float[]{0f,.25f,.5f,.82f,1f},Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,wf,hf,p);p.setShader(null);
            halo(canvas,wf*.53f,hf*.65f,wf*.65f,0x4e35558d);
            halo(canvas,wf*.97f,hf*.52f,wf*.49f,0x4d5a4b9e);
            halo(canvas,wf*.25f,hf*.04f,wf*.45f,0x2938518c);

            ribbon(canvas,wf,hf,t,0,-.11f,.27f,.21f,.025f,.34f,.18f,.55f,-.065f,.75f,-.12f,.91f,-.06f,1.13f,-.19f,.18f);
            ribbon(canvas,wf,hf,t,1,-.12f,.68f,.17f,.68f,.34f,.91f,.55f,.77f,.74f,.64f,.89f,.54f,1.13f,.47f,.16f);
            ribbon(canvas,wf,hf,t,2,-.12f,.72f,.18f,.61f,.35f,.73f,.52f,.85f,.71f,.91f,.90f,.63f,1.13f,.68f,.12f);
            ribbon(canvas,wf,hf,t,3,-.10f,1.08f,.21f,.92f,.44f,1.06f,.62f,.95f,.83f,.82f,.98f,.72f,1.13f,.77f,.13f);
            // A quiet surface reflection adds depth without particle effects.
            halo(canvas,wf*.48f,hf*.90f,wf*.24f,0x235b7abb);
            p.setShader(new LinearGradient(0,hf*.74f,0,hf,new int[]{0x00010710,0x33020710,0x99030711},null,Shader.TileMode.CLAMP));
            canvas.drawRect(0,hf*.74f,wf,hf,p);p.setShader(null);
            if(running && isAttachedToWindow())postInvalidateDelayed(33);
        }
        void halo(Canvas canvas,float x,float y,float radius,int color){
            p.setStyle(Paint.Style.FILL);
            p.setShader(new RadialGradient(x,y,Math.max(1,radius),new int[]{color,0x00000000},null,Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,getWidth(),getHeight(),p);p.setShader(null);
        }
        void ribbon(Canvas c,float w,float h,float t,int index,
                    float sx,float sy,float ax,float ay,float bx,float by,float mx,float my,
                    float cx,float cy,float dx,float dy,float ex,float ey,float thick){
            float slow=(float)Math.sin(t*.20f+index*1.37f)*.011f;
            float fold=(float)Math.sin(t*.28f+index*.87f)*.012f;
            sy+=slow;my-=fold;ey+=slow*.6f;
            rim.reset();rim.moveTo(sx*w,sy*h);
            rim.cubicTo(ax*w,ay*h+slow*h,bx*w,by*h-fold*h,mx*w,my*h);
            rim.cubicTo(cx*w,cy*h+fold*h,dx*w,dy*h-slow*h,ex*w,ey*h);
            body.reset();body.addPath(rim);
            body.lineTo(ex*w,(ey+thick*.50f)*h);
            body.cubicTo(dx*w,(dy+thick*.72f)*h,cx*w,(cy+thick*.94f)*h,mx*w,(my+thick)*h);
            body.cubicTo(bx*w,(by+thick)*h,ax*w,(ay+thick*.82f)*h,sx*w,(sy+thick*.63f)*h);
            body.close();
            p.setStyle(Paint.Style.FILL);
            int a=index==1?0x6b:0x4a;
            p.setShader(new LinearGradient(w*.23f,h*(sy-.11f),w*.69f,h*(my+thick),
                new int[]{0x00284a85,(a<<24)|0x638dcc,0x334a529c,0x12406293,0x005376bb},
                new float[]{0,.23f,.48f,.78f,1},Shader.TileMode.CLAMP));
            c.drawPath(body,p);p.setShader(null);

            // Surface-wide reflection rolls slowly through the refractive glass sheet.
            measure.setPath(rim,false);
            float distance=(.26f+.40f*(float)(.5+.5*Math.sin(t*.32f+index*1.1f)))*measure.getLength();
            measure.getPosTan(distance,lightPoint,null);
            c.save();c.clipPath(body);
            float glow=Math.max(1,w*.17f);
            p.setShader(new RadialGradient(lightPoint[0],lightPoint[1]+h*thick*.35f,glow,
                new int[]{index==1?0x55d6d9ff:0x3cbbcfff,0x18a6a7e8,0x00a8bfe4},
                null,Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h,p);p.setShader(null);c.restore();

            // Light reflecting from the sharp upper edge fades over a broad halo.
            p.setStyle(Paint.Style.STROKE);
            for(int layer=3;layer>=1;layer--){
                p.setStrokeWidth(h*(layer==3?.035f:layer==2?.014f:.0032f));
                p.setColor(layer==3?0x0c8195f2:layer==2?0x266e9bdc:0x99c7dfff);
                c.drawPath(rim,p);
            }
            p.setStrokeWidth(Math.max(1,h*.0017f));
            p.setShader(new LinearGradient(0,0,w,0,new int[]{
                0x002b6ebf,0x64a0caff,0xc8f2f3ff,0x92ac9cf2,0x40d5ecff,0x0095b7fa},
                new float[]{0,.20f,.40f,.57f,.79f,1},Shader.TileMode.CLAMP));
            c.drawPath(rim,p);p.setShader(null);
            // A faint inner fold gives the ribbon an actual visible surface.
            crease.reset();crease.moveTo(sx*w,(sy+thick*.41f)*h);
            crease.cubicTo(ax*w,(ay+thick*.44f)*h,bx*w,(by+thick*.55f)*h,mx*w,(my+thick*.50f)*h);
            crease.cubicTo(cx*w,(cy+thick*.49f)*h,dx*w,(dy+thick*.37f)*h,ex*w,(ey+thick*.24f)*h);
            p.setStrokeWidth(Math.max(1,h*.0011f));p.setColor(0x366d91c9);
            c.drawPath(crease,p);p.setStyle(Paint.Style.FILL);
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
                        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                        .setBufferSizeInBytes(pcm.length*2).setTransferMode(AudioTrack.MODE_STATIC).build();
                    if(track.getState()!=AudioTrack.STATE_INITIALIZED){track.release();return;}
                    track.write(pcm,0,pcm.length);
                    track.setLoopPoints(0,frames,-1);
                    track.setVolume(.24f);
                    if(stopping){track.release();return;}
                    ambient=track;track.play();
                }catch(RuntimeException e){if(track!=null)try{track.release();}catch(Exception ignored){}}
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
                        .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                        .setBufferSizeInBytes(pcm.length*2).setTransferMode(AudioTrack.MODE_STATIC).build();
                    track.write(pcm,0,pcm.length);track.play();Thread.sleep(420);
                }catch(Exception ignored){}finally{if(track!=null)try{track.release();}catch(Exception ignored){}}
            },"POSTLAIN-Confirm").start();
        }
        void fadeOut(Handler handler){
            for(int i=1;i<=9;i++){
                final float volume=.24f*(1f-i/9f);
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

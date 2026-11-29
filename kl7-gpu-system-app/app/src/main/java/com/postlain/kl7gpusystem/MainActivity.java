package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import android.media.AudioTrack;
import android.media.AudioFormat;
import android.media.AudioAttributes;
import java.util.*;
import java.io.*;

public final class MainActivity extends Activity {
    static { System.loadLibrary("kl7probe"); }
    private native String nativeSystemReport();
    private native String nativeStockSurfaceReport(String vertexShaderPath, String fragmentShaderPath, Surface surface);
    private native String nativePanvkReport(String nativeLibraryDir, String computeShaderPath, String vertexShaderPath, String fragmentShaderPath, Surface surface);

    private static final int BG=Color.rgb(3,6,12), TEXT=Color.rgb(242,246,252), MUTED=Color.rgb(151,164,183), ACCENT=Color.rgb(126,190,255);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final List<ResolveInfo> apps=new ArrayList<>();
    private final Set<String> selectedPackages=new LinkedHashSet<>();
    private static final String PREFS="postlain_console";
    private static final String KEY_SELECTED_APPS="selected_android_apps";
    private LinearLayout root, nav, footer;
    private FrameLayout stage, overlayHost;
    private String tab="HOME", filter="NAME", computePath="", vertexPath="", fragmentPath="", systemSection="";
    private ResolveInfo selected;
    private final ArrayList<View> homeCards=new ArrayList<>();
    private int focusIndex=0;
    private boolean quickOpen=false, probeRunning=false, probeRequested=false;
    private SurfaceView gpuSurface;
    private TextView stockStatus, panvkStatus;

    private float consoleUnit(){
        android.util.DisplayMetrics m=getResources().getDisplayMetrics();
        return Math.min(m.widthPixels/960f,m.heightPixels/540f);
    }
    private boolean consoleLandscape(){return getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;}
    private int dp(float n){float scale=getSharedPreferences(PREFS,MODE_PRIVATE).getFloat("console_ui_scale",1f);
        return Math.round(n*(consoleLandscape()?consoleUnit():getResources().getDisplayMetrics().density)*scale);}

    private TextView text(String s,float size,int color,boolean bold){
        TextView v=new TextView(this); v.setText(s); if(consoleLandscape())v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(size));else v.setTextSize(size); v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL); v.setIncludeFontPadding(false);
        v.setTypeface(android.graphics.Typeface.create("sans-serif",bold?1:0)); return v;
    }
    private GradientDrawable shape(int color,int stroke,float radius){
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke); return d;
    }
    private void installAssets(){
        computePath=asset("panvk_compute.comp.spv"); vertexPath=asset("kl7_scene.vert.spv"); fragmentPath=asset("kl7_scene.frag.spv");
    }
    private String asset(String name){
        File f=new File(getFilesDir(),name);
        try(InputStream in=getAssets().open(name);FileOutputStream out=new FileOutputStream(f)){
            byte[] b=new byte[8192];int n;while((n=in.read(b))>0)out.write(b,0,n);return f.getAbsolutePath();
        }catch(Exception e){return "";}
    }
    private boolean isGame(ResolveInfo a){
        try{return a.activityInfo.applicationInfo.category==ApplicationInfo.CATEGORY_GAME;}catch(Exception e){return false;}
    }
    // This catalog exists only for the explicit user picker; it never enrolls apps automatically.
    private void scanApps(){
        apps.clear(); Intent q=new Intent(Intent.ACTION_MAIN);q.addCategory(Intent.CATEGORY_LAUNCHER);
        for(ResolveInfo r:getPackageManager().queryIntentActivities(q,PackageManager.MATCH_ALL)){
            if(r.activityInfo!=null&&!getPackageName().equals(r.activityInfo.packageName))apps.add(r);
        }
        apps.sort(Comparator.comparing(a->a.loadLabel(getPackageManager()).toString().toLowerCase(Locale.ROOT)));
    }
    private void loadSelectedApps(){
        selectedPackages.clear();
        selectedPackages.addAll(getSharedPreferences(PREFS,MODE_PRIVATE).getStringSet(KEY_SELECTED_APPS,Collections.emptySet()));
        selected=null;
        for(ResolveInfo app:apps)if(selectedPackages.contains(app.activityInfo.packageName)){selected=app;break;}
    }
    private void persistSelectedApps(){
        getSharedPreferences(PREFS,MODE_PRIVATE).edit().putStringSet(KEY_SELECTED_APPS,new HashSet<>(selectedPackages)).apply();
        selected=null;
        for(ResolveInfo app:apps)if(selectedPackages.contains(app.activityInfo.packageName)){selected=app;break;}
    }
    private List<ResolveInfo> selectedApps(){
        List<ResolveInfo> result=new ArrayList<>();
        for(ResolveInfo app:apps)if(selectedPackages.contains(app.activityInfo.packageName))result.add(app);
        return result;
    }
    private ResolveInfo firstGame(){List<ResolveInfo> chosen=selectedApps();return chosen.isEmpty()?null:chosen.get(0);}
    private void showAndroidAppPicker(){
        scanApps();openHomeOverlay();
        LinearLayout sheet=homeSheet("ADD TO LIBRARY",1100);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        sheet.addView(scroll,new LinearLayout.LayoutParams(-1,uy(490)));
        LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);scroll.addView(list);
        int count=0;
        for(ResolveInfo game:apps){
            String pkg=game.activityInfo.packageName;if(selectedPackages.contains(pkg))continue;count++;
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ux(18),0,ux(18),0);row.setFocusable(true);row.setClickable(true);
            ImageView icon=new ImageView(this);icon.setImageDrawable(game.loadIcon(getPackageManager()));
            row.addView(icon,new LinearLayout.LayoutParams(uy(60),uy(60)));
            TextView label=cinematicText(game.loadLabel(getPackageManager()).toString(),26,true);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.leftMargin=ux(22);
            row.addView(label,lp);TextView plus=cinematicText("+",30,false);row.addView(plus);
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,uy(84));rp.bottomMargin=uy(5);list.addView(row,rp);
            row.setBackground(v3Glass(0x17324b67,0x10151e30,0,12));
            row.setOnFocusChangeListener((v,f)->{if(f)cue(0);row.setBackground(v3Glass(f?0x865e7e9c:0x17324b67,0x10151e30,f?0xffd9e8ff:0,12));});
            row.setOnClickListener(v->{cue(1);selectedPackages.add(pkg);persistSelectedApps();
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString("focused_game",pkg).apply();
                closeHomeOverlay();showTab("HOME");});
        }
        if(count==0)homeAction(list,"No more apps","Every available app is already added",this::closeHomeOverlay);
        homeAction(sheet,"○  Back","Close library picker",this::closeHomeOverlay);
        View focus=firstFocusable(list);if(focus!=null)focus.requestFocus();
    }
    private android.app.Dialog panel(String heading,View content){
        android.app.Dialog dialog=new android.app.Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(ux(36),uy(23),ux(36),uy(20));
        body.setBackground(v3Glass(0xd147607b,0xf1142338,0x80afcee9,20));
        TextView title=cinematicText(heading,38,false);
        body.addView(title,new LinearLayout.LayoutParams(-1,uy(86)));
        body.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        TextView close=v3Action("○ Close",false);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(ux(210),uy(65));
        cp.gravity=Gravity.RIGHT;cp.topMargin=uy(19);body.addView(close,cp);
        close.setOnClickListener(v->{cue(2);dialog.dismiss();});
        dialog.setContentView(body);
        Window w=dialog.getWindow();
        if(w!=null)w.setBackgroundDrawableResource(android.R.color.transparent);
        dialog.setOnShowListener(d->{
            Window window=dialog.getWindow();
            if(window!=null){
                window.setLayout(Math.round(getResources().getDisplayMetrics().widthPixels*.70f),
                    Math.round(getResources().getDisplayMetrics().heightPixels*.87f));
                window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
        });
        return dialog;
    }

    private void immersive(){
        if(android.os.Build.VERSION.SDK_INT>=28){WindowManager.LayoutParams p=getWindow().getAttributes();p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;getWindow().setAttributes(p); }
        getWindow().setFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN,android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        getWindow().setStatusBarColor(Color.TRANSPARENT);getWindow().setNavigationBarColor(Color.TRANSPARENT);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus)immersive();}

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        homeAudio=new HomeAudio(this);
        homeAudio.setVolume(getSharedPreferences(PREFS,MODE_PRIVATE).getInt("home_ambient_volume",55));
        sounds=new android.media.SoundPool.Builder().setMaxStreams(1).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()).build();
        int[] files={R.raw.move,R.raw.confirm,R.raw.back};
        for(int i=0;i<files.length;i++)cues[i]=sounds.load(this,files[i],1);
        sounds.setOnLoadCompleteListener((pool,sampleId,status)->{
            if(status!=0)android.util.Log.w("PostlainAudio","UI sample load failed: "+sampleId);
        });
        getWindow().addOnFrameMetricsAvailableListener((window,metrics,lost)->{
            long duration=metrics.getMetric(FrameMetrics.TOTAL_DURATION);
            frames[frameCount++ % frames.length]=duration;
            long deadline=android.os.Build.VERSION.SDK_INT>=31?metrics.getMetric(FrameMetrics.DEADLINE):0;
            if(deadline>0 && duration>deadline)lateFrames++;
        },handler);
        immersive(); installAssets(); scanApps(); loadSelectedApps(); if(getPreferences(MODE_PRIVATE).getBoolean("phone_mode",false))phoneMode(true);else showWelcome();
    }

    // Original synthesized startup signature. No copyrighted console audio is used.
    private void playStartupSound(){
        // Original stereo boot chime with warm chord, stereo air and decaying tail.
        new Thread(()->{
            final int rate=32000,frames=Math.round(rate*1.45f);
            short[] pcm=new short[frames*2];
            for(int i=0;i<frames;i++){
                double t=(double)i/rate;
                double env=Math.min(1,t*17)*Math.exp(-2.7*t);
                double chord=Math.sin(2*Math.PI*146.83*t)*.36
                    +Math.sin(2*Math.PI*220*t)*.33
                    +Math.sin(2*Math.PI*293.66*t)*.23
                    +Math.sin(2*Math.PI*440*t)*.09;
                double shine=Math.sin(2*Math.PI*(650+180*t)*t)*.07*Math.exp(-8*t);
                pcm[2*i]=(short)((chord+shine)*env*10500);
                pcm[2*i+1]=(short)((chord+shine*.8+Math.sin(2*Math.PI*329.63*t+.3)*.09)*env*9500);
            }
            AudioTrack track=null;
            try{
                track=new AudioTrack.Builder().setAudioAttributes(
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setBufferSizeInBytes(pcm.length*2).setTransferMode(AudioTrack.MODE_STATIC).build();
                track.write(pcm,0,pcm.length);
                track.play();Thread.sleep(1540);
            }catch(Exception ignored){}finally{
                if(track!=null)try{track.release();}catch(Exception ignored){}
            }
        },"POSTLAIN-Boot-Chime").start();
    }

    private void showWelcome(){
        WelcomeExperience.show(this,handler,
            getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("startup_sound",true),
            this::playStartupSound,
            ()->{
                buildConsole();
                showTab("HOME");
                shell.setAlpha(1f);
                header.setAlpha(0f);header.setTranslationY(-uy(30));header.animate().alpha(1f).translationY(0).setStartDelay(480).setDuration(650).start();
                stage.animate().cancel();stage.setAlpha(0f);stage.setTranslationY(uy(22));stage.animate().alpha(1f).translationY(0).setStartDelay(550).setDuration(850).start();
                homeFooter.setAlpha(0f);homeFooter.animate().alpha(1f).setStartDelay(1150).setDuration(400).start();
            });
    }

    private final class SegmentedSpinner extends View{
        Paint p=new Paint(3);float angle=0;boolean running=true;
        SegmentedSpinner(){super(MainActivity.this);setAlpha(0f);post(new Runnable(){public void run(){if(!running)return;angle+=7;invalidate();postDelayed(this,16);}});}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,r=dp(11);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setStrokeCap(Paint.Cap.ROUND);
            for(int i=0;i<8;i++){p.setColor(Color.argb(55+i*22,150,198,244));c.drawArc(x-r,y-r,x+r,y+r,angle+i*45,24,false,p);}}
    }

    private FrameLayout shell;
    private View header, homeFooter;
    private View quickReturn;

    
    private void buildConsole(){
        shell=new FrameLayout(this);
        shell.setBackgroundColor(Color.BLACK);
        stage=new FrameLayout(this);
        shell.addView(stage,new FrameLayout.LayoutParams(-1,-1));
        FrameLayout bar=new FrameLayout(this);
        bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x8f07101d,0x2007101d,0x0007101d}));
        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.postlain_master);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams brand=new FrameLayout.LayoutParams(ux(73),uy(72),Gravity.LEFT|Gravity.CENTER_VERTICAL);
        brand.leftMargin=ux(42);
        bar.addView(logo,brand);
        TextView wordmark=cinematicText("POSTLAIN",24,false);wordmark.setLetterSpacing(.25f);wordmark.setTextColor(0xffc1ccdc);FrameLayout.LayoutParams wp=new FrameLayout.LayoutParams(ux(240),-1,Gravity.LEFT);wp.leftMargin=ux(132);wordmark.setGravity(Gravity.CENTER_VERTICAL);bar.addView(wordmark,wp);
        nav=new LinearLayout(this);
        nav.setGravity(Gravity.CENTER);
        bar.addView(nav,new FrameLayout.LayoutParams(-2,-1,Gravity.CENTER));
        TextClock clock=new TextClock(this);
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(14));
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("h:mm");
        clock.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);
        FrameLayout.LayoutParams c=new FrameLayout.LayoutParams(ux(120),-1,Gravity.RIGHT|Gravity.TOP);
        c.rightMargin=ux(44);
        bar.addView(clock,c);
        TextView hints=cinematicText("✥  Navigate       ⓧ  Select       ◯  Back       □  Options       △  Details       L1 / R1  Tabs",21,false);
        hints.setTextColor(0xffafc4d8);hints.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams hintPos=new FrameLayout.LayoutParams(-1,uy(76),Gravity.BOTTOM);
        hintPos.leftMargin=ux(92);shell.addView(hints,hintPos);homeFooter=hints;
        header=bar;
        shell.addView(bar,new FrameLayout.LayoutParams(-1,uy(105),Gravity.TOP));
        overlayHost=new FrameLayout(this);
        shell.addView(overlayHost,new FrameLayout.LayoutParams(-1,-1));
        overlayHost.setVisibility(View.GONE);
        setContentView(shell);
        immersive();
    }

    
    private void buildNav(){
        nav.removeAllViews();
        for(String n:new String[]{"HOME","LIBRARY","SYSTEM"}){
            LinearLayout entry=new LinearLayout(this);
            entry.setGravity(Gravity.CENTER);
            entry.setOrientation(LinearLayout.VERTICAL);
            entry.setPadding(ux(30),0,ux(30),0);
            TextView name=cinematicText(n,24,n.equals(tab));
            name.setTextColor(n.equals(tab)?Color.WHITE:0xffa5b2c4);
            name.setLetterSpacing(.10f);
            name.setGravity(Gravity.CENTER);
            entry.addView(name,new LinearLayout.LayoutParams(-2,0,1f));
            View underline=new View(this);
            underline.setBackgroundColor(n.equals(tab)?0xffb1d6ff:Color.TRANSPARENT);
            LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(ux(38),Math.max(1,uy(3)));
            line.bottomMargin=dp(6);
            entry.addView(underline,line);
            entry.setFocusable(true);
            entry.setClickable(true);
            entry.setContentDescription(n);
            entry.setOnFocusChangeListener((v,focused)->{
                if(focused)cue(0);
                entry.animate().alpha(focused||n.equals(tab)?1f:.75f).setDuration(130).start();
            });
            entry.setOnClickListener(v->{cue(1);showTab(n);});
            nav.addView(entry,new LinearLayout.LayoutParams(-2,-1));
        }
    }

    

    private boolean v3MotionEnabled(){
        return !getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("reduce_motion",false)
                && getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("background_motion",true);
    }
    private GradientDrawable v3Glass(int high, int low, int border,int corner){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{high,low});
        d.setCornerRadius(dp(corner));
        if(border!=0)d.setStroke(dp(1),border);
        return d;
    }
    private void v3GlassBackdrop(FrameLayout scene,boolean dark){
        GlassMotionView glass=new GlassMotionView(this);
        glass.setBaseColor(dark?0xff080d18:0xff0c1726);
        glass.setMotion(v3MotionEnabled());
        scene.addView(glass,new FrameLayout.LayoutParams(-1,-1));
    }
    private TextView v3Action(String label, boolean filled){
        TextView b=text(label,13,Color.WHITE,true);
        b.setGravity(Gravity.CENTER);
        b.setLetterSpacing(.015f);
        b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setPadding(dp(10),0,dp(10),0);
        b.setAutoSizeTextTypeUniformWithConfiguration(Math.max(1,dp(9)),Math.max(2,dp(13)),1,android.util.TypedValue.COMPLEX_UNIT_PX);
        b.setBackground(v3Glass(filled?0x9b9baebe:0x331b3249,filled?0x9b23354a:0x330a1425,
                filled?0xffc2e1fa:0x667e9ebc,30));
        b.setFocusable(true);b.setClickable(true);
        b.setOnFocusChangeListener((v,focused)->{
            if(focused)cue(0);
            v.animate().scaleX(focused?1.05f:1f).scaleY(focused?1.05f:1f).setDuration(170).start();
        });
        return b;
    }
    private void v3Toggle(LinearLayout body,String name,String desc,String key,boolean defaultValue){
        boolean active=getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean(key,defaultValue);
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ux(23),0,ux(25),0);
        row.setFocusable(true);row.setClickable(true);
        row.setBackground(v3Glass(0x0c7699bb,0x061b2c43,0,10));
        TextView label=cinematicText(name,28,false);
        row.addView(label,new LinearLayout.LayoutParams(0,-1,1f));
        FrameLayout track=new FrameLayout(this);
        track.setBackground(shape(active?0xff5b91c0:0xff3b4a61,0,26));
        row.addView(track,new LinearLayout.LayoutParams(ux(92),uy(47)));
        View dot=new View(this);dot.setBackground(shape(0xffecf6ff,0,25));
        FrameLayout.LayoutParams knob=new FrameLayout.LayoutParams(uy(36),uy(36),
            (active?Gravity.RIGHT:Gravity.LEFT)|Gravity.CENTER_VERTICAL);
        knob.leftMargin=active?0:uy(6);knob.rightMargin=active?uy(6):0;
        track.addView(dot,knob);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,uy(95));
        lp.bottomMargin=uy(6);body.addView(row,lp);
        row.setOnClickListener(v->{
            cue(1);
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean(key,!active).apply();
            if("background_motion".equals(key)||"reduce_motion".equals(key)){
                showTab("SYSTEM");
            }else{
                v3SystemRight(body,v3SystemCategory);
            }
        });
        row.setOnFocusChangeListener((v,focus)->{
            if(focus)cue(0);
            row.setBackground(v3Glass(focus?0x4b7799b6:0x0c7699bb,0x061b2c43,
                focus?0xffbedfff:0,10));
        });
    }
    private void v3Option(LinearLayout body,String title,String value,String description,Runnable action){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);row.setClickable(true);
        row.setPadding(ux(23),0,ux(22),0);
        row.setBackground(v3Glass(0x0c7699bb,0x061b2c43,0,10));
        TextView name=cinematicText(title,28,false);
        row.addView(name,new LinearLayout.LayoutParams(0,-1,1));
        TextView side=cinematicText(value,23,false);
        side.setTextColor(0xffb7d7ee);side.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        row.addView(side,new LinearLayout.LayoutParams(ux(182),-1));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,uy(94));
        lp.bottomMargin=uy(6);body.addView(row,lp);
        row.setOnClickListener(v->{cue(1);action.run();});
        row.setOnFocusChangeListener((v,focused)->{
            if(focused)cue(0);
            row.setBackground(v3Glass(focused?0x4b7799b6:0x0c7699bb,0x061b2c43,
                focused?0xffbedfff:0,10));
        });
    }
    private String v3SystemCategory="Appearance";
    private void stopGlassRecursive(View view){
        if(view instanceof GlassMotionView){((GlassMotionView)view).stop();return;}
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)stopGlassRecursive(group.getChildAt(i));
        }
    }
    private void showTab(String name){
        homeCards.clear();
        if(!name.equals(tab))cue(1);
        if(quickOpen){
            stage.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            nav.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            overlayHost.removeAllViews();quickReturn=null;
        }
        if(!"SYSTEM".equals(name))systemSection="";
        tab="CINEMA".equals(name)?"HOME":name;quickOpen=false;buildNav();
        if(homeAudio!=null)homeAudio.setAmbient("HOME".equals(name)&&getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true));
        for(int i=0;i<stage.getChildCount();i++)stopGlassRecursive(stage.getChildAt(i));
        if(cinemaTicker!=null){handler.removeCallbacks(cinemaTicker);cinemaTicker=null;}
        if(cinemaVideo!=null){cinemaVideo.stopPlayback();cinemaVideo=null;cinemaPause=null;}
        stage.animate().cancel();
        stage.setAlpha(1f);
        stage.removeAllViews();
        stage.setPadding(0,0,0,0);
        if("HOME".equals(name))home();
        else if("LIBRARY".equals(name))library();
        else system();
        overlayHost.setVisibility(View.GONE);
        stage.setAlpha(v3MotionEnabled()?0f:1f);
        if(v3MotionEnabled())stage.animate().alpha(1f).setDuration(280).start();
    }

    private static final int REQUEST_HERO_ART=4103;
    private String heroArtKey(){
        ResolveInfo a=selected!=null?selected:firstGame();
        return a==null?"":a.activityInfo.packageName;
    }
    private String heroArtUri(){
        String key=heroArtKey();if(key.isEmpty())return "";
        return getSharedPreferences(PREFS,MODE_PRIVATE).getString("hero_art_"+key,"");
    }
    private void chooseHeroArtwork(){
        if(heroArtKey().isEmpty()){showInfo("CHOOSE A GAME","Add a game to your library first, then assign its own artwork.");return;}
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);pick.setType("image/*");
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(pick,REQUEST_HERO_ART);
    }
    
    private int iconEdgeColor(android.graphics.drawable.Drawable icon){
        if(icon==null)return 0xff304356;
        if(icon instanceof android.graphics.drawable.AdaptiveIconDrawable){Drawable bg=((android.graphics.drawable.AdaptiveIconDrawable)icon).getBackground();if(bg instanceof android.graphics.drawable.ColorDrawable)return ((android.graphics.drawable.ColorDrawable)bg).getColor();}
        android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas=new android.graphics.Canvas(bitmap);
        android.graphics.Rect prior=new android.graphics.Rect(icon.getBounds());
        icon.setBounds(0,0,64,64);icon.draw(canvas);icon.setBounds(prior);
        // Pick the dominant *opaque* outer perimeter color. Transparent edge pixels
        // are deliberately ignored, not treated as a dark tint or a gradient.
        java.util.HashMap<Integer,Integer> clusters=new java.util.HashMap<>();
        for(int y=0;y<64;y++)for(int x=0;x<64;x++){
            if(x>=9&&x<55&&y>=9&&y<55)continue;
            int color=bitmap.getPixel(x,y);
            if(Color.alpha(color)<235)continue;
            int key=((Color.red(color)>>4)<<8)|((Color.green(color)>>4)<<4)|(Color.blue(color)>>4);
            clusters.put(key,clusters.getOrDefault(key,0)+1);
        }
        int winner=-1,best=0;
        for(java.util.Map.Entry<Integer,Integer> entry:clusters.entrySet()){
            if(entry.getValue()>best){winner=entry.getKey();best=entry.getValue();}
        }
        if(winner<0){bitmap.recycle();return 0xff304356;}
        long red=0,green=0,blue=0,count=0;
        for(int y=0;y<64;y++)for(int x=0;x<64;x++){
            if(x>=9&&x<55&&y>=9&&y<55)continue;
            int color=bitmap.getPixel(x,y);
            int key=((Color.red(color)>>4)<<8)|((Color.green(color)>>4)<<4)|(Color.blue(color)>>4);
            if(Color.alpha(color)>=235&&key==winner){
                red+=Color.red(color);green+=Color.green(color);blue+=Color.blue(color);count++;
            }
        }
        bitmap.recycle();
        return count>0?Color.rgb((int)(red/count),(int)(green/count),(int)(blue/count)):0xff304356;
    }
    private int ambientColor(android.graphics.drawable.Drawable icon){
        int sample=iconEdgeColor(icon);
        return Color.rgb(Math.min(29,8+Color.red(sample)/13),
            Math.min(44,14+Color.green(sample)/10),
            Math.min(63,22+Color.blue(sample)/8));
    }
    private GradientDrawable adaptiveCard(android.graphics.drawable.Drawable icon,boolean focused){
        int edge=iconEdgeColor(icon);
        int dark=Color.rgb((int)(Color.red(edge)*.38f),(int)(Color.green(edge)*.38f),(int)(Color.blue(edge)*.38f));
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{edge,edge,dark});
        g.setCornerRadius(ux(20));g.setStroke(Math.max(1,ux(1)),focused?0xffe1edff:0x26ffffff);
        return g;
    }
    // Full-HD design coordinates, scaled to the actual viewport.
    private int ux(float x){return Math.round(getResources().getDisplayMetrics().widthPixels*x/1920f);}
    private int uy(float y){return Math.round(getResources().getDisplayMetrics().heightPixels*y/1080f);}
    private TextView cinematicText(String content,float designSize,boolean medium){
        TextView v=text(content,12,Color.WHITE,false);
        float factor=Math.min(getResources().getDisplayMetrics().widthPixels/1920f,
            getResources().getDisplayMetrics().heightPixels/1080f);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.max(1,designSize*factor));
        v.setTypeface(Typeface.create(medium?"sans-serif-medium":"sans-serif-light",Typeface.NORMAL));
        v.setSingleLine(true);v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return v;
    }
    private void home(){
        final FrameLayout scene=new FrameLayout(this);
        stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        final HomeGlass base=new HomeGlass(this,v3MotionEnabled(),false);
        scene.addView(base,new FrameLayout.LayoutParams(-1,-1));
        final HomeArtworkView generatedArtwork=new HomeArtworkView(this,v3MotionEnabled());
        scene.addView(generatedArtwork,new FrameLayout.LayoutParams(-1,-1));
        final ImageView previous=new ImageView(this);previous.setScaleType(ImageView.ScaleType.CENTER_CROP);scene.addView(previous,new FrameLayout.LayoutParams(-1,-1));
        final ImageView backdrop=new ImageView(this);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        scene.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
        View shade=new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xf308101d,0xb8081427,0x0006101e}));
        scene.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        View bottom=new View(this);
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
            new int[]{0xf3060c19,0x60122036,0x000a1020}));
        scene.addView(bottom,new FrameLayout.LayoutParams(-1,-1));
        HomeGlass atmosphere=new HomeGlass(this,v3MotionEnabled(),true);scene.addView(atmosphere,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout hero=new LinearLayout(this);hero.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(ux(1000),uy(390),Gravity.TOP|Gravity.LEFT);
        hp.leftMargin=ux(125);hp.topMargin=uy(180);scene.addView(hero,hp);
        TextView tag=cinematicText("SELECTED GAME",23,false);tag.setLetterSpacing(.22f);tag.setTextColor(0xffb9cbe2);hero.addView(tag,new LinearLayout.LayoutParams(-1,uy(48)));
        TextView title=cinematicText("Your collection",64,false);title.setLetterSpacing(.06f);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hero.addView(title,new LinearLayout.LayoutParams(-1,uy(88)));
        TextView meta=cinematicText("Android",28,false);meta.setTextColor(0xffa6b6ce);hero.addView(meta,new LinearLayout.LayoutParams(-1,uy(48)));
        LinearLayout actions=new LinearLayout(this);actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,uy(105));
        ap.topMargin=uy(12);hero.addView(actions,ap);
        TextView play=v3Action("▶  Play",true);play.setId(View.generateViewId());
        actions.addView(play,new LinearLayout.LayoutParams(ux(245),uy(76)));
        TextView details=v3Action("···",false);
        LinearLayout.LayoutParams detailsLp=new LinearLayout.LayoutParams(ux(92),uy(76));
        detailsLp.leftMargin=ux(22);actions.addView(details,detailsLp);

        List<ResolveInfo> games=selectedApps();
        if(games.isEmpty()){
            play.setText("+ Add game");
            play.setOnClickListener(v->showAndroidAppPicker());
            details.setVisibility(View.GONE);
            TextView empty=cinematicText("Build your collection",34,false);
            FrameLayout.LayoutParams ep=new FrameLayout.LayoutParams(ux(1000),uy(130),Gravity.BOTTOM|Gravity.LEFT);
            ep.leftMargin=ux(125);ep.bottomMargin=uy(160);scene.addView(empty,ep);
            return;
        }

        HorizontalScrollView scrolling=new HorizontalScrollView(this);
        scrolling.setClipChildren(false);scrolling.setClipToPadding(false);
        scrolling.setHorizontalScrollBarEnabled(false);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-1,uy(365),Gravity.BOTTOM);
        sp.bottomMargin=uy(125);scene.addView(scrolling,sp);
        LinearLayout rail=new LinearLayout(this);
        rail.setGravity(Gravity.CENTER_VERTICAL);rail.setClipChildren(false);rail.setClipToPadding(false);
        rail.setPadding(ux(108),uy(30),ux(1450),uy(38));
        scrolling.addView(rail);
        ArrayList<FrameLayout> tiles=new ArrayList<>();
        ArrayList<View> focusRings=new ArrayList<>();
        ArrayList<View> reflections=new ArrayList<>();ArrayList<View> glows=new ArrayList<>();
        int slotW=ux(410),cardW=ux(380),cardH=uy(218);
        String preferred=getSharedPreferences(PREFS,MODE_PRIVATE).getString("focused_game","");
        int initial=0;
        for(int i=0;i<games.size();i++){
            ResolveInfo game=games.get(i);
            String pkg=game.activityInfo.packageName;
            if(pkg.equals(preferred))initial=i;
            final android.graphics.drawable.Drawable iconDrawable=game.loadIcon(getPackageManager());
            String art=getSharedPreferences(PREFS,MODE_PRIVATE).getString("hero_art_"+pkg,"");
            FrameLayout slot=new FrameLayout(this);slot.setClipChildren(false);slot.setClipToPadding(false);
            rail.addView(slot,new LinearLayout.LayoutParams(slotW,uy(276)));
            final int tint=iconEdgeColor(iconDrawable);
            Drawable banner=game.activityInfo.loadBanner(getPackageManager());
            if(banner==null)banner=game.activityInfo.applicationInfo.loadBanner(getPackageManager());
            final Drawable gameBanner=banner;
            final FrameLayout[] reflectedCard=new FrameLayout[1];
            View reflection=new View(this){
                final Paint mask=new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c){
                    FrameLayout source=reflectedCard[0];if(source==null||source.getWidth()==0)return;
                    int layer=c.saveLayer(0,0,getWidth(),getHeight(),null);
                    c.save();c.translate((getWidth()-source.getWidth()*1.12f)/2f,0);
                    c.scale(1.12f,-.42f);c.translate(0,-source.getHeight());source.draw(c);c.restore();
                    mask.setShader(new LinearGradient(0,0,0,getHeight(),new int[]{0x55ffffff,0x16ffffff,0x00ffffff},new float[]{0f,.45f,1f},Shader.TileMode.CLAMP));
                    mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));c.drawRect(0,0,getWidth(),getHeight(),mask);
                    mask.setXfermode(null);c.restoreToCount(layer);
                }
            };
            FrameLayout.LayoutParams rp=new FrameLayout.LayoutParams(ux(390),uy(100),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);rp.bottomMargin=-uy(48);slot.addView(reflection,rp);reflection.setAlpha(0f);reflections.add(reflection);
            FrameLayout card=new FrameLayout(this);card.setClipChildren(false);
            card.setFocusable(true);card.setFocusableInTouchMode(true);card.setClickable(true);
            card.setContentDescription(game.loadLabel(getPackageManager()));
            card.setBackground(adaptiveCard(iconDrawable,false));
            card.setClipToOutline(true);reflectedCard[0]=card;
            slot.addView(card,new FrameLayout.LayoutParams(cardW,cardH,Gravity.CENTER));

            ImageView image=new ImageView(this);
            {
                image.setImageDrawable(iconDrawable);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(cardW/3,cardW/3,Gravity.LEFT|Gravity.CENTER_VERTICAL);ip.leftMargin=ux(11);card.addView(image,ip);
                TextView name=cinematicText(game.loadLabel(getPackageManager()).toString(),28,false);name.setTextColor(Color.luminance(tint)>.42?0xff172033:Color.WHITE);name.setSingleLine(false);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);FrameLayout.LayoutParams np=new FrameLayout.LayoutParams(cardW*5/9,-1,Gravity.RIGHT);np.rightMargin=ux(14);name.setGravity(Gravity.CENTER_VERTICAL);card.addView(name,np);
            }/* Android apps retain their icon even when hero artwork is available. */
            if(false){
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setClipToOutline(true);
                card.addView(image,new FrameLayout.LayoutParams(-1,-1));
                if(art.isEmpty())image.setImageDrawable(gameBanner);
                else loadCover(image,art,cardW*2,false);
                View coverShade=new View(this);
                coverShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xaa07101c,0x0007101c}));
                card.addView(coverShade,new FrameLayout.LayoutParams(-1,-1));
                TextView coverTitle=cinematicText(game.loadLabel(getPackageManager()).toString(),26,true);
                coverTitle.setGravity(Gravity.BOTTOM);coverTitle.setPadding(ux(16),0,ux(12),uy(14));
                card.addView(coverTitle,new FrameLayout.LayoutParams(-1,-1));
            }
            View focusRing=new View(this){
                final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c){
                    float w=getWidth(),h=getHeight(),radius=ux(23);
                    int red=Math.max(115,Color.red(tint)),green=Math.max(135,Color.green(tint)),blue=Math.max(165,Color.blue(tint));
                    p.setStyle(Paint.Style.STROKE);
                    for(int k=8;k>=1;k--){
                        p.setStrokeWidth(Math.max(1,ux(k*2)));
                        p.setColor(Color.argb(9+(9-k)*3,red,green,blue));
                        c.drawRoundRect(ux(5),uy(5),w-ux(5),h-uy(5),radius,radius,p);
                    }
                    p.setStrokeWidth(Math.max(1,ux(2)));
                    p.setColor(0xffdfedff);
                    c.drawRoundRect(ux(4),uy(4),w-ux(4),h-uy(4),radius,radius,p);
                    p.setStyle(Paint.Style.FILL);
                    p.setShader(new LinearGradient(0,0,w,0,
                        new int[]{0x00ffffff,0xffeaf7ff,0x00ffffff},null,Shader.TileMode.CLAMP));
                    c.drawRect(w*.20f,0,w*.80f,Math.max(1,uy(3)),p);
                    c.drawRect(w*.20f,h-Math.max(1,uy(3)),w*.80f,h,p);
                    p.setShader(null);
                }
            };focusRing.setVisibility(View.INVISIBLE);
            slot.addView(focusRing,new FrameLayout.LayoutParams(cardW+ux(16),cardH+uy(16),Gravity.CENTER));
            View glow=new View(this){final Paint p=new Paint(3);@Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight();p.setShader(new RadialGradient(w*.5f,h*.78f,w*.55f,new int[]{0x777b91ff,0x227b91ff,0x007b91ff},null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);}};
            slot.addView(glow,0,new FrameLayout.LayoutParams(-1,-1));glow.setAlpha(0f);glows.add(glow);
            card.setId(View.generateViewId());tiles.add(card);focusRings.add(focusRing);card.setNextFocusUpId(play.getId());
            card.setOnFocusChangeListener((view,focused)->{
                if(!focused)return;
                cue(0);selected=game;
                base.setAccent(ambientColor(iconDrawable));atmosphere.setAccent(ambientColor(iconDrawable));
                generatedArtwork.setGame(iconDrawable,tint,false);
                title.setText(game.loadLabel(getPackageManager()));
                meta.setText("ANDROID  ·  "+(isGame(game)?"GAME":"APPLICATION"));
                if(v3MotionEnabled()){for(int k=0;k<hero.getChildCount();k++){View child=hero.getChildAt(k);child.animate().cancel();child.setAlpha(.25f);child.setTranslationX(-ux(18));child.animate().alpha(1f).translationX(0).setStartDelay(k*40L).setDuration(340).start();}}
                play.setOnClickListener(v->launch(game));
                details.setOnClickListener(v->showHomeOptions(game));
                for(int j=0;j<tiles.size();j++){
                    FrameLayout target=tiles.get(j);
                    boolean active=target==card;glows.get(j).animate().alpha(active?1f:0f).setDuration(v3MotionEnabled()?300:0).start();
                    focusRings.get(j).setVisibility(active?View.VISIBLE:View.INVISIBLE);focusRings.get(j).setScaleX(active?1.10f:1f);focusRings.get(j).setScaleY(active?1.10f:1f);reflections.get(j).invalidate();reflections.get(j).animate().alpha(active?.55f:0f).setDuration(v3MotionEnabled()?300:0).start();
                    target.animate().cancel();
                    target.setElevation(active?ux(22):0);target.setTranslationZ(active?ux(8):0);target.animate().alpha(active?1f:.88f).scaleX(active?1.10f:1f).scaleY(active?1.10f:1f)
                        .setDuration(v3MotionEnabled()?250:0)
                        .setInterpolator(new android.view.animation.PathInterpolator(.22f,1f,.36f,1f)).start();
                }
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString("focused_game",pkg).apply();
                backdrop.animate().cancel();previous.animate().cancel();
                if(art.isEmpty()&&gameBanner!=null){
                    previous.setImageDrawable(backdrop.getDrawable());previous.setAlpha(backdrop.getAlpha());
                    backdrop.setTag(null);backdrop.setImageDrawable(gameBanner);backdrop.setAlpha(0f);
                    backdrop.animate().alpha(1f).setDuration(v3MotionEnabled()?350:0).start();
                    previous.animate().alpha(0f).setDuration(v3MotionEnabled()?350:0).start();
                }else if(art.isEmpty()){
                    backdrop.setTag("");backdrop.animate().alpha(0f).setDuration(v3MotionEnabled()?350:0).withEndAction(()->{if("".equals(backdrop.getTag()))backdrop.setImageDrawable(null);}).start();
                    previous.animate().alpha(0f).setDuration(v3MotionEnabled()?350:0).start();
                }else{
                    loadHomeArtwork(backdrop,previous,art);
                }
                scrolling.post(()->scrolling.smoothScrollTo(Math.max(0,slot.getLeft()-(scrolling.getWidth()-slot.getWidth())/2),0));
            });
            card.setOnClickListener(v->{if(selected==game)launch(game);else card.requestFocus();});
            card.setOnLongClickListener(v->{selected=game;showGameDetails(game);return true;});
            homeCards.add(card);
        }
        for(int j=0;j<tiles.size();j++){View card=tiles.get(j);card.setNextFocusLeftId(tiles.get(Math.max(0,j-1)).getId());card.setNextFocusRightId(tiles.get(Math.min(tiles.size()-1,j+1)).getId());}
        if(!tiles.isEmpty())play.setNextFocusDownId(tiles.get(initial).getId());
        final int chosen=initial;
        scrolling.post(()->{
            if(chosen<tiles.size())tiles.get(chosen).requestFocus();
        });
    }

    private final android.util.LruCache<String,Bitmap> images=new android.util.LruCache<String,Bitmap>(16*1024*1024){
        @Override protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}
    };
    private final java.util.concurrent.ExecutorService artworkWorker =
            java.util.concurrent.Executors.newFixedThreadPool(2);

    private void loadHomeArtwork(ImageView target,ImageView previous,String source){
        Object token=new Object();target.setTag(token);
        java.util.function.Consumer<Bitmap> display=bitmap->{
            if(target.getTag()!=token||!target.isAttachedToWindow()||isDestroyed())return;
            target.animate().cancel();previous.animate().cancel();
            previous.setImageDrawable(target.getDrawable());previous.setAlpha(target.getAlpha());
            target.setImageBitmap(bitmap);target.setAlpha(0f);
            long duration=v3MotionEnabled()?350:0;
            target.animate().alpha(1f).setDuration(duration).start();
            previous.animate().alpha(0f).setDuration(duration).withEndAction(()->{if(target.getTag()==token)previous.setImageDrawable(null);}).start();
        };
        String key=source+"@1920";Bitmap cached=images.get(key);
        if(cached!=null){target.post(()->display.accept(cached));return;}
        artworkWorker.execute(()->{
            try{
                android.net.Uri uri=android.net.Uri.parse(source);
                BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
                try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}
                o.inJustDecodeBounds=false;o.inSampleSize=1;
                while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>1920)o.inSampleSize*=2;
                Bitmap b;try(InputStream in=getContentResolver().openInputStream(uri)){b=BitmapFactory.decodeStream(in,null,o);}
                if(b!=null){images.put(key,b);runOnUiThread(()->display.accept(b));}
            }catch(IOException|RuntimeException e){android.util.Log.w("Postlain","Home artwork unavailable",e);}
        });
    }

    private void loadCover(ImageView target, String source, int width, boolean fade) {
        target.setTag(source);
        String cacheKey=source+"@"+width;
        Bitmap cached=images.get(cacheKey);
        if(cached!=null){target.setScaleType(ImageView.ScaleType.CENTER_CROP);target.setImageBitmap(cached);target.animate().cancel();if(fade){target.setAlpha(0f);target.animate().alpha(1f).setDuration(v3MotionEnabled()?480:0).start();}else target.setAlpha(1f);return;}
        artworkWorker.execute(() -> {
            android.net.Uri uri = android.net.Uri.parse(source);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try {
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    BitmapFactory.decodeStream(input, null, options);
                }
                options.inJustDecodeBounds = false;
                options.inSampleSize = 1;
                while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > width * 2)
                    options.inSampleSize *= 2;
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    Bitmap bitmap = BitmapFactory.decodeStream(input, null, options);
                    if (bitmap == null) return;
                    images.put(cacheKey,bitmap);
                    runOnUiThread(() -> {
                        if (!source.equals(target.getTag()) || isDestroyed()) return;
                        target.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        target.setImageBitmap(bitmap);
                        if (fade) {
                            target.setAlpha(0f);
                            target.animate().alpha(1f).setDuration(v3MotionEnabled()?480:0).start();
                        }
                    });
                }
            } catch (IOException | RuntimeException unavailable) {
                android.util.Log.w("Postlain", "Artwork unavailable", unavailable);
            }
        });
    }

    @Override protected void onPause(){if(homeAudio!=null)homeAudio.setAmbient(false);super.onPause();}
    @Override protected void onResume(){super.onResume();if(homeAudio!=null&&stage!=null&&"HOME".equals(tab)&&getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true))homeAudio.setAmbient(true);}
    @Override protected void onDestroy() {
        if(homeAudio!=null)homeAudio.close();
        WelcomeExperience.cancel();
        handler.removeCallbacksAndMessages(null);
        if(sounds!=null)sounds.release();
        artworkWorker.shutdownNow();
        cinemaWorker.shutdownNow();
        super.onDestroy();
    }

    private TextView heroAction(String label,boolean primary){
        TextView v=text(label,12,primary?Color.WHITE:TEXT,true);
        v.setMinHeight(dp(34));
        v.setGravity(Gravity.CENTER);v.setPadding(dp(20),0,dp(20),0);
        v.setBackground(shape(primary?Color.rgb(35,105,170):0xB51A2635,
            primary?Color.rgb(135,194,242):Color.rgb(104,125,151),4));
        v.setFocusable(true);v.setClickable(true);
        v.setOnFocusChangeListener((view,focused)->{
            view.animate().scaleX(focused?1.045f:1f).scaleY(focused?1.045f:1f)
                .setDuration(130).start();
            view.setBackground(shape(focused?Color.rgb(43,119,188):
                (primary?Color.rgb(35,105,170):0xB51A2635),
                focused?Color.WHITE:(primary?Color.rgb(135,194,242):Color.rgb(104,125,151)),4));
        });
        return v;
    }

    private void showHomeOptions(ResolveInfo game){
        if(game==null)return;selected=game;openHomeOverlay();
        LinearLayout sheet=homeSheet(game.loadLabel(getPackageManager()).toString(),820);
        homeAction(sheet,"▶  Play","Launch this Android title",()->{closeHomeOverlay();launch(game);});
        homeAction(sheet,"▣  Change artwork","Choose a local image",()->{closeHomeOverlay();chooseHeroArtwork();});
        homeAction(sheet,"◇  Game Hub","Details and library management",()->{closeHomeOverlay();showGameDetails(game);});
        homeAction(sheet,"○  Back","Close options",this::closeHomeOverlay);
        View first=firstFocusable(sheet);if(first!=null)first.requestFocus();
    }
    private void openHomeOverlay(){
        if(quickOpen)closeHomeOverlay();
        quickReturn=getCurrentFocus();quickOpen=true;
        stage.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        nav.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        overlayHost.removeAllViews();overlayHost.setVisibility(View.VISIBLE);
        View dim=new View(this);dim.setBackgroundColor(0xba050a16);
        overlayHost.addView(dim,new FrameLayout.LayoutParams(-1,-1));
        dim.setOnClickListener(v->closeHomeOverlay());
    }
    private void closeHomeOverlay(){
        if(!quickOpen)return;
        overlayHost.removeAllViews();overlayHost.setVisibility(View.GONE);quickOpen=false;
        stage.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        nav.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if(quickReturn!=null&&quickReturn.isAttachedToWindow())quickReturn.requestFocus();
        quickReturn=null;
    }
    private LinearLayout homeSheet(String title,int w){
        LinearLayout sheet=new LinearLayout(this);sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(ux(40),uy(20),ux(40),uy(24));
        sheet.setBackground(v3Glass(0xec3c5371,0xf80c1729,0x8898bce5,24));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(ux(w),-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin=uy(80);overlayHost.addView(sheet,lp);
        TextView heading=cinematicText(title,32,true);
        sheet.addView(heading,new LinearLayout.LayoutParams(-1,uy(73)));
        sheet.setTranslationY(uy(400));sheet.animate().translationY(0).setDuration(v3MotionEnabled()?380:0).start();
        return sheet;
    }
    private void homeAction(LinearLayout parent,String title,String subtitle,Runnable action){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(ux(17),0,ux(12),0);
        row.setBackground(v3Glass(0x19384b69,0x17121c30,0,11));
        TextView label=cinematicText(title,26,true);row.addView(label,new LinearLayout.LayoutParams(-1,uy(38)));
        TextView detail=cinematicText(subtitle,19,false);detail.setTextColor(0xffb0c3da);
        row.addView(detail,new LinearLayout.LayoutParams(-1,uy(30)));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,uy(80));lp.bottomMargin=uy(6);parent.addView(row,lp);
        row.setFocusable(true);row.setClickable(true);
        row.setOnClickListener(v->{cue(1);action.run();});
        row.setOnFocusChangeListener((v,f)->{if(f)cue(0);row.setBackground(v3Glass(f?0x9c607ba3:0x19384b69,0x17121c30,f?0xffd5eaff:0,11));});
    }
    private void showGameDetails(ResolveInfo game){
        if(game==null)return;selected=game;openHomeOverlay();
        LinearLayout sheet=homeSheet("GAME HUB",1080);
        LinearLayout titleRow=new LinearLayout(this);titleRow.setGravity(Gravity.CENTER_VERTICAL);
        sheet.addView(titleRow,new LinearLayout.LayoutParams(-1,uy(98)));
        ImageView icon=new ImageView(this);icon.setImageDrawable(game.loadIcon(getPackageManager()));
        titleRow.addView(icon,new LinearLayout.LayoutParams(uy(72),uy(72)));
        LinearLayout labels=new LinearLayout(this);labels.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams labelLp=new LinearLayout.LayoutParams(0,-1,1);labelLp.leftMargin=ux(20);
        titleRow.addView(labels,labelLp);
        TextView title=cinematicText(game.loadLabel(getPackageManager()).toString(),31,true);
        labels.addView(title,new LinearLayout.LayoutParams(-1,uy(50)));
        long last=getPreferences(MODE_PRIVATE).getLong("played_"+game.activityInfo.packageName,0);
        String recent=last==0?"Never launched through POSTLAIN":
            ("Last opened "+new java.text.SimpleDateFormat("dd MMM yyyy",java.util.Locale.getDefault()).format(new java.util.Date(last)));
        TextView time=cinematicText(recent,19,false);time.setTextColor(0xffabc4dc);
        labels.addView(time,new LinearLayout.LayoutParams(-1,uy(30)));
        homeAction(sheet,"▶  Play","Start this installed application",()->{closeHomeOverlay();launch(game);});
        homeAction(sheet,"▣  Artwork","Import a local cinematic image",()->{closeHomeOverlay();chooseHeroArtwork();});
        homeAction(sheet,"◇  Graphics and performance","Open real device diagnostics and limitations",()->{closeHomeOverlay();openSystemSection("GAME BOOSTER");});
        homeAction(sheet,"−  Remove from Library","Does not uninstall the application",()->{
            String pkg=game.activityInfo.packageName;selectedPackages.remove(pkg);persistSelectedApps();
            if(pkg.equals(getSharedPreferences(PREFS,MODE_PRIVATE).getString("focused_game","")))
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().remove("focused_game").apply();
            selected=null;closeHomeOverlay();showTab(tab);
        });
        homeAction(sheet,"○  Back","Return to the collection",this::closeHomeOverlay);
        View first=firstFocusable(sheet);if(first!=null)first.requestFocus();
    }
    private void launch(ResolveInfo a){
        try{Intent i=new Intent(Intent.ACTION_MAIN);i.addCategory(Intent.CATEGORY_LAUNCHER);i.setClassName(a.activityInfo.packageName,a.activityInfo.name);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);cue(1);startActivity(i);getPreferences(MODE_PRIVATE).edit().putLong("played_"+a.activityInfo.packageName,System.currentTimeMillis()).apply();}catch(android.content.ActivityNotFoundException | SecurityException unavailable){Toast.makeText(this,"Game unavailable",Toast.LENGTH_SHORT).show();scanApps();loadSelectedApps();showTab("HOME");}
    }

    private android.media.SoundPool sounds;
    private HomeAudio homeAudio;
    private final int[] cues=new int[3];
    private long lastMove;
    private void cue(int index) {
        if(homeAudio!=null && "HOME".equals(tab) && getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true) && homeAudio.cue(index))return;
        if(sounds==null || !getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true))return;
        long now=android.os.SystemClock.uptimeMillis();
        if(index==0 && now-lastMove<90)return;
        if(index==0)lastMove=now;
        if(index<0||index>=cues.length||cues[index]==0)return;
        sounds.play(cues[index],.60f,.60f,1,0,1f);
    }
    private String search = "";
    
    private void library(){
        FrameLayout scene=new FrameLayout(this);
        stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        v3GlassBackdrop(scene,true);
        ImageView libraryArt=new ImageView(this);libraryArt.setScaleType(ImageView.ScaleType.CENTER_CROP);scene.addView(libraryArt,new FrameLayout.LayoutParams(-1,-1));
        View libraryShade=new View(this);libraryShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xe4071020,0xbf0b1425,0x790b1628}));scene.addView(libraryShade,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(ux(92),uy(118),ux(92),uy(94));
        scene.addView(page,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(header,new LinearLayout.LayoutParams(-1,uy(103)));
        TextView heading=cinematicText("Library",51,false);
        header.addView(heading,new LinearLayout.LayoutParams(0,-1,1));
        List<ResolveInfo> games=selectedApps();
        TextView count=cinematicText(games.size()+" titles",24,false);
        count.setTextColor(0xffb6c8db);header.addView(count);
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams filters=new LinearLayout.LayoutParams(-1,uy(105));
        filters.bottomMargin=uy(21);page.addView(controls,filters);
        TextView all=v3Action("All games",false),recent=v3Action("Recent",false);
        TextView searchButton=v3Action("Search",false),add=v3Action("+ Add game",true);
        TextView remove=v3Action("− Remove",false);
        TextView[] actions={all,recent,searchButton,add,remove};
        int[] widths={210,190,196,255,220};
        remove.setOnClickListener(v->{if(selected!=null&&selectedPackages.contains(selected.activityInfo.packageName))showGameDetails(selected);else showInfo("Remove game","Select a game first.");});
        for(int i=0;i<actions.length;i++){
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ux(widths[i]),uy(65));
            lp.rightMargin=ux(17);controls.addView(actions[i],lp);
        }
        all.setOnClickListener(v->{filter="NAME";search="";showTab("LIBRARY");});
        recent.setOnClickListener(v->{filter="RECENT";showTab("LIBRARY");});
        searchButton.setOnClickListener(v->{
            EditText query=new EditText(this);query.setTextColor(Color.WHITE);
            query.setSingleLine(true);query.setText(search);query.setHint("Search titles");
            LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);
            form.addView(query,new LinearLayout.LayoutParams(-1,dp(55)));
            android.app.Dialog d=panel("Search library",form);
            TextView submit=v3Action("Search",true);
            form.addView(submit,new LinearLayout.LayoutParams(-1,dp(52)));
            submit.setOnClickListener(button->{search=query.getText().toString().trim();d.dismiss();showTab("LIBRARY");});
            d.show();
        });
        add.setOnClickListener(v->showAndroidAppPicker());
        if("RECENT".equals(filter))games.sort(Comparator.comparingLong(
            (ResolveInfo g)->getPreferences(MODE_PRIVATE).getLong("played_"+g.activityInfo.packageName,0)).reversed());
        games.removeIf(g->!g.loadLabel(getPackageManager()).toString().toLowerCase(Locale.ROOT)
            .contains(search.toLowerCase(Locale.ROOT)));
        if(games.isEmpty()){
            TextView empty=cinematicText(search.isEmpty()?"Your library is empty. Add a game to begin.":"No matching games",30,false);
            empty.setGravity(Gravity.CENTER);page.addView(empty,new LinearLayout.LayoutParams(-1,0,1));return;
        }
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);scroll.setClipChildren(false);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        GridLayout grid=new GridLayout(this);grid.setColumnCount(4);grid.setClipChildren(false);
        grid.setClipToPadding(false);scroll.addView(grid);
        int available=getResources().getDisplayMetrics().widthPixels-ux(184);
        int cellW=(available-ux(24)*4)/4;
        int cardH=Math.round(cellW*.47f);
        for(ResolveInfo game:games){
            String pkg=game.activityInfo.packageName;
            String name=game.loadLabel(getPackageManager()).toString();
            LinearLayout cell=new LinearLayout(this);cell.setOrientation(LinearLayout.VERTICAL);
            cell.setFocusable(true);cell.setFocusableInTouchMode(true);cell.setClickable(true);
            GridLayout.LayoutParams gp=new GridLayout.LayoutParams();
            gp.width=cellW;gp.height=cardH+uy(35);gp.setMargins(ux(12),uy(12),ux(12),uy(13));
            grid.addView(cell,gp);
            FrameLayout card=new FrameLayout(this);card.setClipChildren(false);
            android.graphics.drawable.Drawable appIcon=game.loadIcon(getPackageManager());
            card.setBackground(adaptiveCard(appIcon,false));
            card.setClipToOutline(true);
            cell.addView(card,new LinearLayout.LayoutParams(-1,cardH));
            String art=getSharedPreferences(PREFS,MODE_PRIVATE).getString("hero_art_"+pkg,"");
            ImageView image=new ImageView(this);
            // Art is a subtle backdrop. The actual installed application's icon remains visible.
            if(!art.isEmpty()){
                ImageView cover=new ImageView(this);
                cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
                card.addView(cover,new FrameLayout.LayoutParams(-1,-1));
                cover.setAlpha(.42f);
                loadCover(cover,art,cellW*2,false);
                View scrim=new View(this);
                scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0xc7152038,0x65152236,0x9c0c1427}));
                card.addView(scrim,new FrameLayout.LayoutParams(-1,-1));
            }
            image.setImageDrawable(appIcon);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(cellW/3,cellW/3,Gravity.LEFT|Gravity.CENTER_VERTICAL);
            ip.leftMargin=ux(14);card.addView(image,ip);
            TextView label=cinematicText(name,25,true);
            label.setSingleLine(false);label.setMaxLines(2);label.setGravity(Gravity.CENTER_VERTICAL);
            label.setTextColor(Color.luminance(iconEdgeColor(appIcon))>.42?0xff132033:Color.WHITE);
            FrameLayout.LayoutParams titlePos=new FrameLayout.LayoutParams(cellW*5/9,-1,Gravity.RIGHT|Gravity.CENTER_VERTICAL);
            titlePos.rightMargin=ux(14);card.addView(label,titlePos);
            TextView platform=cinematicText(isGame(game)?"Android game":"Android app",17,false);
            platform.setTextColor(0xff9cb5ce);
            cell.addView(platform,new LinearLayout.LayoutParams(-1,uy(35)));
            cell.setOnClickListener(v->{selected=game;showGameDetails(game);});
            cell.setOnLongClickListener(v->{selected=game;showGameDetails(game);return true;});
            cell.setOnFocusChangeListener((v,focus)->{
                if(focus){cue(0);selected=game;((GlassMotionView)scene.getChildAt(0)).setBaseColor(ambientColor(appIcon));libraryArt.animate().cancel();if(art.isEmpty()){libraryArt.setTag("");libraryArt.setImageDrawable(null);}else{libraryArt.setAlpha(0f);loadCover(libraryArt,art,1920,true);}}
                card.setBackground(adaptiveCard(appIcon,focus));
                cell.animate().scaleX(focus?1.055f:1f).scaleY(focus?1.055f:1f)
                    .setDuration(v3MotionEnabled()?220:0).start();
            });
        }
    }

    private static final int REQUEST_MEDIA_TREE=4102;
    private final java.util.concurrent.ExecutorService cinemaWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private void cinema(){
        FrameLayout scene=new FrameLayout(this);stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        v3GlassBackdrop(scene,true);
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(ux(92),uy(118),ux(92),uy(100));scene.addView(page,new FrameLayout.LayoutParams(-1,-1));
        TextView heading=cinematicText("Cinema",52,false);
        page.addView(heading,new LinearLayout.LayoutParams(-1,uy(100)));
        LinearLayout commands=new LinearLayout(this);commands.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(commands,new LinearLayout.LayoutParams(-1,uy(90)));
        TextView add=v3Action("+ Add media folder",true);
        commands.addView(add,new LinearLayout.LayoutParams(ux(350),uy(72)));
        add.setOnClickListener(v->openMediaFolderPicker());
        TextView sources=v3Action("Manage folders",false);
        LinearLayout.LayoutParams mlp=new LinearLayout.LayoutParams(ux(290),uy(72));mlp.leftMargin=ux(25);
        commands.addView(sources,mlp);sources.setOnClickListener(v->showMediaSources());
        FrameLayout content=new FrameLayout(this);page.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        TextView status=cinematicText("Scanning your collection…",30,false);
        status.setGravity(Gravity.CENTER);content.addView(status,new FrameLayout.LayoutParams(-1,-1));
        Set<String> folders=getMediaSources();
        cinemaWorker.execute(()->{
            ArrayList<android.net.Uri> videos=new ArrayList<>();
            for(String source:folders){try{collectVideos(android.net.Uri.parse(source),videos,0);}catch(Exception ignored){}}
            runOnUiThread(()->{
                if(!scene.isAttachedToWindow()||isFinishing()||isDestroyed())return;
                if(videos.isEmpty()){status.setText("Add a folder to watch your movies and series.");return;}
                content.removeAllViews();
                ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
                content.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
                GridLayout gallery=new GridLayout(this);gallery.setColumnCount(4);scroll.addView(gallery);
                int cell=(getResources().getDisplayMetrics().widthPixels-ux(184))/4-ux(24);
                for(android.net.Uri uri:videos){
                    LinearLayout wrapper=new LinearLayout(this);wrapper.setOrientation(LinearLayout.VERTICAL);
                    GridLayout.LayoutParams gl=new GridLayout.LayoutParams();gl.width=cell;gl.height=uy(280);
                    gl.setMargins(ux(12),uy(10),ux(12),uy(10));gallery.addView(wrapper,gl);
                    FrameLayout poster=new FrameLayout(this);poster.setBackground(v3Glass(0x8e31465f,0x9e142437,0x556c93bc,16));
                    wrapper.addView(poster,new LinearLayout.LayoutParams(-1,0,1));
                    ImageView preview=new ImageView(this);preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    poster.addView(preview,new FrameLayout.LayoutParams(-1,-1));
                    TextView film=cinematicText("▶",44,false);film.setGravity(Gravity.CENTER);
                    poster.addView(film,new FrameLayout.LayoutParams(-1,-1));
                    TextView label=cinematicText(mediaName(uri),25,false);
                    wrapper.addView(label,new LinearLayout.LayoutParams(-1,uy(48)));
                    wrapper.setFocusable(true);wrapper.setClickable(true);wrapper.setOnClickListener(v->playMedia(uri));
                    wrapper.setOnFocusChangeListener((v,focused)->{if(focused)cue(0);poster.setBackground(v3Glass(focused?0xff6386a9:0x8e31465f,0x9e142437,focused?0xffc6e7ff:0x556c93bc,16));wrapper.animate().scaleX(focused?1.04f:1).scaleY(focused?1.04f:1).setDuration(200).start();});
                    cinemaWorker.execute(()->{
                        if(android.os.Build.VERSION.SDK_INT<29)return;
                        try{
                            Bitmap thumb=getContentResolver().loadThumbnail(uri,new android.util.Size(480,270),null);
                            runOnUiThread(()->{if(preview.isAttachedToWindow())preview.setImageBitmap(thumb);});
                        }catch(Exception ignored){}
                    });
                }
            });
        });
    }
    private void collectVideos(android.net.Uri folder,List<android.net.Uri> result,int depth){
        if(depth>5||result.size()>=400)return;
        androidx.documentfile.provider.DocumentFile parent=androidx.documentfile.provider.DocumentFile.fromTreeUri(this,folder);
        if(parent==null)return;
        collectVideosRecursive(parent,result,0);
    }
    private void collectVideosRecursive(androidx.documentfile.provider.DocumentFile parent,List<android.net.Uri> result,int depth){
        if(depth>5||result.size()>=400)return;
        for(androidx.documentfile.provider.DocumentFile file:parent.listFiles()){
            if(result.size()>=400)break;
            if(file.isDirectory())collectVideosRecursive(file,result,depth+1);
            else if(file.isFile()){
                String mime=file.getType();String name=file.getName();
                if((mime!=null&&mime.startsWith("video/"))||(name!=null&&name.toLowerCase(Locale.ROOT).matches(".*[.](mp4|mkv|webm|avi|mov|m4v)")))result.add(file.getUri());
            }
        }
    }
    private String mediaName(android.net.Uri uri){
        String text=uri.getLastPathSegment();if(text==null)return "Video";
        int slash=text.lastIndexOf('/');return slash>=0?text.substring(slash+1):text;
    }
    private android.widget.VideoView cinemaVideo;
    private Runnable cinemaTicker;
    private TextView cinemaPause;
    private void cinemaTogglePlayback(){
        if(cinemaVideo==null)return;
        if(cinemaVideo.isPlaying()){cinemaVideo.pause();if(cinemaPause!=null)cinemaPause.setText("▶ Play");}
        else{cinemaVideo.start();if(cinemaPause!=null)cinemaPause.setText("Ⅱ Pause");}
        cue(1);
    }
    private void cinemaSeek(int offsetMs){
        if(cinemaVideo==null)return;
        int duration=cinemaVideo.getDuration();
        int target=cinemaVideo.getCurrentPosition()+offsetMs;
        if(duration>0)target=Math.min(duration,target);
        cinemaVideo.seekTo(Math.max(0,target));cue(0);
    }
    private String videoTime(int ms){
        int seconds=Math.max(0,ms/1000);
        return String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
    }
    private void playMedia(android.net.Uri uri){
        cue(1);
        FrameLayout player=new FrameLayout(this);player.setBackgroundColor(0xff02050b);
        VideoView video=new VideoView(this);cinemaVideo=video;
        player.addView(video,new FrameLayout.LayoutParams(-1,-1));
        View dim=new View(this);
        dim.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
            new int[]{0xd5020b16,0x00020b16}));
        FrameLayout.LayoutParams dimLp=new FrameLayout.LayoutParams(-1,uy(260),Gravity.BOTTOM);
        player.addView(dim,dimLp);
        TextView back=v3Action("○ Back",false);
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(ux(210),uy(69),Gravity.TOP|Gravity.LEFT);
        bp.leftMargin=ux(62);bp.topMargin=uy(43);player.addView(back,bp);
        back.setOnClickListener(v->showTab("CINEMA"));
        LinearLayout controls=new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(ux(16),0,ux(16),0);
        controls.setBackground(v3Glass(0x70556f8b,0x98212e42,0x5596b0cc,18));
        FrameLayout.LayoutParams controlsLp=new FrameLayout.LayoutParams(ux(1080),uy(110),
            Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        controlsLp.bottomMargin=uy(103);player.addView(controls,controlsLp);
        TextView reverse=v3Action("−10s",false);
        cinemaPause=v3Action("Ⅱ Pause",true);
        TextView forward=v3Action("+10s",false);
        LinearLayout.LayoutParams keySize=new LinearLayout.LayoutParams(ux(175),uy(70));
        controls.addView(reverse,keySize);
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(ux(185),uy(70));
        pp.leftMargin=ux(12);controls.addView(cinemaPause,pp);
        LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(ux(175),uy(70));
        fp.leftMargin=ux(12);controls.addView(forward,fp);
        reverse.setOnClickListener(v->cinemaSeek(-10000));
        forward.setOnClickListener(v->cinemaSeek(10000));
        cinemaPause.setOnClickListener(v->cinemaTogglePlayback());
        TextView time=cinematicText("0:00 / 0:00",25,false);
        time.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        controls.addView(time,new LinearLayout.LayoutParams(0,-1,1f));
        for(int i=0;i<stage.getChildCount();i++)stopGlassRecursive(stage.getChildAt(i));
        stage.animate().cancel();stage.setAlpha(1f);stage.removeAllViews();
        stage.addView(player,new FrameLayout.LayoutParams(-1,-1));
        if(cinemaTicker!=null)handler.removeCallbacks(cinemaTicker);
        cinemaTicker=new Runnable(){
            @Override public void run(){
                if(cinemaVideo!=video||isFinishing()||isDestroyed())return;
                time.setText(videoTime(video.getCurrentPosition())+" / "+videoTime(video.getDuration()));
                handler.postDelayed(this,750);
            }
        };
        handler.post(cinemaTicker);
        try{
            video.setOnPreparedListener(mp->{mp.setLooping(false);video.start();cinemaPause.setText("Ⅱ Pause");});
            video.setOnCompletionListener(mp->cinemaPause.setText("▶ Replay"));
            video.setOnErrorListener((mp,what,extra)->{
                showInfo("Cinema","The selected video could not be decoded on this device.");
                return true;
            });
            video.setVideoURI(uri);
            cinemaPause.requestFocus();
        }catch(Exception unavailable){
            showTab("CINEMA");
            showInfo("Cinema","Unable to open this video.");
        }
    }
    private Set<String> getMediaSources(){
        return new LinkedHashSet<>(getSharedPreferences(PREFS,MODE_PRIVATE).getStringSet("media_tree_uris",Collections.emptySet()));
    }
    private void openMediaFolderPicker(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(intent,REQUEST_MEDIA_TREE);}catch(Exception e){android.widget.Toast.makeText(this,"Folder picker unavailable",android.widget.Toast.LENGTH_SHORT).show();}
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==REQUEST_HERO_ART&&resultCode==RESULT_OK&&data!=null&&data.getData()!=null){
            android.net.Uri uri=data.getData();
            try{getContentResolver().takePersistableUriPermission(uri,data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
            String key=heroArtKey();
            if(!key.isEmpty())getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString("hero_art_"+key,uri.toString()).apply();
            showTab("HOME");return;
        }
        if(requestCode==REQUEST_MEDIA_TREE&&resultCode==RESULT_OK&&data!=null&&data.getData()!=null){
            android.net.Uri uri=data.getData();
            final int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try{getContentResolver().takePersistableUriPermission(uri,flags);}catch(Exception ignored){}
            Set<String> sources=getMediaSources();sources.add(uri.toString());
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putStringSet("media_tree_uris",sources).apply();
            showTab("CINEMA");
        }
    }
    private void phoneMode(boolean phone) {
        getPreferences(MODE_PRIVATE).edit().putBoolean("phone_mode", phone).apply();
        setRequestedOrientation(phone ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT :
                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        if (!phone) {buildConsole(); showTab("HOME"); return;}
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);
        page.setPadding(dp(16), dp(22), dp(16), dp(12));
        setContentView(page);
        settingRow(page, "KL7 Console", "Switch to landscape", () -> phoneMode(false));
        ScrollView scroll = new ScrollView(this);
        page.addView(scroll);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        for (ResolveInfo app : apps) settingRow(list, app.loadLabel(getPackageManager()).toString(),
                app.activityInfo.packageName, () -> launch(app));
    }

    
    private void system(){
        if(!systemSection.isEmpty()){systemDetail();return;}
        FrameLayout scene=new FrameLayout(this);
        stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        v3GlassBackdrop(scene,true);
        LinearLayout content=new LinearLayout(this);
        content.setPadding(ux(92),uy(148),ux(110),uy(112));
        scene.addView(content,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout left=new LinearLayout(this);left.setOrientation(LinearLayout.VERTICAL);
        content.addView(left,new LinearLayout.LayoutParams(0,-1,1.05f));
        View divider=new View(this);divider.setBackgroundColor(0x66768faa);
        LinearLayout.LayoutParams dpv=new LinearLayout.LayoutParams(Math.max(1,ux(2)),-1);
        dpv.leftMargin=ux(42);dpv.rightMargin=ux(68);content.addView(divider,dpv);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        content.addView(scroll,new LinearLayout.LayoutParams(0,-1,1.72f));
        LinearLayout right=new LinearLayout(this);right.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(right);
        String[] groups={"Appearance","Audio","Controllers","Game library","Device","Graphics & performance"};
        String[] icons={"◉","♫","✣","▦","▤","✦"};
        for(int index=0;index<groups.length;index++){
            String group=groups[index];boolean active=group.equals(v3SystemCategory);
            LinearLayout entry=new LinearLayout(this);entry.setGravity(Gravity.CENTER_VERTICAL);
            entry.setPadding(ux(24),0,ux(12),0);entry.setFocusable(true);entry.setClickable(true);
            entry.setBackground(v3Glass(active?0x9c7e9bb9:0x080b1727,
                active?0x5c425d80:0x080a1829,active?0x66dcecff:0,27));
            TextView glyph=cinematicText(icons[index],38,false);
            glyph.setGravity(Gravity.CENTER_VERTICAL);
            entry.addView(glyph,new LinearLayout.LayoutParams(ux(62),-1));
            TextView name=cinematicText(group,28,active);
            name.setTextColor(active?Color.WHITE:0xffb9c8dc);
            entry.addView(name,new LinearLayout.LayoutParams(0,-1,1));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,uy(100));
            lp.bottomMargin=uy(14);left.addView(entry,lp);
            entry.setOnClickListener(v->{
                cue(1);v3SystemCategory=group;
                for(int j=0;j<left.getChildCount();j++){
                    LinearLayout row=(LinearLayout)left.getChildAt(j);
                    boolean chosen=row==entry;
                    row.setBackground(v3Glass(chosen?0x9c7e9bb9:0x080b1727,
                        chosen?0x5c425d80:0x080a1829,chosen?0x66dcecff:0,27));
                    ((TextView)row.getChildAt(1)).setTextColor(chosen?Color.WHITE:0xffb9c8dc);
                }
                v3SystemRight(right,group);
            });
            entry.setOnFocusChangeListener((v,focus)->{
                if(focus)cue(0);
                entry.animate().scaleX(focus?1.02f:1f).scaleY(focus?1.02f:1f)
                    .setDuration(v3MotionEnabled()?160:0).start();
            });
        }
        v3SystemRight(right,v3SystemCategory);
    }
    private void v3SystemRight(LinearLayout right,String category){
        right.removeAllViews();
        
        if("Appearance".equals(category)){
            v3Option(right,"Interface scale",Math.round(getSharedPreferences(PREFS,MODE_PRIVATE).getFloat("console_ui_scale",1f)*100)+"%","Adjust legibility for this display",this::showScaleChoices);
            v3Toggle(right,"Background motion","Slow animated glass gradient","background_motion",true);
            v3Option(right,"Artwork transitions","SMOOTH","Crossfade and focus easing",()->showInfo("ARTWORK","Artwork crossfade is enabled."));
            v3Toggle(right,"Reduce motion","Lower visual motion intensity","reduce_motion",false);
        }else if("Audio".equals(category)){
            v3Toggle(right,"Startup audio","Soft original console chime","startup_sound",true);
            v3Toggle(right,"Navigation sound","Quiet focus and confirm cues","ui_sound",true);
        }else if("Controllers".equals(category)){
            v3Option(right,"Connected devices","VIEW","Check Bluetooth or USB controller input",()->openSystemSection("CONTROLLER"));
            v3Option(right,"Button mapping","VIEW","D-pad / stick, A / Cross, B / Circle",()->openSystemSection("CONTROLLER"));
        }else if("Game library".equals(category)){
            v3Option(right,"Manage installed games","OPEN","Choose which applications appear here",this::showAndroidAppPicker);
            v3Option(right,"Change game artwork","OPEN","Assign your own high-quality cover imagery",()->showTab("HOME"));
            v3Option(right,"Media folders","MANAGE","Grant access to local video folders",()->openSystemSection("MEDIA SOURCES"));
        }else if("Device".equals(category)){
            v3Option(right,"Phone launcher","SWITCH","Switch to portrait Android mode",()->phoneMode(true));
            v3Option(right,"Default home","OPEN","Choose the Android home app",()->startActivity(new Intent(android.provider.Settings.ACTION_HOME_SETTINGS)));
            v3Option(right,"Display mode","VIEW","Current mode and display capabilities",()->openSystemSection("DISPLAY"));
        }else {
            v3Option(right,"3D benchmark","STOCK VULKAN","Device graphics testing",()->benchmark(false));
            v3Option(right,"Private PanVK","EXPERIMENTAL","Attempt driver diagnostic, not guaranteed game support",()->benchmark(true));
            v3Option(right,"Frame timing","VIEW","Console UI rendering statistics",this::showTimings);
            v3Option(right,"Graphics report","DETAILS","Inspect GPU, driver and renderer",()->openSystemSection("GRAPHICS & ENGINE"));
        }
    }

    private final long[] frames=new long[1800];
    private int frameCount;
    private int lateFrames;
    private void showTimings(){
        int count=Math.min(frameCount,frames.length);
        if(count==0){showInfo("Performance","No frames captured yet");return;}
        long[] sorted=Arrays.copyOf(frames,count);
        Arrays.sort(sorted);
        showInfo("Performance",String.format(Locale.ROOT,
                "Last %d frames · p95 %.1f ms\n%d late frames in this session",count,
                sorted[(int)Math.ceil(count*.95)-1]/1e6,lateFrames));
    }
    private void openSystemSection(String section){systemSection=section;showTab("SYSTEM");}
    private void systemDetail(){
        FrameLayout scene=new FrameLayout(this);
        stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        v3GlassBackdrop(scene,true);
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(ux(98),uy(123),ux(125),uy(112));
        scene.addView(page,new FrameLayout.LayoutParams(-1,-1));
        TextView back=cinematicText("‹  Back to System",23,false);
        back.setTextColor(0xffc5dcf3);back.setFocusable(true);back.setClickable(true);
        back.setOnClickListener(v->{systemSection="";showTab("SYSTEM");});
        back.setOnFocusChangeListener((v,focus)->{if(focus)cue(0);back.setTextColor(focus?Color.WHITE:0xffc5dcf3);});
        page.addView(back,new LinearLayout.LayoutParams(-1,uy(68)));
        TextView title=cinematicText(systemSection,48,false);
        page.addView(title,new LinearLayout.LayoutParams(-1,uy(103)));
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        if("PERSONALIZATION".equals(systemSection)){
            settingRow(body,"INTERFACE SIZE","Choose a scale that fits the display",()->showScaleChoices());
            settingRow(body,"GAME ARTWORK","Assign title artwork from HOME",()->{systemSection="";showTab("HOME");});
        }else if("DISPLAY".equals(systemSection)){
            TextView note=text("4K ASSET PIPELINE\\nArtwork and textures may be stored at 3840 × 2160. POSTLAIN renders at the active display mode and uses higher-resolution output only when Android exposes a supported 4K mode.\\n\\n"+DisplayCapability.report(this),11,MUTED,false);
            note.setPadding(0,dp(8),0,dp(18));body.addView(note);
            settingRow(body,"INTERFACE SCALE","Current: "+Math.round(getSharedPreferences(PREFS,MODE_PRIVATE).getFloat("console_ui_scale",1f)*100)+"%",this::showScaleChoices);
            settingRow(body,"FULLSCREEN","Immersive fullscreen is active for the console",()->showInfo("FULLSCREEN","Android immersive fullscreen is already enabled for KL7 Console."));
        }else if("AUDIO".equals(systemSection)){
            boolean ui=getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true);
            settingRow(body,"Navigation sounds",ui?"On":"Off",()->{
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("ui_sound",!ui).apply();
                showTab("SYSTEM");
            });
            boolean enabled=getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("startup_sound",true);
            settingRow(body,"STARTUP SOUND",enabled?"ON  •  plays during the welcome sequence":"OFF  •  welcome sequence is silent",()->{
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("startup_sound",!enabled).apply();
                systemSection="AUDIO";showTab("SYSTEM");
            });
        }else if("CONTROLLER".equals(systemSection)){
            int[] ids=android.view.InputDevice.getDeviceIds();
            if(ids.length==0){TextView empty=text("No external controller detected. Connect a Bluetooth or USB controller and return here.",12,MUTED,false);empty.setPadding(0,dp(12),0,dp(16));body.addView(empty);}
            for(int id:ids){android.view.InputDevice device=android.view.InputDevice.getDevice(id);if(device!=null){
                int sources=device.getSources();
                String type=(sources&(InputDevice.SOURCE_GAMEPAD|InputDevice.SOURCE_JOYSTICK))!=0?"GAME CONTROLLER":"INPUT DEVICE";
                settingRow(body,device.getName(),type+"  •  "+device.getDescriptor(),()->showInfo(device.getName(),"Input sources: "+device.getSources()+"\nKeyboard type: "+device.getKeyboardType()));
            }}
            settingRow(body,"BUTTON MAP","D-pad / Left stick: Navigate\nA / Cross: Confirm\nB / Circle: Back\nY / Triangle: Quick Access\nOptions / Menu: Quick Access",()->showInfo("CONTROLS","The console listens to standard Android gamepad and keyboard navigation keys."));
        }else if("ANDROID GAMES".equals(systemSection)){
            settingRow(body,"MANAGE LIBRARY",selectedPackages.size()+" selected apps",this::showAndroidAppPicker);
        }else if("MEDIA SOURCES".equals(systemSection)){
            settingRow(body,"MANAGE FOLDERS",getMediaSources().size()+" authorized folders",this::showMediaSources);
            settingRow(body,"ADD VIDEO FOLDER","Grant access to a folder using Android's picker",this::openMediaFolderPicker);
        }else if("GAME BOOSTER".equals(systemSection)){
            TextView note=text("POSTLAIN can provide launcher-side features such as direct game launch and its own Quick Access. Android does not grant a normal app authority to overclock the CPU/GPU, change another app's process priority or force hidden vendor performance modes. No fake performance switches are shown here.",12,MUTED,false);
            note.setPadding(0,dp(10),0,dp(16));body.addView(note);
            settingRow(body,"LAUNCHER MODE","Immersive console shell is active",()->showInfo("LAUNCHER MODE","KL7 Console uses fullscreen immersive mode while POSTLAIN is in the foreground."));
        }else if("GRAPHICS & ENGINE".equals(systemSection)){
            settingRow(body,"3D Benchmark","Stock Vulkan",()->benchmark(false));
            settingRow(body,"Private PanVK","Experimental driver test",()->benchmark(true));
            TextView report=text(nativeSystemReport(),10,Color.rgb(190,205,223),false);
            report.setGravity(Gravity.TOP|Gravity.LEFT);report.setTextIsSelectable(true);
            report.setPadding(dp(14),dp(14),dp(14),dp(14));
            report.setBackground(shape(Color.rgb(7,13,22),Color.rgb(37,54,75),5));body.addView(report,new LinearLayout.LayoutParams(-1,-2));
        }else if("ABOUT POSTLAIN".equals(systemSection)){
            TextView about=text("POSTLAIN LAUNCHER\nKL7 CONSOLE\n\nTECNO KL7  •  Android\nPrivate ARM64 graphics stack",13,TEXT,false);
            about.setPadding(0,dp(14),0,dp(14));body.addView(about);
        }
    }
    private void showScaleChoices(){
        String[] labels={"90%  COMPACT","100%  STANDARD","110%  LARGE"};
        float[] values={.9f,1f,1.1f};float current=getSharedPreferences(PREFS,MODE_PRIVATE).getFloat("console_ui_scale",1f);
        int checked=Math.abs(current-.9f)<.01f?0:(Math.abs(current-1.1f)<.01f?2:1);
        LinearLayout choices=new LinearLayout(this);choices.setOrientation(LinearLayout.VERTICAL);
        android.app.Dialog dialog=panel("Interface scale",choices);
        for(int i=0;i<labels.length;i++){final int which=i;settingRow(choices,labels[i],i==checked?"Selected":"",()->{getSharedPreferences(PREFS,MODE_PRIVATE).edit().putFloat("console_ui_scale",values[which]).apply();dialog.dismiss();systemSection="";showTab("SYSTEM");});}dialog.show();
    }
    private void settingRow(LinearLayout parent,String heading,String detail,Runnable action){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(ux(22),uy(14),ux(20),uy(12));
        row.setBackground(v3Glass(0x2a7896b7,0x1c13243a,0,13));
        row.setFocusable(true);row.setClickable(true);
        TextView title=cinematicText(heading,24,false);
        row.addView(title,new LinearLayout.LayoutParams(-1,uy(41)));
        TextView subtitle=cinematicText(detail,17,false);
        subtitle.setTextColor(0xffadc3d8);row.addView(subtitle,new LinearLayout.LayoutParams(-1,uy(31)));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,uy(100));
        lp.bottomMargin=uy(9);parent.addView(row,lp);
        row.setOnClickListener(v->{cue(1);action.run();});
        row.setOnFocusChangeListener((v,focused)->{
            if(focused)cue(0);
            row.setBackground(v3Glass(focused?0x8a7392af:0x2a7896b7,
                0x1c13243a,focused?0xffbfdfff:0,13));
        });
    }
    private void showInfo(String title,String message){
        ScrollView scroll=new ScrollView(this);scroll.addView(text(message,14,TEXT,false));panel(title,scroll).show();
    }
    private void showMediaSources(){
        LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll=new ScrollView(this);scroll.addView(rows);
        android.app.Dialog dialog=panel("Media folders",scroll);
        settingRow(rows,"+ Add folder","Choose a local folder",()->{dialog.dismiss();openMediaFolderPicker();});
        for(String source:getMediaSources()){
            android.net.Uri uri=android.net.Uri.parse(source);
            settingRow(rows,uri.getLastPathSegment()==null?"Media folder":uri.getLastPathSegment(),
                "Remove this folder from Cinema",()->{
                    Set<String> updated=getMediaSources();updated.remove(source);
                    getSharedPreferences(PREFS,MODE_PRIVATE).edit().putStringSet("media_tree_uris",updated).apply();
                    try{getContentResolver().releasePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
                    dialog.dismiss();showTab("CINEMA");
                });
        }
        dialog.show();
    }
    private LinearLayout systemPanel(){LinearLayout p=new LinearLayout(this);p.setOrientation(LinearLayout.VERTICAL);p.setBackground(shape(Color.rgb(8,15,26),Color.rgb(31,48,68),4));return p;}
    private void benchmark(boolean privateDriver) {
        if(probeRunning)return;
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        SurfaceView surface=new SurfaceView(this);
        body.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        TextView run=heroAction("Run at 960 × 540",true);
        TextView high=heroAction("Run at 1280 × 720",false);
        body.addView(run);
        body.addView(high);
        android.app.Dialog dialog=panel(privateDriver?"Private PanVK":"Stock Vulkan",body);
        final int[] width={0};
        surface.getHolder().addCallback(new android.view.SurfaceHolder.Callback(){
            public void surfaceCreated(android.view.SurfaceHolder holder){}
            public void surfaceDestroyed(android.view.SurfaceHolder holder){}
            public void surfaceChanged(android.view.SurfaceHolder holder,int format,int w,int h){
                if(width[0]==0 || w!=width[0] || probeRunning)return;
                width[0]=0;
                probeRunning=true;
                Surface target=holder.getSurface();
                String dir=getApplicationInfo().nativeLibraryDir;
                new Thread(()->{
                    String result;
                    try{
                        result=privateDriver?nativePanvkReport(dir,computePath,vertexPath,fragmentPath,target):
                                nativeStockSurfaceReport(vertexPath,fragmentPath,target);
                    }catch(RuntimeException err){result=err.toString();}
                    final String report=(privateDriver?"Private PanVK":"Stock Vulkan")+" · "+w+" × "+h+"\n"+result;
                    runOnUiThread(()->{
                        probeRunning=false;
                        if(isDestroyed()||isFinishing())return;
                        dialog.dismiss();
                        ScrollView scroll=new ScrollView(MainActivity.this);
                        TextView output=text(report,12,TEXT,false);
                        output.setTextIsSelectable(true);
                        scroll.addView(output);
                        android.app.Dialog results=panel("Benchmark report",scroll);
                        output.setOnLongClickListener(v->{
                            Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report);
                            startActivity(Intent.createChooser(send,"Share report"));return true;
                        });
                        results.show();
                    });
                },"Vulkan benchmark").start();
            }
        });
        run.setOnClickListener(v->{width[0]=960;surface.getHolder().setFixedSize(960,540);});
        high.setOnClickListener(v->{width[0]=1280;surface.getHolder().setFixedSize(1280,720);});
        dialog.show();
    }

    private void toggleQuick(){
        if(quickOpen){closeHomeOverlay();return;}
        openHomeOverlay();LinearLayout sheet=homeSheet("CONTROL CENTER",1050);
        android.media.AudioManager audio=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);
        LinearLayout vr=new LinearLayout(this);vr.setGravity(Gravity.CENTER_VERTICAL);
        sheet.addView(vr,new LinearLayout.LayoutParams(-1,uy(75)));
        TextView vl=cinematicText("VOLUME",22,false);vr.addView(vl,new LinearLayout.LayoutParams(ux(235),-1));
        SeekBar volume=new SeekBar(this);volume.setMax(audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC));
        volume.setProgress(audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC));
        vr.addView(volume,new LinearLayout.LayoutParams(0,-1,1));
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int value,boolean fromUser){if(fromUser)audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,value,0);}
            public void onStartTrackingTouch(SeekBar bar){}public void onStopTrackingTouch(SeekBar bar){}
        });
        LinearLayout lr=new LinearLayout(this);lr.setGravity(Gravity.CENTER_VERTICAL);
        sheet.addView(lr,new LinearLayout.LayoutParams(-1,uy(75)));
        TextView bl=cinematicText("BRIGHTNESS",22,false);lr.addView(bl,new LinearLayout.LayoutParams(ux(235),-1));
        SeekBar brightness=new SeekBar(this);brightness.setMax(100);
        float current=getWindow().getAttributes().screenBrightness;
        brightness.setProgress(current<0?65:Math.round(current*100));lr.addView(brightness,new LinearLayout.LayoutParams(0,-1,1));
        brightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int value,boolean fromUser){if(!fromUser)return;
                android.view.WindowManager.LayoutParams params=getWindow().getAttributes();
                params.screenBrightness=Math.max(.05f,value/100f);getWindow().setAttributes(params);}
            public void onStartTrackingTouch(SeekBar bar){}public void onStopTrackingTouch(SeekBar bar){}
        });
        Intent power=registerReceiver(null,new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int level=power==null?-1:power.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL,-1);
        int scale=power==null?100:power.getIntExtra(android.os.BatteryManager.EXTRA_SCALE,100);
        int controllers=0;
        for(int id:InputDevice.getDeviceIds()){InputDevice d=InputDevice.getDevice(id);if(d!=null&&(d.getSources()&InputDevice.SOURCE_GAMEPAD)==InputDevice.SOURCE_GAMEPAD)controllers++;}
        TextView status=cinematicText("BATTERY  "+(level<0?"--":(level*100/Math.max(1,scale))+"%")+"     CONTROLLERS  "+controllers,19,false);
        status.setTextColor(0xffadc9e4);sheet.addView(status,new LinearLayout.LayoutParams(-1,uy(51)));
        homeAction(sheet,"▦  Library","Manage installed games",()->{closeHomeOverlay();showTab("LIBRARY");});
        homeAction(sheet,"⚙  System","Audio and controller settings",()->{closeHomeOverlay();showTab("SYSTEM");});
        homeAction(sheet,"▣  Phone mode","Switch to portrait launcher",()->{closeHomeOverlay();phoneMode(true);});
        homeAction(sheet,"○  Back","Return to the console",this::closeHomeOverlay);
        View first=firstFocusable(sheet);if(first!=null)first.requestFocus();
    }
    private void quickItem(LinearLayout parent,String label,Runnable action){
        TextView item=cinematicText(label,28,false);
        item.setPadding(ux(23),0,ux(12),0);
        item.setBackground(v3Glass(0x224e6a84,0x1b14253b,0,11));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,uy(86));lp.bottomMargin=uy(10);
        parent.addView(item,lp);item.setFocusable(true);item.setClickable(true);
        item.setOnClickListener(v->{cue(1);action.run();});
        item.setOnFocusChangeListener((v,focused)->{
            if(focused)cue(0);
            item.setBackground(v3Glass(focused?0x9d748eaa:0x224e6a84,0x1b14253b,
                focused?0xffc5e3ff:0,11));
        });
    }

    @Override public boolean onKeyDown(int key,KeyEvent e){
        if(stage==null || getPreferences(MODE_PRIVATE).getBoolean("phone_mode",false))return super.onKeyDown(key,e);
        if(cinemaVideo!=null){
            if(key==KeyEvent.KEYCODE_BUTTON_B||key==KeyEvent.KEYCODE_BACK){showTab("CINEMA");return true;}
            if(key==KeyEvent.KEYCODE_BUTTON_A||key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER){
                cinemaTogglePlayback();return true;
            }
            if(key==KeyEvent.KEYCODE_DPAD_LEFT){cinemaSeek(-10000);return true;}
            if(key==KeyEvent.KEYCODE_DPAD_RIGHT){cinemaSeek(10000);return true;}
        }
        if(key==KeyEvent.KEYCODE_BUTTON_B || key==KeyEvent.KEYCODE_BACK)cue(2);
        if((key==KeyEvent.KEYCODE_BUTTON_B || key==KeyEvent.KEYCODE_BACK) && !quickOpen && "SYSTEM".equals(tab) && !systemSection.isEmpty()){systemSection="";showTab("SYSTEM");return true;}
        if(key==KeyEvent.KEYCODE_BUTTON_B && quickOpen){closeHomeOverlay();return true;}
        if(key==KeyEvent.KEYCODE_BUTTON_START||key==KeyEvent.KEYCODE_MENU||key==KeyEvent.KEYCODE_BUTTON_MODE||key==KeyEvent.KEYCODE_SETTINGS){toggleQuick();return true;}
        if(key==KeyEvent.KEYCODE_BACK){if(quickOpen){closeHomeOverlay();return true;}if(!"HOME".equals(tab)){showTab("HOME");return true;}}
        if(key==KeyEvent.KEYCODE_BUTTON_A||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_DPAD_CENTER){return super.onKeyDown(key,e);}
        if(key==KeyEvent.KEYCODE_BUTTON_B){if(!"HOME".equals(tab)){showTab("HOME");return true;}return super.onKeyDown(key,e);}
        if(key==KeyEvent.KEYCODE_BUTTON_X){if(selected!=null&&"HOME".equals(tab)){showHomeOptions(selected);return true;}if(selected!=null&&"LIBRARY".equals(tab)){showGameDetails(selected);return true;}}
        if(key==KeyEvent.KEYCODE_BUTTON_Y){if(selected!=null&&("HOME".equals(tab)||"LIBRARY".equals(tab))){showGameDetails(selected);return true;}toggleQuick();return true;}
        if(key==KeyEvent.KEYCODE_DPAD_DOWN&&"HOME".equals(tab)&&!quickOpen&&homeCards.contains(getCurrentFocus())&&selected!=null){showGameDetails(selected);return true;}
        if(key==KeyEvent.KEYCODE_BUTTON_L2||key==KeyEvent.KEYCODE_BUTTON_R2){
            if("HOME".equals(tab)&&!quickOpen){
                int i=homeCards.indexOf(getCurrentFocus());if(i>=0)homeCards.get(Math.min(homeCards.size()-1,Math.max(0,i+(key==KeyEvent.KEYCODE_BUTTON_R2?3:-3)))).requestFocus();
                return true;
            }
        }
        
        return super.onKeyDown(key,e);
    }
    private int heldDirection;
    private long lastNavigation;
    @Override public boolean onGenericMotionEvent(MotionEvent event) {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return super.onGenericMotionEvent(event);
        float x = event.getAxisValue(MotionEvent.AXIS_HAT_X);
        float y = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
        if (x == 0 && y == 0) { x = event.getAxisValue(MotionEvent.AXIS_X); y = event.getAxisValue(MotionEvent.AXIS_Y); }
        if (Math.max(Math.abs(x), Math.abs(y)) < .55f) { heldDirection=0; return true; }
        int direction = Math.abs(x)>Math.abs(y) ? (x>0?View.FOCUS_RIGHT:View.FOCUS_LEFT)
                : (y>0?View.FOCUS_DOWN:View.FOCUS_UP);
        if (heldDirection!=direction || event.getEventTime()-lastNavigation>=180) {
            View focus=getCurrentFocus();
            if(focus==null){
                View initial=firstFocusable(stage);
                if(initial==null)initial=firstFocusable(nav);
                if(initial!=null){initial.requestFocus();heldDirection=direction;lastNavigation=event.getEventTime();return true;}
            }
            if(direction==View.FOCUS_DOWN&&"HOME".equals(tab)&&!quickOpen&&homeCards.contains(focus)&&selected!=null){showGameDetails(selected);heldDirection=direction;lastNavigation=event.getEventTime();return true;}
            View next=focus==null?null:focus.focusSearch(direction);
            if(next!=null)next.requestFocus();
            heldDirection=direction;
            lastNavigation=event.getEventTime();
        }
        return true;
    }

    private View firstFocusable(View view){
        if(view==null||view.getVisibility()!=View.VISIBLE||!view.isEnabled())return null;
        if(view.isFocusable())return view;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                View candidate=firstFocusable(group.getChildAt(i));
                if(candidate!=null)return candidate;
            }
        }
        return null;
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(WelcomeExperience.handleKey(event))return true;
        if(event.getAction()==KeyEvent.ACTION_DOWN && !getPreferences(MODE_PRIVATE).getBoolean("phone_mode",false)){
            int key=event.getKeyCode();
            if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT
                ||key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){
                if(stage!=null&&getCurrentFocus()==null){
                    View initial=firstFocusable(stage);
                    if(initial==null)initial=firstFocusable(nav);
                    if(initial!=null){initial.requestFocus();return true;}
                }
            }
            if(event.getRepeatCount()==0&&(key==KeyEvent.KEYCODE_BUTTON_L1||key==KeyEvent.KEYCODE_BUTTON_R1)){
                String[] tabs={"HOME","CINEMA","LIBRARY","SYSTEM"};
                int i=java.util.Arrays.asList(tabs).indexOf(tab);
                cue(1);showTab(tabs[(i+(key==KeyEvent.KEYCODE_BUTTON_R1?1:3))%4]);return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }


    /** Home-only GPU shader; does not alter the approved welcome scene. */
    private static final class HomeAtmosphere extends View {
        private final Paint paint=new Paint(3);
        private final android.graphics.RuntimeShader shader;
        private final long start=android.os.SystemClock.uptimeMillis();
        private final boolean motion;
        HomeAtmosphere(android.content.Context c,boolean motion){super(c);this.motion=motion;
            android.graphics.RuntimeShader compiled=null;
            if(android.os.Build.VERSION.SDK_INT>=33){
                try{compiled=new android.graphics.RuntimeShader(
                    "uniform float2 resolution; uniform float time; "+
                    "half4 main(float2 frag){float2 p=frag/resolution; float x=p.x; float y=p.y; "+
                    "float3 col=float3(0.0); float a=0.0; "+
                    "for(int i=0;i<3;i++){float k=float(i); float edge=0.85+k*0.095-0.19*x+0.105*sin(x*4.5+k*0.8+time*0.13); "+
                    "float d=y-edge; float glow=exp(-abs(d)*65.0); float core=exp(-abs(d)*480.0); "+
                    "float sweep=0.35+0.65*pow(0.5+0.5*cos(x*7.0-time*0.25+k),4.0); "+
                    "float body=smoothstep(0.0,0.025,d)*(1.0-smoothstep(0.035,0.17,d)); "+
                    "float3 hue=mix(float3(0.28,0.48,0.95),float3(0.67,0.40,0.94),0.5+0.5*sin(x*4.0+k)); "+
                    "col+=hue*(glow*0.19+core*0.52*sweep+body*0.07); a+=glow*0.18+core*0.52*sweep+body*0.08;} "+
                    "return half4(half3(min(col,float3(1.0))),half(clamp(a,0.0,1.0))); }");
                }catch(RuntimeException ignored){}
            }shader=compiled;
        }
        @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)invalidate();}
        @Override protected void onDraw(Canvas c){super.onDraw(c);if(shader==null||getWidth()==0||getHeight()==0||!c.isHardwareAccelerated())return;
            shader.setFloatUniform("resolution",(float)getWidth(),(float)getHeight());
            shader.setFloatUniform("time",motion?(android.os.SystemClock.uptimeMillis()-start)/1000f:0f);
            paint.setShader(shader);c.drawRect(0,0,getWidth(),getHeight(),paint);
            if(motion&&isShown()&&hasWindowFocus())postInvalidateDelayed(33);
        }
    }
}
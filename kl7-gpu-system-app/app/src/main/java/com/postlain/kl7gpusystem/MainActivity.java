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
        scanApps();
        LinearLayout choices=new LinearLayout(this);choices.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.addView(choices);
        android.app.Dialog picker=panel("Choose applications",scroll);
        for(ResolveInfo game:apps){
            String pkg=game.activityInfo.packageName;
            if(selectedPackages.contains(pkg))continue;
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10),dp(6),dp(10),dp(6));row.setFocusable(true);
            row.setBackground(v3Glass(0x303d5673,0x14121e32,0,9));
            ImageView icon=new ImageView(this);icon.setImageDrawable(game.loadIcon(getPackageManager()));
            row.addView(icon,new LinearLayout.LayoutParams(dp(44),dp(44)));
            TextView name=text(game.loadLabel(getPackageManager()).toString(),14,TEXT,false);
            LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(0,-1,1);np.leftMargin=dp(17);row.addView(name,np);
            TextView plus=text("+",20,ACCENT,true);row.addView(plus);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(63));lp.bottomMargin=dp(7);choices.addView(row,lp);
            row.setOnClickListener(v->{cue(1);selectedPackages.add(pkg);persistSelectedApps();
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString("focused_game",pkg).apply();
                picker.dismiss();showTab("LIBRARY");});
            row.setOnFocusChangeListener((v,focused)->{if(focused)cue(0);
                row.setBackground(v3Glass(focused?0x9b738aa6:0x303d5673,0x14121e32,focused?ACCENT:0,9));});
        }
        if(choices.getChildCount()==0)choices.addView(text("Every available application is already added.",14,TEXT,false));
        picker.show();
    }

    private android.app.Dialog panel(String heading, View content) {
        android.app.Dialog dialog=new android.app.Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24),dp(14),dp(24),dp(14));
        body.setBackground(v3Glass(0xff27374b,0xff0c1627,0xff93b4d2,18));
        TextView title=text(heading,20,Color.WHITE,false);
        body.addView(title,new LinearLayout.LayoutParams(-1,dp(45)));
        body.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        TextView close=v3Action("○  Close",false);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(dp(120),dp(36));
        cp.gravity=Gravity.RIGHT;cp.topMargin=dp(12);body.addView(close,cp);
        close.setOnClickListener(v->{cue(2);dialog.dismiss();});
        dialog.setContentView(body);
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.setOnShowListener(d->{
            Window window=dialog.getWindow();if(window!=null)window.setLayout(
                Math.round(getResources().getDisplayMetrics().widthPixels*.62f),
                Math.round(getResources().getDisplayMetrics().heightPixels*.86f));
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
        sounds=new android.media.SoundPool.Builder().setMaxStreams(1).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()).build();
        int[] files={R.raw.move,R.raw.confirm,R.raw.back};
        for(int i=0;i<files.length;i++)cues[i]=sounds.load(this,files[i],1);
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
        new Thread(()->{
            final int rate=44100, frames=rate*2/3;
            short[] pcm=new short[frames];
            for(int i=0;i<frames;i++){
                double t=(double)i/rate, fade=Math.min(1,t*18)*Math.max(0,1-t/0.67);
                double f=180+520*t;
                double wave=Math.sin(2*Math.PI*f*t)*0.48+Math.sin(2*Math.PI*(f*1.5)*t)*0.16+Math.sin(2*Math.PI*82*t)*0.22;
                pcm[i]=(short)(wave*fade*5000);
            }
            try{
                AudioTrack track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(pcm.length*2).setTransferMode(AudioTrack.MODE_STATIC).build();
                track.write(pcm,0,pcm.length);track.play();Thread.sleep(720);track.release();
            }catch(Exception ignored){}
        },"POSTLAIN-Startup-Audio").start();
    }
    private void showWelcome(){
        WelcomeExperience.show(this,handler,
            getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("startup_sound",true),
            this::playStartupSound,
            ()->{buildConsole();showTab("HOME");shell.setAlpha(0f);shell.animate().alpha(1f).setDuration(600).start();});
    }

    private final class SegmentedSpinner extends View{
        Paint p=new Paint(3);float angle=0;boolean running=true;
        SegmentedSpinner(){super(MainActivity.this);setAlpha(0f);post(new Runnable(){public void run(){if(!running)return;angle+=7;invalidate();postDelayed(this,16);}});}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,r=dp(11);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setStrokeCap(Paint.Cap.ROUND);
            for(int i=0;i<8;i++){p.setColor(Color.argb(55+i*22,150,198,244));c.drawArc(x-r,y-r,x+r,y+r,angle+i*45,24,false,p);}}
    }

    private FrameLayout shell;
    private View header;
    private View quickReturn;

    
    private void buildConsole(){
        shell=new FrameLayout(this);
        shell.setBackgroundColor(0xff08101b);
        stage=new FrameLayout(this);
        shell.addView(stage,new FrameLayout.LayoutParams(-1,-1));
        FrameLayout bar=new FrameLayout(this);
        bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x8f07101d,0x2007101d,0x0007101d}));
        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.postlain_master);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams brand=new FrameLayout.LayoutParams(dp(60),dp(42),Gravity.LEFT|Gravity.CENTER_VERTICAL);
        brand.leftMargin=dp(19);
        bar.addView(logo,brand);
        nav=new LinearLayout(this);
        nav.setGravity(Gravity.CENTER);
        bar.addView(nav,new FrameLayout.LayoutParams(-2,-1,Gravity.CENTER));
        TextClock clock=new TextClock(this);
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(14));
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("h:mm");
        clock.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);
        FrameLayout.LayoutParams c=new FrameLayout.LayoutParams(dp(82),-1,Gravity.RIGHT|Gravity.TOP);
        c.rightMargin=dp(15);
        bar.addView(clock,c);
        TextView hints=text("✕  Select       ○  Back       L1 / R1  Switch tab",11,0xffb5c8dd,false);hints.setGravity(Gravity.CENTER_VERTICAL);FrameLayout.LayoutParams hintPos=new FrameLayout.LayoutParams(-1,uy(70),Gravity.BOTTOM);hintPos.leftMargin=ux(90);shell.addView(hints,hintPos);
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
        for(String n:new String[]{"HOME","CINEMA","LIBRARY","SYSTEM"}){
            LinearLayout entry=new LinearLayout(this);
            entry.setGravity(Gravity.CENTER);
            entry.setOrientation(LinearLayout.VERTICAL);
            entry.setPadding(dp(19),0,dp(19),0);
            TextView name=text(n,13,n.equals(tab)?Color.WHITE:0xffa5b2c4,n.equals(tab));
            name.setLetterSpacing(.16f);
            name.setGravity(Gravity.CENTER);
            entry.addView(name,new LinearLayout.LayoutParams(-2,0,1f));
            View underline=new View(this);
            underline.setBackgroundColor(n.equals(tab)?0xffb1d6ff:Color.TRANSPARENT);
            LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(dp(29),dp(2));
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
        row.setPadding(dp(18),dp(10),dp(22),dp(10));row.setFocusable(true);row.setClickable(true);
        row.setBackground(v3Glass(0x1f859cb3,0x12101d2e,0,13));
        TextView nameView=text(name,15,TEXT,false);
        row.addView(nameView,new LinearLayout.LayoutParams(0,dp(56),1));
        View switchView=new View(this);
        switchView.setBackground(shape(active?0xff82bbec:0xff384656,active?0xffaadaff:0xff697f94,20));
        FrameLayout switchTrack=new FrameLayout(this);
        row.addView(switchTrack,new LinearLayout.LayoutParams(dp(57),dp(32)));
        switchTrack.addView(switchView,new FrameLayout.LayoutParams(-1,-1));
        View knob=new View(this);knob.setBackground(shape(0xfff1f8ff,0,24));
        FrameLayout.LayoutParams k=new FrameLayout.LayoutParams(dp(25),dp(25),active?Gravity.RIGHT|Gravity.CENTER_VERTICAL:Gravity.LEFT|Gravity.CENTER_VERTICAL);
        k.leftMargin=active?0:dp(4);k.rightMargin=active?dp(4):0;switchTrack.addView(knob,k);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(78));lp.bottomMargin=dp(8);body.addView(row,lp);
        row.setOnClickListener(v->{cue(1);
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean(key,!active).apply();
            if("reduce_motion".equals(key)||"background_motion".equals(key))showTab("SYSTEM");
            else v3SystemRight(body,v3SystemCategory);
        });
        row.setOnFocusChangeListener((v,focus)->{
            if(focus)cue(0);row.setBackground(v3Glass(focus?0x667d9fc1:0x1f859cb3,0x12101d2e,focus?0xffd8ebff:0,13));
        });
    }
    private void v3Option(LinearLayout body,String title,String value,String description,Runnable action){
        LinearLayout item=new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setPadding(dp(18),dp(12),dp(14),dp(10));
        item.setBackground(v3Glass(0x304d6179,0x10101b2c,0,12));
        LinearLayout top=new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        item.addView(top);
        TextView text=text(title,14,0xfff3f7fc,true);
        top.addView(text,new LinearLayout.LayoutParams(0,dp(24),1));
        TextView side=text(value,12,0xffb5dafa,false);
        side.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        top.addView(side);
        TextView sub=text(description,10,0xffa3afbd,false);
        sub.setPadding(0,dp(4),0,0);
        
        
        LinearLayout.LayoutParams opt=new LinearLayout.LayoutParams(-1,dp(79));opt.bottomMargin=dp(8);body.addView(item,opt);
        item.setFocusable(true);
        item.setClickable(true);
        item.setOnClickListener(v->{cue(1);action.run();});
        item.setOnFocusChangeListener((v,focus)->{
            if(focus)cue(0);
            item.setBackground(v3Glass(focus?0x666c8eae:0x28455d77,0x0a101c30,
                    focus?0xffbcdffd:0,13));
        });
    }
    private String v3SystemCategory="Appearance";
    private void showTab(String name){
        if(!name.equals(tab))cue(1);
        tab=name;quickOpen=false;buildNav();
        for(int i=0;i<stage.getChildCount();i++){
            View child=stage.getChildAt(i);
            if(child instanceof FrameLayout){
                FrameLayout frame=(FrameLayout)child;
                for(int j=0;j<frame.getChildCount();j++){
                    View v=frame.getChildAt(j);if(v instanceof GlassMotionView)((GlassMotionView)v).stop();
                }
            }
        }
        if(cinemaVideo!=null){cinemaVideo.stopPlayback();cinemaVideo=null;}
        stage.removeAllViews();
        stage.setPadding(0,0,0,0);
        if("HOME".equals(name))home();
        else if("LIBRARY".equals(name))library();
        else if("CINEMA".equals(name))cinema();
        else system();
        overlayHost.setVisibility(View.GONE);
        if(stage!=null){stage.setAlpha(0f);stage.animate().alpha(1f).setDuration(v3MotionEnabled()?260:0).start();}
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
    private GradientDrawable adaptiveCard(android.graphics.drawable.Drawable icon,boolean focused){
        // App icon card: flat, full-bleed, exact perimeter-derived color. No gradient.
        return shape(iconEdgeColor(icon),focused?0xffe1edff:0,10);
    }
    // Full-HD design coordinates, scaled to the actual viewport.
    private int ux(float x){return Math.round(getResources().getDisplayMetrics().widthPixels*x/1920f);}
    private int uy(float y){return Math.round(getResources().getDisplayMetrics().heightPixels*y/1080f);}
    private void home(){
        FrameLayout scene=new FrameLayout(this);
        stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        v3GlassBackdrop(scene,false);
        ImageView backdrop=new ImageView(this);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        scene.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
        View shade=new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xd908101a,0x7f0b1727,0x16050b14}));
        scene.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        View floor=new View(this);
        floor.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xe6091424,0x870d1a2a,0x00070e19}));
        scene.addView(floor,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout hero=new LinearLayout(this);hero.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(ux(1020),-2,Gravity.LEFT|Gravity.TOP);
        hp.leftMargin=ux(105);hp.topMargin=uy(214);scene.addView(hero,hp);
        TextView title=text("Your collection",37,Color.WHITE,false);
        title.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));
        title.setSingleLine(true);title.setShadowLayer(dp(12),0,dp(2),0x85000000);
        hero.addView(title,new LinearLayout.LayoutParams(-1,uy(100)));
        TextView subtitle=text("Your games, ready when you are.",13,0xffd1deee,false);
        hero.addView(subtitle,new LinearLayout.LayoutParams(-1,uy(42)));
        LinearLayout actions=new LinearLayout(this);actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams alp=new LinearLayout.LayoutParams(-1,uy(92));alp.topMargin=uy(10);hero.addView(actions,alp);
        TextView play=v3Action("▶   Play",true);
        actions.addView(play,new LinearLayout.LayoutParams(ux(230),uy(70)));
        TextView more=v3Action("···",false);
        LinearLayout.LayoutParams moreP=new LinearLayout.LayoutParams(ux(90),uy(70));
        moreP.leftMargin=ux(16);actions.addView(more,moreP);
        List<ResolveInfo> games=selectedApps();
        if(games.isEmpty()){
            title.setText("Your game world");
            subtitle.setText("Add an application to start building your library.");
            play.setText("+  Add game");play.setOnClickListener(v->showAndroidAppPicker());
            more.setVisibility(View.GONE);
            return;
        }
        HorizontalScrollView scroll=new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipChildren(false);scroll.setClipToPadding(false);scroll.setFillViewport(false);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-1,uy(348),Gravity.BOTTOM);
        sp.bottomMargin=uy(90);scene.addView(scroll,sp);
        LinearLayout rail=new LinearLayout(this);
        rail.setGravity(Gravity.CENTER_VERTICAL);rail.setClipChildren(false);rail.setClipToPadding(false);
        rail.setPadding(ux(88),uy(30),ux(96),uy(30));scroll.addView(rail);
        ArrayList<FrameLayout> tiles=new ArrayList<>();
        final int w=ux(278),h=uy(193),slotWidth=ux(365);
        String saved=getSharedPreferences(PREFS,MODE_PRIVATE).getString("focused_game","");
        int initial=0;
        for(int i=0;i<games.size();i++){
            ResolveInfo game=games.get(i);String pkg=game.activityInfo.packageName;
            if(pkg.equals(saved))initial=i;
            FrameLayout slot=new FrameLayout(this);
            slot.setClipChildren(false);slot.setClipToPadding(false);
            rail.addView(slot,new LinearLayout.LayoutParams(slotWidth,uy(286)));
            FrameLayout tile=new FrameLayout(this);
            tile.setClipChildren(false);tile.setClipToPadding(false);
            tile.setFocusable(true);tile.setFocusableInTouchMode(true);tile.setClickable(true);
            tile.setContentDescription(game.loadLabel(getPackageManager()));
            tile.setBackground(adaptiveCard(game.loadIcon(getPackageManager()),false));
            slot.addView(tile,new FrameLayout.LayoutParams(w,h,Gravity.CENTER));
            tiles.add(tile);
            String artwork=getSharedPreferences(PREFS,MODE_PRIVATE).getString("hero_art_"+pkg,"");
            ImageView image=new ImageView(this);
            if(artwork.isEmpty()){
                image.setImageDrawable(game.loadIcon(getPackageManager()));
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                tile.addView(image,new FrameLayout.LayoutParams(w/3,w/3,Gravity.CENTER));
            }else{
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                tile.addView(image,new FrameLayout.LayoutParams(-1,-1));
                loadCover(image,artwork,w*2,false);
                View dim=new View(this);
                dim.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                        new int[]{0xb5000711,0x00000711}));
                tile.addView(dim,new FrameLayout.LayoutParams(-1,-1));
                TextView cardLabel=text(game.loadLabel(getPackageManager()).toString(),12,Color.WHITE,true);
                cardLabel.setSingleLine(true);cardLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
                FrameLayout.LayoutParams textLp=new FrameLayout.LayoutParams(-1,uy(46),Gravity.BOTTOM);
                textLp.leftMargin=ux(16);textLp.rightMargin=ux(12);tile.addView(cardLabel,textLp);
            }
            final View[] border=new View[1];
            View halo=new View(this);
            halo.setBackground(shape(0x17d2e8ff,0xffe8f5ff,12));
            halo.setVisibility(View.INVISIBLE);
            FrameLayout.LayoutParams haloLp=new FrameLayout.LayoutParams(-1,-1);
            tile.addView(halo,haloLp);border[0]=halo;
            tile.setOnFocusChangeListener((v,focused)->{
                if(!focused)return;
                cue(0);selected=game;title.setText(game.loadLabel(getPackageManager()));
                subtitle.setText(artwork.isEmpty()?"Installed on this device":"Ready to play");
                for(int j=0;j<tiles.size();j++){
                    FrameLayout t=tiles.get(j);
                    boolean active=t==tile;
                    t.animate().cancel();
                    t.animate().scaleX(active?1.24f:1f).scaleY(active?1.24f:1f)
                            .setDuration(v3MotionEnabled()?300:0)
                            .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
                    t.setBackground(adaptiveCard(games.get(j).loadIcon(getPackageManager()),active));
                    if(t.getChildCount()>0){
                        View last=t.getChildAt(t.getChildCount()-1);
                        if(last!=null && last.getTag()!=null && "postlain_focus".equals(last.getTag()))last.setVisibility(active?View.VISIBLE:View.INVISIBLE);
                    }
                }
                play.setOnClickListener(button->launch(game));
                more.setOnClickListener(button->showGameDetails(game));
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString("focused_game",pkg).apply();
                backdrop.animate().cancel();
                if(artwork.isEmpty()){
                    backdrop.setTag("");
                    backdrop.animate().alpha(0f).setDuration(220).withEndAction(()->{if("".equals(backdrop.getTag()))backdrop.setImageDrawable(null);}).start();
                }else{
                    backdrop.animate().cancel();backdrop.setTag(artwork);backdrop.setAlpha(0f);
                    loadCover(backdrop,artwork,1920,true);
                }
                scroll.post(()->scroll.smoothScrollTo(Math.max(0,slot.getLeft()-ux(110)),0));
            });
            halo.setTag("postlain_focus");
            tile.setOnClickListener(v->{if(selected==game)launch(game);else tile.requestFocus();});
            tile.setOnLongClickListener(v->{selected=game;showGameDetails(game);return true;});
        }
        int start=initial;scroll.post(()->{if(start<tiles.size())tiles.get(start).requestFocus();});
    }

    private final android.util.LruCache<String,Bitmap> images=new android.util.LruCache<String,Bitmap>(16*1024*1024){
        @Override protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}
    };
    private final java.util.concurrent.ExecutorService artworkWorker =
            java.util.concurrent.Executors.newFixedThreadPool(2);

    private void loadCover(ImageView target, String source, int width, boolean fade) {
        target.setTag(source);
        String cacheKey=source+"@"+width;
        Bitmap cached=images.get(cacheKey);
        if(cached!=null){target.setScaleType(ImageView.ScaleType.CENTER_CROP);target.setImageBitmap(cached);return;}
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
                            target.animate().alpha(1f).setDuration(150).start();
                        }
                    });
                }
            } catch (IOException | RuntimeException unavailable) {
                android.util.Log.w("Postlain", "Artwork unavailable", unavailable);
            }
        });
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if(sounds!=null)sounds.release();
        artworkWorker.shutdownNow();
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

    private void showGameDetails(ResolveInfo game){
        if(game==null)return;
        selected=game;
        LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.addView(list);
        android.app.Dialog dialog=panel(game.loadLabel(getPackageManager()).toString(),scroll);
        ImageView icon=new ImageView(this);icon.setImageDrawable(game.loadIcon(getPackageManager()));
        LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(52),dp(52));
        ip.gravity=Gravity.CENTER_HORIZONTAL;ip.bottomMargin=dp(10);list.addView(icon,ip);
        settingRow(list,"▶  Play","Launch this application",()->{dialog.dismiss();launch(game);});
        settingRow(list,"▧  Change artwork","Choose cinematic artwork for this game",()->{dialog.dismiss();chooseHeroArtwork();});
        settingRow(list,"−  Remove from Library","Remove this game from Postlain only",()->{
            selectedPackages.remove(game.activityInfo.packageName);
            persistSelectedApps();
            String focused=getSharedPreferences(PREFS,MODE_PRIVATE).getString("focused_game","");
            if(game.activityInfo.packageName.equals(focused))
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().remove("focused_game").apply();
            if(selected==game)selected=null;
            cue(2);dialog.dismiss();showTab(tab);
        });
        dialog.show();
    }
    private void launch(ResolveInfo a){
        try{Intent i=new Intent(Intent.ACTION_MAIN);i.addCategory(Intent.CATEGORY_LAUNCHER);i.setClassName(a.activityInfo.packageName,a.activityInfo.name);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);cue(1);startActivity(i);getPreferences(MODE_PRIVATE).edit().putLong("played_"+a.activityInfo.packageName,System.currentTimeMillis()).apply();}catch(android.content.ActivityNotFoundException | SecurityException unavailable){Toast.makeText(this,"Game unavailable",Toast.LENGTH_SHORT).show();scanApps();loadSelectedApps();showTab("HOME");}
    }

    private android.media.SoundPool sounds;
    private final int[] cues=new int[3];
    private long lastMove;
    private void cue(int index) {
        if(sounds==null || !getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true))return;
        long now=android.os.SystemClock.uptimeMillis();
        if(index==0 && now-lastMove<90)return;
        if(index==0)lastMove=now;
        if(index<0||index>=cues.length||cues[index]==0)return;
        sounds.play(cues[index],.60f,.60f,1,0,1f);
    }
    private String search = "";
    
    private void library(){
        FrameLayout scene=new FrameLayout(this);stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        v3GlassBackdrop(scene,true);
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(ux(64),uy(122),ux(64),uy(100));
        scene.addView(page,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(header,new LinearLayout.LayoutParams(-1,uy(88)));
        List<ResolveInfo> games=selectedApps();
        TextView heading=text("Library",33,Color.WHITE,false);
        heading.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));
        header.addView(heading,new LinearLayout.LayoutParams(0,-1,1));
        TextView count=text(games.size()+"  GAMES",12,0xffb8cce0,true);header.addView(count);
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams clp=new LinearLayout.LayoutParams(-1,uy(86));
        clp.bottomMargin=uy(15);page.addView(controls,clp);
        TextView all=v3Action("All games",false);
        TextView recent=v3Action("Recent",false);
        TextView searchButton=v3Action("Search",false);
        TextView add=v3Action("+ Add game",true);
        TextView[] buttons={all,recent,searchButton,add};
        for(TextView button:buttons){
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,uy(60));
            lp.rightMargin=ux(15);controls.addView(button,lp);
        }
        all.setOnClickListener(v->{filter="NAME";search="";showTab("LIBRARY");});
        recent.setOnClickListener(v->{filter="RECENT";showTab("LIBRARY");});
        searchButton.setOnClickListener(v->{
            EditText query=new EditText(this);query.setTextColor(Color.WHITE);query.setSingleLine(true);
            query.setHintTextColor(0xffa4bbd1);query.setHint("Find a game");query.setText(search);
            LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.addView(query);
            android.app.Dialog dialog=panel("Search library",form);
            TextView apply=v3Action("Search",true);form.addView(apply,new LinearLayout.LayoutParams(-1,dp(56)));
            apply.setOnClickListener(btn->{search=query.getText().toString().trim();dialog.dismiss();showTab("LIBRARY");});
            dialog.show();
        });
        add.setOnClickListener(v->showAndroidAppPicker());
        if(filter.equals("RECENT"))games.sort(Comparator.comparingLong(
                (ResolveInfo game)->getPreferences(MODE_PRIVATE).getLong("played_"+game.activityInfo.packageName,0)).reversed());
        games.removeIf(game->!game.loadLabel(getPackageManager()).toString().toLowerCase(Locale.ROOT)
                .contains(search.toLowerCase(Locale.ROOT)));
        if(games.isEmpty()){
            TextView empty=text(search.isEmpty()?"No games yet. Choose + Add game.":"No games match your search.",17,MUTED,false);
            empty.setGravity(Gravity.CENTER);page.addView(empty,new LinearLayout.LayoutParams(-1,0,1));return;
        }
        ScrollView scrolling=new ScrollView(this);scrolling.setVerticalScrollBarEnabled(false);
        page.addView(scrolling,new LinearLayout.LayoutParams(-1,0,1));
        GridLayout grid=new GridLayout(this);grid.setClipChildren(false);grid.setClipToPadding(false);
        grid.setColumnCount(4);scrolling.addView(grid);
        int available=getResources().getDisplayMetrics().widthPixels-ux(128);
        int width=Math.max(dp(125),available/4-ux(25));
        int posterH=Math.min(Math.round(width*.56f),uy(245));
        for(ResolveInfo game:games){
            String pkg=game.activityInfo.packageName;
            String title=game.loadLabel(getPackageManager()).toString();
            LinearLayout cell=new LinearLayout(this);cell.setOrientation(LinearLayout.VERTICAL);
            cell.setFocusable(true);cell.setFocusableInTouchMode(true);cell.setClickable(true);
            GridLayout.LayoutParams gp=new GridLayout.LayoutParams();gp.width=width;
            gp.height=posterH+uy(48);gp.setMargins(ux(12),uy(7),ux(12),uy(7));grid.addView(cell,gp);
            FrameLayout card=new FrameLayout(this);
            card.setBackground(adaptiveCard(game.loadIcon(getPackageManager()),false));
            cell.addView(card,new LinearLayout.LayoutParams(-1,posterH));
            String artwork=getSharedPreferences(PREFS,MODE_PRIVATE).getString("hero_art_"+pkg,"");
            ImageView image=new ImageView(this);
            if(artwork.isEmpty()){
                image.setImageDrawable(game.loadIcon(getPackageManager()));image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                card.addView(image,new FrameLayout.LayoutParams(width/3,width/3,Gravity.CENTER));
            }else{
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                card.addView(image,new FrameLayout.LayoutParams(-1,-1));
                loadCover(image,artwork,width*2,false);
            }
            TextView label=text(title,13,Color.WHITE,false);label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cell.addView(label,new LinearLayout.LayoutParams(-1,uy(42)));
            cell.setOnClickListener(v->{selected=game;cue(1);showGameDetails(game);});
            cell.setOnLongClickListener(v->{selected=game;showGameDetails(game);return true;});
            cell.setOnFocusChangeListener((v,focus)->{
                if(focus)cue(0);cell.animate().scaleX(focus?1.035f:1).scaleY(focus?1.035f:1)
                    .setDuration(v3MotionEnabled()?180:0).start();
                card.setBackground(adaptiveCard(game.loadIcon(getPackageManager()),focus));
            });
        }
    }

    private static final int REQUEST_MEDIA_TREE=4102;
    private void cinema(){
        FrameLayout scene=new FrameLayout(this);stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        v3GlassBackdrop(scene,false);
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(ux(80),uy(120),ux(80),uy(100));scene.addView(page,new FrameLayout.LayoutParams(-1,-1));
        TextView heading=text("Cinema",32,Color.WHITE,false);
        heading.setTypeface(Typeface.create("sans-serif-light",0));page.addView(heading);
        LinearLayout commands=new LinearLayout(this);commands.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams clp=new LinearLayout.LayoutParams(-1,uy(100));page.addView(commands,clp);
        TextView add=v3Action("+ Add media folder",true);
        commands.addView(add,new LinearLayout.LayoutParams(ux(330),uy(68)));add.setOnClickListener(v->{cue(1);openMediaFolderPicker();});
        TextView sources=v3Action("Manage folders",false);LinearLayout.LayoutParams mlp=new LinearLayout.LayoutParams(ux(260),uy(68));mlp.leftMargin=ux(25);commands.addView(sources,mlp);
        sources.setOnClickListener(v->{cue(1);showMediaSources();});
        ArrayList<android.net.Uri> videos=new ArrayList<>();
        for(String source:getMediaSources()){
            try{collectVideos(android.net.Uri.parse(source),videos,0);}catch(Exception unavailable){android.util.Log.w("Postlain","Media folder unavailable",unavailable);}
        }
        if(videos.isEmpty()){
            TextView empty=text("Your movies and series will appear here.\nChoose a folder to begin.",18,0xffb4c4d6,false);
            empty.setGravity(Gravity.CENTER);page.addView(empty,new LinearLayout.LayoutParams(-1,0,1));
            return;
        }
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        GridLayout gallery=new GridLayout(this);int cols=4;gallery.setColumnCount(cols);scroll.addView(gallery);
        int cell=(getResources().getDisplayMetrics().widthPixels-ux(180))/cols;
        for(android.net.Uri uri:videos){
            String display=mediaName(uri);
            LinearLayout wrapper=new LinearLayout(this);wrapper.setOrientation(LinearLayout.VERTICAL);
            GridLayout.LayoutParams gl=new GridLayout.LayoutParams();gl.width=cell-ux(18);gl.height=uy(260);gl.setMargins(ux(9),uy(9),ux(9),uy(9));gallery.addView(wrapper,gl);
            FrameLayout poster=new FrameLayout(this);poster.setBackground(v3Glass(0x8e31465f,0x9e142437,0x556c93bc,16));wrapper.addView(poster,new LinearLayout.LayoutParams(-1,0,1));
            TextView film=text("▶",38,0xffcfdeef,false);film.setGravity(Gravity.CENTER);poster.addView(film,new FrameLayout.LayoutParams(-1,-1));
            TextView label=text(display,13,Color.WHITE,false);label.setSingleLine(true);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            wrapper.addView(label,new LinearLayout.LayoutParams(-1,uy(40)));
            wrapper.setFocusable(true);wrapper.setClickable(true);wrapper.setOnClickListener(v->playMedia(uri));
            wrapper.setOnFocusChangeListener((v,focused)->{if(focused)cue(0);poster.setBackground(v3Glass(focused?0xff6386a9:0x8e31465f,0x9e142437,focused?0xffc6e7ff:0x556c93bc,16));});
        }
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
    private void playMedia(android.net.Uri uri){
        cue(1);
        FrameLayout player=new FrameLayout(this);player.setBackgroundColor(Color.BLACK);
        VideoView video=new VideoView(this);cinemaVideo=video;
        player.addView(video,new FrameLayout.LayoutParams(-1,-1));
        TextView back=v3Action("○  Back to Cinema",false);
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(dp(205),dp(48),Gravity.LEFT|Gravity.TOP);
        bp.leftMargin=dp(30);bp.topMargin=dp(20);player.addView(back,bp);
        back.setOnClickListener(v->{video.stopPlayback();cinemaVideo=null;showTab("CINEMA");});
        stage.removeAllViews();
        stage.addView(player,new FrameLayout.LayoutParams(-1,-1));
        try{
            video.setVideoURI(uri);
            video.setOnPreparedListener(mp->{
                mp.setLooping(false);
                android.widget.MediaController controls=new android.widget.MediaController(this);
                controls.setAnchorView(video);video.setMediaController(controls);
                controls.show(2000);video.start();
            });
            video.setOnErrorListener((mp,what,extra)->{
                showInfo("Cinema","This video format cannot be decoded on the device.");
                return true;
            });
            video.requestFocus();
        }catch(Exception e){
            cinemaVideo=null;showTab("CINEMA");
            showInfo("Cinema","Unable to open the selected video.");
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
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(ux(70),uy(132),ux(76),uy(98));scene.addView(page,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout content=new LinearLayout(this);
        page.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout categories=new LinearLayout(this);categories.setOrientation(LinearLayout.VERTICAL);
        content.addView(categories,new LinearLayout.LayoutParams(0,-1,1));
        View divider=new View(this);divider.setBackgroundColor(0x668ba3bb);
        LinearLayout.LayoutParams dividerLp=new LinearLayout.LayoutParams(dp(1),-1);
        dividerLp.leftMargin=ux(35);dividerLp.rightMargin=ux(68);content.addView(divider,dividerLp);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);
        content.addView(scroll,new LinearLayout.LayoutParams(0,-1,2));
        LinearLayout right=new LinearLayout(this);right.setOrientation(LinearLayout.VERTICAL);scroll.addView(right);
        String[] groups={"Appearance","Audio","Controllers","Game library","Device","Graphics & performance"};
        String[] icons={"◉","♫","✣","▦","▤","✦"};
        for(int n=0;n<groups.length;n++){
            String group=groups[n];
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ux(22),0,ux(12),0);
            boolean active=group.equals(v3SystemCategory);
            row.setBackground(v3Glass(active?0x8a748da9:0x110e1b2c,active?0x44283854:0x00000000,
                active?0x99d8ecff:0,25));
            row.setFocusable(true);row.setClickable(true);
            TextView mark=text(icons[n],20,0xffd0e5f6,true);
            row.addView(mark,new LinearLayout.LayoutParams(ux(54),-1));
            TextView name=text(group,15,active?Color.WHITE:0xffb3c4d5,active);
            row.addView(name,new LinearLayout.LayoutParams(-1,-1));
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,uy(92));rp.bottomMargin=uy(12);
            categories.addView(row,rp);
            row.setOnClickListener(v->{cue(1);v3SystemCategory=group;
                for(int i=0;i<categories.getChildCount();i++){
                    LinearLayout item=(LinearLayout)categories.getChildAt(i);boolean picked=item==row;
                    item.setBackground(v3Glass(picked?0x8a748da9:0x110e1b2c,picked?0x44283854:0,
                            picked?0x99d8ecff:0,25));
                    ((TextView)item.getChildAt(1)).setTextColor(picked?Color.WHITE:0xffb3c4d5);
                }
                v3SystemRight(right,group);
            });
            row.setOnFocusChangeListener((v,focused)->{if(focused)cue(0);});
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
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(58),dp(20),dp(58),dp(16));
        stage.addView(page,new FrameLayout.LayoutParams(-1,-1));
        TextView back=text("‹   SETTINGS",10,ACCENT,true);back.setLetterSpacing(.12f);
        back.setFocusable(true);back.setOnClickListener(v->{systemSection="";showTab("SYSTEM");});
        page.addView(back,new LinearLayout.LayoutParams(-1,dp(30)));
        TextView title=text(systemSection,25,TEXT,true);title.setPadding(0,dp(8),0,dp(8));page.addView(title);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);scroll.addView(body);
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
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);row.setPadding(dp(14),dp(8),dp(14),dp(8));
        row.setBackground(shape(Color.rgb(8,15,26),Color.rgb(27,42,60),5));row.setFocusable(true);row.setClickable(true);
        TextView h=text(heading,11,TEXT,true);h.setLetterSpacing(.025f);row.addView(h);
        TextView d=text(detail,9,MUTED,false);d.setPadding(0,dp(5),0,0);row.addView(d);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(7);parent.addView(row,lp);
        row.setOnClickListener(v->{cue(1);action.run();});row.setOnFocusChangeListener((v,focused)->{if(focused)cue(0);v.setBackground(shape(focused?Color.rgb(16,34,53):Color.rgb(8,15,26),focused?ACCENT:Color.rgb(27,42,60),5));});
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
        if(quickOpen){overlayHost.removeAllViews();overlayHost.setVisibility(View.GONE);quickOpen=false;stage.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);nav.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);if(quickReturn!=null)quickReturn.requestFocus();return;}
        quickReturn=getCurrentFocus();stage.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);nav.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);quickOpen=true;overlayHost.setVisibility(View.VISIBLE);overlayHost.removeAllViews();
        View dim=new View(this);dim.setBackgroundColor(0xCC02050B);overlayHost.addView(dim,new FrameLayout.LayoutParams(-1,-1));dim.setOnClickListener(v->toggleQuick());
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(28),dp(24),dp(28),dp(24));panel.setBackground(shape(Color.rgb(9,18,31),Color.rgb(65,100,139),8));
        int panelWidth=Math.min(dp(500),Math.max(dp(300),(int)(getResources().getDisplayMetrics().widthPixels*.44f)));
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(panelWidth,-1,Gravity.RIGHT);
        p.setMargins(0,dp(18),dp(18),dp(18));overlayHost.addView(panel,p);
        TextView h=text("QUICK ACCESS",12,TEXT,true);h.setLetterSpacing(.2f);panel.addView(h);
        TextView status=text("POSTLAIN CONSOLE  /  TECNO KL7",9,MUTED,true);status.setPadding(0,dp(8),0,dp(20));panel.addView(status);
        quickItem(panel,"CONTINUE HOME",()->{toggleQuick();showTab("HOME");});
        quickItem(panel,"OPEN LIBRARY",()->{toggleQuick();showTab("LIBRARY");});
        quickItem(panel,"SYSTEM & VULKAN",()->{toggleQuick();showTab("SYSTEM");});
        quickItem(panel,"MANAGE ANDROID GAMES",()->{toggleQuick();showAndroidAppPicker();});
        quickItem(panel,"CLOSE QUICK ACCESS",this::toggleQuick);
        panel.getChildAt(2).requestFocus();
    }
    private void quickItem(LinearLayout p,String label,Runnable action){TextView t=text(label,11,TEXT,true);t.setPadding(dp(12),0,dp(12),0);t.setBackground(shape(Color.rgb(14,27,43),Color.rgb(31,52,75),3));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48));lp.topMargin=dp(8);p.addView(t,lp);t.setFocusable(true);t.setOnClickListener(v->action.run());}

    @Override public boolean onKeyDown(int key,KeyEvent e){
        if(stage==null || getPreferences(MODE_PRIVATE).getBoolean("phone_mode",false))return super.onKeyDown(key,e);
        if(cinemaVideo!=null && (key==KeyEvent.KEYCODE_BUTTON_B||key==KeyEvent.KEYCODE_BACK)){
            cinemaVideo.stopPlayback();cinemaVideo=null;showTab("CINEMA");return true;
        }
        if(key==KeyEvent.KEYCODE_BUTTON_B || key==KeyEvent.KEYCODE_BACK)cue(2);
        if((key==KeyEvent.KEYCODE_BUTTON_B || key==KeyEvent.KEYCODE_BACK) && !quickOpen && "SYSTEM".equals(tab) && !systemSection.isEmpty()){systemSection="";showTab("SYSTEM");return true;}
        if(key==KeyEvent.KEYCODE_BUTTON_B && quickOpen){toggleQuick();return true;}
        if(key==KeyEvent.KEYCODE_BUTTON_START||key==KeyEvent.KEYCODE_MENU||key==KeyEvent.KEYCODE_BUTTON_MODE||key==KeyEvent.KEYCODE_SETTINGS){toggleQuick();return true;}
        if(key==KeyEvent.KEYCODE_BACK){if(quickOpen){toggleQuick();return true;}if(!"HOME".equals(tab)){showTab("HOME");return true;}}
        if(key==KeyEvent.KEYCODE_BUTTON_A||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_DPAD_CENTER){return super.onKeyDown(key,e);}
        if(key==KeyEvent.KEYCODE_BUTTON_B){if(!"HOME".equals(tab)){showTab("HOME");return true;}return super.onKeyDown(key,e);}
        if(key==KeyEvent.KEYCODE_BUTTON_X){if(selected!=null&&"HOME".equals(tab)){showGameDetails(selected);return true;}}
        if(key==KeyEvent.KEYCODE_BUTTON_Y){toggleQuick();return true;}
        if(key==KeyEvent.KEYCODE_BUTTON_L2||key==KeyEvent.KEYCODE_BUTTON_R2){
            if("HOME".equals(tab)){
                View focus=getCurrentFocus();int d=key==KeyEvent.KEYCODE_BUTTON_R2?View.FOCUS_RIGHT:View.FOCUS_LEFT;
                if(focus!=null){View next=focus.focusSearch(d);if(next!=null)next.requestFocus();}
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
            View next=focus==null?null:focus.focusSearch(direction);
            if(next!=null)next.requestFocus();
            heldDirection=direction;
            lastNavigation=event.getEventTime();
        }
        return true;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(event.getAction()==KeyEvent.ACTION_DOWN && !getPreferences(MODE_PRIVATE).getBoolean("phone_mode",false)){
            int key=event.getKeyCode();
            if(event.getRepeatCount()==0&&(key==KeyEvent.KEYCODE_BUTTON_L1||key==KeyEvent.KEYCODE_BUTTON_R1)){
                String[] tabs={"HOME","CINEMA","LIBRARY","SYSTEM"};
                int i=java.util.Arrays.asList(tabs).indexOf(tab);
                cue(1);showTab(tabs[(i+(key==KeyEvent.KEYCODE_BUTTON_R1?1:3))%4]);return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

}
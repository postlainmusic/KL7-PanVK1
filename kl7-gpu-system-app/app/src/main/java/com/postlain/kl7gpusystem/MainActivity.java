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
    private String tab="HOME", filter="GAMES", computePath="", vertexPath="", fragmentPath="", systemSection="";
    private ResolveInfo selected;
    private int focusIndex=0;
    private boolean quickOpen=false, probeRunning=false, probeRequested=false;
    private SurfaceView gpuSurface;
    private TextView stockStatus, panvkStatus;

    private int dp(float n){float scale=getSharedPreferences(PREFS,MODE_PRIVATE).getFloat("console_ui_scale",1f);return Math.round(n*getResources().getDisplayMetrics().density*scale);}
    private TextView text(String s,float size,int color,boolean bold){
        TextView v=new TextView(this); v.setText(s); v.setTextSize(size); v.setTextColor(color);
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
        List<String> labels=new ArrayList<>();boolean[] checked=new boolean[apps.size()];
        for(int i=0;i<apps.size();i++){ResolveInfo app=apps.get(i);labels.add(app.loadLabel(getPackageManager()).toString());checked[i]=selectedPackages.contains(app.activityInfo.packageName);}
        new android.app.AlertDialog.Builder(this).setTitle("ADD ANDROID APPS")
            .setMultiChoiceItems(labels.toArray(new String[0]),checked,(dialog,which,isChecked)->{
                String pkg=apps.get(which).activityInfo.packageName;
                if(isChecked)selectedPackages.add(pkg);else selectedPackages.remove(pkg);
            }).setNegativeButton("CANCEL",(d,w)->loadSelectedApps())
            .setPositiveButton("SAVE LIBRARY",(d,w)->{persistSelectedApps();showTab("HOME");})
            .setNeutralButton("CLEAR ALL",(d,w)->{selectedPackages.clear();persistSelectedApps();showTab("HOME");}).show();
    }
    private void immersive(){
        getWindow().setFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN,android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        getWindow().setStatusBarColor(Color.TRANSPARENT);getWindow().setNavigationBarColor(Color.TRANSPARENT);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus)immersive();}

    @Override public void onCreate(Bundle state){
        super.onCreate(state); immersive(); installAssets(); scanApps(); loadSelectedApps(); showWelcome();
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
            ()->{buildConsole();showTab("HOME");});
    }

    private final class SegmentedSpinner extends View{
        Paint p=new Paint(3);float angle=0;boolean running=true;
        SegmentedSpinner(){super(MainActivity.this);setAlpha(0f);post(new Runnable(){public void run(){if(!running)return;angle+=7;invalidate();postDelayed(this,16);}});}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,r=dp(11);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setStrokeCap(Paint.Cap.ROUND);
            for(int i=0;i<8;i++){p.setColor(Color.argb(55+i*22,150,198,244));c.drawArc(x-r,y-r,x+r,y+r,angle+i*45,24,false,p);}}
    }

    private void buildConsole(){
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        float screenWidthDp=getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density;
        float screenHeightDp=getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density;
        int topHeight=dp(Math.max(42f,Math.min(68f,screenHeightDp*.18f)));
        int footerHeight=dp(Math.max(22f,Math.min(34f,screenHeightDp*.09f)));
        int sideInset=dp(Math.max(12f,Math.min(42f,screenWidthDp*.04f)));
        FrameLayout top=new FrameLayout(this);top.setPadding(sideInset,dp(3),sideInset,dp(2));
        LinearLayout brand=new LinearLayout(this);brand.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.postlain_master);mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        brand.addView(mark,new LinearLayout.LayoutParams(dp(35),dp(35)));
        if(screenWidthDp>=520f){
            TextView word=text("POSTLAIN",11,TEXT,true);word.setLetterSpacing(.18f);
            LinearLayout.LayoutParams bl=new LinearLayout.LayoutParams(-2,-2);bl.leftMargin=dp(9);brand.addView(word,bl);
        }else{
            brand.removeAllViews();brand.addView(mark,new LinearLayout.LayoutParams(dp(29),dp(29)));
        }
        top.addView(brand,new FrameLayout.LayoutParams(-2,-1,Gravity.LEFT|Gravity.CENTER_VERTICAL));
        nav=new LinearLayout(this);nav.setGravity(Gravity.CENTER);top.addView(nav,new FrameLayout.LayoutParams(-2,Math.min(dp(44),topHeight),Gravity.CENTER));
        if(screenWidthDp>=520f){
            TextView device=text("KL7  /  CONSOLE",9,MUTED,true);device.setLetterSpacing(.12f);
            top.addView(device,new FrameLayout.LayoutParams(-2,-1,Gravity.RIGHT|Gravity.CENTER_VERTICAL));
        }
        root.addView(top,new LinearLayout.LayoutParams(-1,topHeight));
        View rule=new View(this);rule.setBackgroundColor(Color.rgb(27,37,52));root.addView(rule,new LinearLayout.LayoutParams(-1,dp(1)));
        stage=new FrameLayout(this);root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        footer=new LinearLayout(this);footer.setGravity(Gravity.CENTER_VERTICAL);footer.setPadding(sideInset,0,sideInset,0);
        TextView hints=text(screenWidthDp<520f?"✕ SELECT     ○ BACK     △ QUICK ACCESS":"✕  SELECT     ○  BACK     △  QUICK ACCESS     □  DETAILS",8.5f,MUTED,false);
        hints.setLetterSpacing(.08f);footer.addView(hints);
        if(screenWidthDp>=520f){
            TextView build=text("POSTLAIN  •  KL7",8,Color.rgb(91,107,129),true);
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-1,1f);
            build.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);footer.addView(build,bp);
        }
        root.addView(footer,new LinearLayout.LayoutParams(-1,footerHeight));
        overlayHost=new FrameLayout(this);overlayHost.setVisibility(View.GONE);
        setContentView(root);immersive();
    }
    private void buildNav(){
        nav.removeAllViews();
        for(String n:new String[]{"HOME","LIBRARY","SYSTEM"}){
            LinearLayout tabItem=new LinearLayout(this);tabItem.setOrientation(LinearLayout.VERTICAL);
            tabItem.setGravity(Gravity.CENTER);float widthDp=getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density;int tabPad=dp(widthDp<520f?10:20);tabItem.setPadding(tabPad,0,tabPad,0);
            TextView item=text(n,11,n.equals(tab)?TEXT:Color.rgb(151,164,183),n.equals(tab));
            item.setGravity(Gravity.CENTER);item.setLetterSpacing(.16f);
            tabItem.addView(item,new LinearLayout.LayoutParams(-2,0,1f));
            View indicator=new View(this);
            indicator.setBackgroundColor(n.equals(tab)?Color.rgb(133,190,239):Color.TRANSPARENT);
            LinearLayout.LayoutParams indicatorLp=new LinearLayout.LayoutParams(dp(26),dp(2));
            indicatorLp.bottomMargin=dp(5);tabItem.addView(indicator,indicatorLp);
            tabItem.setFocusable(true);tabItem.setClickable(true);
            tabItem.setOnFocusChangeListener((v,focused)->{
                if(focused&&!n.equals(tab))v.setAlpha(1f);
                else v.setAlpha(n.equals(tab)?1f:.72f);
            });
            tabItem.setOnClickListener(v->showTab(n));
            nav.addView(tabItem,new LinearLayout.LayoutParams(-2,-1));
        }
    }
    private void showTab(String name){
        tab=name;quickOpen=false;buildNav();stage.removeAllViews();
        if("HOME".equals(name))home();else if("LIBRARY".equals(name))library();else system();
        stage.addView(overlayHost,new FrameLayout.LayoutParams(-1,-1));overlayHost.setVisibility(View.GONE);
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
    private void home(){
        final ResolveInfo game=selected!=null?selected:firstGame();
        FrameLayout canvas=new FrameLayout(this);
        canvas.setBackgroundColor(Color.rgb(3,7,14));
        stage.addView(canvas,new FrameLayout.LayoutParams(-1,-1));

        ImageView backdrop=new ImageView(this);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        String art=heroArtUri();
        if(!art.isEmpty()){
            try{backdrop.setImageURI(android.net.Uri.parse(art));}catch(Exception ignored){}
        }else if(game!=null){
            backdrop.setImageDrawable(game.loadIcon(getPackageManager()));
            backdrop.setAlpha(.13f);
        }
        canvas.addView(backdrop,new FrameLayout.LayoutParams(-1,-1));

        View atmosphere=new View(this){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                float w=getWidth(),h=getHeight();
                p.setShader(new LinearGradient(0,0,w*.88f,h*.10f,
                    new int[]{0xF5030710,0xD9030710,0x64030710,0x16030710},
                    new float[]{0f,.43f,.76f,1f},Shader.TileMode.CLAMP));
                c.drawRect(0,0,w,h,p);p.setShader(null);
                p.setShader(new LinearGradient(0,h*.48f,0,h,
                    new int[]{0x00030710,0xE8030710,0xFF030710},null,Shader.TileMode.CLAMP));
                c.drawRect(0,h*.42f,w,h,p);p.setShader(null);
            }
        };
        canvas.addView(atmosphere,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        float widthDp=getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density;
        float heightDp=getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density;
        int railHeight=dp(Math.max(58f,Math.min(94f,heightDp*.25f)));
        int heroInset=dp(Math.max(22f,Math.min(64f,widthDp*.06f)));
        content.setPadding(heroInset,dp(8),dp(14),railHeight+dp(14));
        FrameLayout.LayoutParams contentLp=new FrameLayout.LayoutParams(
            (int)(getResources().getDisplayMetrics().widthPixels*.70f),-1,Gravity.LEFT|Gravity.CENTER_VERTICAL);
        canvas.addView(content,contentLp);

        TextView eyebrow=text(game==null?"YOUR CONSOLE":"FEATURED GAME",10,Color.rgb(169,205,239),true);
        eyebrow.setLetterSpacing(.24f);content.addView(eyebrow);

        float heroTitleSize=Math.max(22f,Math.min(46f,heightDp*.09f));
        TextView title=text(game==null?"Welcome to your\ngame space":game.loadLabel(getPackageManager()).toString(),
            heroTitleSize,TEXT,true);
        title.setMaxLines(2);title.setLetterSpacing(-.035f);title.setShadowLayer(dp(16),0,dp(2),0xAA000000);
        LinearLayout.LayoutParams titleLp=new LinearLayout.LayoutParams(-1,-2);
        titleLp.topMargin=dp(Math.max(7f,Math.min(14f,heightDp*.045f)));titleLp.bottomMargin=dp(5);content.addView(title,titleLp);

        TextView subtitle=text(game==null?"Choose the games you want to see here":"READY TO PLAY  •  TECNO KL7",
            10,Color.rgb(211,220,233),true);
        subtitle.setLetterSpacing(.14f);content.addView(subtitle);

        LinearLayout actions=new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsLp=new LinearLayout.LayoutParams(-1,dp(Math.max(36f,Math.min(48f,heightDp*.16f))));
        actionsLp.topMargin=dp(Math.max(10f,Math.min(25f,heightDp*.07f)));content.addView(actions,actionsLp);
        TextView play=heroAction("▶   PLAY GAME",true);
        play.setEnabled(game!=null);play.setAlpha(game==null?.45f:1f);
        play.setOnClickListener(v->{if(game!=null)launch(game);});
        actions.addView(play,new LinearLayout.LayoutParams(-2,-1));
        TextView artButton=heroAction("＋   SET GAME ART",false);
        LinearLayout.LayoutParams artLp=new LinearLayout.LayoutParams(-2,-1);
        artLp.leftMargin=dp(10);actions.addView(artButton,artLp);
        artButton.setOnClickListener(v->chooseHeroArtwork());

        TextView collection=text("YOUR GAMES",9,Color.rgb(190,204,222),true);
        collection.setLetterSpacing(.22f);
        FrameLayout.LayoutParams collectionLp=new FrameLayout.LayoutParams(-2,dp(18),Gravity.BOTTOM|Gravity.LEFT);
        collectionLp.leftMargin=heroInset;collectionLp.bottomMargin=railHeight+dp(4);canvas.addView(collection,collectionLp);

        HorizontalScrollView railScroll=new HorizontalScrollView(this);
        railScroll.setHorizontalScrollBarEnabled(false);railScroll.setClipToPadding(false);
        LinearLayout rail=new LinearLayout(this);rail.setGravity(Gravity.CENTER_VERTICAL);
        rail.setPadding(heroInset,dp(3),heroInset,dp(4));railScroll.addView(rail);
        FrameLayout.LayoutParams railLp=new FrameLayout.LayoutParams(-1,railHeight,Gravity.BOTTOM);
        railLp.bottomMargin=dp(3);canvas.addView(railScroll,railLp);
        int count=0;
        for(ResolveInfo item:selectedApps()){if(count++>=12)break;addRailItem(rail,item,item==game);}
        if(count==0){
            TextView empty=text("ADD GAMES TO YOUR LIBRARY  ›",10,Color.rgb(190,204,222),true);
            empty.setPadding(dp(8),0,dp(8),0);empty.setFocusable(true);
            empty.setOnClickListener(v->showTab("LIBRARY"));rail.addView(empty);
        }
        play.requestFocus();
        canvas.setAlpha(0f);canvas.setTranslationY(dp(10));
        canvas.animate().alpha(1f).translationY(0).setDuration(460)
            .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }
    private TextView heroAction(String label,boolean primary){
        TextView v=text(label,10,primary?Color.WHITE:TEXT,true);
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

    private void addRailItem(LinearLayout rail,ResolveInfo app,boolean active){
        LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);item.setGravity(Gravity.CENTER);item.setPadding(dp(7),dp(5),dp(7),dp(4));
        ImageView cover=new ImageView(this);cover.setImageDrawable(app.loadIcon(getPackageManager()));cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
        item.addView(cover,new LinearLayout.LayoutParams(dp(active?58:48),dp(active?58:48)));
        View marker=new View(this);marker.setBackgroundColor(active?ACCENT:Color.TRANSPARENT);LinearLayout.LayoutParams ml=new LinearLayout.LayoutParams(dp(active?38:12),dp(2));ml.topMargin=dp(5);item.addView(marker,ml);
        item.setAlpha(active?1f:.72f);item.setFocusable(true);item.setClickable(true);
        item.setOnFocusChangeListener((v,has)->{v.animate().scaleX(has?1.10f:1f).scaleY(has?1.10f:1f).setDuration(120).start();v.setAlpha(has?1f:(active?.72f:.62f));});
        item.setOnClickListener(v->{selected=app;showTab("HOME");});item.setOnLongClickListener(v->{selected=app;showGameDetails(app);return true;});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(76),dp(80));lp.rightMargin=dp(7);rail.addView(item,lp);
    }

    private void showGameDetails(ResolveInfo a){
        if(a==null)return;new android.app.AlertDialog.Builder(this).setTitle(a.loadLabel(getPackageManager()))
            .setMessage("Package: "+a.activityInfo.packageName+"\nCategory: "+(isGame(a)?"Game":"Application"))
            .setNegativeButton("CLOSE",null).setPositiveButton("PLAY",(d,w)->launch(a)).show();
    }
    private void launch(ResolveInfo a){
        try{Intent i=new Intent(Intent.ACTION_MAIN);i.addCategory(Intent.CATEGORY_LAUNCHER);i.setClassName(a.activityInfo.packageName,a.activityInfo.name);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);}catch(Exception ignored){}
    }

    private void library(){
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(42),dp(20),dp(42),dp(14));
        stage.addView(page,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout heading=new LinearLayout(this);heading.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(heading,new LinearLayout.LayoutParams(-1,dp(48)));
        LinearLayout titles=new LinearLayout(this);titles.setOrientation(LinearLayout.VERTICAL);
        heading.addView(titles,new LinearLayout.LayoutParams(0,-2,1f));
        TextView eyebrow=text("YOUR COLLECTION",9,ACCENT,true);eyebrow.setLetterSpacing(.22f);titles.addView(eyebrow);
        TextView title=text("GAME LIBRARY",25,TEXT,true);title.setLetterSpacing(.04f);title.setPadding(0,dp(3),0,0);titles.addView(title);
        TextView total=text(String.format(Locale.ROOT,"%02d TITLES",selectedPackages.size()),9,MUTED,true);
        heading.addView(total,new LinearLayout.LayoutParams(-2,-1));
        View divider=new View(this);divider.setBackgroundColor(Color.rgb(29,43,60));
        LinearLayout.LayoutParams dl=new LinearLayout.LayoutParams(-1,dp(1));dl.topMargin=dp(10);dl.bottomMargin=dp(9);page.addView(divider,dl);

        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(controls,new LinearLayout.LayoutParams(-1,dp(38)));
        for(String f:new String[]{"ALL","GAMES","APPS"}){
            TextView b=text(f,9,f.equals(filter)?TEXT:MUTED,true);b.setGravity(Gravity.CENTER);
            b.setPadding(dp(15),0,dp(15),0);
            if(f.equals(filter))b.setBackground(shape(Color.rgb(20,42,66),Color.rgb(92,151,205),4));
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-2,-1);bp.rightMargin=dp(7);controls.addView(b,bp);
            b.setFocusable(true);b.setOnClickListener(v->{filter=f;showTab("LIBRARY");});
        }
        TextView add=text("+  ADD GAMES",9,ACCENT,true);add.setGravity(Gravity.CENTER);
        add.setPadding(dp(12),0,dp(12),0);add.setBackground(shape(Color.rgb(10,22,36),Color.rgb(48,80,112),4));
        add.setFocusable(true);add.setOnClickListener(v->showAndroidAppPicker());
        LinearLayout.LayoutParams al=new LinearLayout.LayoutParams(-2,-1);al.leftMargin=dp(5);controls.addView(add,al);

        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        LinearLayout.LayoutParams sl=new LinearLayout.LayoutParams(-1,0,1f);sl.topMargin=dp(10);page.addView(scroll,sl);
        GridLayout grid=new GridLayout(this);grid.setColumnCount(Math.max(2,Math.min(7,getResources().getDisplayMetrics().widthPixels/Math.max(1,dp(205)))));
        grid.setUseDefaultMargins(false);scroll.addView(grid);
        List<ResolveInfo> collection=new ArrayList<>();
        for(ResolveInfo app:selectedApps()){
            if("GAMES".equals(filter)&&!isGame(app))continue;
            if("APPS".equals(filter)&&isGame(app))continue;
            collection.add(app);
        }
        int columns=grid.getColumnCount();
        int width=(getResources().getDisplayMetrics().widthPixels-dp(84))/columns;
        for(ResolveInfo app:collection){
            FrameLayout tile=new FrameLayout(this);
            tile.setBackground(shape(Color.rgb(10,18,30),Color.rgb(39,57,78),7));
            tile.setClipToOutline(true);
            LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
            tile.addView(card,new FrameLayout.LayoutParams(-1,-1));
            FrameLayout artwork=new FrameLayout(this);
            artwork.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF203B59,0xFF101C2D,0xFF080E18}));
            card.addView(artwork,new LinearLayout.LayoutParams(-1,0,1f));
            String art=getSharedPreferences(PREFS,MODE_PRIVATE).getString("hero_art_"+app.activityInfo.packageName,"");
            if(!art.isEmpty()){
                ImageView cover=new ImageView(this);cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
                try{cover.setImageURI(android.net.Uri.parse(art));}catch(Exception ignored){}
                artwork.addView(cover,new FrameLayout.LayoutParams(-1,-1));
            }else{
                View glow=new View(this);glow.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0x553C8ACB,0x00203B59,0x553B4B7A}));
                artwork.addView(glow,new FrameLayout.LayoutParams(-1,-1));
                ImageView icon=new ImageView(this);icon.setImageDrawable(app.loadIcon(getPackageManager()));
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(dp(68),dp(68),Gravity.CENTER);
                artwork.addView(icon,ip);
            }
            TextView type=text(isGame(app)?"GAME  /  ANDROID":"APP  /  ANDROID",8,Color.rgb(158,193,226),true);
            type.setLetterSpacing(.14f);type.setPadding(dp(11),dp(8),dp(8),0);card.addView(type);
            TextView name=text(app.loadLabel(getPackageManager()).toString(),11,TEXT,true);
            name.setMaxLines(1);name.setSingleLine(true);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setPadding(dp(11),dp(4),dp(8),dp(11));card.addView(name);
            GridLayout.LayoutParams gp=new GridLayout.LayoutParams();gp.width=width-dp(12);gp.height=dp(190);
            gp.setMargins(dp(5),dp(5),dp(7),dp(8));grid.addView(tile,gp);
            tile.setFocusable(true);tile.setClickable(true);
            tile.setOnFocusChangeListener((v,focused)->{
                v.animate().scaleX(focused?1.045f:1f).scaleY(focused?1.045f:1f).setDuration(140).start();
                v.setBackground(shape(focused?Color.rgb(18,37,57):Color.rgb(10,18,30),
                    focused?Color.rgb(151,205,249):Color.rgb(39,57,78),7));
            });
            tile.setOnClickListener(v->{selected=app;showGameDetails(app);});
            tile.setOnLongClickListener(v->{selected=app;launch(app);return true;});
        }
        if(collection.isEmpty()){
            LinearLayout empty=new LinearLayout(this);empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);empty.setPadding(dp(20),dp(25),dp(20),dp(25));
            TextView icon=text("＋",34,ACCENT,true);icon.setGravity(Gravity.CENTER);empty.addView(icon);
            TextView message=text(selectedPackages.isEmpty()?"YOUR LIBRARY IS EMPTY":"NO TITLES IN THIS CATEGORY",13,TEXT,true);
            message.setGravity(Gravity.CENTER);message.setPadding(0,dp(8),0,dp(5));empty.addView(message);
            TextView detail=text("Add games and apps to build your collection.",10,MUTED,false);
            detail.setGravity(Gravity.CENTER);empty.addView(detail);
            empty.setFocusable(true);empty.setOnClickListener(v->showAndroidAppPicker());
            page.addView(empty,new LinearLayout.LayoutParams(-1,0,1f));
        }
    }

    private static final int REQUEST_MEDIA_TREE=4102;
    private void cinema(){
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);page.setPadding(dp(54),dp(28),dp(54),dp(20));
        stage.addView(page,new FrameLayout.LayoutParams(-1,-1));
        TextView eyebrow=text("POSTLAIN CINEMA",10,ACCENT,true);eyebrow.setLetterSpacing(.22f);page.addView(eyebrow);
        TextView title=text("Your screen. Your collection.",30,TEXT,true);title.setPadding(0,dp(12),0,dp(8));page.addView(title);
        TextView sub=text("A dedicated home for your movies, series and anime.",12,MUTED,false);page.addView(sub);
        View gap=new View(this);page.addView(gap,new LinearLayout.LayoutParams(1,dp(24)));
        TextView sourceTitle=text("MEDIA SOURCES",10,MUTED,true);sourceTitle.setLetterSpacing(.18f);page.addView(sourceTitle);
        TextView sourceCount=text(getMediaSources().size()+" FOLDERS CONNECTED",12,TEXT,true);sourceCount.setPadding(0,dp(10),0,dp(16));page.addView(sourceCount);
        TextView add=text("+  ADD VIDEO FOLDER",11,TEXT,true);add.setGravity(Gravity.CENTER);add.setBackground(shape(Color.rgb(24,67,105),Color.rgb(76,139,194),4));add.setFocusable(true);add.setOnClickListener(v->openMediaFolderPicker());
        page.addView(add,new LinearLayout.LayoutParams(dp(230),dp(48)));
        TextView note=text("Your media stays on your device. POSTLAIN only indexes folders you explicitly grant access to.",10,MUTED,false);note.setPadding(0,dp(18),0,0);page.addView(note);
        TextView empty=text("YOUR CINEMA IS READY FOR CONTENT",10,Color.rgb(104,124,148),true);empty.setGravity(Gravity.CENTER);LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(-1,0,1);page.addView(empty,ep);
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
            showTab("SYSTEM");
        }
    }
    private void system(){
        if(!systemSection.isEmpty()){systemDetail();return;}
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(58),dp(24),dp(58),dp(18));
        stage.addView(page,new FrameLayout.LayoutParams(-1,-1));
        TextView title=text("SETTINGS",27,TEXT,true);title.setLetterSpacing(.04f);page.addView(title);
        TextView subtitle=text("CONSOLE PREFERENCES",9,MUTED,true);
        subtitle.setLetterSpacing(.2f);subtitle.setPadding(0,dp(7),0,dp(18));page.addView(subtitle);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);scroll.addView(list);
        settingRow(list,"PERSONALIZATION","Interface scale and visual preferences",()->openSystemSection("PERSONALIZATION"));
        settingRow(list,"DISPLAY","Landscape layout, fullscreen and interface scale",()->openSystemSection("DISPLAY"));
        settingRow(list,"AUDIO","Startup sound",()->openSystemSection("AUDIO"));
        settingRow(list,"CONTROLLER","Connected input devices and button mapping",()->openSystemSection("CONTROLLER"));
        settingRow(list,"ANDROID GAMES",selectedPackages.size()+" games selected",()->openSystemSection("ANDROID GAMES"));
        settingRow(list,"MEDIA SOURCES",getMediaSources().size()+" folders authorized",()->openSystemSection("MEDIA SOURCES"));
        settingRow(list,"GAME BOOSTER","Supported launch behavior and platform limits",()->openSystemSection("GAME BOOSTER"));
        settingRow(list,"GRAPHICS & ENGINE","Vulkan and private driver information",()->openSystemSection("GRAPHICS & ENGINE"));
        settingRow(list,"ABOUT POSTLAIN","Build and device information",()->openSystemSection("ABOUT POSTLAIN"));
    }
    private void openSystemSection(String section){systemSection=section;stage.removeAllViews();system();}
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
        new android.app.AlertDialog.Builder(this).setTitle("INTERFACE SCALE")
            .setSingleChoiceItems(labels,checked,(dialog,which)->{
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().putFloat("console_ui_scale",values[which]).apply();
                dialog.dismiss();systemSection="DISPLAY";showTab("SYSTEM");
            }).setNegativeButton("CANCEL",null).show();
    }
    private void settingRow(LinearLayout parent,String heading,String detail,Runnable action){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);row.setPadding(dp(18),dp(13),dp(18),dp(13));
        row.setBackground(shape(Color.rgb(8,15,26),Color.rgb(27,42,60),5));row.setFocusable(true);row.setClickable(true);
        TextView h=text(heading,11,TEXT,true);h.setLetterSpacing(.12f);row.addView(h);
        TextView d=text(detail,9,MUTED,false);d.setPadding(0,dp(5),0,0);row.addView(d);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(7);parent.addView(row,lp);
        row.setOnClickListener(v->action.run());row.setOnFocusChangeListener((v,focused)->v.setBackground(shape(focused?Color.rgb(16,34,53):Color.rgb(8,15,26),focused?ACCENT:Color.rgb(27,42,60),5)));
    }
    private void showInfo(String title,String message){
        new android.app.AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("DONE",null).show();
    }
    private void showMediaSources(){
        List<String> uris=new ArrayList<>(getMediaSources());
        String[] labels=new String[uris.size()+1];labels[0]="+ Add folder";
        for(int i=0;i<uris.size();i++)labels[i+1]=android.net.Uri.parse(uris.get(i)).getLastPathSegment();
        new android.app.AlertDialog.Builder(this).setTitle("MEDIA SOURCES")
            .setItems(labels,(d,which)->{if(which==0){openMediaFolderPicker();return;}
                String uri=uris.get(which-1);Set<String> updated=getMediaSources();updated.remove(uri);
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().putStringSet("media_tree_uris",updated).apply();
                try{getContentResolver().releasePersistableUriPermission(android.net.Uri.parse(uri),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
                showTab("SYSTEM");
            }).setNegativeButton("CLOSE",null).show();
    }
    private LinearLayout systemPanel(){LinearLayout p=new LinearLayout(this);p.setOrientation(LinearLayout.VERTICAL);p.setBackground(shape(Color.rgb(8,15,26),Color.rgb(31,48,68),4));return p;}
    private void runProbe(){
        if(probeRunning||gpuSurface==null)return;Surface s=gpuSurface.getHolder().getSurface();if(s==null||!s.isValid())return;
        if(computePath.isEmpty()||vertexPath.isEmpty()||fragmentPath.isEmpty()){panvkStatus.setText("SPIR-V assets missing");return;}
        probeRunning=true;stockStatus.setText("Stock Vulkan: running");panvkStatus.setText("Private PanVK: running");
        String dir=getApplicationInfo().nativeLibraryDir;
        new Thread(()->{String a,b;try{a=nativeStockSurfaceReport(vertexPath,fragmentPath,s);b=nativePanvkReport(dir,computePath,vertexPath,fragmentPath,s);}catch(Throwable e){a="Stock Vulkan: "+e;b="Private PanVK: "+e;}
            final String x=a,y=b;runOnUiThread(()->{if(stockStatus!=null)stockStatus.setText(x);if(panvkStatus!=null)panvkStatus.setText(y);probeRunning=false;probeRequested=false;});
        },"KL7-GPU-Diagnostics").start();
    }

    private void toggleQuick(){
        if(quickOpen){overlayHost.removeAllViews();overlayHost.setVisibility(View.GONE);quickOpen=false;return;}
        quickOpen=true;overlayHost.setVisibility(View.VISIBLE);overlayHost.removeAllViews();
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
    }
    private void quickItem(LinearLayout p,String label,Runnable action){TextView t=text(label,11,TEXT,true);t.setPadding(dp(12),0,dp(12),0);t.setBackground(shape(Color.rgb(14,27,43),Color.rgb(31,52,75),3));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48));lp.topMargin=dp(8);p.addView(t,lp);t.setFocusable(true);t.setOnClickListener(v->action.run());}

    @Override public boolean onKeyDown(int key,KeyEvent e){
        if(key==KeyEvent.KEYCODE_MENU||key==KeyEvent.KEYCODE_BUTTON_MODE||key==KeyEvent.KEYCODE_SETTINGS){toggleQuick();return true;}
        if(key==KeyEvent.KEYCODE_BACK){if(quickOpen){toggleQuick();return true;}if(!"HOME".equals(tab)){showTab("HOME");return true;}}
        if(key==KeyEvent.KEYCODE_BUTTON_A||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_DPAD_CENTER){return super.onKeyDown(key,e);}
        if(key==KeyEvent.KEYCODE_BUTTON_B){if(!"HOME".equals(tab)){showTab("HOME");return true;}return super.onKeyDown(key,e);}
        if(key==KeyEvent.KEYCODE_BUTTON_X){if(selected!=null){launch(selected);return true;}}
        if(key==KeyEvent.KEYCODE_BUTTON_Y){toggleQuick();return true;}
        if(key==KeyEvent.KEYCODE_BUTTON_L1){showTab("HOME");return true;}
        if(key==KeyEvent.KEYCODE_BUTTON_R1){showTab("LIBRARY");return true;}
        return super.onKeyDown(key,e);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(event.getAction()==KeyEvent.ACTION_DOWN){
            int k=event.getKeyCode();
            if(k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_DPAD_RIGHT||k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_DOWN){
                View focused=getCurrentFocus();if(focused==null){stage.requestFocus();return true;}
            }
        }
        return super.dispatchKeyEvent(event);
    }
}
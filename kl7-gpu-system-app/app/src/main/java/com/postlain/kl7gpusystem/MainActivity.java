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
    private void showAndroidAppPicker() {
        scanApps();
        LinearLayout choices = new LinearLayout(this);
        choices.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(choices);
        android.app.Dialog picker = panel("Add game", scroll);
        for (ResolveInfo game : apps) {
            String pkg = game.activityInfo.packageName;
            if (selectedPackages.contains(pkg)) continue;
            settingRow(choices, game.loadLabel(getPackageManager()).toString(), pkg, () -> {
                selectedPackages.add(pkg);
                persistSelectedApps();
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("focused_game", pkg).apply();
                picker.dismiss();
                showTab("HOME");
            });
        }
        if (choices.getChildCount()==0) choices.addView(text("All available apps are in your library",14,TEXT,false));
        picker.show();
    }

    private android.app.Dialog panel(String heading, View content) {
        android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18),dp(12),dp(18),dp(12));
        body.setBackground(shape(0xff112133,0xff52677a,10));
        TextView title = text(heading,18,TEXT,true);
        body.addView(title);
        body.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        TextView close = heroAction("Close",false);
        body.addView(close);
        close.setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(body);
        dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.getWindow().setLayout(Math.min(dp(460), getResources().getDisplayMetrics().widthPixels),
                Math.round(getResources().getDisplayMetrics().heightPixels*.84f));
        return dialog;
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
        super.onCreate(state);
        sounds=new android.media.SoundPool.Builder().setMaxStreams(1).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()).build();
        int[] files={R.raw.move,R.raw.confirm,R.raw.back};
        for(int i=0;i<files.length;i++)cues[i]=sounds.load(this,files[i],1);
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
            ()->{buildConsole();showTab("HOME");});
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

    private void buildConsole() {
        shell = new FrameLayout(this);
        shell.setBackgroundColor(BG);
        stage = new FrameLayout(this);
        shell.addView(stage);
        FrameLayout bar = new FrameLayout(this);
        bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xcc080c13, 0x00080c13}));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.postlain_master);
        FrameLayout.LayoutParams brand = new FrameLayout.LayoutParams(dp(48), dp(38), Gravity.LEFT | Gravity.CENTER_VERTICAL);
        brand.leftMargin = dp(20);
        bar.addView(logo, brand);
        nav = new LinearLayout(this);
        bar.addView(nav, new FrameLayout.LayoutParams(-2, -1, Gravity.CENTER));
        TextClock clock = new TextClock(this);
        clock.setTextColor(TEXT);
        clock.setGravity(Gravity.CENTER);
        bar.addView(clock, new FrameLayout.LayoutParams(dp(70), -1, Gravity.RIGHT));
        header = bar;
        shell.addView(bar, new FrameLayout.LayoutParams(-1, dp(45), Gravity.TOP));
        overlayHost = new FrameLayout(this);
        shell.addView(overlayHost);
        overlayHost.setVisibility(View.GONE);
        setContentView(shell);
        immersive();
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
        stage.setPadding(0, "HOME".equals(name) ? 0 : dp(45), 0, 0);
        if("HOME".equals(name))home();else if("LIBRARY".equals(name))library();else system();
        overlayHost.setVisibility(View.GONE);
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
    private void home() {
        List<ResolveInfo> games = selectedApps();
        FrameLayout scene = new FrameLayout(this);
        scene.setBackgroundResource(R.drawable.postlain_horizon);
        stage.addView(scene);
        ImageView backdrop = new ImageView(this);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        scene.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x18050a10, 0x08050a10, 0xe9060a12}));
        scene.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout shelf = new LinearLayout(this);
        shelf.setOrientation(LinearLayout.VERTICAL);
        shelf.setPadding(dp(26), 0, dp(20), dp(10));
        scene.addView(shelf, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        TextView title = text(games.isEmpty() ? "Your games" : "", 22, TEXT, true);
        title.setSingleLine();
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        shelf.addView(title);
        if (games.isEmpty()) {
            TextView add = heroAction("+   Add game", true);
            shelf.addView(add, new LinearLayout.LayoutParams(dp(145), dp(40)));
            add.setOnClickListener(v -> showAndroidAppPicker());
            add.requestFocus();
            return;
        }
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        shelf.addView(scroll);
        LinearLayout rail = new LinearLayout(this);
        rail.setPadding(dp(3), dp(5), dp(3), dp(4));
        scroll.addView(rail);
        String previous = getSharedPreferences(PREFS, MODE_PRIVATE).getString("focused_game", "");
        View initial = null;
        for (ResolveInfo game : games) {
            String pkg = game.activityInfo.packageName;
            String label = game.loadLabel(getPackageManager()).toString();
            String uri = getSharedPreferences(PREFS, MODE_PRIVATE).getString("hero_art_" + pkg, "");
            FrameLayout card = new FrameLayout(this);
            card.setFocusable(true);
            card.setContentDescription(label);
            ImageView art = new ImageView(this);
            art.setScaleType(ImageView.ScaleType.FIT_CENTER);
            art.setImageDrawable(game.loadIcon(getPackageManager()));
            card.setPadding(dp(4), dp(4), dp(4), dp(4));
            card.addView(art);
            if (!uri.isEmpty()) loadCover(art, uri, dp(105), false);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(91), dp(91));
            size.rightMargin = dp(6);
            rail.addView(card, size);
            card.setBackground(shape(0xff18283a, 0xff405167, 6));
            card.setOnFocusChangeListener((v, focused) -> {
                card.setBackground(shape(focused ? 0xffede2c7 : 0xff18283a,
                        focused ? Color.WHITE : 0xff405167, 6));
                if (!focused) return;
                cue(0);
                selected = game;
                title.setText(label);
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("focused_game", pkg).apply();
                backdrop.setTag(uri);
                backdrop.setImageDrawable(null);
                if (!uri.isEmpty()) loadCover(backdrop, uri, getResources().getDisplayMetrics().widthPixels, true);
            });
            card.setOnClickListener(v -> { selected = game; launch(game); });
            card.setOnLongClickListener(v -> { selected = game; chooseHeroArtwork(); return true; });
            if (initial == null || previous.equals(pkg)) initial = card;
        }
        initial.setFocusableInTouchMode(true);
        initial.requestFocus();
    }

    private final java.util.concurrent.ExecutorService artworkWorker =
            java.util.concurrent.Executors.newFixedThreadPool(2);

    private void loadCover(ImageView target, String source, int width, boolean fade) {
        target.setTag(source);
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
                    target.post(() -> {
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

    private void showGameDetails(ResolveInfo game) {
        if(game==null)return;
        selected=game;
        LinearLayout list=new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll=new ScrollView(this);
        scroll.addView(list);
        android.app.Dialog dialog=panel(game.loadLabel(getPackageManager()).toString(),scroll);
        settingRow(list,"Play",game.activityInfo.packageName,()->{dialog.dismiss();launch(game);});
        settingRow(list,"Artwork","Choose a cover image",()->{dialog.dismiss();chooseHeroArtwork();});
        settingRow(list,"Remove","Remove from collection",()->{
            selectedPackages.remove(game.activityInfo.packageName);
            persistSelectedApps();
            dialog.dismiss();
            showTab(tab);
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
        sounds.play(cues[index],.45f,.45f,1,0,1f);
    }
    private String search = "";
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
        for(String f:new String[]{"NAME","RECENT"}){
            TextView b=text(f,9,f.equals(filter)?TEXT:MUTED,true);b.setGravity(Gravity.CENTER);
            b.setPadding(dp(15),0,dp(15),0);
            if(f.equals(filter))b.setBackground(shape(Color.rgb(20,42,66),Color.rgb(92,151,205),4));
            LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-2,-1);bp.rightMargin=dp(7);controls.addView(b,bp);
            b.setFocusable(true);b.setOnClickListener(v->{filter=f;showTab("LIBRARY");});
        }
        TextView find = heroAction(search.isEmpty() ? "Search" : search, false);
        controls.addView(find);
        find.setOnClickListener(v -> {
            EditText input = new EditText(this);
            input.setSingleLine(true);
            input.setText(search);
            new android.app.AlertDialog.Builder(this).setTitle("Search library").setView(input)
                    .setPositiveButton("Search", (d, w) -> {search=input.getText().toString(); showTab("LIBRARY");})
                    .setNeutralButton("Clear", (d,w) -> {search="";showTab("LIBRARY");}).show();
        });
        TextView add=text("+  ADD GAMES",9,ACCENT,true);add.setGravity(Gravity.CENTER);
        add.setPadding(dp(12),0,dp(12),0);add.setBackground(shape(Color.rgb(10,22,36),Color.rgb(48,80,112),4));
        add.setFocusable(true);add.setOnClickListener(v->showAndroidAppPicker());
        LinearLayout.LayoutParams al=new LinearLayout.LayoutParams(-2,-1);al.leftMargin=dp(5);controls.addView(add,al);

        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        LinearLayout.LayoutParams sl=new LinearLayout.LayoutParams(-1,0,1f);sl.topMargin=dp(10);page.addView(scroll,sl);
        GridLayout grid=new GridLayout(this);grid.setColumnCount(Math.max(2,Math.min(7,getResources().getDisplayMetrics().widthPixels/Math.max(1,dp(205)))));
        grid.setUseDefaultMargins(false);scroll.addView(grid);
        List<ResolveInfo> collection = selectedApps();
        if (filter.equals("RECENT")) collection.sort(Comparator.comparingLong((ResolveInfo app) ->
                getPreferences(MODE_PRIVATE).getLong("played_" + app.activityInfo.packageName, 0)).reversed());
        collection.removeIf(app -> !app.loadLabel(getPackageManager()).toString()
                .toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT)));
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
                cover.setImageDrawable(app.loadIcon(getPackageManager()));loadCover(cover,art,width,false);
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
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(58),dp(24),dp(58),dp(18));
        stage.addView(page,new FrameLayout.LayoutParams(-1,-1));
        TextView title=text("SETTINGS",27,TEXT,true);title.setLetterSpacing(.04f);page.addView(title);
        TextView subtitle=text("CONSOLE PREFERENCES",9,MUTED,true);
        subtitle.setLetterSpacing(.2f);subtitle.setPadding(0,dp(7),0,dp(18));page.addView(subtitle);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);scroll.addView(list);
        settingRow(list,"PHONE LAUNCHER","Portrait apps",()->phoneMode(true));
        settingRow(list,"DEFAULT HOME","Choose Android home app",()->startActivity(new Intent(android.provider.Settings.ACTION_HOME_SETTINGS)));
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
        if(key==KeyEvent.KEYCODE_BUTTON_B || key==KeyEvent.KEYCODE_BACK)cue(2);
        if(key==KeyEvent.KEYCODE_BUTTON_B && quickOpen){toggleQuick();return true;}
        if(key==KeyEvent.KEYCODE_BUTTON_START||key==KeyEvent.KEYCODE_MENU||key==KeyEvent.KEYCODE_BUTTON_MODE||key==KeyEvent.KEYCODE_SETTINGS){toggleQuick();return true;}
        if(key==KeyEvent.KEYCODE_BACK){if(quickOpen){toggleQuick();return true;}if(!"HOME".equals(tab)){showTab("HOME");return true;}}
        if(key==KeyEvent.KEYCODE_BUTTON_A||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_DPAD_CENTER){return super.onKeyDown(key,e);}
        if(key==KeyEvent.KEYCODE_BUTTON_B){if(!"HOME".equals(tab)){showTab("HOME");return true;}return super.onKeyDown(key,e);}
        if(key==KeyEvent.KEYCODE_BUTTON_X){if(selected!=null){showGameDetails(selected);return true;}}
        if(key==KeyEvent.KEYCODE_BUTTON_Y){toggleQuick();return true;}
        if(key==KeyEvent.KEYCODE_BUTTON_L1){showTab("HOME");return true;}
        if(key==KeyEvent.KEYCODE_BUTTON_R1){showTab("LIBRARY");return true;}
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
        if(event.getAction()==KeyEvent.ACTION_DOWN){
            int k=event.getKeyCode();
            if(k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_DPAD_RIGHT||k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_DOWN){
                View focused=getCurrentFocus();if(stage!=null && focused==null){stage.requestFocus();return true;}
            }
        }
        return super.dispatchKeyEvent(event);
    }
}
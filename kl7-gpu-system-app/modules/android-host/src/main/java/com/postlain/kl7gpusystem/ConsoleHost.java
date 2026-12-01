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

public abstract class ConsoleHost extends FeatureHost {
    static { System.loadLibrary("kl7probe"); }
    native String nativeSystemReport();
    native String nativeStockSurfaceReport(String vertexShaderPath, String fragmentShaderPath, Surface surface);
    native String nativePanvkReport(String nativeLibraryDir, String computeShaderPath, String vertexShaderPath, String fragmentShaderPath, Surface surface);

    static final int BG=Color.rgb(3,6,12), TEXT=Color.rgb(242,246,252), MUTED=Color.rgb(151,164,183), ACCENT=Color.rgb(126,190,255);
    final com.postlain.kl7gpusystem.prism.PrismRuntime prism=new com.postlain.kl7gpusystem.prism.PrismRuntime();
    private com.postlain.kl7gpusystem.lingua.AndroidLinguaController lingua;
    void resetInterfaceTheme() {
        if (lingua != null) lingua.resetTheme();
        prism.reset();
    }
    String L(String key){return lingua==null?key:lingua.text(key);}
    String linguaFormat(String key,Object... args){
        if(lingua==null)return key;
        try{return new android.icu.text.MessageFormat(lingua.text(key),java.util.Locale.forLanguageTag(linguaLocaleTag())).format(args);}
        catch(IllegalArgumentException bad){return lingua.runtime().format(key,args);}
    }
    String interfaceLanguage(){return lingua==null?"en":lingua.preference();}
    boolean linguaAvailable(String tag){return lingua!=null&&lingua.available(tag);}
    String linguaLocaleTag(){return lingua==null?"en":lingua.runtime().selected();}
    String linguaRegionTag(){return lingua==null?"en":lingua.regionalLocale();}
    String linguaRegionPreference(){return lingua==null?"system":lingua.regionalPreference();}
    void chooseRegion(String selection){if(lingua!=null)lingua.chooseRegion(selection);}
    String linguaAudioPreference(){return lingua==null?"auto":lingua.mediaAudio();}
    String linguaSubtitlePreference(){return lingua==null?"auto":lingua.mediaSubtitle();}
    void chooseMediaAudio(String language){if(lingua!=null)lingua.chooseMediaAudio(language);}
    void chooseMediaSubtitle(String language){if(lingua!=null)lingua.chooseMediaSubtitle(language);}
    void showLanguagePicker(){
        if(lingua==null)return;
        java.util.List<String> tags=lingua.runtime().catalogTags();
        java.util.ArrayList<String> codes=new java.util.ArrayList<>();
        java.util.ArrayList<String> names=new java.util.ArrayList<>();
        codes.add("system");names.add(L("language.system"));
        java.util.Locale ui=java.util.Locale.forLanguageTag(linguaLocaleTag());
        for(String tag:tags){
            codes.add(tag);
            java.util.Locale candidate=java.util.Locale.forLanguageTag(tag);
            names.add(candidate.getDisplayName(candidate)+" · "+candidate.getDisplayName(ui));
        }
        showSystemChoices(L("language.interface"),names.toArray(new String[0]),
            codes.indexOf(interfaceLanguage()),index->chooseInterfaceLanguage(codes.get(index)));
    }
    void selectRegion(){
        String[] values={"system","en-US","vi-VN","fr-FR","de-DE","ja-JP","zh-CN","ar-SA","hi-IN"};
        String[] names={L("language.region.system"),"United States","Việt Nam","France","Deutschland","日本","中国","السعودية","भारत"};
        showSystemChoices(L("language.region"),names,java.util.Arrays.asList(values).indexOf(linguaRegionPreference()),
            index->chooseRegion(values[index]));
    }
    void showSystemChoices(String heading,String[] labels,int selected,java.util.function.IntConsumer onChoice){
        View origin=getCurrentFocus();
        LinearLayout choices=new LinearLayout(this);
        choices.setOrientation(LinearLayout.VERTICAL);
        android.app.Dialog dialog=compactPanel(heading,choices);
        View initial=null;
        for(int index=0;index<labels.length;index++){
            final int choice=index;
            TextView option=cinematicText((index==selected?"✓   ":"     ")+labels[index],29,index==selected);
            option.setContentDescription(labels[index]+(index==selected?", selected":""));
            option.setFocusable(true);option.setClickable(true);
            option.setPadding(ux(20),uy(12),ux(20),uy(12));
            option.setMinHeight(uy(72));
            choices.addView(option,new LinearLayout.LayoutParams(-1,-2));
            styleSystemRow(option,false);
            option.setOnFocusChangeListener((view,focused)->styleSystemRow(view,focused));
            option.setOnClickListener(view->{dialog.dismiss();onChoice.accept(choice);});
            if(initial==null||index==selected)initial=option;
        }
        dialog.setOnKeyListener((window,key,event)->{
            if(key==KeyEvent.KEYCODE_BUTTON_B){
                if(event.getAction()==KeyEvent.ACTION_UP)dialog.dismiss();
                return true;
            }
            if(key==KeyEvent.KEYCODE_BUTTON_A){
                View current=dialog.getCurrentFocus();
                if(event.getAction()==KeyEvent.ACTION_UP&&current!=null&&current.isClickable())
                    current.performClick();
                return true;
            }
            return false;
        });
        dialog.setOnDismissListener(window->{
            if(origin!=null&&origin.isAttachedToWindow()&&!origin.isInTouchMode())origin.requestFocus();
        });
        View focused=initial;
        dialog.show();
        if(focused!=null)focused.post(()->{
            if(dialog.isShowing()&&!focused.isInTouchMode())focused.requestFocus();
        });
    }
    void onLinguaRevision(String localeTag,long revision){
        if(stage==null||isFinishing()||isDestroyed())return;
        // Preserve running media on non-System tabs while refreshing navigation labels.
        if("SYSTEM".equals(tab))rebuildSystemWithFocus();
        else buildNav();
    }
    void chooseInterfaceLanguage(String selection){
        if(lingua==null)return;
        try {
            lingua.choose(selection);
            // Presentation updates are dispatched through the locale revision listener.
        }catch(IllegalArgumentException|IllegalStateException invalid){
            showInfo(L("language.title"),L("language.unavailable"));
        }
    }
    final Handler handler=new Handler(Looper.getMainLooper());
    final DiagnosticsAgent diagnostics=new DiagnosticsAgent(this);
    final PostlainFirmware firmware=new PostlainFirmware(this);
    private com.postlain.kl7gpusystem.corepro.AndroidCoreProBridge corePro;
    final List<ResolveInfo> apps=new ArrayList<>();
    final Set<String> selectedPackages=new LinkedHashSet<>();
    static final String PREFS="postlain_console";
    static final String KEY_SELECTED_APPS="selected_android_apps";
    StoreInstallCoordinator storeInstall;
    LinearLayout root, nav, footer;
    FrameLayout stage, overlayHost;
    String tab="HOME", filter="NAME", computePath="", vertexPath="", fragmentPath="", systemSection="";
    ResolveInfo selected;
    final ArrayList<View> homeCards=new ArrayList<>();
    int focusIndex=0;
    boolean quickOpen=false, probeRunning=false, probeRequested=false;
    SurfaceView gpuSurface;
    TextView stockStatus, panvkStatus;

    float consoleUnit(){
        android.util.DisplayMetrics m=getResources().getDisplayMetrics();
        return Math.min(m.widthPixels/960f,m.heightPixels/540f);
    }
    boolean consoleLandscape(){return getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;}
    int dp(float n){return Math.round(n*(consoleLandscape()?consoleUnit():getResources().getDisplayMetrics().density));}
    String deviceProfile(){return getSharedPreferences(PREFS,MODE_PRIVATE).getString("device_profile","balanced");}
    String configText(String en,String vi){return linguaLocaleTag().startsWith("vi")?vi:en;}
    String profileLabel(){switch(deviceProfile()){
        case "battery":return configText("Battery saver","Tiết kiệm pin");
        case "performance":return configText("Smooth display","Màn hình mượt");
        default:return configText("Balanced","Cân bằng");
    }}
    void applyDeviceConfiguration(){
        WindowManager.LayoutParams attrs=getWindow().getAttributes();
        attrs.preferredDisplayModeId=0;
        android.view.Display display=getWindowManager().getDefaultDisplay();
        android.view.Display.Mode current=display.getMode(), best=current;
        String profile=deviceProfile();
        for(android.view.Display.Mode mode:display.getSupportedModes()){
            if(mode.getPhysicalWidth()!=current.getPhysicalWidth()||mode.getPhysicalHeight()!=current.getPhysicalHeight())continue;
            if(("battery".equals(profile)&&mode.getRefreshRate()<best.getRefreshRate())||
               ("performance".equals(profile)&&mode.getRefreshRate()>best.getRefreshRate()))best=mode;
        }
        if(!"balanced".equals(profile))attrs.preferredDisplayModeId=best.getModeId();
        getWindow().setAttributes(attrs);
        if(getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("keep_awake",false))
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    void openAndroidSetting(String action){
        try{startActivity(new android.content.Intent(action));}
        catch(android.content.ActivityNotFoundException|SecurityException ex){showInfo(configText("Android settings","Cài đặt Android"),configText("Not available on this device.","Thiết bị không hỗ trợ."));}
    }

    TextView text(String s,float size,int color,boolean bold){
        TextView v=new TextView(this); v.setText(s); if(consoleLandscape())v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(size));else v.setTextSize(size); v.setTextColor(prism.snapshot().resolveLegacyColor(color));
        v.setGravity(Gravity.CENTER_VERTICAL); v.setIncludeFontPadding(false);
        v.setTypeface(android.graphics.Typeface.create(prism.snapshot().fontFamily,bold?1:0)); return v;
    }
    GradientDrawable shape(int color,int stroke,float radius){
        GradientDrawable d=new GradientDrawable(); d.setColor(prism.snapshot().resolveLegacyColor(color)); d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),prism.snapshot().resolveLegacyColor(stroke)); return d;
    }
    void installAssets(){
        computePath=asset("panvk_compute.comp.spv"); vertexPath=asset("kl7_scene.vert.spv"); fragmentPath=asset("kl7_scene.frag.spv");
    }
    String asset(String name){
        File f=new File(getFilesDir(),name);
        try(InputStream in=getAssets().open(name);FileOutputStream out=new FileOutputStream(f)){
            byte[] b=new byte[8192];int n;while((n=in.read(b))>0)out.write(b,0,n);return f.getAbsolutePath();
        }catch(Exception e){return "";}
    }
    boolean isGame(ResolveInfo a){
        try{return a.activityInfo.applicationInfo.category==ApplicationInfo.CATEGORY_GAME;}catch(Exception e){return false;}
    }
    // This catalog exists only for the explicit user picker; it never enrolls apps automatically.
    void scanApps(){
        apps.clear(); Intent q=new Intent(Intent.ACTION_MAIN);q.addCategory(Intent.CATEGORY_LAUNCHER);
        for(ResolveInfo r:getPackageManager().queryIntentActivities(q,PackageManager.MATCH_ALL)){
            if(r.activityInfo!=null&&!getPackageName().equals(r.activityInfo.packageName))apps.add(r);
        }
        apps.sort(Comparator.comparing(a->a.loadLabel(getPackageManager()).toString().toLowerCase(Locale.ROOT)));
    }
    void loadSelectedApps(){
        selectedPackages.clear();
        selectedPackages.addAll(getSharedPreferences(PREFS,MODE_PRIVATE).getStringSet(KEY_SELECTED_APPS,Collections.emptySet()));
        selected=null;
        for(ResolveInfo app:apps)if(selectedPackages.contains(app.activityInfo.packageName)){selected=app;break;}
    }
    void persistSelectedApps(){
        getSharedPreferences(PREFS,MODE_PRIVATE).edit().putStringSet(KEY_SELECTED_APPS,new HashSet<>(selectedPackages)).apply();
        selected=null;
        for(ResolveInfo app:apps)if(selectedPackages.contains(app.activityInfo.packageName)){selected=app;break;}
    }
    List<ResolveInfo> selectedApps(){
        List<ResolveInfo> result=new ArrayList<>();
        for(ResolveInfo app:apps)if(selectedPackages.contains(app.activityInfo.packageName))result.add(app);
        return result;
    }
    ResolveInfo firstGame(){List<ResolveInfo> chosen=selectedApps();return chosen.isEmpty()?null:chosen.get(0);}

    void recordOwnCinemaPlayback(boolean active){
        if(corePro!=null)corePro.onCinemaPlayback(active);
    }

    private static final int REQUEST_HOME_ROLE_CORE = 4211;
    private static final int REQUEST_NOTIFICATION_CORE = 4212;

    String corePermissionStatus(com.postlain.kl7gpusystem.corepro.CoreProCapabilities.Key key) {
        if(corePro == null) return "UNKNOWN";
        com.postlain.kl7gpusystem.corepro.CoreProCapabilities.Entry entry =
                corePro.capabilities().get(key);
        return entry == null ? "UNKNOWN" : entry.status.name();
    }

    void requestCoreHomeRole() {
        try {
            android.app.role.RoleManager manager=getSystemService(android.app.role.RoleManager.class);
            if(manager!=null && manager.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) {
                if(manager.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
                    showInfo("DEFAULT HOME","POSTLAIN is already the selected HOME launcher.");
                    return;
                }
                startActivityForResult(
                    manager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME),
                    REQUEST_HOME_ROLE_CORE);
                return;
            }
            startActivity(new Intent(android.provider.Settings.ACTION_HOME_SETTINGS));
        } catch (RuntimeException error) {
            showInfo("DEFAULT HOME","The device could not open the Home selector. Please use Android Settings > Default apps.");
        }
    }

    void requestCoreNotifications() {
        if(android.os.Build.VERSION.SDK_INT<33) {
            showInfo("NOTIFICATIONS","Android notification runtime permission is not required on this OS version.");
            return;
        }
        if(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) {
            showInfo("NOTIFICATIONS","Notification permission already granted.");
            return;
        }
        requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},REQUEST_NOTIFICATION_CORE);
    }

    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(requestCode,permissions,results);
        if(requestCode==REQUEST_NOTIFICATION_CORE) {
            if(corePro!=null)corePro.refreshNow();
            if("PERMISSIONS".equals(systemSection)&&stage!=null)showTab("SYSTEM");
        }
    }

    String coreDiagnosticReport() {
        if(corePro==null)return "CORE PRO+ not initialized";
        StringBuilder b = new StringBuilder(corePro.diagnosticReport());
        b.append("Frame timing is Window FrameMetrics, not a GPU benchmark.\n\n");
        b.append("ANDROID CAPABILITIES (read-only)\n");
        for(com.postlain.kl7gpusystem.corepro.CoreProCapabilities.Entry entry :
                corePro.capabilities().values()) {
            b.append(entry.key).append(": ").append(entry.status).append("\n");
            if(!entry.reason.isEmpty())b.append("  ").append(entry.reason).append("\n");
        }
        b.append("\nNo root/system privileges. Permissions require user/OS approval.");
        return b.toString();
    }



    abstract void showAndroidAppPicker();
    android.app.Dialog panel(String heading,View content){return panel(heading,content,false);}
    android.app.Dialog compactPanel(String heading,View content){return panel(heading,content,true);}
    private android.app.Dialog panel(String heading,View content,boolean compact){
        View origin=getCurrentFocus();
        android.app.Dialog dialog=new android.app.Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(ux(30),uy(18),ux(30),uy(18));
        body.setBackground(v3Glass(0xef18293e,0xf10a1425,0x607ea5c9,16));
        TextView title=cinematicText(heading,38,false);
        body.addView(title,new LinearLayout.LayoutParams(-1,uy(64)));
        if(compact){
            ScrollView scroll=new ScrollView(this){
                @Override protected void onMeasure(int width,int height){
                    int limit=Math.round(getResources().getDisplayMetrics().heightPixels*.48f);
                    super.onMeasure(width,View.MeasureSpec.makeMeasureSpec(limit,View.MeasureSpec.AT_MOST));
                }
            };
            scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
            body.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
        }else body.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        TextView close=v3Action(L("system.close"),false);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(ux(210),uy(65));
        cp.gravity=Gravity.RIGHT;cp.topMargin=uy(19);body.addView(close,cp);
        close.setOnClickListener(v->{cue(2);dialog.dismiss();});
        dialog.setContentView(body);
        dialog.setOnDismissListener(d->{if(origin!=null&&origin.isAttachedToWindow()&&!origin.isInTouchMode())origin.requestFocus();});
        dialog.setOnKeyListener((d,key,event)->{
            if(key==KeyEvent.KEYCODE_BUTTON_B){if(event.getAction()==KeyEvent.ACTION_UP)dialog.dismiss();return true;}
            if(key==KeyEvent.KEYCODE_BUTTON_A){View focused=dialog.getCurrentFocus();if(event.getAction()==KeyEvent.ACTION_UP&&focused!=null&&focused.isClickable())focused.performClick();return true;}
            return false;
        });
        Window w=dialog.getWindow();
        if(w!=null)w.setBackgroundDrawableResource(android.R.color.transparent);
        dialog.setOnShowListener(d->{
            Window window=dialog.getWindow();
            if(window!=null){
                window.setLayout(Math.round(getResources().getDisplayMetrics().widthPixels*(compact?.52f:.70f)),
                    compact?WindowManager.LayoutParams.WRAP_CONTENT:Math.round(getResources().getDisplayMetrics().heightPixels*.87f));
                window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
        });
        return dialog;
    }

    void immersive(){
        if(android.os.Build.VERSION.SDK_INT>=28){WindowManager.LayoutParams p=getWindow().getAttributes();p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;getWindow().setAttributes(p); }
        getWindow().setFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN,android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        getWindow().setStatusBarColor(Color.TRANSPARENT);getWindow().setNavigationBarColor(Color.TRANSPARENT);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus)immersive();}

    PostlainExperienceConfig experienceConfig = PostlainExperienceConfig.DEFAULT;
    private String lastExperienceVersion = "";

    private void applySignedExperience(){
        String version = com.postlain.kl7gpusystem.lingua.CoreModuleCatalog.moduleVersion(this,"experience-postlain");
        if(version.equals(lastExperienceVersion))return;
        org.json.JSONObject payload = com.postlain.kl7gpusystem.lingua.CoreModuleCatalog.dataModule(this,"experience-postlain");
        PostlainExperienceConfig candidate = PostlainExperienceConfig.DEFAULT;
        if(payload!=null){
            try{candidate=PostlainExperienceConfig.from(payload);}
            catch(Exception invalid){
                PostlainLogger.error("modules","EXPERIENCE_PAYLOAD_REJECTED",invalid);
            }
        }
        experienceConfig=candidate;
        lastExperienceVersion=version;
        if(nav!=null){
            View current=getCurrentFocus();
            int index=(current!=null&&current.getParent()==nav)?nav.indexOfChild(current):-1;
            buildNav();
            if(index>=0&&index<nav.getChildCount())nav.getChildAt(index).requestFocus();
        }
        if(stage!=null&&"HOME".equals(tab)){
            View hero=stage.findViewWithTag("postlain-home-hero");
            if(hero!=null&&hero.getLayoutParams() instanceof FrameLayout.LayoutParams){
                FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)hero.getLayoutParams();
                p.leftMargin=ux(candidate.homeHeroLeft);
                p.topMargin=uy(candidate.homeHeroTop);
                hero.setLayoutParams(p);
            }
            View rail=stage.findViewWithTag("postlain-home-rail");
            if(rail!=null&&rail.getLayoutParams() instanceof FrameLayout.LayoutParams){
                FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)rail.getLayoutParams();
                p.height=uy(candidate.homeRailHeight);
                p.bottomMargin=uy(candidate.homeRailBottom);
                rail.setLayoutParams(p);
            }
            View title=stage.findViewWithTag("postlain-home-title");
            if(title instanceof TextView)
                ((TextView)title).setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(candidate.homeHeroTitleSize));
        }
        if(stage!=null&&!"HOME".equals(tab)&&
           com.postlain.foundation.PortableCorePolicy.activationDecision(
               true,true,!features().updaterSafeForModuleActivation()||cinemaPlayerActive())
               == com.postlain.foundation.ActivationDecision.HOT_RELOAD){
            String activeTab=tab;
            showTab(activeTab);
        }
        PostlainLogger.info("modules","EXPERIENCE_APPLIED",payload==null?"bundled":version);
    }

    private String safeThemeFont(org.json.JSONObject theme,String name,String fallback){
        String font=theme.optString(name,fallback);
        return font.matches("[a-z][a-z0-9-]{2,32}")?font:fallback;
    }
    private void applySignedTheme(){
        if(lingua==null||!com.postlain.kl7gpusystem.prism.PrismTheme.DEFAULT_ID.equals(
            lingua.experiencePreferences().theme().id))return;
        org.json.JSONObject theme=com.postlain.kl7gpusystem.lingua.CoreModuleCatalog.dataModule(this,"theme-postlain");
        if(theme==null||theme.optInt("schema")!=1||!"postlain.default".equals(theme.optString("id")))return;
        try{
            com.postlain.kl7gpusystem.prism.PrismTheme updated=
                new com.postlain.kl7gpusystem.prism.PrismTheme("postlain.default",
                Color.parseColor(theme.getString("background")),
                Color.parseColor(theme.getString("text")),
                Color.parseColor(theme.getString("muted")),
                Color.parseColor(theme.getString("accent")),
                safeThemeFont(theme,"fontFamily","sans-serif"),
                safeThemeFont(theme,"lightFontFamily","sans-serif-light"),
                safeThemeFont(theme,"mediumFontFamily","sans-serif-medium"),
                theme.optBoolean("motion",true),theme.optBoolean("sounds",true));
            prism.activate(updated);
            if(stage!=null){buildNav();if("SYSTEM".equals(tab))rebuildSystemWithFocus();}
        }catch(Exception invalid){
            PostlainLogger.error("modules","THEME_PAYLOAD_REJECTED",invalid);
        }
    }

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        lingua=new com.postlain.kl7gpusystem.lingua.AndroidLinguaController(this);
        prism.activate(lingua.experiencePreferences().theme());
        applySignedExperience();
        applySignedTheme();
        features().observeModuleActivation(()->{
            if(lingua!=null)lingua.refreshModuleCatalogs();
            applySignedTheme();
            applySignedExperience();
        });
        lingua.runtime().addListener((localeTag,revision)->handler.post(()->onLinguaRevision(localeTag,revision)));
        lingua.startRemoteUpdate();
        corePro=new com.postlain.kl7gpusystem.corepro.AndroidCoreProBridge(this);
        corePro.start();
        diagnostics.install();
        firmware.boot();
        storeInstall=new StoreInstallCoordinator(this);
        storeInstall.register();
        features().updaterResult(getIntent());
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        homeAudio=features().createAudio();
        homeAudio.setVolume(getSharedPreferences(PREFS,MODE_PRIVATE).getInt("home_ambient_volume",55));
        sounds=new android.media.SoundPool.Builder().setMaxStreams(1).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()).build();
        int[] files={getResources().getIdentifier("move","raw",getPackageName()),getResources().getIdentifier("confirm","raw",getPackageName()),getResources().getIdentifier("back","raw",getPackageName())};
        for(int i=0;i<files.length;i++)cues[i]=sounds.load(this,files[i],1);
        sounds.setOnLoadCompleteListener((pool,sampleId,status)->{
            if(status!=0)android.util.Log.w("PostlainAudio","UI sample load failed: "+sampleId);
        });
        getWindow().addOnFrameMetricsAvailableListener((window,metrics,lost)->{
            long duration=metrics.getMetric(FrameMetrics.TOTAL_DURATION);
            frames[frameCount++ % frames.length]=duration;
            if(corePro!=null)corePro.recordFrame(duration);
            long deadline=android.os.Build.VERSION.SDK_INT>=31?metrics.getMetric(FrameMetrics.DEADLINE):0;
            if(deadline>0 && duration>deadline)lateFrames++;
        },handler);
        immersive(); installAssets(); scanApps(); loadSelectedApps(); if(getPreferences(MODE_PRIVATE).getBoolean("phone_mode",false)){phoneMode(true);features().updaterInit();}else showWelcome();
    }

    // Original synthesized startup signature. No copyrighted console audio is used.
    void playStartupSound(){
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

    void showWelcome(){
        features().showWelcome(handler,
            getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("startup_sound",true),
            this::playStartupSound,
            ()->{
                buildConsole();
                showTab(storeInstall!=null&&storeInstall.hasPending()?"CINEMA":corePro.lastConsoleTab());
                if(storeInstall!=null)storeInstall.afterConsoleReady();
                shell.setAlpha(1f);
                header.setAlpha(0f);header.setTranslationY(-uy(30));header.animate().alpha(1f).translationY(0).setStartDelay(480).setDuration(650).start();
                stage.animate().cancel();stage.setAlpha(0f);stage.setTranslationY(uy(22));stage.animate().alpha(1f).translationY(0).setStartDelay(550).setDuration(850).start();
                handler.postDelayed(()->{
                    if(isFinishing()||isDestroyed())return;
                    features().storageFirstRun();
                    features().updaterInit();
                },1700);
                homeFooter.setAlpha(0f);homeFooter.animate().alpha(1f).setStartDelay(1150).setDuration(400).start();
            },this::L);
    }

    final class SegmentedSpinner extends View{
        Paint p=new Paint(3);float angle=0;boolean running=true;
        SegmentedSpinner(){super(ConsoleHost.this);setAlpha(0f);post(new Runnable(){public void run(){if(!running)return;angle+=7;invalidate();postDelayed(this,16);}});}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float x=getWidth()/2f,y=getHeight()/2f,r=dp(11);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setStrokeCap(Paint.Cap.ROUND);
            for(int i=0;i<8;i++){p.setColor(Color.argb(55+i*22,150,198,244));c.drawArc(x-r,y-r,x+r,y+r,angle+i*45,24,false,p);}}
    }

    FrameLayout shell;
    static final String PROMPT_DEFAULT="✥  Navigate       ⓧ  Select       ◯  Back       □  Options       △  Details       L1 / R1  Tabs";
    static final String PROMPT_CINEMA="✥  Navigate       ⓧ  Select       ◯  Back       □  Options       △  Details       L1 / R1  Tabs";
    static final String PROMPT_YOUTUBE="✥  Navigate       ⓧ  Select       ◯  Back       □  Search       △  Categories       L1 / R1  Tabs";
    static final String PROMPT_PLAYBACK="ⓧ  Play / Pause       ◀ ▶  Seek ±10s       □  Aspect / Quality       △  Captions       ◯  Back";
    void cinemaShellContext(String context){
        if(homeFooter instanceof TextView){
            TextView prompts=(TextView)homeFooter;
            prompts.setText("YOUTUBE".equals(context)?PROMPT_YOUTUBE:"PLAYBACK".equals(context)?PROMPT_PLAYBACK:"CINEMA".equals(context)?PROMPT_CINEMA:PROMPT_DEFAULT);
            prompts.setVisibility("PLAYBACK".equals(context)?View.GONE:View.VISIBLE);
        }
        if(header!=null)header.setVisibility("PLAYBACK".equals(context)?View.GONE:View.VISIBLE);
    }
    /** Reveal the same console header/footer only while player OSD is active. */
    void cinemaPlaybackChrome(boolean visible){
        if(!"CINEMA".equals(tab))return;
        if(homeFooter instanceof TextView){
            TextView prompts=(TextView)homeFooter;
            prompts.setText(PROMPT_PLAYBACK);
            prompts.setVisibility(visible?View.VISIBLE:View.GONE);
        }
        if(header!=null)header.setVisibility(visible?View.VISIBLE:View.GONE);
    }
    CoreFeaturePort.Background mainBackground;
    ConsoleTabTransition tabTransition;
    View header, homeFooter;
    View quickReturn;

    
    void buildConsole(){
        shell=new FrameLayout(this);
        shell.setBackgroundColor(Color.BLACK);
        mainBackground=features().createBackground(v3MotionEnabled());
        mainBackground.setSceneAnimated(v3MotionEnabled()&&"HOME".equals(tab));
        shell.addView(mainBackground.view(),new FrameLayout.LayoutParams(-1,-1));
        tabTransition=new ConsoleTabTransition((palette,phase,energy)->mainBackground.setEnvironment(palette,phase,energy),uy(14));
        stage=new FrameLayout(this);
        shell.addView(stage,new FrameLayout.LayoutParams(-1,-1));
        FrameLayout bar=new FrameLayout(this);
        bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x8f07101d,0x2007101d,0x0007101d}));
        ImageView logo=new ImageView(this);
        logo.setImageResource(getResources().getIdentifier("postlain_master","drawable",getPackageName()));
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams brand=new FrameLayout.LayoutParams(ux(92),uy(84),Gravity.LEFT|Gravity.CENTER_VERTICAL);
        brand.leftMargin=ux(45);
        bar.addView(logo,brand);
        TextView wordmark=cinematicText("POSTLAIN",24,false);wordmark.setLetterSpacing(.25f);wordmark.setTextColor(0xffc1ccdc);FrameLayout.LayoutParams wp=new FrameLayout.LayoutParams(ux(240),-1,Gravity.LEFT);wp.leftMargin=ux(151);wordmark.setGravity(Gravity.CENTER_VERTICAL);bar.addView(wordmark,wp);
        nav=new LinearLayout(this);
        nav.setGravity(Gravity.CENTER);
        bar.addView(nav,new FrameLayout.LayoutParams(-2,-1,Gravity.CENTER));
        TextClock clock=new TextClock(this);
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(23));
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("h:mm");
        clock.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);
        FrameLayout.LayoutParams c=new FrameLayout.LayoutParams(ux(120),-1,Gravity.RIGHT|Gravity.TOP);
        c.rightMargin=ux(44);
        bar.addView(clock,c);
        ConsoleStatusIcons hud=new ConsoleStatusIcons(this);
        FrameLayout.LayoutParams hudPos=new FrameLayout.LayoutParams(ux(210),uy(67),Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        hudPos.rightMargin=ux(186);bar.addView(hud,hudPos);
        TextView hints=cinematicText(PROMPT_DEFAULT,27,false);
        hints.setTextColor(0xffafc4d8);hints.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams hintPos=new FrameLayout.LayoutParams(-1,uy(76),Gravity.BOTTOM);
        hintPos.leftMargin=ux(92);shell.addView(hints,hintPos);homeFooter=hints;
        header=bar;
        shell.addView(bar,new FrameLayout.LayoutParams(-1,uy(105),Gravity.TOP));
        overlayHost=new FrameLayout(this);
        shell.addView(overlayHost,new FrameLayout.LayoutParams(-1,-1));
        overlayHost.setVisibility(View.GONE);
        // Keep controller prompts above modal-style Hub overlays.
        homeFooter.bringToFront();
        setContentView(shell);
        immersive();
    }

    
    void buildNav(){
        nav.removeAllViews();
        for(String n:com.postlain.platform.DesignContract.sections()){
            LinearLayout entry=new LinearLayout(this);
            entry.setGravity(Gravity.CENTER);
            entry.setOrientation(LinearLayout.VERTICAL);
            double navScale=getResources().getDisplayMetrics().widthPixels/(double)com.postlain.experience.ExperienceTokens.REFERENCE_WIDTH;
            int navPadding=com.postlain.experience.ExperienceLayout.px(experienceConfig.navPadding,navScale);
            entry.setPadding(navPadding,0,navPadding,0);
            String key="nav."+n.toLowerCase(java.util.Locale.ROOT);
            TextView name=cinematicText(L(key),experienceConfig.navTextSize,n.equals(tab));
            name.setMaxLines(2);name.setSingleLine(false);
            name.setTextColor(n.equals(tab)?Color.WHITE:0xffa5b2c4);
            name.setLetterSpacing(.10f);
            name.setGravity(Gravity.CENTER);
            entry.addView(name,new LinearLayout.LayoutParams(-2,0,1f));
            View underline=new View(this);
            underline.setBackgroundColor(n.equals(tab)?0xffb1d6ff:Color.TRANSPARENT);
            LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(com.postlain.experience.ExperienceLayout.px(experienceConfig.navUnderlineWidth,navScale),com.postlain.experience.ExperienceLayout.px(experienceConfig.navUnderlineHeight,getResources().getDisplayMetrics().heightPixels/(double)com.postlain.experience.ExperienceTokens.REFERENCE_HEIGHT));
            line.bottomMargin=dp(6);
            entry.addView(underline,line);
            entry.setFocusable(true);
            entry.setClickable(true);
            entry.setContentDescription(L(key));
            entry.setOnFocusChangeListener((v,focused)->{
                if(focused)cue(0);
                entry.animate().alpha(focused||n.equals(tab)?1f:.75f).setDuration(130).start();
            });
            entry.setOnClickListener(v->{cue(1);showTab(n);});
            nav.addView(entry,new LinearLayout.LayoutParams(-2,-1));
        }
    }

    

    boolean v3MotionEnabled(){
        return !"battery".equals(deviceProfile()) && prism.snapshot().motion && firmware.animationsEnabled()
                && !getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("reduce_motion",false)
                && getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("background_motion",true);
    }
    GradientDrawable v3Glass(int high, int low, int border,int corner){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{prism.snapshot().resolveLegacyColor(high),prism.snapshot().resolveLegacyColor(low)});
        d.setCornerRadius(dp(corner));
        if(border!=0)d.setStroke(dp(1),border);
        return d;
    }
    void v3GlassBackdrop(FrameLayout scene,boolean dark){
        View glass=features().createGlass(dark?0xff080d18:0xff0c1726,v3MotionEnabled());
        scene.addView(glass,new FrameLayout.LayoutParams(-1,-1));
    }
    /** Shared console action: soft rectangular PS-style focus, never pill buttons. */
    TextView v3Action(String label, boolean filled){
        TextView b=text(label,13,filled?0xff101923:0xffe2ebf6,true);
        b.setGravity(Gravity.CENTER);
        b.setLetterSpacing(.035f);
        b.setSingleLine(true);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setPadding(dp(12),0,dp(12),0);
        b.setAutoSizeTextTypeUniformWithConfiguration(Math.max(1,dp(9)),Math.max(2,dp(13)),1,android.util.TypedValue.COMPLEX_UNIT_PX);
        b.setBackground(v3Glass(filled?0xfff0f4fb:0x7a20354d,filled?0xffd9e6f4:0x66121e30,
                filled?0xfff8fbff:0x557c91a8,8));
        b.setFocusable(true);b.setClickable(true);
        b.setOnFocusChangeListener((v,focused)->{
            if(focused)cue(0);
            b.setBackground(v3Glass(focused?0xfff5f9ff:(filled?0xfff0f4fb:0x7a20354d),
                focused?0xffddeaf6:(filled?0xffd9e6f4:0x66121e30),
                focused?0xffffffff:(filled?0xfff8fbff:0x557c91a8),8));
            b.setTextColor(focused?0xff101923:(filled?0xff101923:0xffe2ebf6));
            b.animate().cancel();
            b.animate().scaleX(focused?1.035f:1f).scaleY(focused?1.035f:1f)
                .setDuration(v3MotionEnabled()?170:0).start();
        });
        return b;
    }
    /** Text-only console tab with selected underline, distinct from solid actions. */
    TextView consoleTab(String label,boolean active){
        TextView v=cinematicText(label,25,active);
        v.setGravity(Gravity.CENTER);
        v.setTextColor(active?Color.WHITE:0xff9fb3c9);
        v.setLetterSpacing(.09f);
        v.setBackground(v3Glass(0x00102030,0x00102030,active?0x00ffffff:0,2));
        v.setFocusable(true);v.setClickable(true);
        v.setOnFocusChangeListener((view,focus)->{
            if(focus)cue(0);
            v.setTextColor(focus||active?Color.WHITE:0xff9fb3c9);
            v.setBackground(v3Glass(focus?0x39334e69:0x00102030,
                focus?0x15213348:0x00102030,0,4));
            v.animate().cancel();
            v.animate().alpha(focus||active?1f:.78f)
              .scaleX(focus?1.03f:1f).scaleY(focus?1.03f:1f)
              .setDuration(v3MotionEnabled()?140:0).start();
        });
        return v;
    }
    void v3Toggle(LinearLayout body,String name,String key,boolean defaultValue){
        Switch control=new Switch(this);
        control.setText(name);
        control.setTag(name);
        control.setTextColor(0xffedf5ff);
        control.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.max(16,ux(25)));
        control.setPaddingRelative(ux(17),0,ux(17),0);
        control.setMinHeight(Math.max(dp(48),uy(72)));
        control.setChecked(getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean(key,defaultValue));
        control.setOnFocusChangeListener((view,focused)->styleSystemRow(view,focused));
        styleSystemRow(control,false);
        body.addView(control,new LinearLayout.LayoutParams(-1,-2));
        control.setOnCheckedChangeListener((button,enabled)->{
            cue(1);
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean(key,enabled).apply();
            if("ui_sound".equals(key)&&homeAudio!=null)homeAudio.setAmbient(enabled);
        });
    }
    void v3Option(LinearLayout body,String title,String value,String description,Runnable action){
        addSystemOption(body,title,value,description,action);
    }
    TextView addSystemOption(LinearLayout body,String title,String value,String description,Runnable action){
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(ux(17),uy(7),ux(17),uy(7));
        row.setMinimumHeight(Math.max(dp(48),uy(72)));
        row.setTag(title);
        row.setFocusable(action!=null);
        row.setClickable(action!=null);
        styleSystemRow(row,false);
        LinearLayout copy=new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        TextView name=cinematicText(title,25,false);
        name.setMaxLines(2);
        copy.addView(name,new LinearLayout.LayoutParams(-1,-2));
        if(!description.isEmpty()){
            TextView detail=cinematicText(description,17,false);
            detail.setTextColor(0xffb9c8dc);
            copy.addView(detail,new LinearLayout.LayoutParams(-1,-2));
        }
        row.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        TextView side=cinematicText(value,21,false);
        side.setTextColor(0xffb7d7ee);
        side.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        side.setMaxWidth(ux(235));
        side.setPaddingRelative(ux(12),0,0,0);
        row.addView(side,new LinearLayout.LayoutParams(-2,-2));
        LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-1,-2);
        layout.bottomMargin=uy(3);
        body.addView(row,layout);
        if(action!=null){
            row.setOnClickListener(view->{cue(1);action.run();});
            row.setOnFocusChangeListener((view,focused)->styleSystemRow(view,focused));
        }
        return side;
    }
    private void styleSystemRow(View row,boolean focused){
        if(focused)cue(0);
        row.setBackground(v3Glass(focused?0x3a7799b6:0x0c7699bb,0x061b2c43,
            focused?0xffbedfff:0,8));
    }
    void refreshSystemSetting(LinearLayout body){
        View focused=body.findFocus();
        Object tag=focused==null?null:focused.getTag();
        v3SystemRight(body,v3SystemCategory);
        restoreSystemFocus(tag);
    }
    void rebuildSystemWithFocus(){
        View focused=getCurrentFocus();
        Object tag=focused==null?null:focused.getTag();
        showTab("SYSTEM");
        restoreSystemFocus(tag);
    }
    private void restoreSystemFocus(Object tag){
        if(tag==null||stage==null)return;
        View row=stage.findViewWithTag(tag);
        if(row!=null)row.post(()->{
            if(row.isAttachedToWindow()&&!row.isInTouchMode())row.requestFocus();
        });
    }
    void backFromSystemDetail(){
        String section=systemSection;
        systemSection=("CORE PRO+".equals(section)||"GRAPHICS & ENGINE".equals(section))
            ?"ADVANCED DIAGNOSTICS":"";
        showTab("SYSTEM");
        restoreSystemFocus(systemDetailFocus.remove(section));
    }
    final java.util.Map<String,Object> systemDetailFocus=new java.util.HashMap<>();
    String v3SystemCategory="APPEARANCE";
    void stopGlassRecursive(View view){
        if(features().stopGlass(view))return;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)stopGlassRecursive(group.getChildAt(i));
        }
    }
    void showTab(String name){
        if(overlayHost!=null&&overlayHost.getTag() instanceof Runnable)
            ((Runnable)overlayHost.getTag()).run();
        firmware.activateIfIdle();
        diagnostics.tab(name);
        PostlainLogger.info("launcher","TAB_OPEN",name);
        homeCards.clear();
        if(!name.equals(tab))cue(1);
        if(quickOpen){
            stage.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            nav.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            overlayHost.removeAllViews();quickReturn=null;
        }
        if(!"SYSTEM".equals(name)){systemSection="";systemDetailFocus.clear();}
        tab=name;quickOpen=false;if(corePro!=null)corePro.recordView(name);buildNav();
        if(mainBackground!=null)mainBackground.setSceneAnimated(v3MotionEnabled()&&"HOME".equals(name));
        features().updaterActivityState(false,false);
        cinemaShellContext(com.postlain.platform.CinemaAvailability.ENABLED&&"CINEMA".equals(name)?"CINEMA":"DEFAULT");
        if(homeAudio!=null)homeAudio.setAmbient(getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true));
        for(int i=0;i<stage.getChildCount();i++)stopGlassRecursive(stage.getChildAt(i));
        cinemaPlayerRelease();
        boolean changing=tabTransition!=null&&!tabTransition.isCurrent(name);
        // Keep HOME game artwork out of non-HOME environments. A new HOME hero
        // supplies its own actual artwork after content is mounted.
        if(changing && !"HOME".equals(name)){
            mainBackground.clearArtwork();
        }
        stage.animate().cancel();
        stage.setAlpha(1f);
        stage.removeAllViews();
        stage.setPadding(0,0,0,0);
        if("HOME".equals(name))home();
        else if("LIBRARY".equals(name))library();
        else if("CINEMA".equals(name))cinema();
        else system();
        overlayHost.setVisibility(View.GONE);
        if(tabTransition!=null)tabTransition.enter(name,stage,v3MotionEnabled(),changing);
        else stage.setAlpha(1f);
    }

    static final int REQUEST_HERO_ART=4103;
    String heroArtKey(){
        ResolveInfo a=selected!=null?selected:firstGame();
        return a==null?"":a.activityInfo.packageName;
    }
    String heroArtUri(){
        String key=heroArtKey();if(key.isEmpty())return "";
        return getSharedPreferences(PREFS,MODE_PRIVATE).getString("hero_art_"+key,"");
    }
    void chooseHeroArtwork(){
        if(heroArtKey().isEmpty()){showInfo("CHOOSE A GAME","Add a game to your library first, then assign its own artwork.");return;}
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);pick.setType("image/*");
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(pick,REQUEST_HERO_ART);
    }
    
    int iconEdgeColor(android.graphics.drawable.Drawable icon){
        if(icon==null)return 0xff283b59;
        Bitmap bitmap=Bitmap.createBitmap(72,72,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);Rect previous=new Rect(icon.getBounds());
        icon.setBounds(0,0,72,72);icon.draw(canvas);icon.setBounds(previous);
        long[] rgb={0,0,0};int count=0;
        for(int y=0;y<72;y+=2)for(int x=0;x<72;x+=2){
            if(x>=12&&x<60&&y>=12&&y<60)continue;
            int color=bitmap.getPixel(x,y);if(Color.alpha(color)<220)continue;
            rgb[0]+=Color.red(color);rgb[1]+=Color.green(color);rgb[2]+=Color.blue(color);count++;
        }
        bitmap.recycle();
        return count==0?0xff283b59:Color.rgb((int)(rgb[0]/count),(int)(rgb[1]/count),(int)(rgb[2]/count));
    }
    int ambientColor(android.graphics.drawable.Drawable icon){
        int sample=iconEdgeColor(icon);
        return Color.rgb(Math.min(34,8+Color.red(sample)/12),
            Math.min(49,12+Color.green(sample)/10),
            Math.min(75,19+Color.blue(sample)/7));
    }
    GradientDrawable adaptiveCard(android.graphics.drawable.Drawable icon,boolean focused){
        int edge=iconEdgeColor(icon);
        int end=Color.rgb((Color.red(edge)*3+100)/4,(Color.green(edge)*3+120)/4,(Color.blue(edge)*3+150)/4);
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{edge,edge,end});
        g.setCornerRadius(ux(22));g.setStroke(Math.max(1,ux(1)),focused?0xffe5f2ff:0x33ffffff);
        return g;
    }
    // Full-HD design coordinates, scaled to the actual viewport.
    int ux(float x){return Math.round(getResources().getDisplayMetrics().widthPixels*x/1920f);}
    int uy(float y){return Math.round(getResources().getDisplayMetrics().heightPixels*y/1080f);}
    TextView cinematicText(String content,float designSize,boolean medium){
        TextView v=text(content,12,Color.WHITE,false);
        float factor=Math.min(getResources().getDisplayMetrics().widthPixels/1920f,
            getResources().getDisplayMetrics().heightPixels/1080f);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.max(1,designSize*factor));
        boolean rtl=lingua!=null&&lingua.runtime().isRtl();
        // System font fallback handles complex scripts; do not force a Latin-only theme face.
        String themed=medium?prism.snapshot().mediumFontFamily:prism.snapshot().lightFontFamily;
        v.setTypeface(Typeface.create(rtl?"sans-serif":themed,Typeface.NORMAL));
        v.setTextLocale(java.util.Locale.forLanguageTag(linguaLocaleTag()));
        v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        v.setLayoutDirection(rtl?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
        v.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY);
        v.setSingleLine(true);v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return v;
    }
    abstract void home();

    final android.util.LruCache<String,Bitmap> images=new android.util.LruCache<String,Bitmap>(16*1024*1024){
        @Override protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}
    };
    final java.util.concurrent.ExecutorService artworkWorker =
            java.util.concurrent.Executors.newFixedThreadPool(2);

    abstract void loadHomeArtwork(ImageView target,ImageView previous,String source);

    abstract void loadCover(ImageView target, String source, int width, boolean fade);

    @Override protected void onPause(){if(mainBackground!=null)mainBackground.setSceneAnimated(false);if(corePro!=null)corePro.background();features().updaterForeground(false);firmware.pause();diagnostics.pause();if(storeInstall!=null)storeInstall.onPause();if(homeAudio!=null)homeAudio.setAmbient(false);if(cinemaPlayerActive())cinemaPlayerPause();super.onPause();}
    @Override protected void onNewIntent(Intent i){
        super.onNewIntent(i);setIntent(i);features().updaterResult(i);
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration configuration){
        super.onConfigurationChanged(configuration);
        if(lingua!=null){lingua.syncPlatformLocale(false);lingua.refreshSystemLocale();}
    }
    @Override protected void onResume(){super.onResume();if(lingua!=null)lingua.refreshModuleCatalogs();applySignedTheme();applySignedExperience();features().storageResume();PostlainLogger.syncPublic();applyDeviceConfiguration();if(lingua!=null)lingua.refreshSystemLocale();if(mainBackground!=null)mainBackground.setSceneAnimated(v3MotionEnabled()&&"HOME".equals(tab));if(corePro!=null)corePro.foreground();features().updaterForeground(true);firmware.start();diagnostics.resume();if(storeInstall!=null)storeInstall.onResume();if(homeAudio!=null&&stage!=null&&getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true))homeAudio.setAmbient(true);features().updaterCheck(false);}
    @Override protected void onDestroy() {
        features().stopModuleObserving();
        if(corePro!=null)corePro.stop();
        if(lingua!=null)lingua.shutdown();
        diagnostics.shutdown();
        firmware.shutdown();
        features().updaterStop();
        if(storeInstall!=null)storeInstall.dispose();
        if(homeAudio!=null)homeAudio.close();
        cinemaPlayerRelease();
        features().cancelWelcome();
        if(tabTransition!=null)tabTransition.cancel();
        handler.removeCallbacksAndMessages(null);
        if(sounds!=null)sounds.release();
        artworkWorker.shutdownNow();
        cinemaWorker.shutdownNow();
        super.onDestroy();
    }

    TextView heroAction(String label,boolean primary){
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

    abstract void showHomeOptions(ResolveInfo game);

    abstract void openHomeOverlay();

    abstract void closeHomeOverlay();

    abstract LinearLayout homeSheet(String title,int w);

    abstract void homeAction(LinearLayout parent,String title,String subtitle,Runnable action);

    abstract void showGameDetails(ResolveInfo game);
    abstract boolean dismissGameHubDrawer();
    abstract boolean isGameHubShowing();
    void launch(ResolveInfo a){
        features().updaterActivityState(false,true);
        try{Intent i=new Intent(Intent.ACTION_MAIN);i.addCategory(Intent.CATEGORY_LAUNCHER);i.setClassName(a.activityInfo.packageName,a.activityInfo.name);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);cue(1);startActivity(i);getPreferences(MODE_PRIVATE).edit().putLong("played_"+a.activityInfo.packageName,System.currentTimeMillis()).apply();}catch(android.content.ActivityNotFoundException | SecurityException unavailable){Toast.makeText(this,"Game unavailable",Toast.LENGTH_SHORT).show();scanApps();loadSelectedApps();showTab("HOME");}
    }

    android.media.SoundPool sounds;
    CoreFeaturePort.Audio homeAudio;
    final int[] cues=new int[3];
    long lastMove;
    void cue(int index) {
        if(homeAudio!=null && getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true) && homeAudio.cue(index))return;
        if(sounds==null || !getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true))return;
        long now=android.os.SystemClock.uptimeMillis();
        if(index==0 && now-lastMove<90)return;
        if(index==0)lastMove=now;
        if(index<0||index>=cues.length||cues[index]==0)return;
        sounds.play(cues[index],.60f,.60f,1,0,1f);
    }
    String search = "";
    
    abstract CoreFeaturePort features();
    abstract void library();

    static final int REQUEST_MEDIA_TREE=4102;
    final java.util.concurrent.ExecutorService cinemaWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    abstract void cinema();

    /** Store installation remains system-owned; Cinema and Library update natively on return. */
    void startStoreInstall(String packageName){if(storeInstall!=null)storeInstall.openStore(packageName);}
    abstract void refreshCinemaAppStates();
    abstract void focusCinemaApp(String packageName);

    abstract void collectVideos(android.net.Uri folder,List<android.net.Uri> result,int depth);

    abstract void collectVideosRecursive(androidx.documentfile.provider.DocumentFile parent,List<android.net.Uri> result,int depth);

    abstract String mediaName(android.net.Uri uri);
    // Cinema player engine lives in the cinema module; core never holds VideoView.
    boolean cinemaBrowseInput(int key){return false;}
    abstract boolean cinemaPlayerActive();
    abstract boolean cinemaPlayerInput(int key);
    abstract void cinemaPlayerRelease();
    abstract void cinemaPlayerPause();
    abstract void postlainPlaybackState(boolean active);

    abstract void cinemaTogglePlayback();

    abstract void cinemaSeek(int offsetMs);

    abstract String videoTime(int ms);

    abstract void playMedia(android.net.Uri uri);

    abstract Set<String> getMediaSources();

    abstract void openMediaFolderPicker();
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==REQUEST_HOME_ROLE_CORE) {
            if(corePro!=null)corePro.refreshNow();
            if("PERMISSIONS".equals(systemSection)&&stage!=null)showTab("SYSTEM");
            return;
        }
        if(features().storageResult(requestCode,resultCode,data)){
            if(resultCode==RESULT_OK&&"SYSTEM".equals(tab))rebuildSystemWithFocus();
            return;
        }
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
            showTab("SYSTEM".equals(tab)&&"MEDIA SOURCES".equals(systemSection)?"SYSTEM":"CINEMA");
        }
    }
    void phoneMode(boolean phone) {
        getPreferences(MODE_PRIVATE).edit().putBoolean("phone_mode", phone).apply();
        if(phone&&corePro!=null)corePro.recordView("PHONE");
        features().updaterActivityState(false,false);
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

    
    abstract void system();

    abstract void v3SystemRight(LinearLayout right,String category);

    final long[] frames=new long[1800];
    int frameCount;
    int lateFrames;

    abstract void showTimings();

    abstract void openSystemSection(String section);

    abstract void systemDetail();

    abstract void showScaleChoices();

    abstract void settingRow(LinearLayout parent,String heading,String detail,Runnable action);
    void showInfo(String title,String message){
        TextView detail=cinematicText(message,25,false);
        detail.setTextColor(0xffd3e0ee);
        compactPanel(title,detail).show();
    }

    abstract void showMediaSources();

    abstract LinearLayout systemPanel();
    void benchmark(boolean privateDriver) {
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
                String selected=features().driverDirectory();
                String dir=selected!=null?selected:getApplicationInfo().nativeLibraryDir;
                new Thread(()->{
                    String result;
                    try{
                        result=privateDriver?nativePanvkReport(dir,computePath,vertexPath,fragmentPath,target):
                                nativeStockSurfaceReport(vertexPath,fragmentPath,target);
                    }catch(LinkageError|RuntimeException err){
                        PostlainLogger.error("gpu","BENCHMARK_JNI_EXCEPTION",err);
                        result=err.getClass().getSimpleName();
                    }
                    PostlainLogger.captureReport("gpu",privateDriver?"PANVK_BENCHMARK":"STOCK_VULKAN_BENCHMARK",result);
                    final String report=(privateDriver?"Private PanVK":"Stock Vulkan")+" · "+w+" × "+h+"\n"+result;
                    runOnUiThread(()->{
                        probeRunning=false;
                        if(isDestroyed()||isFinishing())return;
                        dialog.dismiss();
                        ScrollView scroll=new ScrollView(ConsoleHost.this);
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

    void toggleQuick(){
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
    void quickItem(LinearLayout parent,String label,Runnable action){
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
        if(cinemaPlayerActive()){
            if(cinemaPlayerInput(key))return true;
            return super.onKeyDown(key,e);
        }
        if((key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE||
                key==KeyEvent.KEYCODE_BUTTON_B)&&dismissGameHubDrawer())return true;
        if(key==KeyEvent.KEYCODE_DPAD_UP&&quickOpen&&isGameHubShowing()&&
                getCurrentFocus()!=null&&"postlain-hub-header".equals(getCurrentFocus().getTag())){
            closeHomeOverlay();return true;
        }
        if(key==KeyEvent.KEYCODE_ESCAPE){
            if(quickOpen){cue(2);closeHomeOverlay();return true;}
            if(!"HOME".equals(tab)){cue(2);showTab("HOME");return true;}
        }
        if(key==KeyEvent.KEYCODE_BUTTON_B || key==KeyEvent.KEYCODE_BACK)cue(2);
        if((key==KeyEvent.KEYCODE_BUTTON_B || key==KeyEvent.KEYCODE_BACK) && !quickOpen && "SYSTEM".equals(tab) && !systemSection.isEmpty()){backFromSystemDetail();return true;}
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
    int heldDirection;
    long lastNavigation;
    @Override public boolean onGenericMotionEvent(MotionEvent event) {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return super.onGenericMotionEvent(event);
        if(cinemaPlayerActive()){
            float ax=event.getAxisValue(MotionEvent.AXIS_HAT_X),ay=event.getAxisValue(MotionEvent.AXIS_HAT_Y);
            if(ax==0&&ay==0){ax=event.getAxisValue(MotionEvent.AXIS_X);ay=event.getAxisValue(MotionEvent.AXIS_Y);}
            if(Math.max(Math.abs(ax),Math.abs(ay))<.55f){heldDirection=0;return true;}
            int direction=Math.abs(ax)>Math.abs(ay)?(ax>0?View.FOCUS_RIGHT:View.FOCUS_LEFT):(ay>0?View.FOCUS_DOWN:View.FOCUS_UP);
            if(direction!=heldDirection||event.getEventTime()-lastNavigation>=160){
                int key=direction==View.FOCUS_RIGHT?KeyEvent.KEYCODE_DPAD_RIGHT:direction==View.FOCUS_LEFT?KeyEvent.KEYCODE_DPAD_LEFT:direction==View.FOCUS_UP?KeyEvent.KEYCODE_DPAD_UP:KeyEvent.KEYCODE_DPAD_DOWN;
                if(!cinemaPlayerInput(key)){
                    View current=getCurrentFocus();if(current!=null){View next=current.focusSearch(direction);if(next!=null)next.requestFocus();}
                }
                heldDirection=direction;lastNavigation=event.getEventTime();
            }
            return true;
        }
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
            if(direction==View.FOCUS_UP&&quickOpen&&isGameHubShowing()&&focus!=null&&
                    "postlain-hub-header".equals(focus.getTag())){
                closeHomeOverlay();heldDirection=direction;lastNavigation=event.getEventTime();return true;
            }
            View next=focus==null?null:focus.focusSearch(direction);
            if(next!=null)next.requestFocus();
            heldDirection=direction;
            lastNavigation=event.getEventTime();
        }
        return true;
    }

    View firstFocusable(View view){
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
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        diagnostics.touch(event);
        return super.dispatchTouchEvent(event);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        diagnostics.key(event);
        // Full-canvas runtime Hub owns controller input. Do not let L1/R1
        // navigate away or B dispatch to the HOME tab while the Hub is open.
        if(overlayHost!=null&&overlayHost.getVisibility()==View.VISIBLE&&
            overlayHost.getTag() instanceof Runnable){
            int code=event.getKeyCode();
            if(code==KeyEvent.KEYCODE_BACK||code==KeyEvent.KEYCODE_BUTTON_B||
               code==KeyEvent.KEYCODE_ESCAPE){
                if(event.getAction()==KeyEvent.ACTION_UP)
                    ((Runnable)overlayHost.getTag()).run();
                return true;
            }
            if(code==KeyEvent.KEYCODE_BUTTON_A||
               code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER){
                View current=getCurrentFocus();
                if(current!=null&&current.isEnabled()&&current.isClickable()){
                    if(event.getAction()==KeyEvent.ACTION_UP)current.performClick();
                    return true;
                }
            }
            if(code==KeyEvent.KEYCODE_BUTTON_L1||code==KeyEvent.KEYCODE_BUTTON_R1)
                return true;
        }
        if(features().handleWelcomeKey(event))return true;
        if("SYSTEM".equals(tab)&&!quickOpen&&event.getKeyCode()==KeyEvent.KEYCODE_BUTTON_A
            &&!getPreferences(MODE_PRIVATE).getBoolean("phone_mode",false)){
            View current=getCurrentFocus();
            if(current!=null&&current.isClickable()&&current.isEnabled()){
                if(event.getAction()==KeyEvent.ACTION_UP)current.performClick();
                return true;
            }
        }
        if(event.getAction()==KeyEvent.ACTION_DOWN&&cinemaPlayerActive()&&cinemaPlayerInput(event.getKeyCode()))return true;
        if(event.getAction()==KeyEvent.ACTION_DOWN&&"CINEMA".equals(tab)&&
            !cinemaPlayerActive()&&cinemaBrowseInput(event.getKeyCode()))return true;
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
                if(corePro!=null){
                    String next=corePro.navigateInput(
                        com.postlain.kl7gpusystem.corepro.CoreProInputContract.Source.CONTROLLER,
                        key==KeyEvent.KEYCODE_BUTTON_R1
                            ? com.postlain.kl7gpusystem.corepro.CoreProInputContract.Action.NEXT_SECTION
                            : com.postlain.kl7gpusystem.corepro.CoreProInputContract.Action.PREVIOUS_SECTION);
                    cue(1);showTab(next);return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }


    /** Home-only GPU shader; does not alter the approved welcome scene. */
    static final class HomeAtmosphere extends View {
        final Paint paint=new Paint(3);
        final android.graphics.RuntimeShader shader;
        final long start=android.os.SystemClock.uptimeMillis();
        final boolean motion;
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

    // Android UI contract implementation; all mutable state stays in the concrete host.
    @Override FrameLayout featureStage(){return stage;}
    @Override FrameLayout featureOverlayHost(){return overlayHost;}
    @Override PostlainExperienceConfig featureExperienceConfig(){return experienceConfig;}
    @Override ArrayList<View> featureHomeCards(){return homeCards;}
    @Override ResolveInfo featureSelected(){return selected;}
    @Override void featureSetSelected(ResolveInfo value){selected=value;}
    @Override boolean featureQuickOpen(){return quickOpen;}
    @Override void featureSetQuickOpen(boolean value){quickOpen=value;}
    @Override View featureQuickReturn(){return quickReturn;}
    @Override void featureSetQuickReturn(View value){quickReturn=value;}
    @Override View featureHomeFooter(){return homeFooter;}
    @Override LinearLayout featureNav(){return nav;}
    @Override List<ResolveInfo> featureApps(){return apps;}
    @Override Set<String> featureSelectedPackages(){return selectedPackages;}
    @Override String featureTab(){return tab;}
    @Override String featureFilter(){return filter;}
    @Override void featureSetFilter(String value){filter=value;}
    @Override String featureSearch(){return search;}
    @Override void featureSetSearch(String value){search=value;}
    @Override String featureSystemSection(){return systemSection;}
    @Override void featureSetSystemSection(String value){systemSection=value;}
    @Override String featureV3SystemCategory(){return v3SystemCategory;}
    @Override void featureSetV3SystemCategory(String value){v3SystemCategory=value;}
    @Override Map<String,Object> featureSystemDetailFocus(){return systemDetailFocus;}
    @Override int featureFrameCount(){return frameCount;}
    @Override long[] featureFrames(){return frames;}
    @Override int featureLateFrames(){return lateFrames;}
    @Override android.util.LruCache<String,Bitmap> featureImages(){return images;}
    @Override java.util.concurrent.ExecutorService featureArtworkWorker(){return artworkWorker;}
    @Override String featurePrefs(){return PREFS;}
    @Override int featureMuted(){return MUTED;}
    @Override int featureTextColor(){return TEXT;}
    @Override View featureBackgroundView(){return mainBackground==null?null:mainBackground.view();}
    @Override boolean featureDiagnosticsEnabled(){return diagnostics.enabled();}
    @Override void featureSetDiagnosticsEnabled(boolean enabled){diagnostics.setEnabled(enabled);}
    @Override String featureDiagnosticsStatus(){return diagnostics.status();}
    @Override String featureDiagnosticsDetail(){return diagnostics.detailStatus();}
    @Override String featureDiagnosticsDeviceId(){return diagnostics.deviceId();}
    @Override void featureDiagnosticsCheck(){diagnostics.checkNow();}
    @Override void featureDiagnosticsManualReport(java.util.function.Consumer<ReportResult> callback){
        diagnostics.manualReport(result->callback.accept(ReportResult.valueOf(result.name())));
    }
    @Override String featureCorePermissionStatus(String capability){
        return corePermissionStatus(com.postlain.kl7gpusystem.corepro.CoreProCapabilities.Key.valueOf(capability));
    }
}

package com.postlain.kl7gpusystem;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * Full-canvas console Game Hub. Developer diagnostics belong in System/Logs,
 * never in a cramped game dialog. The Play action is real only with an engine.
 */
final class RuntimeGameHub {
    private final FeatureHost host;
    private final String title, type, dataStatus;
    private final Uri folder;
    private final List<GameRuntimeBridge.Engine> engines;
    private final FrameLayout canvas;
    private View previousFocus;
    private TextView verification;
    private boolean closed;

    private RuntimeGameHub(FeatureHost host, String title, String type, Uri folder,
                           String dataStatus, List<GameRuntimeBridge.Engine> engines) {
        this.host=host;
        this.title=title;
        this.type=type;
        this.folder=folder;
        this.dataStatus=dataStatus;
        this.engines=engines;
        canvas=new FrameLayout(host);
    }

    static void open(FeatureHost host,String title,String type,Uri folder,
                     String status,List<GameRuntimeBridge.Engine> engines) {
        RuntimeGameHub hub=new RuntimeGameHub(host,title,type,folder,status,engines);
        hub.show();
    }

    private int px(float value) { return host.ux(value); }
    private int py(float value) { return host.uy(value); }

    private TextView label(String text,int size,boolean strong,int color) {
        TextView view=host.cinematicText(text,size,strong);
        view.setTextColor(color);
        view.setSingleLine(false);
        return view;
    }

    private GradientDrawable fill(int from,int to,int radius) {
        GradientDrawable gradient=new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,new int[]{from,to});
        gradient.setCornerRadius(px(radius));
        return gradient;
    }

    private void show() {
        if(host.featureOverlayHost()==null)return;
        previousFocus=host.getCurrentFocus();
        host.featureOverlayHost().removeAllViews();
        host.featureOverlayHost().setTag((Runnable)this::close);
        host.featureOverlayHost().setVisibility(View.VISIBLE);
        host.featureOverlayHost().setClickable(true);
        FrameLayout.LayoutParams contentArea=new FrameLayout.LayoutParams(-1,-1);
        // The console shell owns its header and controller footer. Keep them visible.
        contentArea.topMargin=py(80);
        contentArea.bottomMargin=py(68);
        host.featureOverlayHost().addView(canvas,contentArea);
        host.featureOverlayHost().bringToFront();
        canvas.setFocusable(true);
        canvas.setFocusableInTouchMode(true);
        canvas.setBackground(fill(0xff07101c,0xff13263b,0));
        canvas.setOnKeyListener(this::handleBack);
        canvas.requestFocus();
        overview();
        // The folder scan is automatic. Never expose verbose diagnostic text in the Hub.
        new Thread(()->{
            GameDataPreflight.Report report=GameDataPreflight.examine(host,folder,type);
            host.runOnUiThread(()->{
                if(closed||verification==null||host.isDestroyed())return;
                verification.setText(report.complete?
                    "GAME DATA READY  ·  ENGINE CHECK REQUIRED":
                    "GAME FILES NEED ATTENTION  ·  OPEN OPTIONS");
            });
        },"Postlain-Game-Hub-Preflight").start();
        // Auto-diagnostics runs away from the presentation. No debug buttons in Play.
        if(RuntimePersonalImporter.imported(host)&&RuntimeHostFolderAccess.allowed(folder)) {
            RuntimeHostClient.prepare(host,folder,type,reply->
                PostlainLogger.info("runtime","GAME_HUB_HOST_CHECK",
                    reply.contains("runtime host is responsive")?
                    "HOST_RESPONDED_PLAYABILITY_UNVERIFIED":"HOST_UNAVAILABLE"));
        }
        RuntimeCloudCatalog.check(host,result->
            PostlainLogger.info("runtime","GAME_HUB_CATALOG",
                result.startsWith("Cloud catalog: online")?"ONLINE":"OFFLINE"));
        PostlainLogger.info("runtime","GAME_HUB_OPEN",type);
    }

    private boolean handleBack(View view,int code,KeyEvent event) {
        if(code==KeyEvent.KEYCODE_BACK||code==KeyEvent.KEYCODE_BUTTON_B||
           code==KeyEvent.KEYCODE_ESCAPE) {
            if(event.getAction()==KeyEvent.ACTION_UP)close();
            return true;
        }
        return false;
    }

    private void close() {
        if(closed)return;
        closed=true;
        if(host.featureOverlayHost()!=null) {
            host.featureOverlayHost().removeView(canvas);
            host.featureOverlayHost().setTag(null);
            if(host.featureOverlayHost().getChildCount()==0)host.featureOverlayHost().setVisibility(View.GONE);
        }
        if(previousFocus!=null&&previousFocus.isAttachedToWindow())previousFocus.requestFocus();
    }

    private void renderBase(String section) {
        canvas.removeAllViews();
        FrameLayout hero=new FrameLayout(host);
        FrameLayout.LayoutParams heroParams=new FrameLayout.LayoutParams(-1,-1);
        canvas.addView(hero,heroParams);
        ImageView art=artwork();
        if(art!=null){
            FrameLayout.LayoutParams imageParams=new FrameLayout.LayoutParams(-1,-1);
            imageParams.leftMargin=px(370);
            hero.addView(art,imageParams);
        }
        // Unifies with the current POSTLAIN cosmic/console backdrop.
        View shade=new View(host);
        GradientDrawable veil=new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xff07101c,0xf5091524,0x98101c2a,0xa30a1627});
        shade.setBackground(veil);
        hero.addView(shade,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout content=new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(px(60),py(16),px(55),py(8));
        hero.addView(content,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout heading=new LinearLayout(host);
        heading.setOrientation(LinearLayout.HORIZONTAL);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(heading,new LinearLayout.LayoutParams(-1,py(40)));
        TextView crumb=label("LIBRARY   /   "+section.toUpperCase(Locale.ROOT),19,true,0xffa4b7ca);
        crumb.setLetterSpacing(.16f);
        heading.addView(crumb,new LinearLayout.LayoutParams(0,-2,1));
        TextView back=host.v3Action("BACK  ○",false);
        heading.addView(back,new LinearLayout.LayoutParams(px(150),py(42)));
        back.setOnKeyListener(this::handleBack);
        back.setOnClickListener(v->{
            if("GAME HUB".equals(section))close();
            else overview();
        });

        ScrollView scroll=new ScrollView(host);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,0,1);
        sp.topMargin=py(28);
        content.addView(scroll,sp);
        LinearLayout body=new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.TOP|Gravity.LEFT);
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        currentBody=body;
        verification=null;
    }

    private LinearLayout currentBody;

    private void overview() {
        renderBase("GAME HUB");
        TextView eyebrow=label("POSTLAIN  /  NATIVE GAME",18,false,0xff84b4d7);
        eyebrow.setLetterSpacing(.17f);
        currentBody.addView(eyebrow,new LinearLayout.LayoutParams(-1,py(34)));
        TextView game=label(title,60,true,Color.WHITE);
        LinearLayout.LayoutParams titleParams=new LinearLayout.LayoutParams(-1,-2);
        titleParams.bottomMargin=py(7);
        currentBody.addView(game,titleParams);
        TextView description=label("POSTLAIN GAME RUNTIME  ·  GRAND THEFT AUTO V",24,false,0xffc8d4e2);
        currentBody.addView(description,new LinearLayout.LayoutParams(-1,-2));
        verification=label("VERIFYING GAME DATA…",18,true,0xff9fb3c9);
        LinearLayout.LayoutParams info=new LinearLayout.LayoutParams(-1,py(45));
        info.topMargin=py(17);
        currentBody.addView(verification,info);

        LinearLayout actions=new LinearLayout(host);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,py(70));
        row.topMargin=py(16);
        currentBody.addView(actions,row);

        boolean personal=RuntimePersonalImporter.imported(host)&&
            "file".equalsIgnoreCase(folder.getScheme())&&
            RuntimeHostFolderAccess.allowed(folder);
        boolean external=!engines.isEmpty()&&
            RuntimeEngineProtocol.shareableScheme(folder.getScheme());
        boolean canPlay=personal||external;
        TextView play=host.v3Action("▶  PLAY",canPlay);
        LinearLayout.LayoutParams playParams=new LinearLayout.LayoutParams(px(266),py(61));
        actions.addView(play,playParams);
        play.setEnabled(canPlay);
        play.setAlpha(canPlay?1f:.63f);
        play.setOnKeyListener(this::handleBack);
        if(canPlay)play.setOnClickListener(v->{
            close();
            if(personal)RuntimePersonalImporter.launch(host,folder,type);
            else GameRuntimeBridge.launch(host,title,type,folder,engines.get(0));
        });
        TextView settings=host.v3Action("SETTINGS",false);
        LinearLayout.LayoutParams settingsParams=new LinearLayout.LayoutParams(px(204),py(61));
        settingsParams.leftMargin=px(14);
        actions.addView(settings,settingsParams);
        settings.setOnKeyListener(this::handleBack);
        settings.setOnClickListener(v->settings());
        TextView options=host.v3Action("OPTIONS",false);
        LinearLayout.LayoutParams more=new LinearLayout.LayoutParams(px(180),py(61));
        more.leftMargin=px(14);
        actions.addView(options,more);
        options.setOnKeyListener(this::handleBack);
        options.setOnClickListener(v->options());

        GtaRuntimeProfile profile=RuntimeSettingsStore.current(host,type,folder);
        TextView meta=label("PERFORMANCE PROFILE    "+profile.mode.name()+
            "     ·     "+profile.width+"×"+profile.height+
            "     ·     "+profile.targetFps+" FPS TARGET",18,false,0xffa9bfd3);
        LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);
        mp.topMargin=py(20);
        currentBody.addView(meta,mp);
        TextView hint=label(canPlay?
            "Engine handoff available. Gameplay still requires on-device verification.":
            RuntimePersonalImporter.imported(host)?
                "Original native runtime is available for experimental launch. GTA V gameplay on KL7 is not verified.":
                "Your game files are indexed. Import a personal engine APK under Options to prepare the native runtime.",
            18,false,0xff9eb1c4);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);
        hp.topMargin=py(12);
        currentBody.addView(hint,hp);
        if(canPlay)play.requestFocus();else settings.requestFocus();
    }

    private void settings() {
        renderBase("SETTINGS");
        addHeading("GAME SETTINGS","Device-aware launch preferences");
        TextView value=label("",22,false,0xffd2dfed);
        currentBody.addView(value,new LinearLayout.LayoutParams(-1,py(44)));
        TextView mode=action("PROFILE MODE",()->{
            RuntimeSettingsStore.nextMode(host,type,folder);
            settings();
        });
        TextView resolution=action("RESOLUTION",()->{
            RuntimeSettingsStore.nextResolution(host,type,folder);
            settings();
        });
        TextView scale=action("RENDER SCALE",()->{
            RuntimeSettingsStore.nextScale(host,type,folder);
            settings();
        });
        TextView fps=action("FRAME RATE TARGET",()->{
            RuntimeSettingsStore.nextFps(host,type,folder);
            settings();
        });
        GtaRuntimeProfile profile=RuntimeSettingsStore.current(host,type,folder);
        boolean custom=RuntimeSettingsStore.mode(host,type,folder)==GtaRuntimeProfile.Mode.CUSTOM;
        value.setText(profile.deviceKey+"  ·  "+profile.mode.name()+
            "   ·   These are launch hints, not verified game settings.");
        mode.setText("MODE     "+profile.mode+"     /     CHANGE");
        resolution.setText("RESOLUTION     "+profile.width+" × "+profile.height);
        scale.setText("RENDER SCALE     "+profile.renderScalePercent+"%");
        fps.setText("FPS TARGET     "+profile.targetFps);
        for(TextView field:new TextView[]{resolution,scale,fps}){
            field.setEnabled(custom);field.setAlpha(custom?1f:.48f);
        }
        mode.requestFocus();
    }

    private void options() {
        renderBase("OPTIONS");
        addHeading("GAME OPTIONS","Storage and compatibility");
        TextView location=label("Game data location is saved in Library. "+
            "A working native engine is required to start GTA V.",21,false,0xffbdd0e2);
        currentBody.addView(location,new LinearLayout.LayoutParams(-1,py(72)));
        TextView scan=action("RECHECK GAME FILES",()->{
            new Thread(()->{
                GameDataPreflight.Report result=GameDataPreflight.examine(host,folder,type);
                host.runOnUiThread(()->{if(!closed)host.showInfo("GAME FILES",result.summary);});
            },"Postlain-Manual-Game-Scan").start();
        });
        TextView personal=action(RuntimePersonalImporter.imported(host)?
            "REPLACE PERSONAL ENGINE APK":"IMPORT PERSONAL ENGINE APK",()->{
            close();
            RuntimePersonalImporter.pick(host);
        });
        TextView analyzer=action("ANALYZE GAME DATA",()->{
            new Thread(()->{
                try{
                    PostlainDataAnalyzer.Result result=PostlainDataAnalyzer.scan(host,folder,type);
                    host.runOnUiThread(()->{if(!closed)host.showInfo("DATA ANALYZER",result.summary());});
                }catch(Exception error){
                    PostlainLogger.error("gtav","DATA_ANALYZER_ERROR",error);
                    host.runOnUiThread(()->{if(!closed)host.showInfo("DATA ANALYZER",
                        "Scan failed: "+error.getClass().getSimpleName()+". See POSTLAIN Logs.");});
                }
            },"Postlain-Game-Data-Analyzer").start();
        });
        TextView diagnostics=action("OPEN SYSTEM DIAGNOSTICS",()->{
            close();host.showTab("SYSTEM");
        });
        TextView restore=action("BACK TO GAME HUB",this::overview);
        scan.requestFocus();
    }

    private void addHeading(String heading,String subtitle) {
        TextView label=label(heading,53,true,Color.WHITE);
        currentBody.addView(label,new LinearLayout.LayoutParams(-1,py(82)));
        TextView description=label(subtitle,22,false,0xffb0c7dc);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,py(53));
        params.bottomMargin=py(20);
        currentBody.addView(description,params);
    }

    private TextView action(String label,Runnable onClick) {
        TextView button=host.v3Action(label,false);
        button.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);
        button.setPadding(px(22),0,px(16),0);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(px(700),py(66));
        params.bottomMargin=py(10);
        currentBody.addView(button,params);
        button.setOnKeyListener(this::handleBack);
        button.setOnClickListener(v->onClick.run());
        return button;
    }

    /** Optional user-owned poster. Never substitute random or fake GTA artwork. */
    private ImageView artwork() {
        try {
            File image=new File(PostlainStorage.publicDataPath(),"Artwork/GTAV.jpg");
            if(!image.isFile()){
                image=new File(host.getNoBackupFilesDir(),
                    "runtime-import/artwork/michael.webp");
            }
            if(!image.isFile()||image.length()>12*1024*1024)return null;
            BitmapFactory.Options bounds=new BitmapFactory.Options();
            bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(image.getAbsolutePath(),bounds);
            if(bounds.outWidth<1||bounds.outHeight<1)return null;
            BitmapFactory.Options opts=new BitmapFactory.Options();
            opts.inSampleSize=Math.max(1,Math.max(bounds.outWidth/1280,bounds.outHeight/720));
            Bitmap bitmap=BitmapFactory.decodeFile(image.getAbsolutePath(),opts);
            if(bitmap==null)return null;
            ImageView view=new ImageView(host);
            view.setImageBitmap(bitmap);
            view.setScaleType(ImageView.ScaleType.CENTER_CROP);
            return view;
        }catch(RuntimeException ignored){return null;}
    }
}

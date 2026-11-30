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

/** Separate SYSTEM presentation. Navigation and lifecycle remain owned by ConsoleHost. */
final class SystemScreen {
    private SystemScreen() {}
    static void render(ConsoleHost host) {
        if(!host.systemSection.isEmpty()){host.systemDetail();return;}
        FrameLayout scene=new FrameLayout(host);
        host.stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout content=new LinearLayout(host);
        content.setPadding(host.ux(92),host.uy(148),host.ux(110),host.uy(112));
        scene.addView(content,new FrameLayout.LayoutParams(-1,-1));
        ScrollView leftScroll=new ScrollView(host);
        leftScroll.setFillViewport(true);
        leftScroll.setVerticalScrollBarEnabled(true);
        content.addView(leftScroll,new LinearLayout.LayoutParams(0,-1,1.05f));
        LinearLayout left=new LinearLayout(host);left.setOrientation(LinearLayout.VERTICAL);
        leftScroll.addView(left,new ScrollView.LayoutParams(-1,-2));
        View divider=new View(host);divider.setBackgroundColor(0x66768faa);
        LinearLayout.LayoutParams dpv=new LinearLayout.LayoutParams(Math.max(1,host.ux(2)),-1);
        dpv.leftMargin=host.ux(42);dpv.rightMargin=host.ux(68);content.addView(divider,dpv);
        ScrollView scroll=new ScrollView(host);scroll.setVerticalScrollBarEnabled(false);
        content.addView(scroll,new LinearLayout.LayoutParams(0,-1,1.72f));
        LinearLayout right=new LinearLayout(host);right.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(right);
        String[] groups={"Diagnostics","Theme","Language & Region","Appearance","Audio","Controllers","Game library","Device","Graphics & performance","Storage & updates"};
        String[] groupKeys={"system.diagnostics","system.theme","language.title","system.appearance","system.audio","system.controllers","system.games","system.device","system.graphics","system.storage"};
        String[] icons={"⌁","◈","文","◉","♫","✣","▦","▤","✦","⬆"};
        for(int index=0;index<groups.length;index++){
            String group=groups[index];boolean active=group.equals(host.v3SystemCategory);
            LinearLayout entry=new LinearLayout(host);entry.setGravity(Gravity.CENTER_VERTICAL);
            entry.setPadding(host.ux(24),0,host.ux(12),0);entry.setFocusable(true);entry.setClickable(true);
            entry.setBackground(host.v3Glass(active?0x9c7e9bb9:0x080b1727,
                active?0x5c425d80:0x080a1829,active?0x66dcecff:0,27));
            TextView glyph=host.cinematicText(icons[index],38,false);
            glyph.setGravity(Gravity.CENTER_VERTICAL);
            entry.addView(glyph,new LinearLayout.LayoutParams(host.ux(62),-1));
            TextView name=host.cinematicText(host.L(groupKeys[index]),28,active);
            name.setSingleLine(false);name.setMaxLines(2);
            name.setTextColor(active?Color.WHITE:0xffb9c8dc);
            entry.addView(name,new LinearLayout.LayoutParams(0,-1,1));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,host.uy(100));
            lp.bottomMargin=host.uy(14);left.addView(entry,lp);
            entry.setOnClickListener(v->{
                host.cue(1);host.v3SystemCategory=group;
                for(int j=0;j<left.getChildCount();j++){
                    LinearLayout row=(LinearLayout)left.getChildAt(j);
                    boolean chosen=row==entry;
                    row.setBackground(host.v3Glass(chosen?0x9c7e9bb9:0x080b1727,
                        chosen?0x5c425d80:0x080a1829,chosen?0x66dcecff:0,27));
                    ((TextView)row.getChildAt(1)).setTextColor(chosen?Color.WHITE:0xffb9c8dc);
                }
                host.v3SystemRight(right,group);
            });
            entry.setOnFocusChangeListener((v,focus)->{
                if(focus)host.cue(0);
                entry.animate().scaleX(focus?1.02f:1f).scaleY(focus?1.02f:1f)
                    .setDuration(host.v3MotionEnabled()?160:0).start();
            });
        }
        host.v3SystemRight(right,host.v3SystemCategory);
    
    }

    static void v3SystemRight(ConsoleHost host, LinearLayout right,String category) {
        right.removeAllViews();
        
        if("Language & Region".equals(category)){
            TextView heading=host.cinematicText(host.L("language.title"),28,true);
            right.addView(heading,new LinearLayout.LayoutParams(-1,host.uy(65)));
            String current=host.interfaceLanguage();
            host.v3Option(right,host.L("language.en"),"en".equals(current)?host.L("status.active"):host.L("status.apply"),
                host.L("language.description"),()->host.chooseInterfaceLanguage("en"));
            if(host.linguaAvailable("vi"))
                host.v3Option(right,host.L("language.vi"),"vi".equals(current)?host.L("status.active"):host.L("status.apply"),
                    host.L("language.description"),()->host.chooseInterfaceLanguage("vi"));
            host.v3Option(right,host.L("language.system"),"system".equals(current)?host.L("status.active"):host.L("status.apply"),
                host.L("language.region.description"),()->host.chooseInterfaceLanguage("system"));
            host.v3Option(right,host.L("language.all"),host.linguaLocaleTag(),host.L("language.note"),host::showLanguagePicker);
            host.v3Option(right,host.L("language.region"),host.linguaRegionTag(),host.L("language.region.choice"),host::selectRegion);
            host.v3Option(right,host.L("media.audio"),host.linguaAudioPreference(),host.L("language.media.audio_description"),()->{
                String value=host.linguaAudioPreference();host.chooseMediaAudio("auto".equals(value)?"en":"en".equals(value)?"vi":"auto");
            });
            host.v3Option(right,host.L("media.subtitle"),host.linguaSubtitlePreference(),host.L("language.media.subtitle_description"),()->{
                String value=host.linguaSubtitlePreference();host.chooseMediaSubtitle("auto".equals(value)?"en":"en".equals(value)?"vi":"auto");
            });
            host.v3Option(right,host.L("language.current"),host.linguaLocaleTag(),host.L("language.note"),
                ()->host.showInfo(host.L("language.title"),host.linguaLocaleTag()));
        }else if("Theme".equals(category)){
            com.postlain.kl7gpusystem.prism.PrismTheme active=host.prism.snapshot();
            TextView heading=host.cinematicText(host.L("theme.my"),28,true);
            right.addView(heading,new LinearLayout.LayoutParams(-1,host.uy(65)));
            boolean selected=com.postlain.kl7gpusystem.prism.PrismTheme.DEFAULT_ID.equals(active.id);
            host.v3Option(right,host.L("theme.default"),selected?host.L("status.active"):host.L("status.apply"),
                host.L("theme.about"),()->{
                    if(!com.postlain.kl7gpusystem.prism.PrismTheme.DEFAULT_ID.equals(host.prism.snapshot().id)){
                        host.resetInterfaceTheme();
                        host.recreate();
                    }
                });
        }else if("Appearance".equals(category)){
            host.v3Option(right,host.L("appearance.scale"),Math.round(host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).getFloat("console_ui_scale",1f)*100)+"%",host.L("desc.interface"),host::showScaleChoices);
            host.v3Toggle(right,host.L("appearance.motion"),host.L("desc.background"),"background_motion",true);
            host.v3Option(right,host.L("appearance.artwork"),host.L("state.smooth"),host.L("desc.artwork"),()->host.showInfo(host.L("appearance.artwork"),host.L("appearance.artwork_enabled")));
            host.v3Toggle(right,host.L("appearance.reduce"),host.L("desc.reduce"),"reduce_motion",false);
        }else if("Audio".equals(category)){
            host.v3Toggle(right,host.L("audio.startup"),host.L("desc.startup"),"startup_sound",true);
            host.v3Toggle(right,host.L("audio.navigation"),host.L("desc.navigation"),"ui_sound",true);
        }else if("Controllers".equals(category)){
            host.v3Option(right,host.L("controller.devices"),host.L("status.view"),host.L("desc.controller"),()->host.openSystemSection("CONTROLLER"));
            host.v3Option(right,host.L("controller.mapping"),host.L("status.view"),host.L("desc.mapping"),()->host.openSystemSection("CONTROLLER"));
        }else if("Game library".equals(category)){
            host.v3Option(right,host.L("games.installed"),host.L("status.open"),host.L("desc.games"),host::showAndroidAppPicker);
            host.v3Option(right,host.L("games.artwork"),host.L("status.open"),host.L("desc.art"),()->host.showTab("HOME"));
            host.v3Option(right,host.L("games.folders"),host.L("status.manage"),host.L("desc.folder"),()->host.openSystemSection("MEDIA SOURCES"));
        }else if("Storage & updates".equals(category)){
            host.v3Option(right,host.L("updates.version"),PostlainUpdater.version(host),
                host.L("updates.build")+" "+PostlainUpdater.code(host)+" · "+host.L("updates.development"),()->
                    host.showInfo("POSTLAIN VERSION",PostlainUpdater.version(host)+" · build "+PostlainUpdater.code(host)));
            host.v3Option(right,host.L("updates.storage"),PostlainStorage.ready(host)?host.L("state.connected"):host.L("status.setup"),
                PostlainStorage.status(host),()->PostlainStorage.request(host));
            host.v3Option(right,host.L("updates.auto"),PostlainUpdater.enabled(host)?host.L("status.on"):host.L("status.off"),
                host.L("updates.auto_description"),()->{
                    PostlainUpdater.toggle(host);host.v3SystemRight(right,category);
                });
            host.v3Option(right,host.L("updates.status"),PostlainUpdater.state(host),host.L("desc.updater"),
                ()->host.showInfo("AUTO UPDATE",PostlainUpdater.state(host)));
            host.v3Option(right,host.L("updates.firmware"), "GEN "+host.firmware.generation(),
                host.L("updates.signed_configuration")+": "+host.firmware.state(),()->host.showInfo("FIRMWARE","Generation "+host.firmware.generation()+" · "+host.firmware.state()));
            host.v3Option(right,host.L("updates.check"),host.L("status.check"),host.L("updates.query_sources"),()->PostlainUpdater.check(host,true));
            host.v3Option(right,host.L("updates.retry"),host.L("status.retry"),host.L("updates.retry_description"),()->PostlainUpdater.retry(host));
        }else if("Diagnostics".equals(category)){
            host.v3Option(right,host.L("diag.cap"),host.L("status.inspect"),
                host.L("desc.diag"),()->
                    host.openSystemSection("CORE PRO+"));
            host.v3Option(right,host.L("diag.remote"),host.diagnostics.enabled()?host.L("status.on"):host.L("status.off"),
                host.L("desc.remote"),()->{
                    host.diagnostics.setEnabled(!host.diagnostics.enabled());
                    host.v3SystemRight(right,category);
                });
            host.v3Option(right,host.L("diag.connection"),host.diagnostics.status(),
                host.L("diag.gateway_description"),()->host.showInfo("DIAGNOSTICS",host.diagnostics.detailStatus()));
            host.v3Option(right,host.L("diag.upload"),host.L("status.upload"),
                host.L("desc.report"),()->{
                    host.diagnostics.manualReport();
                    host.showInfo("DIAGNOSTICS",host.L("diag.report_queued"));
                });
            host.v3Option(right,host.L("diag.pair"),host.L("status.view"),
                host.L("desc.pair"),()->host.showInfo("DEVICE ID",host.diagnostics.deviceId()));
        }else if("Device".equals(category)){
            host.v3Option(right,host.L("device.permissions"),host.L("status.manage"),
                host.L("desc.permissions"),
                ()->host.openSystemSection("PERMISSIONS"));
            host.v3Option(right,host.L("device.phone"),host.L("status.switch"),host.L("desc.phone"),()->host.phoneMode(true));
            host.v3Option(right,host.L("device.home"),host.L("status.open"),host.L("desc.home"),()->host.startActivity(new Intent(android.provider.Settings.ACTION_HOME_SETTINGS)));
            host.v3Option(right,host.L("device.display"),host.L("status.view"),host.L("desc.display"),()->host.openSystemSection("DISPLAY"));
        }else {
            host.v3Option(right,host.L("graphics.benchmark"),"STOCK VULKAN",host.L("graphics.testing"),()->host.benchmark(false));
            host.v3Option(right,host.L("graphics.panvk"),host.L("state.experimental"),host.L("graphics.experimental_description"),()->host.benchmark(true));
            host.v3Option(right,host.L("graphics.frames"),host.L("status.view"),host.L("desc.frame"),host::showTimings);
            host.v3Option(right,host.L("graphics.report"),host.L("status.details"),host.L("desc.gpu"),()->host.openSystemSection("GRAPHICS & ENGINE"));
        }
    
    }

    static void showTimings(ConsoleHost host) {
        int count=Math.min(host.frameCount,host.frames.length);
        if(count==0){host.showInfo("Performance",host.L("graphics.no_frames"));return;}
        long[] sorted=Arrays.copyOf(host.frames,count);
        Arrays.sort(sorted);
        host.showInfo("Performance",String.format(Locale.ROOT,
                "Last %d frames · p95 %.1f ms\n%d late frames in this session",count,
                sorted[(int)Math.ceil(count*.95)-1]/1e6,host.lateFrames));
    
    }

    static void openSystemSection(ConsoleHost host, String section) {host.systemSection=section;host.showTab("SYSTEM");
    }

    static void systemDetail(ConsoleHost host) {
        FrameLayout scene=new FrameLayout(host);
        host.stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout page=new LinearLayout(host);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(host.ux(98),host.uy(123),host.ux(125),host.uy(112));
        scene.addView(page,new FrameLayout.LayoutParams(-1,-1));
        TextView back=host.cinematicText("‹  "+host.L("ui.back"),23,false);
        back.setTextColor(0xffc5dcf3);back.setFocusable(true);back.setClickable(true);
        back.setOnClickListener(v->{host.systemSection="";host.showTab("SYSTEM");});
        back.setOnFocusChangeListener((v,focus)->{if(focus)host.cue(0);back.setTextColor(focus?Color.WHITE:0xffc5dcf3);});
        page.addView(back,new LinearLayout.LayoutParams(-1,host.uy(68)));
        TextView title=host.cinematicText(host.systemSection,48,false);
        page.addView(title,new LinearLayout.LayoutParams(-1,host.uy(103)));
        ScrollView scroll=new ScrollView(host);scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=new LinearLayout(host);body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        if("PERSONALIZATION".equals(host.systemSection)){
            host.settingRow(body,host.L("appearance.scale"),host.L("appearance.scale_description"),()->host.showScaleChoices());
            host.settingRow(body,host.L("games.artwork"),host.L("games.artwork_description"),()->{host.systemSection="";host.showTab("HOME");});
        }else if("PERMISSIONS".equals(host.systemSection)){
            TextView explanation=host.text(
                "Permissions are managed by Android. POSTLAIN will only request a permission when you select it. "+
                "These controls cannot bypass OS restrictions.",12,host.MUTED,false);
            explanation.setPadding(0,host.dp(10),0,host.dp(16));
            body.addView(explanation,new LinearLayout.LayoutParams(-1,-2));
            host.settingRow(body,host.L("device.home"),
                host.corePermissionStatus(com.postlain.kl7gpusystem.corepro.CoreProCapabilities.Key.HOME_ROLE)+
                " · Needed only to return to POSTLAIN via Home",host::requestCoreHomeRole);
            host.settingRow(body,host.L("device.notifications"),
                host.corePermissionStatus(com.postlain.kl7gpusystem.corepro.CoreProCapabilities.Key.NOTIFICATION_PERMISSION)+
                " · Update and recovery notices",host::requestCoreNotifications);
            host.settingRow(body,host.L("device.apk_permission"),
                host.corePermissionStatus(com.postlain.kl7gpusystem.corepro.CoreProCapabilities.Key.PACKAGE_INSTALL_REQUEST)+
                " · Android still controls every installation",()->
                    host.showInfo("INSTALL PERMISSION","This setting does not grant silent APK installation."));
            host.settingRow(body,host.L("device.usage_access"),
                host.corePermissionStatus(com.postlain.kl7gpusystem.corepro.CoreProCapabilities.Key.USAGE_ACCESS)+
                " · Not requested in this build",()->
                    host.showInfo(host.L("device.usage_access"),"POSTLAIN does not currently declare usage statistics access. No permission is requested."));
        }else if("CORE PRO+".equals(host.systemSection)){
            TextView report=host.text(host.coreDiagnosticReport(),11,host.MUTED,false);
            report.setTextIsSelectable(true);
            report.setGravity(Gravity.TOP|Gravity.LEFT);
            report.setPadding(host.dp(16),host.dp(14),host.dp(16),host.dp(16));
            report.setBackground(host.shape(0xff09111e,0xff304257,8));
            body.addView(report,new LinearLayout.LayoutParams(-1,-2));
        }else if("DISPLAY".equals(host.systemSection)){
            TextView note=host.text("4K ASSET PIPELINE\\nArtwork and textures may be stored at 3840 × 2160. POSTLAIN renders at the active display mode and uses higher-resolution output only when Android exposes a supported 4K mode.\\n\\n"+DisplayCapability.report(host),11,host.MUTED,false);
            note.setPadding(0,host.dp(8),0,host.dp(18));body.addView(note);
            host.settingRow(body,host.L("appearance.scale"),"Current: "+Math.round(host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).getFloat("console_ui_scale",1f)*100)+"%",host::showScaleChoices);
            host.settingRow(body,host.L("appearance.fullscreen"),host.L("appearance.fullscreen_description"),()->host.showInfo(host.L("appearance.fullscreen"),"Android immersive fullscreen is already enabled for KL7 Console."));
        }else if("AUDIO".equals(host.systemSection)){
            boolean ui=host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).getBoolean("ui_sound",true);
            host.settingRow(body,host.L("audio.navigation"),ui?"On":"Off",()->{
                host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).edit().putBoolean("ui_sound",!ui).apply();
                host.showTab("SYSTEM");
            });
            boolean enabled=host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).getBoolean("startup_sound",true);
            host.settingRow(body,host.L("audio.startup"),enabled?"ON  •  plays during the welcome sequence":"OFF  •  welcome sequence is silent",()->{
                host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).edit().putBoolean("startup_sound",!enabled).apply();
                host.systemSection="AUDIO";host.showTab("SYSTEM");
            });
        }else if("CONTROLLER".equals(host.systemSection)){
            int[] ids=android.view.InputDevice.getDeviceIds();
            if(ids.length==0){TextView empty=host.text("No external controller detected. Connect a Bluetooth or USB controller and return here.",12,host.MUTED,false);empty.setPadding(0,host.dp(12),0,host.dp(16));body.addView(empty);}
            for(int id:ids){android.view.InputDevice device=android.view.InputDevice.getDevice(id);if(device!=null){
                int sources=device.getSources();
                String type=(sources&(InputDevice.SOURCE_GAMEPAD|InputDevice.SOURCE_JOYSTICK))!=0?host.L("controller.gamepad"):host.L("controller.input_device");
                host.settingRow(body,device.getName(),type+"  •  "+device.getDescriptor(),()->host.showInfo(device.getName(),"Input sources: "+device.getSources()+"\nKeyboard type: "+device.getKeyboardType()));
            }}
            host.settingRow(body,host.L("controller.mapping"),"D-pad / Left stick: Navigate\nA / Cross: Confirm\nB / Circle: Back\nY / Triangle: Quick Access\nOptions / Menu: Quick Access",()->host.showInfo("CONTROLS","The console listens to standard Android gamepad and keyboard navigation keys."));
        }else if("ANDROID GAMES".equals(host.systemSection)){
            host.settingRow(body,host.L("games.installed"),host.selectedPackages.size()+" selected apps",host::showAndroidAppPicker);
        }else if("MEDIA SOURCES".equals(host.systemSection)){
            host.settingRow(body,host.L("games.folders"),host.getMediaSources().size()+" authorized folders",host::showMediaSources);
            host.settingRow(body,host.L("cinema.add_folder"),"Grant access to a folder using Android's picker",host::openMediaFolderPicker);
        }else if("GAME BOOSTER".equals(host.systemSection)){
            TextView note=host.text("POSTLAIN can provide launcher-side features such as direct game launch and its own Quick Access. Android does not grant a normal app authority to overclock the CPU/GPU, change another app's process priority or force hidden vendor performance modes. No fake performance switches are shown here.",12,host.MUTED,false);
            note.setPadding(0,host.dp(10),0,host.dp(16));body.addView(note);
            host.settingRow(body,host.L("device.launcher_mode"),"Immersive console shell is active",()->host.showInfo(host.L("device.launcher_mode"),"KL7 Console uses fullscreen immersive mode while POSTLAIN is in the foreground."));
        }else if("GRAPHICS & ENGINE".equals(host.systemSection)){
            host.settingRow(body,host.L("graphics.benchmark"),host.L("graphics.stock_vulkan"),()->host.benchmark(false));
            host.settingRow(body,host.L("graphics.panvk"),host.L("graphics.experimental"),()->host.benchmark(true));
            TextView report=host.text(host.nativeSystemReport(),10,Color.rgb(190,205,223),false);
            report.setGravity(Gravity.TOP|Gravity.LEFT);report.setTextIsSelectable(true);
            report.setPadding(host.dp(14),host.dp(14),host.dp(14),host.dp(14));
            report.setBackground(host.shape(Color.rgb(7,13,22),Color.rgb(37,54,75),5));body.addView(report,new LinearLayout.LayoutParams(-1,-2));
        }else if("STORAGE & UPDATES".equals(host.systemSection)){
            host.settingRow(body,host.L("updates.version"),PostlainUpdater.version(host)+" · Build "+PostlainUpdater.code(host),()->{});
            host.settingRow(body,host.L("updates.storage"),PostlainStorage.status(host),()->PostlainStorage.request(host));
            host.settingRow(body,"AUTO UPDATE",PostlainUpdater.enabled(host)?"Enabled":"Disabled",()->{PostlainUpdater.toggle(host);host.showTab("SYSTEM");});
            host.settingRow(body,host.L("updates.check"),host.L("updates.download_verified"),()->PostlainUpdater.check(host,true));
            host.settingRow(body,host.L("updates.retry"),host.L("updates.verified_apk"),()->PostlainUpdater.retry(host));
        }else if("ABOUT POSTLAIN".equals(host.systemSection)){
            TextView about=host.text("POSTLAIN LAUNCHER\nKL7 CONSOLE\n\nTECNO KL7  •  Android\nPrivate ARM64 graphics stack",13,host.TEXT,false);
            about.setPadding(0,host.dp(14),0,host.dp(14));body.addView(about);
        }
    
    }

    static void showScaleChoices(ConsoleHost host) {
        String[] labels={"90%  COMPACT","100%  STANDARD","110%  LARGE"};
        float[] values={.9f,1f,1.1f};float current=host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).getFloat("console_ui_scale",1f);
        int checked=Math.abs(current-.9f)<.01f?0:(Math.abs(current-1.1f)<.01f?2:1);
        LinearLayout choices=new LinearLayout(host);choices.setOrientation(LinearLayout.VERTICAL);
        android.app.Dialog dialog=host.panel("Interface scale",choices);
        for(int i=0;i<labels.length;i++){final int which=i;host.settingRow(choices,labels[i],i==checked?"Selected":"",()->{host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).edit().putFloat("console_ui_scale",values[which]).apply();dialog.dismiss();host.systemSection="";host.showTab("SYSTEM");});}dialog.show();
    
    }

    static void settingRow(ConsoleHost host, LinearLayout parent,String heading,String detail,Runnable action) {
        LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(host.ux(22),host.uy(14),host.ux(20),host.uy(12));
        row.setBackground(host.v3Glass(0x2a7896b7,0x1c13243a,0,13));
        row.setFocusable(true);row.setClickable(true);
        TextView title=host.cinematicText(heading,24,false);
        row.addView(title,new LinearLayout.LayoutParams(-1,host.uy(41)));
        TextView subtitle=host.cinematicText(detail,17,false);
        subtitle.setTextColor(0xffadc3d8);row.addView(subtitle,new LinearLayout.LayoutParams(-1,host.uy(31)));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,host.uy(100));
        lp.bottomMargin=host.uy(9);parent.addView(row,lp);
        row.setOnClickListener(v->{host.cue(1);action.run();});
        row.setOnFocusChangeListener((v,focused)->{
            if(focused)host.cue(0);
            row.setBackground(host.v3Glass(focused?0x8a7392af:0x2a7896b7,
                0x1c13243a,focused?0xffbfdfff:0,13));
        });
    
    }

    static void showMediaSources(ConsoleHost host) {
        LinearLayout rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll=new ScrollView(host);scroll.addView(rows);
        android.app.Dialog dialog=host.panel("Media folders",scroll);
        host.settingRow(rows,"+ Add folder","Choose a local folder",()->{dialog.dismiss();host.openMediaFolderPicker();});
        for(String source:host.getMediaSources()){
            android.net.Uri uri=android.net.Uri.parse(source);
            host.settingRow(rows,uri.getLastPathSegment()==null?"Media folder":uri.getLastPathSegment(),
                "Remove this folder from Cinema",()->{
                    Set<String> updated=host.getMediaSources();updated.remove(source);
                    host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).edit().putStringSet("media_tree_uris",updated).apply();
                    try{host.getContentResolver().releasePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
                    dialog.dismiss();host.showTab("CINEMA");
                });
        }
        dialog.show();
    
    }

    static LinearLayout systemPanel(ConsoleHost host) {LinearLayout p=new LinearLayout(host);p.setOrientation(LinearLayout.VERTICAL);p.setBackground(host.shape(Color.rgb(8,15,26),Color.rgb(31,48,68),4));return p;
    }

}

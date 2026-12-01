package com.postlain.kl7gpusystem;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Separate SYSTEM presentation. Navigation and lifecycle remain owned by FeatureHost. */
final class SystemScreen {
    private SystemScreen() {}
    static void render(FeatureHost host) {
        if(!host.featureSystemSection().isEmpty()){host.systemDetail();return;}
        FrameLayout scene=new FrameLayout(host);
        host.featureStage().addView(scene,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout content=new LinearLayout(host);
        content.setPadding(host.ux(host.featureExperienceConfig().systemPaddingLeft),host.uy(host.featureExperienceConfig().systemPaddingTop),host.ux(host.featureExperienceConfig().systemPaddingRight),host.uy(host.featureExperienceConfig().systemPaddingBottom));
        scene.addView(content,new FrameLayout.LayoutParams(-1,-1));
        ScrollView leftScroll=new ScrollView(host);
        leftScroll.setFillViewport(true);
        leftScroll.setVerticalScrollBarEnabled(true);
        content.addView(leftScroll,new LinearLayout.LayoutParams(0,-1,host.featureExperienceConfig().systemLeftWeight/100f));
        LinearLayout left=new LinearLayout(host);left.setOrientation(LinearLayout.VERTICAL);
        leftScroll.addView(left,new ScrollView.LayoutParams(-1,-2));
        View divider=new View(host);divider.setBackgroundColor(0x66768faa);
        LinearLayout.LayoutParams dpv=new LinearLayout.LayoutParams(Math.max(1,host.ux(2)),-1);
        dpv.leftMargin=host.ux(host.featureExperienceConfig().systemDividerLeft);dpv.rightMargin=host.ux(host.featureExperienceConfig().systemDividerRight);content.addView(divider,dpv);
        ScrollView scroll=new ScrollView(host);scroll.setVerticalScrollBarEnabled(true);
        content.addView(scroll,new LinearLayout.LayoutParams(0,-1,host.featureExperienceConfig().systemRightWeight/100f));
        LinearLayout right=new LinearLayout(host);right.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(right);
        Section[] sections=Section.values();
        for(Section section:sections){
            TextView entry=host.cinematicText(host.L(section.label),26,false);
            entry.setGravity(Gravity.CENTER_VERTICAL);
            entry.setPadding(host.ux(19),0,host.ux(12),0);
            entry.setFocusable(true);
            entry.setClickable(true);
            entry.setMaxLines(2);
            entry.setTag(section);
            LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,host.uy(76));
            row.bottomMargin=host.uy(4);
            left.addView(entry,row);
            entry.setOnFocusChangeListener((view,focused)->styleSection(host,entry,section));
            entry.setOnClickListener(view->{
                if(section.name().equals(host.featureV3SystemCategory()))return;
                host.cue(1);
                host.featureSetV3SystemCategory(section.name());
                for(int index=0;index<left.getChildCount();index++){
                    TextView item=(TextView)left.getChildAt(index);
                    styleSection(host,item,(Section)item.getTag());
                }
                scroll.scrollTo(0,0);
                host.v3SystemRight(right,section.name());
            });
            styleSection(host,entry,section);
        }
        host.v3SystemRight(right,host.featureV3SystemCategory());
    
    }

    private enum Section {
        APPEARANCE("system.group.appearance"),
        LANGUAGE("language.title"),
        DEVICE("system.group.device"),
        LIBRARY("system.group.library"),
        SUPPORT("system.group.support");

        final String label;
        Section(String label){this.label=label;}
    }

    private static void styleSection(FeatureHost host,TextView entry,Section section){
        boolean selected=section.name().equals(host.featureV3SystemCategory());
        entry.setSelected(selected);
        entry.setTextColor(selected?Color.WHITE:0xffb9c8dc);
        entry.setTypeface(entry.getTypeface(),selected?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL);
        entry.setBackground(host.v3Glass(selected?0x506b91b6:0x00000000,selected?0x38425d80:0,
                entry.hasFocus()?0xffbedfff:0,9));
    }

    private static void subheading(FeatureHost host,LinearLayout parent,String key){
        TextView heading=host.cinematicText(host.L(key),24,true);
        heading.setAccessibilityHeading(true);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(heading,new LinearLayout.LayoutParams(-1,host.uy(66)));
    }

    static void v3SystemRight(FeatureHost host,LinearLayout right,String category){
        right.removeAllViews();
        Section section=Section.valueOf(category);
        subheading(host,right,section.label);
        switch(section){
        case APPEARANCE:
            host.v3Option(right,host.configText("Device profile","Cấu hình thiết bị"),host.profileLabel(),host.configText("Display refresh and launcher motion","Tần số quét và hiệu ứng launcher"),host::showScaleChoices);
            host.v3Option(right,host.configText("Keep screen awake","Giữ màn hình sáng"),host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).getBoolean("keep_awake",false)?"ON":"OFF","",()->{
                android.content.SharedPreferences prefs=host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE);
                prefs.edit().putBoolean("keep_awake",!prefs.getBoolean("keep_awake",false)).apply();
                host.applyDeviceConfiguration();host.rebuildSystemWithFocus();
            });
            host.v3Option(right,host.configText("Android device settings","Cài đặt thiết bị Android"),"›","",()->host.openSystemSection("ANDROID CONFIGURATION"));
            host.v3Toggle(right,host.L("appearance.motion"),"background_motion",true);
            host.v3Toggle(right,host.L("appearance.reduce"),"reduce_motion",false);

            host.v3Toggle(right,host.L("audio.startup"),"startup_sound",true);
            host.v3Toggle(right,host.L("audio.navigation"),"ui_sound",true);
            break;
        case LANGUAGE:
            Locale ui=Locale.forLanguageTag(host.linguaLocaleTag());
            Locale region=Locale.forLanguageTag(host.linguaRegionTag());
            addPicker(host,right,"language.interface","system".equals(host.interfaceLanguage())
                ?host.L("language.system"):ui.getDisplayName(ui),host::showLanguagePicker);
            host.v3Option(right,host.L("language.region"),
                region.getCountry().isEmpty()?region.getDisplayName(ui):region.getDisplayCountry(ui),
                host.L("language.region.system"),null);
            break;
        case DEVICE:
            host.v3Option(right,host.L("controller.devices"),"›","",()->host.openSystemSection("CONTROLLER"));

            host.v3Option(right,host.L("device.permissions"),host.L("status.manage"),
                host.L("desc.permissions"),
                ()->host.openSystemSection("PERMISSIONS"));
            host.v3Option(right,host.L("device.phone"),host.L("status.switch"),host.L("desc.phone"),()->host.phoneMode(true));
            host.v3Option(right,host.L("device.home"),host.L("status.open"),host.L("desc.home"),()->host.startActivity(new Intent(android.provider.Settings.ACTION_HOME_SETTINGS)));
            host.v3Option(right,host.L("device.display"),host.L("status.view"),host.L("desc.display"),()->host.openSystemSection("DISPLAY"));
            break;
        case LIBRARY:
            host.v3Option(right,host.L("games.installed"),"›","",host::showAndroidAppPicker);
            host.v3Option(right,host.L("games.folders"),Integer.toString(host.getMediaSources().size()),"",
                ()->host.openSystemSection("MEDIA SOURCES"));
            break;
        case SUPPORT:
            host.v3Option(right,host.L("updates.version"),PostlainUpdater.version(host),
                host.L("updates.build")+" "+PostlainUpdater.code(host),null);
            TextView updateStatus=host.addSystemOption(right,host.L("updates.check"),"","",
                ()->PostlainUpdater.check(host,true));
            observeUpdateStatus(host,updateStatus);
            host.v3Option(right,host.L("updates.auto"),PostlainUpdater.enabled(host)?host.L("status.on"):host.L("status.off"),
                "",()->{PostlainUpdater.toggle(host);host.refreshSystemSetting(right);});
            host.v3Option(right,"MODULAR PLATFORM",PostlainModuleManager.status(host),
                "Manage and inspect installed modules",()->host.openSystemSection("MODULE CENTER"));
            host.v3Option(right,"MODULE NETWORK",PostlainModuleManager.wifiOnly(host)?"Wi-Fi only":"Wi-Fi + mobile data",
                "Network policy for independent components",()->{
                    PostlainModuleManager.toggleWifiOnly(host);host.refreshSystemSetting(right);
                });
            host.v3Option(right,host.L("system.storage.folder"),PostlainStorage.ready(host)?host.L("state.connected"):host.L("status.setup"),
                PostlainStorage.status(host),()->PostlainStorage.request(host));
            subheading(host,right,"system.diagnostics");
            host.v3Option(right,host.L("diag.remote"),host.featureDiagnosticsEnabled()?host.L("status.on"):host.L("status.off"),
                host.L("desc.remote"),()->{
                    if(host.featureDiagnosticsEnabled()){
                        host.featureSetDiagnosticsEnabled(false);
                        host.refreshSystemSetting(right);
                    }else confirmDiagnostics(host,()->{
                        host.featureSetDiagnosticsEnabled(true);
                        host.refreshSystemSetting(right);
                    });
                });
            TextView connection=host.addSystemOption(right,host.L("diag.connection"),host.featureDiagnosticsStatus(),"",
                ()->showDiagnostics(host));
            connection.post(new Runnable(){
                public void run(){if(connection.isAttachedToWindow()){
                    connection.setText(host.featureDiagnosticsStatus());connection.postDelayed(this,1000);
                }}
            });
            host.v3Option(right,host.L("system.report.send"),"›","",()->confirmDiagnostics(host,()->sendReport(host)));
            host.v3Option(right,host.L("system.diagnostics.advanced"),"›","",
                ()->host.openSystemSection("ADVANCED DIAGNOSTICS"));
            break;
        }
    }

    private static void observeUpdateStatus(FeatureHost host,TextView status){
        java.util.function.Consumer<String> update=state->{
            switch(state){
            case "CHECKING":status.setText(host.L("system.update.checking"));break;
            case "UP_TO_DATE":status.setText(host.L("system.update.current"));break;
            case "UPDATE_AVAILABLE":status.setText(host.L("system.update.available"));break;
            case "CHECK_FAILED":status.setText(host.L("system.update.failed"));break;
            case "IDLE":status.setText("—");break;
            default:status.setText(state.replace('_',' '));
            }
        };
        SharedPreferences.OnSharedPreferenceChangeListener listener=(preferences,key)->{
            if("state".equals(key))update.accept(PostlainUpdater.state(host));
        };
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            @Override public void onViewAttachedToWindow(View view){
                PostlainUpdater.observeState(host,listener);
                update.accept(PostlainUpdater.state(host));
            }
            @Override public void onViewDetachedFromWindow(View view){
                PostlainUpdater.stopObservingState(host,listener);
            }
        });
        if(status.isAttachedToWindow())PostlainUpdater.observeState(host,listener);
        update.accept(PostlainUpdater.state(host));
    }

    private static void addPicker(FeatureHost host,LinearLayout parent,String key,String value,Runnable action){
        TextView status=host.addSystemOption(parent,host.L(key),value,"",action);
        ((View)status.getParent()).setTag(key);
    }

    private static void showDiagnostics(FeatureHost host){
        LinearLayout content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);
        TextView status=host.cinematicText(host.featureDiagnosticsStatus(),32,true);
        content.addView(status,new LinearLayout.LayoutParams(-1,-2));
        TextView detail=host.cinematicText(host.featureDiagnosticsDetail(),23,false);
        detail.setTextColor(0xffb9c8dc);detail.setPadding(0,host.uy(12),0,host.uy(16));
        content.addView(detail,new LinearLayout.LayoutParams(-1,-2));
        if(host.featureDiagnosticsEnabled()){
            TextView check=host.v3Action(host.L("status.check"),false);
            content.addView(check,new LinearLayout.LayoutParams(host.ux(230),host.uy(66)));
            check.setOnClickListener(v->host.featureDiagnosticsCheck());
        }
        android.app.Dialog dialog=host.compactPanel(host.L("system.diagnostics"),content);
        dialog.show();
        status.post(new Runnable(){public void run(){if(dialog.isShowing()){
            status.setText(host.featureDiagnosticsStatus());detail.setText(host.featureDiagnosticsDetail());
            status.postDelayed(this,1000);
        }}});
    }
    private static void confirmDiagnostics(FeatureHost host,Runnable confirm){
        LinearLayout content=new LinearLayout(host);content.setOrientation(LinearLayout.VERTICAL);
        TextView message=host.cinematicText(host.L("system.diagnostics.consent"),23,false);
        content.addView(message,new LinearLayout.LayoutParams(-1,-2));
        TextView allow=host.v3Action(host.L("system.diagnostics.allow"),true);
        LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,host.uy(72));row.topMargin=host.uy(20);
        content.addView(allow,row);
        android.app.Dialog dialog=host.compactPanel(host.L("system.diagnostics"),content);
        allow.setOnClickListener(v->{dialog.dismiss();confirm.run();});
        dialog.show();
    }
    private static void sendReport(FeatureHost host){
        TextView message=host.cinematicText(host.L("system.report.sending"),25,false);
        android.app.Dialog progress=host.compactPanel(host.L("system.report.send"),message);
        progress.show();
        host.featureDiagnosticsManualReport(result->{
            if(progress.isShowing()){
                String key=switch(result){
                    case SENT->"system.report.sent";
                    case PAIRING_REQUIRED->"system.report.pairing";
                    case THROTTLED->"system.report.recent";
                    case FAILED->"system.report.failed";
                };
                message.setText(host.L(key));
            }
        });
    }

    static void showTimings(FeatureHost host) {
        int count=Math.min(host.featureFrameCount(),host.featureFrames().length);
        if(count==0){host.showInfo("Performance",host.L("graphics.no_frames"));return;}
        long[] sorted=Arrays.copyOf(host.featureFrames(),count);
        Arrays.sort(sorted);
        host.showInfo("Performance",String.format(Locale.ROOT,
                "Last %d frames · p95 %.1f ms\n%d late frames in this session",count,
                sorted[(int)Math.ceil(count*.95)-1]/1e6,host.featureLateFrames()));
    
    }

    static void openSystemSection(FeatureHost host,String section){
        View focused=host.getCurrentFocus();
        if("SYSTEM".equals(host.featureTab())&&focused!=null&&focused.getTag()!=null)
            host.featureSystemDetailFocus().put(section,focused.getTag());
        host.featureSetSystemSection(section);
        host.showTab("SYSTEM");
    }

    static void systemDetail(FeatureHost host) {
        FrameLayout scene=new FrameLayout(host);
        host.featureStage().addView(scene,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout page=new LinearLayout(host);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(host.ux(98),host.uy(123),host.ux(125),host.uy(112));
        scene.addView(page,new FrameLayout.LayoutParams(-1,-1));
        TextView back=host.cinematicText("‹  "+host.L("ui.back"),23,false);
        back.setTextColor(0xffc5dcf3);back.setFocusable(true);back.setClickable(true);
        back.setOnClickListener(v->host.backFromSystemDetail());
        back.setOnFocusChangeListener((v,focus)->{if(focus)host.cue(0);back.setTextColor(focus?Color.WHITE:0xffc5dcf3);});
        page.addView(back,new LinearLayout.LayoutParams(-1,host.uy(68)));
        TextView title=host.cinematicText(detailTitle(host),38,false);
        page.addView(title,new LinearLayout.LayoutParams(-1,host.uy(103)));
        ScrollView scroll=new ScrollView(host);scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=new LinearLayout(host);body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        if("PERSONALIZATION".equals(host.featureSystemSection())){
            host.settingRow(body,host.configText("Device profile","Cấu hình thiết bị"),host.profileLabel(),()->host.showScaleChoices());
            host.settingRow(body,host.L("games.artwork"),host.L("games.artwork_description"),()->{host.featureSetSystemSection("");host.showTab("HOME");});
        }else if("PERMISSIONS".equals(host.featureSystemSection())){
            TextView explanation=host.text(
                "Permissions are managed by Android. POSTLAIN will only request a permission when you select it. "+
                "These controls cannot bypass OS restrictions.",12,host.featureMuted(),false);
            explanation.setPadding(0,host.dp(10),0,host.dp(16));
            body.addView(explanation,new LinearLayout.LayoutParams(-1,-2));
            host.settingRow(body,host.L("device.home"),
                host.featureCorePermissionStatus("HOME_ROLE")+
                " · Needed only to return to POSTLAIN via Home",host::requestCoreHomeRole);
            host.settingRow(body,host.L("device.notifications"),
                host.featureCorePermissionStatus("NOTIFICATION_PERMISSION")+
                " · Update and recovery notices",host::requestCoreNotifications);
            host.settingRow(body,host.L("device.apk_permission"),
                host.featureCorePermissionStatus("PACKAGE_INSTALL_REQUEST")+
                " · Android still controls every installation",()->
                    host.showInfo("INSTALL PERMISSION","This setting does not grant silent APK installation."));
            host.settingRow(body,host.L("device.usage_access"),
                host.featureCorePermissionStatus("USAGE_ACCESS")+
                " · Not requested in this build",()->
                    host.showInfo(host.L("device.usage_access"),"POSTLAIN does not currently declare usage statistics access. No permission is requested."));
        }else if("ADVANCED DIAGNOSTICS".equals(host.featureSystemSection())){
            host.settingRow(body,host.L("diag.cap"),"",()->host.openSystemSection("CORE PRO+"));
            host.settingRow(body,host.L("graphics.report"),"",()->host.openSystemSection("GRAPHICS & ENGINE"));
            host.settingRow(body,host.L("graphics.frames"),"",host::showTimings);
            host.settingRow(body,host.L("diag.pair"),"",()->host.showInfo(host.L("diag.pair"),host.featureDiagnosticsDeviceId()));
        }else if("CORE PRO+".equals(host.featureSystemSection())){
            TextView report=host.text(host.coreDiagnosticReport(),11,host.featureMuted(),false);
            report.setTextIsSelectable(true);
            report.setGravity(Gravity.TOP|Gravity.LEFT);
            report.setPadding(host.dp(16),host.dp(14),host.dp(16),host.dp(16));
            report.setBackground(host.shape(0xff09111e,0xff304257,8));
            body.addView(report,new LinearLayout.LayoutParams(-1,-2));
            new Thread(()->{
                String result;
                try{result=host.nativeSystemReport();}
                catch(LinkageError|RuntimeException failure){
                    PostlainLogger.error("gpu","GRAPHICS_REPORT_JNI",failure);
                    result="Graphics report unavailable: "+failure.getClass().getSimpleName();
                }
                PostlainLogger.captureReport("gpu","GRAPHICS_SYSTEM_REPORT",result);
                final String value=result;
                host.runOnUiThread(()->{if(report.isAttachedToWindow())report.setText(value);});
            },"graphics-report").start();
        }else if("DISPLAY".equals(host.featureSystemSection())){
            TextView note=host.text("4K ASSET PIPELINE\\nArtwork and textures may be stored at 3840 × 2160. POSTLAIN renders at the active display mode and uses higher-resolution output only when Android exposes a supported 4K mode.\\n\\n"+DisplayCapability.report(host),11,host.featureMuted(),false);
            note.setPadding(0,host.dp(8),0,host.dp(18));body.addView(note);
            host.settingRow(body,host.configText("Device profile","Cấu hình thiết bị"),host.profileLabel(),host::showScaleChoices);
            host.settingRow(body,host.L("appearance.fullscreen"),host.L("appearance.fullscreen_description"),()->host.showInfo(host.L("appearance.fullscreen"),"Android immersive fullscreen is already enabled for KL7 Console."));
        }else if("AUDIO".equals(host.featureSystemSection())){
            boolean ui=host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).getBoolean("ui_sound",true);
            host.settingRow(body,host.L("audio.navigation"),ui?"On":"Off",()->{
                host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).edit().putBoolean("ui_sound",!ui).apply();
                host.showTab("SYSTEM");
            });
            boolean enabled=host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).getBoolean("startup_sound",true);
            host.settingRow(body,host.L("audio.startup"),enabled?"ON  •  plays during the welcome sequence":"OFF  •  welcome sequence is silent",()->{
                host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).edit().putBoolean("startup_sound",!enabled).apply();
                host.featureSetSystemSection("AUDIO");host.showTab("SYSTEM");
            });
        }else if("CONTROLLER".equals(host.featureSystemSection())){
            boolean connected=false;
            for(int id:InputDevice.getDeviceIds()){
                InputDevice device=InputDevice.getDevice(id);
                if(device==null||device.isVirtual()||
                    (!device.supportsSource(InputDevice.SOURCE_GAMEPAD)&&!device.supportsSource(InputDevice.SOURCE_JOYSTICK)))continue;
                connected=true;
                host.settingRow(body,device.getName(),host.L("controller.gamepad"),()->host.showInfo(device.getName(),
                    host.L("controller.devices")+" · "+device.getDescriptor()));
            }
            if(!connected){
                TextView empty=host.cinematicText(host.L("system.controller.empty"),22,false);
                body.addView(empty,new LinearLayout.LayoutParams(-1,-2));
            }
            host.settingRow(body,host.L("system.controller.layout"),"D-pad / Left stick: Navigate\nA / Cross: Confirm\nB / Circle: Back\nY / Triangle: Quick Access\nOptions / Menu: Quick Access",()->host.showInfo("CONTROLS","The console listens to standard Android gamepad and keyboard navigation keys."));
        }else if("ANDROID GAMES".equals(host.featureSystemSection())){
            host.settingRow(body,host.L("games.installed"),host.featureSelectedPackages().size()+" selected apps",host::showAndroidAppPicker);
        }else if("MEDIA SOURCES".equals(host.featureSystemSection())){
            host.settingRow(body,host.L("cinema.add_folder"),host.L("system.source.access"),host::openMediaFolderPicker);
            if(host.getMediaSources().isEmpty()){
                TextView empty=host.cinematicText(host.L("system.source.empty"),22,false);
                body.addView(empty,new LinearLayout.LayoutParams(-1,-2));
            }
            for(String source:host.getMediaSources()){
                android.net.Uri uri=android.net.Uri.parse(source);
                String name=uri.getLastPathSegment()==null?source:uri.getLastPathSegment();
                host.settingRow(body,name,host.L("system.source.remove"),()->confirmRemoveSource(host,uri,name,()->host.showTab("SYSTEM")));
            }
        }else if("GAME BOOSTER".equals(host.featureSystemSection())){
            TextView note=host.text("POSTLAIN can provide launcher-side features such as direct game launch and its own Quick Access. Android does not grant a normal app authority to overclock the CPU/GPU, change another app's process priority or force hidden vendor performance modes. No fake performance switches are shown here.",12,host.featureMuted(),false);
            note.setPadding(0,host.dp(10),0,host.dp(16));body.addView(note);
            host.settingRow(body,host.L("device.launcher_mode"),"Immersive console shell is active",()->host.showInfo(host.L("device.launcher_mode"),"KL7 Console uses fullscreen immersive mode while POSTLAIN is in the foreground."));
        }else if("ANDROID CONFIGURATION".equals(host.featureSystemSection())){
            android.view.Display.Mode mode=host.getWindowManager().getDefaultDisplay().getMode();
            host.settingRow(body,host.configText("Display","Màn hình"),mode.getPhysicalWidth()+" × "+mode.getPhysicalHeight()+" · "+Math.round(mode.getRefreshRate())+" Hz",()->host.openAndroidSetting(android.provider.Settings.ACTION_DISPLAY_SETTINGS));
            host.settingRow(body,"Wi-Fi","›",()->host.openAndroidSetting(android.provider.Settings.ACTION_WIFI_SETTINGS));
            host.settingRow(body,"Bluetooth","›",()->host.openAndroidSetting(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));
            host.settingRow(body,host.configText("Sound","Âm thanh"),"›",()->host.openAndroidSetting(android.provider.Settings.ACTION_SOUND_SETTINGS));
            host.settingRow(body,host.configText("Battery","Pin"),"›",()->host.openAndroidSetting(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS));
            host.settingRow(body,host.configText("Apps","Ứng dụng"),"›",()->host.openAndroidSetting(android.provider.Settings.ACTION_APPLICATION_SETTINGS));
        }else if("GRAPHICS & ENGINE".equals(host.featureSystemSection())){
            host.settingRow(body,host.L("graphics.benchmark"),host.L("graphics.stock_vulkan"),()->host.benchmark(false));
            host.settingRow(body,host.L("graphics.panvk"),host.L("graphics.experimental"),()->host.benchmark(true));
            TextView report=host.text(host.configText("Reading graphics capabilities…","Đang đọc cấu hình đồ họa…"),10,Color.rgb(190,205,223),false);
            report.setGravity(Gravity.TOP|Gravity.LEFT);report.setTextIsSelectable(true);
            report.setPadding(host.dp(14),host.dp(14),host.dp(14),host.dp(14));
            report.setBackground(host.shape(Color.rgb(7,13,22),Color.rgb(37,54,75),5));body.addView(report,new LinearLayout.LayoutParams(-1,-2));
            new Thread(()->{
                String result;
                try{result=host.nativeSystemReport();}
                catch(LinkageError|RuntimeException failure){result="Graphics report unavailable: "+failure.getClass().getSimpleName();}
                final String value=result;
                host.runOnUiThread(()->{if(report.isAttachedToWindow())report.setText(value);});
            },"graphics-report").start();
        }else if("MODULE CENTER".equals(host.featureSystemSection())){
            TextView inventory=host.text(PostlainModuleManager.inventory(host),15,host.featureMuted(),false);
            inventory.setTextIsSelectable(true);
            inventory.setPadding(host.dp(16),host.dp(14),host.dp(16),host.dp(16));
            inventory.setBackground(host.shape(0xff09111e,0xff304257,8));
            body.addView(inventory,new LinearLayout.LayoutParams(-1,-2));
            host.settingRow(body,"CHECK & REPAIR","Check signed drivers and hardware compatibility",
                ()->{PostlainModuleManager.check(host,true);host.showInfo("MODULE CENTER",
                    host.configText("Checking signed modules and driver hardware target. Reopen this page for the result.",
                        "Đang kiểm tra module và phần cứng GPU. Mở lại trang này để xem kết quả."));});
            host.settingRow(body,"NETWORK POLICY",PostlainModuleManager.wifiOnly(host)?"Wi-Fi only":"Wi-Fi + mobile",
                ()->{PostlainModuleManager.toggleWifiOnly(host);host.openSystemSection("MODULE CENTER");});
        }else if("STORAGE & UPDATES".equals(host.featureSystemSection())){
            host.settingRow(body,host.L("updates.version"),PostlainUpdater.version(host)+" · Build "+PostlainUpdater.code(host),()->{});
            host.settingRow(body,host.L("updates.storage"),PostlainStorage.status(host),()->PostlainStorage.request(host));
            host.settingRow(body,"AUTO UPDATE",PostlainUpdater.enabled(host)?"Enabled":"Disabled",()->{PostlainUpdater.toggle(host);host.showTab("SYSTEM");});
            host.settingRow(body,host.L("updates.check"),host.L("updates.download_verified"),()->PostlainUpdater.check(host,true));
            host.settingRow(body,"MODULE STATUS",PostlainModuleManager.status(host),()->PostlainModuleManager.check(host,true));
            host.settingRow(body,"MODULE NETWORK",PostlainModuleManager.wifiOnly(host)?"Wi-Fi only":"Wi-Fi + mobile",
                ()->{PostlainModuleManager.toggleWifiOnly(host);host.showTab("SYSTEM");});

        }else if("ABOUT POSTLAIN".equals(host.featureSystemSection())){
            TextView about=host.text("POSTLAIN LAUNCHER\nKL7 CONSOLE\n\nTECNO KL7  •  Android\nPrivate ARM64 graphics stack",13,host.featureTextColor(),false);
            about.setPadding(0,host.dp(14),0,host.dp(14));body.addView(about);
        }
    
    }

    private static String detailTitle(FeatureHost host){
        switch(host.featureSystemSection()){
        case "ADVANCED DIAGNOSTICS":return host.L("system.diagnostics.advanced");
        case "CONTROLLER":return host.L("system.controllers");
        case "PERMISSIONS":return host.L("device.permissions");
        case "DISPLAY":return host.L("device.display");
        case "ANDROID CONFIGURATION":return host.configText("Android device settings","Cài đặt thiết bị Android");
        case "MEDIA SOURCES":return host.L("games.folders");
        case "GRAPHICS & ENGINE":return host.L("system.graphics");
        default:return host.featureSystemSection();
        }
    }

    static void showScaleChoices(FeatureHost host) {
        String[] values={"battery","balanced","performance"};
        String[] labels={host.configText("Battery saver · lower refresh, less motion","Tiết kiệm pin · tần số thấp, ít hiệu ứng"),
            host.configText("Balanced · system refresh","Cân bằng · tần số hệ thống"),
            host.configText("Smooth display · highest supported refresh","Màn hình mượt · tần số tối đa hỗ trợ")};
        host.showSystemChoices(host.configText("Device profile","Cấu hình thiết bị"),labels,java.util.Arrays.asList(values).indexOf(host.deviceProfile()),index->{
            host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).edit().putString("device_profile",values[index]).remove("console_ui_scale").apply();
            host.applyDeviceConfiguration();host.rebuildSystemWithFocus();
        });
    }

    static void settingRow(FeatureHost host, LinearLayout parent,String heading,String detail,Runnable action) {
        LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(host.ux(22),host.uy(14),host.ux(20),host.uy(12));
        row.setBackground(host.v3Glass(0x2a7896b7,0x1c13243a,0,13));
        row.setFocusable(true);row.setClickable(true);
        row.setTag(heading);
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

    private static void confirmRemoveSource(FeatureHost host,android.net.Uri uri,String name,Runnable onRemove){
        new android.app.AlertDialog.Builder(host)
            .setTitle(host.L("system.source.remove"))
            .setMessage(name+"\n\n"+host.L("system.source.remove_explanation"))
            .setNegativeButton(host.L("ui.cancel"),null)
            .setPositiveButton(host.L("system.source.remove"),(dialog,which)->{
                Set<String> updated=host.getMediaSources();
                updated.remove(uri.toString());
                host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).edit()
                    .putStringSet("media_tree_uris",updated).apply();
                for(android.content.UriPermission permission:host.getContentResolver().getPersistedUriPermissions()){
                    if(uri.equals(permission.getUri())){
                        int flags=(permission.isReadPermission()?Intent.FLAG_GRANT_READ_URI_PERMISSION:0)
                            |(permission.isWritePermission()?Intent.FLAG_GRANT_WRITE_URI_PERMISSION:0);
                        try{host.getContentResolver().releasePersistableUriPermission(uri,flags);}
                        catch(SecurityException ignored){}
                        break;
                    }
                }
                onRemove.run();
            }).show();
    }

    static void showMediaSources(FeatureHost host) {
        LinearLayout rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll=new ScrollView(host);scroll.addView(rows);
        android.app.Dialog dialog=host.panel("Media folders",scroll);
        host.settingRow(rows,"+ Add folder","Choose a local folder",()->{dialog.dismiss();host.openMediaFolderPicker();});
        for(String source:host.getMediaSources()){
            android.net.Uri uri=android.net.Uri.parse(source);
            String name=uri.getLastPathSegment()==null?source:uri.getLastPathSegment();
            host.settingRow(rows,name,host.L("system.source.remove"),()->confirmRemoveSource(host,uri,name,()->{
                dialog.dismiss();
                host.showTab("CINEMA");
            }));
        }
        dialog.show();
    
    }

    static LinearLayout systemPanel(FeatureHost host) {LinearLayout p=new LinearLayout(host);p.setOrientation(LinearLayout.VERTICAL);p.setBackground(host.shape(Color.rgb(8,15,26),Color.rgb(31,48,68),4));return p;
    }

}

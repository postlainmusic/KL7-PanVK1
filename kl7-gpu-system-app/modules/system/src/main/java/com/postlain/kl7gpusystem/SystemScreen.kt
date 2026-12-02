package com.postlain.kl7gpusystem

import android.content.Intent
import android.content.SharedPreferences
import android.graphics.*
import android.view.*
import android.widget.*
import java.util.*

/** Separate SYSTEM presentation. Navigation and lifecycle remain owned by FeatureHost. */
class SystemScreen {
private constructor() {}
private enum class Section {
fun APPEARANCE("system.group.appearance"),
        LANGUAGE("language.title"),
        DEVICE("system.group.device"),
        LIBRARY("system.group.library"),
        SUPPORT("system.group.support"): 
lateinit var label: String
constructor(label: String) {this.label=label
}
}
companion object {
@JvmStatic fun render(host: FeatureHost): Unit {
        if(!host.featureSystemSection().isEmpty()){host.systemDetail()
return
}
        var scene: FrameLayout = FrameLayout(host)

        host.featureStage().addView(scene,FrameLayout.LayoutParams(-1,-1))

        var content: LinearLayout = LinearLayout(host)

        content.setPadding(host.ux(host.featureExperienceConfig().systemPaddingLeft),host.uy(host.featureExperienceConfig().systemPaddingTop),host.ux(host.featureExperienceConfig().systemPaddingRight),host.uy(host.featureExperienceConfig().systemPaddingBottom))

        scene.addView(content,FrameLayout.LayoutParams(-1,-1))

        var leftScroll: ScrollView = ScrollView(host)

        leftScroll.setFillViewport(true)

        leftScroll.setVerticalScrollBarEnabled(true)

        content.addView(leftScroll,LinearLayout.LayoutParams(0,-1,host.featureExperienceConfig().systemLeftWeight/100f))

        var left: LinearLayout = LinearLayout(host)
left.setOrientation(LinearLayout.VERTICAL)

        leftScroll.addView(left,ScrollView.LayoutParams(-1,-2))

        var divider: View = View(host)
divider.setBackgroundColor(0x66768faa)

        LinearLayout.LayoutParams dpv=LinearLayout.LayoutParams(Math.max(1,host.ux(2)),-1)

        dpv.leftMargin=host.ux(host.featureExperienceConfig().systemDividerLeft)
dpv.rightMargin=host.ux(host.featureExperienceConfig().systemDividerRight)
content.addView(divider,dpv)

        var scroll: ScrollView = ScrollView(host)
scroll.setVerticalScrollBarEnabled(true)

        content.addView(scroll,LinearLayout.LayoutParams(0,-1,host.featureExperienceConfig().systemRightWeight/100f))

        var right: LinearLayout = LinearLayout(host)
right.setOrientation(LinearLayout.VERTICAL)

        scroll.addView(right)

        var sections: Array<Section> = Section.values()

        for (section in sections){
            var entry: TextView = host.cinematicText(host.L(section.label),26,false)

            entry.setGravity(Gravity.CENTER_VERTICAL)

            entry.setPadding(host.ux(19),0,host.ux(12),0)

            entry.setFocusable(true)

            entry.setClickable(true)

            entry.setMaxLines(2)

            entry.setTag(section)

            LinearLayout.LayoutParams row=LinearLayout.LayoutParams(-1,host.uy(76))

            row.bottomMargin=host.uy(4)

            left.addView(entry,row)

            entry.setOnFocusChangeListener((view,focused)->styleSection(host,entry,section))

            entry.setOnClickListener({ view ->
                if(section.name().equals(host.featureV3SystemCategory()))return

                host.cue(1)

                host.featureSetV3SystemCategory(section.name())

                for (index in 0 until (left.getChildCount())){
                    var item: TextView = (left.getChildAt(index) as TextView)

                    styleSection(host,item,(item.getTag() as Section))

                }
                scroll.scrollTo(0,0)

                host.v3SystemRight(right,section.name())

            })

            styleSection(host,entry,section)

        }
        host.v3SystemRight(right,host.featureV3SystemCategory())

    
    }
@JvmStatic private fun styleSection(host: FeatureHost, entry: TextView, section: Section): Unit {
        var selected: Boolean = section.name().equals(host.featureV3SystemCategory())

        entry.setSelected(selected)

        entry.setTextColor(selected?Color.WHITE:0xffb9c8dc.toInt())

        entry.setTypeface(entry.getTypeface(),selected?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL)

        entry.setBackground(host.v3Glass(selected?0x506b91b6:0x00000000,selected?0x38425d80:0,
                entry.hasFocus()?0xffbedfff.toInt():0,9))

    }
@JvmStatic private fun subheading(host: FeatureHost, parent: LinearLayout, key: String): Unit {
        var heading: TextView = host.cinematicText(host.L(key),24,true)

        heading.setAccessibilityHeading(true)

        heading.setGravity(Gravity.CENTER_VERTICAL)

        parent.addView(heading,LinearLayout.LayoutParams(-1,host.uy(66)))

    }
@JvmStatic fun v3SystemRight(host: FeatureHost, right: LinearLayout, category: String): Unit {
        right.removeAllViews()

        var section: Section = Section.valueOf(com.postlain.foundation.PortableConsoleSystem.safeCategory(category))

        subheading(host,right,section.label)

        switch(section){
        case APPEARANCE:
            host.v3Option(right,host.configText("Device profile","Cấu hình thiết bị"),host.profileLabel(),host.configText("Display refresh and launcher motion","Tần số quét và hiệu ứng launcher"),host::showScaleChoices)

            host.v3Option(right,host.configText("Keep screen awake","Giữ màn hình sáng"),host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).getBoolean("keep_awake",false)?"ON":"OFF","",{
                android.content.SharedPreferences prefs=host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE)

                prefs.edit().putBoolean("keep_awake",!prefs.getBoolean("keep_awake",false)).apply()

                host.applyDeviceConfiguration()
host.rebuildSystemWithFocus()

            })

            host.v3Option(right,host.configText("Android device settings","Cài đặt thiết bị Android"),"›","",{ host.openSystemSection("ANDROID CONFIGURATION")) }
            host.v3Toggle(right,host.L("appearance.motion"),"background_motion",true)

            host.v3Toggle(right,host.L("appearance.reduce"),"reduce_motion",false)


            host.v3Toggle(right,host.L("audio.startup"),"startup_sound",true)

            host.v3Toggle(right,host.L("audio.navigation"),"ui_sound",true)

            break

        case LANGUAGE:
            Locale ui=Locale.forLanguageTag(host.linguaLocaleTag())

            var region: Locale = Locale.forLanguageTag(host.linguaRegionTag())

            addPicker(host,right,"language.interface","system".equals(host.interfaceLanguage())
                ?host.L("language.system"):ui.getDisplayName(ui),host::showLanguagePicker)

            host.v3Option(right,host.L("language.region"),
                region.getCountry().isEmpty()?region.getDisplayName(ui):region.getDisplayCountry(ui),
                host.L("language.region.system"),null)

            break

        case DEVICE:
            host.v3Option(right,host.L("controller.devices"),"›","",{ host.openSystemSection("CONTROLLER")) }

            host.v3Option(right,host.L("device.permissions"),host.L("status.manage"),
                host.L("desc.permissions"),
                { host.openSystemSection("PERMISSIONS")) }
            host.v3Option(right,host.L("device.phone"),host.L("status.switch"),host.L("desc.phone"),{ host.phoneMode(true)) }
            host.v3Option(right,host.L("device.home"),host.L("status.open"),host.L("desc.home"),{ host.startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS))) }
            host.v3Option(right,host.L("device.display"),host.L("status.view"),host.L("desc.display"),{ host.openSystemSection("DISPLAY")) }
            break

        case LIBRARY:
            host.v3Option(right,host.L("games.installed"),"›","",host::showAndroidAppPicker)

            break

        case SUPPORT:
            host.v3Option(right,host.L("updates.version"),PostlainUpdater.version(host),
                host.L("updates.build")+" "+PostlainUpdater.code(host),null)

            var updateStatus: TextView = host.addSystemOption(right,host.L("updates.check"),"","",
                { PostlainUpdater.check(host,true)) }
            observeUpdateStatus(host,updateStatus)

            host.v3Option(right,host.L("updates.auto"),PostlainUpdater.enabled(host)?host.L("status.on"):host.L("status.off"),
                "",{PostlainUpdater.toggle(host)
host.refreshSystemSetting(right)
})

            host.v3Option(right,"MODULAR PLATFORM",PostlainModuleManager.status(host),
                "Manage and inspect installed modules",{ host.openSystemSection("MODULE CENTER")) }
            host.v3Option(right,"MODULE NETWORK",PostlainModuleManager.wifiOnly(host)?"Wi-Fi only":"Wi-Fi + mobile data",
                "Network policy for independent components",{
                    PostlainModuleManager.toggleWifiOnly(host)
host.refreshSystemSetting(right)

                })

            host.v3Option(right,host.L("system.storage.folder"),PostlainStorage.ready(host)?host.L("state.connected"):host.L("status.setup"),
                PostlainStorage.status(host),{ PostlainStorage.request(host)) }
            subheading(host,right,"system.diagnostics")

            host.v3Option(right,host.L("diag.remote"),host.featureDiagnosticsEnabled()?host.L("status.on"):host.L("status.off"),
                host.L("desc.remote"),{
                    if(host.featureDiagnosticsEnabled()){
                        host.featureSetDiagnosticsEnabled(false)

                        host.refreshSystemSetting(right)

                    }else confirmDiagnostics(host,{
                        host.featureSetDiagnosticsEnabled(true)

                        host.refreshSystemSetting(right)

                    })

                })

            var connection: TextView = host.addSystemOption(right,host.L("diag.connection"),host.featureDiagnosticsStatus(),"",
                { showDiagnostics(host)) }
            connection.post(object : Runnable {
                public void run(){if(connection.isAttachedToWindow()){
                    connection.setText(host.featureDiagnosticsStatus())
connection.postDelayed(this,1000)

                }}
            })

            host.v3Option(right,host.L("system.report.send"),"›","",{ confirmDiagnostics(host,()->sendReport(host))) }
            host.v3Option(right,host.L("system.diagnostics.advanced"),"›","",
                { host.openSystemSection("ADVANCED DIAGNOSTICS")) }
            break

        }
    }
@JvmStatic private fun observeUpdateStatus(host: FeatureHost, status: TextView): Unit {
        java.util.function.Consumer<String> update=state->{
            switch(state){
            case "CHECKING":status.setText(host.L("system.update.checking"))
break

            case "UP_TO_DATE":status.setText(host.L("system.update.current"))
break

            case "UPDATE_AVAILABLE":status.setText(host.L("system.update.available"))
break

            case "CHECK_FAILED":status.setText(host.L("system.update.failed"))
break

            case "IDLE":status.setText("—")
break

            default:status.setText(state.replace('_',' '))

            }
        }

        SharedPreferences.OnSharedPreferenceChangeListener listener={ preferences,key ->
            if("state".equals(key))update.accept(PostlainUpdater.state(host))

        }

        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)

        status.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override public void onViewAttachedToWindow(View view){
                PostlainUpdater.observeState(host,listener)

                update.accept(PostlainUpdater.state(host))

            }
            override public void onViewDetachedFromWindow(View view){
                PostlainUpdater.stopObservingState(host,listener)

            }
        })

        if(status.isAttachedToWindow())PostlainUpdater.observeState(host,listener)

        update.accept(PostlainUpdater.state(host))

    }
@JvmStatic private fun addPicker(host: FeatureHost, parent: LinearLayout, key: String, value: String, action: Runnable): Unit {
        var status: TextView = host.addSystemOption(parent,host.L(key),value,"",action)

        ((status.getParent() as View)).setTag(key)

    }
@JvmStatic private fun showDiagnostics(host: FeatureHost): Unit {
        var content: LinearLayout = LinearLayout(host)
content.setOrientation(LinearLayout.VERTICAL)

        var status: TextView = host.cinematicText(host.featureDiagnosticsStatus(),32,true)

        content.addView(status,LinearLayout.LayoutParams(-1,-2))

        var detail: TextView = host.cinematicText(host.featureDiagnosticsDetail(),23,false)

        detail.setTextColor(0xffb9c8dc.toInt())
detail.setPadding(0,host.uy(12),0,host.uy(16))

        content.addView(detail,LinearLayout.LayoutParams(-1,-2))

        if(host.featureDiagnosticsEnabled()){
            var check: TextView = host.v3Action(host.L("status.check"),false)

            content.addView(check,LinearLayout.LayoutParams(host.ux(230),host.uy(66)))

            check.setOnClickListener({ v -> host.featureDiagnosticsCheck()) }
        }
        android.app.Dialog dialog=host.compactPanel(host.L("system.diagnostics"),content)

        dialog.show()

        status.post(object : Runnable {public void run(){if(dialog.isShowing()){
            status.setText(host.featureDiagnosticsStatus())
detail.setText(host.featureDiagnosticsDetail())

            status.postDelayed(this,1000)

        }}})

    }
@JvmStatic private fun confirmDiagnostics(host: FeatureHost, confirm: Runnable): Unit {
        var content: LinearLayout = LinearLayout(host)
content.setOrientation(LinearLayout.VERTICAL)

        var message: TextView = host.cinematicText(host.L("system.diagnostics.consent"),23,false)

        content.addView(message,LinearLayout.LayoutParams(-1,-2))

        var allow: TextView = host.v3Action(host.L("system.diagnostics.allow"),true)

        LinearLayout.LayoutParams row=LinearLayout.LayoutParams(-1,host.uy(72))
row.topMargin=host.uy(20)

        content.addView(allow,row)

        android.app.Dialog dialog=host.compactPanel(host.L("system.diagnostics"),content)

        allow.setOnClickListener({ v ->dialog.dismiss()
confirm.run()
})

        dialog.show()

    }
@JvmStatic private fun sendReport(host: FeatureHost): Unit {
        var message: TextView = host.cinematicText(host.L("system.report.sending"),25,false)

        android.app.Dialog progress=host.compactPanel(host.L("system.report.send"),message)

        progress.show()

        host.featureDiagnosticsManualReport({ result ->
            if(progress.isShowing()){
                var key: String = switch(result){
                    case SENT->"system.report.sent"

                    case PAIRING_REQUIRED->"system.report.pairing"

                    case THROTTLED->"system.report.recent"

                    case FAILED->"system.report.failed"

                }

                message.setText(host.L(key))

            }
        })

    }
@JvmStatic fun showTimings(host: FeatureHost): Unit {
        var count: Int =Math.min(host.featureFrameCount(),host.featureFrames().length)

        if(count==0){host.showInfo("Performance",host.L("graphics.no_frames"))
return
}
        var sorted: LongArray =Arrays.copyOf(host.featureFrames(),count)

        Arrays.sort(sorted)

        host.showInfo("Performance",String.format(Locale.ROOT,
                "Last %d frames · p95 %.1f ms\n%d late frames in this session",count,
                sorted[(Math.ceil(count*.95)).toInt()-1]/1e6,host.featureLateFrames()))

    
    }
@JvmStatic fun openSystemSection(host: FeatureHost, section: String): Unit {
        var focused: View = host.getCurrentFocus()

        if("SYSTEM".equals(host.featureTab())&&focused!=null&&focused.getTag()!=null)
            host.featureSystemDetailFocus().put(section,focused.getTag())

        host.featureSetSystemSection(section)

        host.showTab("SYSTEM")

    }
@JvmStatic fun systemDetail(host: FeatureHost): Unit {
        var scene: FrameLayout = FrameLayout(host)

        host.featureStage().addView(scene,FrameLayout.LayoutParams(-1,-1))

        var page: LinearLayout = LinearLayout(host)
page.setOrientation(LinearLayout.VERTICAL)

        page.setPadding(host.ux(98),host.uy(123),host.ux(125),host.uy(112))

        scene.addView(page,FrameLayout.LayoutParams(-1,-1))

        var back: TextView = host.cinematicText("‹  "+host.L("ui.back"),23,false)

        back.setTextColor(0xffc5dcf3.toInt())
back.setFocusable(true)
back.setClickable(true)

        back.setOnClickListener({ v -> host.backFromSystemDetail()) }
        back.setOnFocusChangeListener({ v,focus ->if(focus)host.cue(0)
back.setTextColor(focus?Color.WHITE:0xffc5dcf3.toInt())
})

        page.addView(back,LinearLayout.LayoutParams(-1,host.uy(68)))

        var title: TextView = host.cinematicText(detailTitle(host),38,false)

        page.addView(title,LinearLayout.LayoutParams(-1,host.uy(103)))

        var scroll: ScrollView = ScrollView(host)
scroll.setVerticalScrollBarEnabled(false)

        scroll.setClipToPadding(false)
page.addView(scroll,LinearLayout.LayoutParams(-1,0,1))

        var body: LinearLayout = LinearLayout(host)
body.setOrientation(LinearLayout.VERTICAL)

        scroll.addView(body)

        if("PERSONALIZATION".equals(host.featureSystemSection())){
            host.settingRow(body,host.configText("Device profile","Cấu hình thiết bị"),host.profileLabel(),{ host.showScaleChoices()) }
            host.settingRow(body,host.L("games.artwork"),host.L("games.artwork_description"),{host.featureSetSystemSection("")
host.showTab("HOME")
})

        }else if("PERMISSIONS".equals(host.featureSystemSection())){
            var explanation: TextView = host.text(
                "Permissions are managed by Android. POSTLAIN will only request a permission when you select it. "+
                "These controls cannot bypass OS restrictions.",12,host.featureMuted(),false)

            explanation.setPadding(0,host.dp(10),0,host.dp(16))

            body.addView(explanation,LinearLayout.LayoutParams(-1,-2))

            host.settingRow(body,host.L("device.home"),
                host.featureCorePermissionStatus("HOME_ROLE")+
                " · Needed only to return to POSTLAIN via Home",host::requestCoreHomeRole)

            host.settingRow(body,host.L("device.notifications"),
                host.featureCorePermissionStatus("NOTIFICATION_PERMISSION")+
                " · Update and recovery notices",host::requestCoreNotifications)

            host.settingRow(body,host.L("device.apk_permission"),
                host.featureCorePermissionStatus("PACKAGE_INSTALL_REQUEST")+
                " · Android still controls every installation",{ host.showInfo("INSTALL PERMISSION","This setting does not grant silent APK installation.")) }
            host.settingRow(body,host.L("device.usage_access"),
                host.featureCorePermissionStatus("USAGE_ACCESS")+
                " · Not requested in this build",{ host.showInfo(host.L("device.usage_access"),"POSTLAIN does not currently declare usage statistics access. No permission is requested.")) }
        }else if("ADVANCED DIAGNOSTICS".equals(host.featureSystemSection())){
            host.settingRow(body,host.L("diag.cap"),"",{ host.openSystemSection("CORE PRO+")) }
            host.settingRow(body,host.L("graphics.report"),"",{ host.openSystemSection("GRAPHICS & ENGINE")) }
            host.settingRow(body,host.L("graphics.frames"),"",host::showTimings)

            host.settingRow(body,host.L("diag.pair"),"",{ host.showInfo(host.L("diag.pair"),host.featureDiagnosticsDeviceId())) }
        }else if("CORE PRO+".equals(host.featureSystemSection())){
            var report: TextView = host.text(host.coreDiagnosticReport(),11,host.featureMuted(),false)

            report.setTextIsSelectable(true)

            report.setGravity(Gravity.TOP|Gravity.LEFT)

            report.setPadding(host.dp(16),host.dp(14),host.dp(16),host.dp(16))

            report.setBackground(host.shape(0xff09111e.toInt(),0xff304257.toInt(),8))

            body.addView(report,LinearLayout.LayoutParams(-1,-2))

            Thread({
var result: String = ""

                try{result=host.nativeSystemReport()
}
                catch (failure: Exception){
                    PostlainLogger.error("gpu","GRAPHICS_REPORT_JNI",failure)

                    result="Graphics report unavailable: "+failure.javaClass.simpleName

                }
                PostlainLogger.captureReport("gpu","GRAPHICS_SYSTEM_REPORT",result)

                val var value: String = result

                host.runOnUiThread({if(report.isAttachedToWindow())report.setText(value)
})

            },"graphics-report").start()

        }else if("DISPLAY".equals(host.featureSystemSection())){
            var note: TextView = host.text("4K ASSET PIPELINE\\nArtwork and textures may be stored at 3840 × 2160. POSTLAIN renders at the active display mode and uses higher-resolution output only when Android exposes a supported 4K mode.\\n\\n"+DisplayCapability.report(host),11,host.featureMuted(),false)

            note.setPadding(0,host.dp(8),0,host.dp(18))
body.addView(note)

            host.settingRow(body,host.configText("Device profile","Cấu hình thiết bị"),host.profileLabel(),host::showScaleChoices)

            host.settingRow(body,host.L("appearance.fullscreen"),host.L("appearance.fullscreen_description"),{ host.showInfo(host.L("appearance.fullscreen"),"Android immersive fullscreen is already enabled for KL7 Console.")) }
        }else if("AUDIO".equals(host.featureSystemSection())){
            var ui: Boolean = host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).getBoolean("ui_sound",true)

            host.settingRow(body,host.L("audio.navigation"),ui?"On":"Off",{
                host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).edit().putBoolean("ui_sound",!ui).apply()

                host.showTab("SYSTEM")

            })

            var enabled: Boolean = host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).getBoolean("startup_sound",true)

            host.settingRow(body,host.L("audio.startup"),enabled?"ON  •  plays during the welcome sequence":"OFF  •  welcome sequence is silent",{
                host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).edit().putBoolean("startup_sound",!enabled).apply()

                host.featureSetSystemSection("AUDIO")
host.showTab("SYSTEM")

            })

        }else if("CONTROLLER".equals(host.featureSystemSection())){
            var connected: Boolean = false

            for (id in InputDevice.getDeviceIds()){
                var device: InputDevice = InputDevice.getDevice(id)

                if(device==null||device.isVirtual()||
                    (!device.supportsSource(InputDevice.SOURCE_GAMEPAD)&&!device.supportsSource(InputDevice.SOURCE_JOYSTICK)))continue

                connected=true

                host.settingRow(body,device.getName(),host.L("controller.gamepad"),()->host.showInfo(device.getName(),
                    host.L("controller.devices")+" · "+device.getDescriptor()))

            }
            if(!connected){
                var empty: TextView = host.cinematicText(host.L("system.controller.empty"),22,false)

                body.addView(empty,LinearLayout.LayoutParams(-1,-2))

            }
            host.settingRow(body,host.L("system.controller.layout"),"D-pad / Left stick: Navigate\nA / Cross: Confirm\nB / Circle: Back\nY / Triangle: Quick Access\nOptions / Menu: Quick Access",{ host.showInfo("CONTROLS","The console listens to standard Android gamepad and keyboard navigation keys.")) }
        }else if("ANDROID GAMES".equals(host.featureSystemSection())){
            host.settingRow(body,host.L("games.installed"),host.featureSelectedPackages().size()+" selected apps",host::showAndroidAppPicker)

        }else if("GAME BOOSTER".equals(host.featureSystemSection())){
            var note: TextView = host.text("POSTLAIN can provide launcher-side features such as direct game launch and its own Quick Access. Android does not grant a normal app authority to overclock the CPU/GPU, change another app's process priority or force hidden vendor performance modes. No fake performance switches are shown here.",12,host.featureMuted(),false)

            note.setPadding(0,host.dp(10),0,host.dp(16))
body.addView(note)

            host.settingRow(body,host.L("device.launcher_mode"),"Immersive console shell is active",{ host.showInfo(host.L("device.launcher_mode"),"KL7 Console uses fullscreen immersive mode while POSTLAIN is in the foreground.")) }
        }else if("ANDROID CONFIGURATION".equals(host.featureSystemSection())){
            android.view.Display.Mode mode=host.getWindowManager().getDefaultDisplay().getMode()

            host.settingRow(body,host.configText("Display","Màn hình"),mode.getPhysicalWidth()+" × "+mode.getPhysicalHeight()+" · "+Math.round(mode.getRefreshRate())+" Hz",{ host.openAndroidSetting(android.provider.Settings.ACTION_DISPLAY_SETTINGS)) }
            host.settingRow(body,"Wi-Fi","›",{ host.openAndroidSetting(android.provider.Settings.ACTION_WIFI_SETTINGS)) }
            host.settingRow(body,"Bluetooth","›",{ host.openAndroidSetting(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) }
            host.settingRow(body,host.configText("Sound","Âm thanh"),"›",{ host.openAndroidSetting(android.provider.Settings.ACTION_SOUND_SETTINGS)) }
            host.settingRow(body,host.configText("Battery","Pin"),"›",{ host.openAndroidSetting(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS)) }
            host.settingRow(body,host.configText("Apps","Ứng dụng"),"›",{ host.openAndroidSetting(android.provider.Settings.ACTION_APPLICATION_SETTINGS)) }
        }else if("GRAPHICS & ENGINE".equals(host.featureSystemSection())){
            host.settingRow(body,host.L("graphics.benchmark"),host.L("graphics.stock_vulkan"),{ host.benchmark(false)) }
            host.settingRow(body,host.L("graphics.panvk"),host.L("graphics.experimental"),{ host.benchmark(true)) }
            var report: TextView = host.text(host.configText("Reading graphics capabilities…","Đang đọc cấu hình đồ họa…"),10,Color.rgb(190,205,223),false)

            report.setGravity(Gravity.TOP|Gravity.LEFT)
report.setTextIsSelectable(true)

            report.setPadding(host.dp(14),host.dp(14),host.dp(14),host.dp(14))

            report.setBackground(host.shape(Color.rgb(7,13,22),Color.rgb(37,54,75),5))
body.addView(report,LinearLayout.LayoutParams(-1,-2))

            Thread({
var result: String = ""

                try{result=host.nativeSystemReport()
}
                catch (failure: Exception){result="Graphics report unavailable: "+failure.javaClass.simpleName
}
                val var value: String = result

                host.runOnUiThread({if(report.isAttachedToWindow())report.setText(value)
})

            },"graphics-report").start()

        }else if("MODULE CENTER".equals(host.featureSystemSection())){
            var inventory: TextView = host.text(PostlainModuleManager.inventory(host),15,host.featureMuted(),false)

            inventory.setTextIsSelectable(true)

            inventory.setPadding(host.dp(16),host.dp(14),host.dp(16),host.dp(16))

            inventory.setBackground(host.shape(0xff09111e.toInt(),0xff304257.toInt(),8))

            body.addView(inventory,LinearLayout.LayoutParams(-1,-2))

            host.settingRow(body,"CHECK & REPAIR","Check signed drivers and hardware compatibility",
                {PostlainModuleManager.check(host,true)
host.showInfo("MODULE CENTER",
                    host.configText("Checking signed modules and driver hardware target. Reopen this page for the result.",
                        "Đang kiểm tra module và phần cứng GPU. Mở lại trang này để xem kết quả."))
})

            host.settingRow(body,"NETWORK POLICY",PostlainModuleManager.wifiOnly(host)?"Wi-Fi only":"Wi-Fi + mobile",
                {PostlainModuleManager.toggleWifiOnly(host)
host.openSystemSection("MODULE CENTER")
})

        }else if("STORAGE & UPDATES".equals(host.featureSystemSection())){
            host.settingRow(body,host.L("updates.version"),PostlainUpdater.version(host)+" · Build "+PostlainUpdater.code(host),{})

            host.settingRow(body,host.L("updates.storage"),PostlainStorage.status(host),{ PostlainStorage.request(host)) }
            host.settingRow(body,"AUTO UPDATE",PostlainUpdater.enabled(host)?"Enabled":"Disabled",{PostlainUpdater.toggle(host)
host.showTab("SYSTEM")
})

            host.settingRow(body,host.L("updates.check"),host.L("updates.download_verified"),{ PostlainUpdater.check(host,true)) }
            host.settingRow(body,"MODULE STATUS",PostlainModuleManager.status(host),{ PostlainModuleManager.check(host,true)) }
            host.settingRow(body,"MODULE NETWORK",PostlainModuleManager.wifiOnly(host)?"Wi-Fi only":"Wi-Fi + mobile",
                {PostlainModuleManager.toggleWifiOnly(host)
host.showTab("SYSTEM")
})


        }else if("ABOUT POSTLAIN".equals(host.featureSystemSection())){
            var about: TextView = host.text("POSTLAIN LAUNCHER\nKL7 CONSOLE\n\nTECNO KL7  •  Android\nPrivate ARM64 graphics stack",13,host.featureTextColor(),false)

            about.setPadding(0,host.dp(14),0,host.dp(14))
body.addView(about)

        }
    
    }
@JvmStatic private fun detailTitle(host: FeatureHost): String {
        var section: String = host.featureSystemSection()

        if("ANDROID CONFIGURATION".equals(section))
            return host.configText("Android device settings","Cài đặt thiết bị Android")

        var key: String = com.postlain.foundation.PortableConsoleSystem.detailTitleKey(section)

        return (if (key==null) section else host.L(key))

    }
@JvmStatic fun showScaleChoices(host: FeatureHost): Unit {
        var values: Array<String> ={"battery","balanced","performance"}

        var labels: Array<String> ={host.configText("Battery saver · lower refresh, less motion","Tiết kiệm pin · tần số thấp, ít hiệu ứng"),
            host.configText("Balanced · system refresh","Cân bằng · tần số hệ thống"),
            host.configText("Smooth display · highest supported refresh","Màn hình mượt · tần số tối đa hỗ trợ")}

        host.showSystemChoices(host.configText("Device profile","Cấu hình thiết bị"),labels,com.postlain.foundation.PortableConsoleSystem.deviceProfileIndex(host.deviceProfile()),index->{
            host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).edit().putString("device_profile",values[index]).remove("console_ui_scale").apply()

            host.applyDeviceConfiguration()
host.rebuildSystemWithFocus()

        })

    }
@JvmStatic fun settingRow(host: FeatureHost, parent: LinearLayout, heading: String, detail: String, action: Runnable): Unit {
        var row: LinearLayout = LinearLayout(host)
row.setOrientation(LinearLayout.VERTICAL)

        row.setPadding(host.ux(22),host.uy(14),host.ux(20),host.uy(12))

        row.setBackground(host.v3Glass(0x2a7896b7,0x1c13243a,0,13))

        row.setFocusable(true)
row.setClickable(true)

        row.setTag(heading)

        var title: TextView = host.cinematicText(heading,24,false)

        row.addView(title,LinearLayout.LayoutParams(-1,host.uy(41)))

        var subtitle: TextView = host.cinematicText(detail,17,false)

        subtitle.setTextColor(0xffadc3d8.toInt())
row.addView(subtitle,LinearLayout.LayoutParams(-1,host.uy(31)))

        LinearLayout.LayoutParams lp=LinearLayout.LayoutParams(-1,host.uy(100))

        lp.bottomMargin=host.uy(9)
parent.addView(row,lp)

        row.setOnClickListener({ v ->host.cue(1)
action.run()
})

        row.setOnFocusChangeListener({ v,focused ->
            if(focused)host.cue(0)

            row.setBackground(host.v3Glass(focused?0x8a7392af.toInt():0x2a7896b7,
                0x1c13243a,focused?0xffbfdfff.toInt():0,13))

        })

    
    }
@JvmStatic fun systemPanel(host: FeatureHost): LinearLayout {var p: LinearLayout = LinearLayout(host)
p.setOrientation(LinearLayout.VERTICAL)
p.setBackground(host.shape(Color.rgb(8,15,26),Color.rgb(31,48,68),4))
return p

    }
}

}


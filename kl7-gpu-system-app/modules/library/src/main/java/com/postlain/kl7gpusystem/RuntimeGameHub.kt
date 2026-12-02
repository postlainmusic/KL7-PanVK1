package com.postlain.kl7gpusystem

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.util.List
import java.util.Locale

/**
 * Full-canvas console Game Hub. Developer diagnostics belong in System/Logs,
 * never in a cramped game dialog. The Play action is real only with an engine.
 */
class RuntimeGameHub {
private lateinit var host: FeatureHost
private lateinit var title: String
private lateinit var type: String
private lateinit var dataStatus: String
private lateinit var folder: Uri
private lateinit var engines: MutableList<GameRuntimeBridge.Engine>
private lateinit var canvas: FrameLayout
private lateinit var previousFocus: View
private lateinit var verification: TextView
private var closed: Boolean = false
private constructor(host: FeatureHost, title: String, type: String, folder: Uri, dataStatus: String, engines: MutableList<GameRuntimeBridge.Engine>) {
        this.host=host

        this.title=title

        this.type=type

        this.folder=folder

        this.dataStatus=dataStatus

        this.engines=engines

        canvas=FrameLayout(host)

    }
private fun px(value: Float): Int { return host.ux(value)
 }
private fun py(value: Float): Int { return host.uy(value)
 }
private fun label(text: String, size: Int, strong: Boolean, color: Int): TextView {
        var view: TextView = host.cinematicText(text,size,strong)

        view.setTextColor(color)

        view.setSingleLine(false)

        return view

    }
private fun fill(from: Int, to: Int, radius: Int): GradientDrawable {
        var gradient: GradientDrawable = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,intArrayOf(from,to))

        gradient.setCornerRadius(px(radius))

        return gradient

    }
private fun show(): Unit {
        if(host.featureOverlayHost()==null)return

        previousFocus=host.getCurrentFocus()

        host.featureOverlayHost().removeAllViews()

        host.featureOverlayHost().setTag((this as Runnable)::close)

        host.featureOverlayHost().setVisibility(View.VISIBLE)

        host.featureOverlayHost().setClickable(true)

        FrameLayout.LayoutParams contentArea=FrameLayout.LayoutParams(-1,-1)

        // The console shell owns its header and controller footer. Keep them visible.
        contentArea.topMargin=py(80)

        contentArea.bottomMargin=py(68)

        host.featureOverlayHost().addView(canvas,contentArea)

        host.featureOverlayHost().bringToFront()

        canvas.setFocusable(true)

        canvas.setFocusableInTouchMode(true)

        canvas.setBackground(fill(0xff07101c.toInt(),0xff13263b.toInt(),0))

        canvas.setOnKeyListener(this::handleBack)

        canvas.requestFocus()

        overview()

        // The folder scan is automatic. Never expose verbose diagnostic text in the Hub.
        Thread({
            GameDataPreflight.Report report=GameDataPreflight.examine(host,folder,type)

            host.runOnUiThread({
                if(closed||verification==null||host.isDestroyed())return

                verification.setText(report.complete?
                    "GAME DATA READY  ·  ENGINE CHECK REQUIRED":
                    "GAME FILES NEED ATTENTION  ·  OPEN OPTIONS")

            })

        },"Postlain-Game-Hub-Preflight").start()

        // Auto-diagnostics runs away from the presentation. No debug buttons in Play.
        if(RuntimePersonalImporter.imported(host)&&RuntimeHostFolderAccess.allowed(folder)) {
            RuntimeHostClient.prepare(host,folder,type,reply->
                PostlainLogger.info("runtime","GAME_HUB_HOST_CHECK",
                    reply.contains("runtime host is responsive")?
                    "HOST_RESPONDED_PLAYABILITY_UNVERIFIED":"HOST_UNAVAILABLE"))

        }
        RuntimeCloudCatalog.check(host,result->
            PostlainLogger.info("runtime","GAME_HUB_CATALOG",
                result.startsWith("Cloud catalog: online")?"ONLINE":"OFFLINE"))

        PostlainLogger.info("runtime","GAME_HUB_OPEN",type)

    }
private fun handleBack(view: View, code: Int, event: KeyEvent): Boolean {
        if(code==KeyEvent.KEYCODE_BACK||code==KeyEvent.KEYCODE_BUTTON_B||
           code==KeyEvent.KEYCODE_ESCAPE) {
            if(event.getAction()==KeyEvent.ACTION_UP)close()

            return true

        }
        return false

    }
private fun close(): Unit {
        if(closed)return

        closed=true

        if(host.featureOverlayHost()!=null) {
            host.featureOverlayHost().removeView(canvas)

            host.featureOverlayHost().setTag(null)

            if(host.featureOverlayHost().getChildCount()==0)host.featureOverlayHost().setVisibility(View.GONE)

        }
        if(previousFocus!=null&&previousFocus.isAttachedToWindow())previousFocus.requestFocus()

    }
private fun renderBase(section: String): Unit {
        canvas.removeAllViews()

        var hero: FrameLayout = FrameLayout(host)

        FrameLayout.LayoutParams heroParams=FrameLayout.LayoutParams(-1,-1)

        canvas.addView(hero,heroParams)

        var art: ImageView = artwork()

        if(art!=null){
            FrameLayout.LayoutParams imageParams=FrameLayout.LayoutParams(-1,-1)

            imageParams.leftMargin=px(370)

            hero.addView(art,imageParams)

        }
        // Unifies with the current POSTLAIN cosmic/console backdrop.
        View shade=View(host)

        var veil: GradientDrawable = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(0xff07101c.toInt(),0xf5091524.toInt(),0x98101c2a.toInt(),0xa30a1627.toInt()))

        shade.setBackground(veil)

        hero.addView(shade,FrameLayout.LayoutParams(-1,-1))


        var content: LinearLayout = LinearLayout(host)

        content.setOrientation(LinearLayout.VERTICAL)

        content.setPadding(px(60),py(16),px(55),py(8))

        hero.addView(content,FrameLayout.LayoutParams(-1,-1))


        var heading: LinearLayout = LinearLayout(host)

        heading.setOrientation(LinearLayout.HORIZONTAL)

        heading.setGravity(Gravity.CENTER_VERTICAL)

        content.addView(heading,LinearLayout.LayoutParams(-1,py(40)))

        var crumb: TextView = label("LIBRARY   /   "+section.toUpperCase(Locale.ROOT),19,true,0xffa4b7ca.toInt())

        crumb.setLetterSpacing(.16f)

        heading.addView(crumb,LinearLayout.LayoutParams(0,-2,1))

        var back: TextView = host.v3Action("BACK  ○",false)

        heading.addView(back,LinearLayout.LayoutParams(px(150),py(42)))

        back.setOnKeyListener(this::handleBack)

        back.setOnClickListener({ v ->
            if("GAME HUB".equals(section))close()

            else overview()

        })


        var scroll: ScrollView = ScrollView(host)

        scroll.setFillViewport(true)

        scroll.setVerticalScrollBarEnabled(false)

        LinearLayout.LayoutParams sp=LinearLayout.LayoutParams(-1,0,1)

        sp.topMargin=py(28)

        content.addView(scroll,sp)

        var body: LinearLayout = LinearLayout(host)

        body.setOrientation(LinearLayout.VERTICAL)

        body.setGravity(Gravity.TOP|Gravity.LEFT)

        scroll.addView(body,ScrollView.LayoutParams(-1,-2))

        currentBody=body

        verification=null

    }
private lateinit var currentBody: LinearLayout
private fun overview(): Unit {
        renderBase("GAME HUB")

        var eyebrow: TextView = label("POSTLAIN  /  NATIVE GAME",18,false,0xff84b4d7.toInt())

        eyebrow.setLetterSpacing(.17f)

        currentBody.addView(eyebrow,LinearLayout.LayoutParams(-1,py(34)))

        var game: TextView = label(title,60,true,Color.WHITE)

        LinearLayout.LayoutParams titleParams=LinearLayout.LayoutParams(-1,-2)

        titleParams.bottomMargin=py(7)

        currentBody.addView(game,titleParams)

        var description: TextView = label("POSTLAIN GAME RUNTIME  ·  GRAND THEFT AUTO V",24,false,0xffc8d4e2.toInt())

        currentBody.addView(description,LinearLayout.LayoutParams(-1,-2))

        verification=label("VERIFYING GAME DATA…",18,true,0xff9fb3c9.toInt())

        LinearLayout.LayoutParams info=LinearLayout.LayoutParams(-1,py(45))

        info.topMargin=py(17)

        currentBody.addView(verification,info)


        var actions: LinearLayout = LinearLayout(host)

        actions.setOrientation(LinearLayout.HORIZONTAL)

        actions.setGravity(Gravity.CENTER_VERTICAL)

        LinearLayout.LayoutParams row=LinearLayout.LayoutParams(-1,py(70))

        row.topMargin=py(16)

        currentBody.addView(actions,row)


        var personal: Boolean = RuntimePersonalImporter.imported(host)&&
            "file".equalsIgnoreCase(folder.getScheme())&&
            RuntimeHostFolderAccess.allowed(folder)

        boolean external=!engines.isEmpty()&&
            RuntimeEngineProtocol.shareableScheme(folder.getScheme())

        var canPlay: Boolean = personal||external

        var play: TextView = host.v3Action("▶  PLAY",canPlay)

        LinearLayout.LayoutParams playParams=LinearLayout.LayoutParams(px(266),py(61))

        actions.addView(play,playParams)

        play.setEnabled(canPlay)

        play.setAlpha(canPlay?1f:.63f)

        play.setOnKeyListener(this::handleBack)

        if(canPlay)play.setOnClickListener({ v ->
            close()

            if(personal)RuntimePersonalImporter.launch(host,folder,type)

            else GameRuntimeBridge.launch(host,title,type,folder,engines.get(0))

        })

        var settings: TextView = host.v3Action("SETTINGS",false)

        LinearLayout.LayoutParams settingsParams=LinearLayout.LayoutParams(px(204),py(61))

        settingsParams.leftMargin=px(14)

        actions.addView(settings,settingsParams)

        settings.setOnKeyListener(this::handleBack)

        settings.setOnClickListener({ v -> settings()) }
        var options: TextView = host.v3Action("OPTIONS",false)

        LinearLayout.LayoutParams more=LinearLayout.LayoutParams(px(180),py(61))

        more.leftMargin=px(14)

        actions.addView(options,more)

        options.setOnKeyListener(this::handleBack)

        options.setOnClickListener({ v -> options()) }

        var profile: GtaRuntimeProfile = RuntimeSettingsStore.current(host,type,folder)

        var meta: TextView = label("PERFORMANCE PROFILE    "+profile.mode.name()+
            "     ·     "+profile.width+"×"+profile.height+
            "     ·     "+profile.targetFps+" FPS TARGET",18,false,0xffa9bfd3.toInt())

        LinearLayout.LayoutParams mp=LinearLayout.LayoutParams(-1,-2)

        mp.topMargin=py(20)

        currentBody.addView(meta,mp)

        var hint: TextView = label(canPlay?
            "Engine handoff available. Gameplay still requires on-device verification.":
            RuntimePersonalImporter.imported(host)?
                "Original native runtime is available for experimental launch. GTA V gameplay on KL7 is not verified.":
                "Your game files are indexed. Import a personal engine APK under Options to prepare the native runtime.",
            18,false,0xff9eb1c4.toInt())

        LinearLayout.LayoutParams hp=LinearLayout.LayoutParams(-1,-2)

        hp.topMargin=py(12)

        currentBody.addView(hint,hp)

        if(canPlay)play.requestFocus()
else settings.requestFocus()

    }
private fun settings(): Unit {
        renderBase("SETTINGS")

        addHeading("GAME SETTINGS","Device-aware launch preferences")

        var value: TextView = label("",22,false,0xffd2dfed.toInt())

        currentBody.addView(value,LinearLayout.LayoutParams(-1,py(44)))

        var mode: TextView = action("PROFILE MODE",{
            RuntimeSettingsStore.nextMode(host,type,folder)

            settings()

        })

        var resolution: TextView = action("RESOLUTION",{
            RuntimeSettingsStore.nextResolution(host,type,folder)

            settings()

        })

        var scale: TextView = action("RENDER SCALE",{
            RuntimeSettingsStore.nextScale(host,type,folder)

            settings()

        })

        var fps: TextView = action("FRAME RATE TARGET",{
            RuntimeSettingsStore.nextFps(host,type,folder)

            settings()

        })

        var profile: GtaRuntimeProfile = RuntimeSettingsStore.current(host,type,folder)

        var custom: Boolean = RuntimeSettingsStore.mode(host,type,folder)==GtaRuntimeProfile.Mode.CUSTOM

        value.setText(profile.deviceKey+"  ·  "+profile.mode.name()+
            "   ·   These are launch hints, not verified game settings.")

        mode.setText("MODE     "+profile.mode+"     /     CHANGE")

        resolution.setText("RESOLUTION     "+profile.width+" × "+profile.height)

        scale.setText("RENDER SCALE     "+profile.renderScalePercent+"%")

        fps.setText("FPS TARGET     "+profile.targetFps)

        for (field in TextView[]{resolution,scale,fps}){
            field.setEnabled(custom)
field.setAlpha(custom?1f:.48f)

        }
        mode.requestFocus()

    }
private fun options(): Unit {
        renderBase("OPTIONS")

        addHeading("GAME OPTIONS","Storage and compatibility")

        var location: TextView = label("Game data location is saved in Library. "+
            "A working native engine is required to start GTA V.",21,false,0xffbdd0e2.toInt())

        currentBody.addView(location,LinearLayout.LayoutParams(-1,py(72)))

        var scan: TextView = action("RECHECK GAME FILES",{
            Thread({
                GameDataPreflight.Report result=GameDataPreflight.examine(host,folder,type)

                host.runOnUiThread({if(!closed)host.showInfo("GAME FILES",result.summary)
})

            },"Postlain-Manual-Game-Scan").start()

        })

        var personal: TextView = action(RuntimePersonalImporter.imported(host)?
            "REPLACE PERSONAL ENGINE APK":"IMPORT PERSONAL ENGINE APK",{
            close()

            RuntimePersonalImporter.pick(host)

        })

        var analyzer: TextView = action("ANALYZE GAME DATA",{
            Thread({
                try{
                    PostlainDataAnalyzer.Result result=PostlainDataAnalyzer.scan(host,folder,type)

                    host.runOnUiThread({if(!closed)host.showInfo("DATA ANALYZER",result.summary())
})

                }catch (error: Exception){
                    PostlainLogger.error("gtav","DATA_ANALYZER_ERROR",error)

                    host.runOnUiThread({if(!closed)host.showInfo("DATA ANALYZER",
                        "Scan failed: "+error.javaClass.simpleName+". See POSTLAIN Logs.")
})

                }
            },"Postlain-Game-Data-Analyzer").start()

        })

        var diagnostics: TextView = action("OPEN SYSTEM DIAGNOSTICS",{
            close()
host.showTab("SYSTEM")

        })

        var restore: TextView = action("BACK TO GAME HUB",this::overview)

        scan.requestFocus()

    }
private fun addHeading(heading: String, subtitle: String): Unit {
        var label: TextView = label(heading,53,true,Color.WHITE)

        currentBody.addView(label,LinearLayout.LayoutParams(-1,py(82)))

        var description: TextView = label(subtitle,22,false,0xffb0c7dc.toInt())

        LinearLayout.LayoutParams params=LinearLayout.LayoutParams(-1,py(53))

        params.bottomMargin=py(20)

        currentBody.addView(description,params)

    }
private fun action(label: String, onClick: Runnable): TextView {
        var button: TextView = host.v3Action(label,false)

        button.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT)

        button.setPadding(px(22),0,px(16),0)

        LinearLayout.LayoutParams params=LinearLayout.LayoutParams(px(700),py(66))

        params.bottomMargin=py(10)

        currentBody.addView(button,params)

        button.setOnKeyListener(this::handleBack)

        button.setOnClickListener({ v -> onClick.run()) }
        return button

    }


    /** Optional user-owned poster. Never substitute random or fake GTA artwork. */private fun artwork(): ImageView {
        try {
            var image: File = File(PostlainStorage.publicDataPath(),"Artwork/GTAV.jpg")

            if(!image.isFile()){
                image=File(host.getNoBackupFilesDir(),
                    "runtime-import/artwork/michael.webp")

            }
            if(!image.isFile()||image.length()>12*1024*1024)return null

            BitmapFactory.Options bounds=BitmapFactory.Options()

            bounds.inJustDecodeBounds=true

            BitmapFactory.decodeFile(image.getAbsolutePath(),bounds)

            if(bounds.outWidth<1||bounds.outHeight<1)return null

            BitmapFactory.Options opts=BitmapFactory.Options()

            opts.inSampleSize=Math.max(1,Math.max(bounds.outWidth/1280,bounds.outHeight/720))

            var bitmap: Bitmap = BitmapFactory.decodeFile(image.getAbsolutePath(),opts)

            if(bitmap==null)return null

            var view: ImageView = ImageView(host)

            view.setImageBitmap(bitmap)

            view.setScaleType(ImageView.ScaleType.CENTER_CROP)

            return view

        }catch (ignored: RuntimeException){return null
}
    }
companion object {
@JvmStatic fun open(host: FeatureHost, title: String, type: String, folder: Uri, status: String, engines: MutableList<GameRuntimeBridge.Engine>): Unit {
        var hub: RuntimeGameHub = RuntimeGameHub(host,title,type,folder,status,engines)

        hub.show()

    }
}

}


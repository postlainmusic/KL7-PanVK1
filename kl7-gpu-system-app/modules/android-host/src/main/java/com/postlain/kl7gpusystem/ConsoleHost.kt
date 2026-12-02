package com.postlain.kl7gpusystem

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.*
import android.media.AudioTrack
import android.media.AudioFormat
import android.media.AudioAttributes
import java.util.ArrayList
import java.util.LinkedHashSet
import java.util.Locale
import java.io.*


abstract class ConsoleHost : FeatureHost() {
external override fun nativeSystemReport(): String
external fun nativeStockSurfaceReport(vertexShaderPath: String, fragmentShaderPath: String, surface: Surface): String
external fun nativePanvkReport(nativeLibraryDir: String, computeShaderPath: String, vertexShaderPath: String, fragmentShaderPath: String, surface: Surface): String
val prism: com.postlain.kl7gpusystem.prism.PrismRuntime = com.postlain.kl7gpusystem.prism.PrismRuntime()
private lateinit var lingua: com.postlain.kl7gpusystem.lingua.AndroidLinguaController
fun resetInterfaceTheme(): Unit {
        if (::lingua.isInitialized) lingua.resetTheme()

        prism.reset()

    }
override fun L(key: String): String {return if (!::lingua.isInitialized) key else lingua.text(key)
}
override fun linguaFormat(key: String, vararg args: Any): String {
        if(!::lingua.isInitialized)return key

        try{return android.icu.text.MessageFormat(lingua.text(key),java.util.Locale.forLanguageTag(linguaLocaleTag())).format(args)
}
        catch (bad: IllegalArgumentException){return lingua.runtime().format(key,*args)
}
    }
override fun interfaceLanguage(): String {return if (!::lingua.isInitialized) "en" else lingua.preference()
}
fun linguaAvailable(tag: String): Boolean {return ::lingua.isInitialized&&lingua.available(tag)
}
override fun linguaLocaleTag(): String {return if (!::lingua.isInitialized) "en" else lingua.runtime().selected()
}
override fun linguaRegionTag(): String {return if (!::lingua.isInitialized) "en" else lingua.regionalLocale()
}
fun linguaRegionPreference(): String {return if (!::lingua.isInitialized) "system" else lingua.regionalPreference()
}
fun chooseRegion(selection: String): Unit {if(::lingua.isInitialized)lingua.chooseRegion(selection)
}
fun linguaAudioPreference(): String {return if (!::lingua.isInitialized) "auto" else lingua.mediaAudio()
}
fun linguaSubtitlePreference(): String {return if (!::lingua.isInitialized) "auto" else lingua.mediaSubtitle()
}
fun chooseMediaAudio(language: String): Unit {if(::lingua.isInitialized)lingua.chooseMediaAudio(language)
}
fun chooseMediaSubtitle(language: String): Unit {if(::lingua.isInitialized)lingua.chooseMediaSubtitle(language)
}
override fun showLanguagePicker(): Unit {
    if (!::lingua.isInitialized) return
    val tags = lingua.runtime().catalogTags()
    val codes = arrayListOf("system")
    val names = arrayListOf(L("language.system"))
    val uiLocale = Locale.forLanguageTag(linguaLocaleTag())
    for (tag in tags) {
        codes.add(tag)
        val candidate = Locale.forLanguageTag(tag)
        names.add(candidate.getDisplayName(candidate) + " · " + candidate.getDisplayName(uiLocale))
    }
    showSystemChoices(L("language.interface"), names.toTypedArray(),
        codes.indexOf(interfaceLanguage()), java.util.function.IntConsumer { index ->
            chooseInterfaceLanguage(codes[index])
        })
}
fun selectRegion(): Unit {
    val values = arrayOf("system", "en-US", "vi-VN", "fr-FR", "de-DE", "ja-JP", "zh-CN", "ar-SA", "hi-IN")
    val names = arrayOf(L("language.region.system"), "United States", "Việt Nam", "France",
        "Deutschland", "日本", "中国", "السعودية", "भारत")
    showSystemChoices(L("language.region"), names,
        values.indexOf(linguaRegionPreference()),
        java.util.function.IntConsumer { index -> chooseRegion(values[index]) })
}
override fun showSystemChoices(heading: String, labels: Array<String>, selected: Int,
                               onChoice: java.util.function.IntConsumer): Unit {
    val origin = currentFocus
    val choices = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val dialog = compactPanel(heading, choices)
    var first: View? = null
    for ((index, label) in labels.withIndex()) {
        val caption = (if (index == selected) "✓   " else "     ") + label
        val option = cinematicText(caption, 29f, index == selected)
        option.contentDescription = label + if (index == selected) ", selected" else ""
        option.isFocusable = true
        option.isClickable = true
        option.setPadding(ux(20f), uy(12f), ux(20f), uy(12f))
        option.minimumHeight = uy(72f)
        choices.addView(option, LinearLayout.LayoutParams(-1, -2))
        styleSystemRow(option, false)
        option.setOnFocusChangeListener { view, focused -> styleSystemRow(view, focused) }
        option.setOnClickListener {
            dialog.dismiss()
            onChoice.accept(index)
        }
        if (first == null || index == selected) first = option
    }
    dialog.setOnKeyListener { _, key, event ->
        when (key) {
            KeyEvent.KEYCODE_BUTTON_B -> {
                if (event.action == KeyEvent.ACTION_UP) dialog.dismiss()
                true
            }
            KeyEvent.KEYCODE_BUTTON_A -> {
                val focused = dialog.currentFocus
                if (event.action == KeyEvent.ACTION_UP && focused?.isClickable == true)
                    focused.performClick()
                true
            }
            else -> false
        }
    }
    dialog.setOnDismissListener {
        if (origin?.isAttachedToWindow == true && !origin.isInTouchMode) origin.requestFocus()
    }
    dialog.show()
    first?.let { focus ->
        focus.post { if (dialog.isShowing && !focus.isInTouchMode) focus.requestFocus() }
    }
}
fun onLinguaRevision(localeTag: String, revision: Long): Unit {
        if(!::stage.isInitialized||isFinishing()||isDestroyed())return

        // Preserve running media on non-System tabs while refreshing navigation labels.
        if("SYSTEM".equals(tab))rebuildSystemWithFocus()

        else buildNav()

    }
fun chooseInterfaceLanguage(selection: String): Unit {
        if(!::lingua.isInitialized)return

        try {
            lingua.choose(selection)

            // Presentation updates are dispatched through the locale revision listener.
        }catch (invalid: Exception){
            showInfo(L("language.title"),L("language.unavailable"))

        }
    }
val handler: Handler = Handler(Looper.getMainLooper())
val diagnostics: DiagnosticsAgent = DiagnosticsAgent(this)
val firmware: PostlainFirmware = PostlainFirmware(this)
private lateinit var corePro: com.postlain.kl7gpusystem.corepro.AndroidCoreProBridge
val apps: MutableList<ResolveInfo> = ArrayList()
val selectedPackages: MutableSet<String> = LinkedHashSet()
internal lateinit var storeInstall: StoreInstallCoordinator
lateinit var root: LinearLayout
lateinit var nav: LinearLayout
lateinit var footer: LinearLayout
lateinit var stage: FrameLayout
lateinit var overlayHost: FrameLayout
var tab: String = "HOME"
var filter: String = "NAME"
var computePath: String = ""
var vertexPath: String = ""
var fragmentPath: String = ""
var systemSection: String = ""
var selected: ResolveInfo? = null
val homeCards: ArrayList<View> = ArrayList()
var focusIndex: Int = 0
var quickOpen: Boolean = false
var probeRunning: Boolean = false
var probeRequested: Boolean = false
lateinit var gpuSurface: SurfaceView
lateinit var stockStatus: TextView
lateinit var panvkStatus: TextView
fun consoleUnit(): Float {
        val m = resources.displayMetrics

        return Math.min(m.widthPixels/960f,m.heightPixels/540f)

    }
fun consoleLandscape(): Boolean {return getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE
}
override fun dp(n: Int): Int = dp(n.toFloat())
override fun dp(n: Float): Int {return Math.round(n * (if (consoleLandscape()) consoleUnit() else resources.displayMetrics.density))
}
override fun deviceProfile(): String {return getSharedPreferences(PREFS,MODE_PRIVATE).getString("device_profile","balanced") ?: "balanced"
}
override fun configText(en: String, vi: String): String {return if (linguaLocaleTag().startsWith("vi")) vi else en
}
override fun profileLabel(): String = when (deviceProfile()) {
        "battery" -> configText("Battery saver", "Tiết kiệm pin")
        "performance" -> configText("Smooth display", "Màn hình mượt")
        else -> configText("Balanced", "Cân bằng")
    }
override fun applyDeviceConfiguration(): Unit {
        val attrs = window.attributes

        attrs.preferredDisplayModeId=0

        val display = windowManager.defaultDisplay

        val current = display.mode
        var best = current

        val profile = deviceProfile()

        for (mode in display.getSupportedModes()){
            if(mode.getPhysicalWidth()!=current.getPhysicalWidth()||mode.getPhysicalHeight()!=current.getPhysicalHeight())continue

            if(("battery".equals(profile)&&mode.getRefreshRate()<best.getRefreshRate())||
               ("performance".equals(profile)&&mode.getRefreshRate()>best.getRefreshRate()))best=mode

        }
        if(!"balanced".equals(profile))attrs.preferredDisplayModeId=best.getModeId()

        getWindow().setAttributes(attrs)

        if(getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("keep_awake",false))
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

    }
override fun openAndroidSetting(action: String): Unit {
        try{startActivity(android.content.Intent(action))
}
        catch (ex: Exception){showInfo(configText("Android settings","Cài đặt Android"),configText("Not available on this device.","Thiết bị không hỗ trợ."))
}
    }
override fun text(s: String, size: Int, color: Int, bold: Boolean): TextView = text(s, size.toFloat(), color, bold)
override fun text(s: String, size: Float, color: Int, bold: Boolean): TextView {
        var v: TextView = TextView(this)
 v.setText(s)
 if(consoleLandscape())v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(size).toFloat())
else v.setTextSize(size)
 v.setTextColor(prism.snapshot().resolveLegacyColor(color))

        v.setGravity(Gravity.CENTER_VERTICAL)
 v.setIncludeFontPadding(false)

        v.setTypeface(android.graphics.Typeface.create(prism.snapshot().fontFamily,if (bold) 1 else 0))
 return v

    }
override fun shape(color: Int, stroke: Int, radius: Int): GradientDrawable = shape(color, stroke, radius.toFloat())
override fun shape(color: Int, stroke: Int, radius: Float): GradientDrawable {
        var d: GradientDrawable = GradientDrawable()
 d.setColor(prism.snapshot().resolveLegacyColor(color))
 d.setCornerRadius(dp(radius).toFloat())

        if(stroke!=0)d.setStroke(dp(1),prism.snapshot().resolveLegacyColor(stroke))
 return d

    }
fun installAssets(): Unit {
        computePath=asset("panvk_compute.comp.spv")
 vertexPath=asset("kl7_scene.vert.spv")
 fragmentPath=asset("kl7_scene.frag.spv")

    }
fun asset(name: String): String {
    val destination = File(filesDir, name)
    return try {
        assets.open(name).use { input ->
            FileOutputStream(destination).use { output ->
                val bytes = ByteArray(8192)
                while (true) {
                    val count = input.read(bytes)
                    if (count <= 0) break
                    output.write(bytes, 0, count)
                }
            }
        }
        destination.absolutePath
    } catch (_: Exception) { "" }
}
override fun isGame(a: ResolveInfo): Boolean {
        try{return a.activityInfo.applicationInfo.category==ApplicationInfo.CATEGORY_GAME
}catch (e: Exception){return false
}
    }

    // This catalog exists only for the explicit user picker; it never enrolls apps automatically.
override fun scanApps(): Unit {
        apps.clear()
 var q: Intent = Intent(Intent.ACTION_MAIN)
q.addCategory(Intent.CATEGORY_LAUNCHER)

        for (r in getPackageManager().queryIntentActivities(q,PackageManager.MATCH_ALL)){
            if(r.activityInfo!=null&&!getPackageName().equals(r.activityInfo.packageName))apps.add(r)

        }
        apps.sortBy { it.loadLabel(packageManager).toString().lowercase(Locale.ROOT) }
    }
fun loadSelectedApps(): Unit {
        selectedPackages.clear()

        selectedPackages.addAll(getSharedPreferences(PREFS,MODE_PRIVATE).getStringSet(KEY_SELECTED_APPS,emptySet()) ?: emptySet())

        selected=null

        for (app in apps)if(selectedPackages.contains(app.activityInfo.packageName)){selected=app
break
}
    }
override fun persistSelectedApps(): Unit {
        getSharedPreferences(PREFS,MODE_PRIVATE).edit().putStringSet(KEY_SELECTED_APPS,HashSet(selectedPackages)).apply()

        selected=null

        for (app in apps)if(selectedPackages.contains(app.activityInfo.packageName)){selected=app
break
}
    }
override fun selectedApps(): MutableList<ResolveInfo> {
        val result = ArrayList<ResolveInfo>()

        for (app in apps)if(selectedPackages.contains(app.activityInfo.packageName))result.add(app)

        return result

    }
fun firstGame(): ResolveInfo? = selectedApps().firstOrNull()
fun corePermissionStatus(key: com.postlain.kl7gpusystem.corepro.CoreProCapabilities.Key): String {
        if(!::corePro.isInitialized) return "UNKNOWN"

        val entry = corePro.capabilities().get(key)

        return (if (entry == null) "UNKNOWN" else entry.status.name)

    }
override fun requestCoreHomeRole(): Unit {
        try {
            val manager = getSystemService(android.app.role.RoleManager::class.java)

            if(manager!=null && manager.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) {
                if(manager.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
                    showInfo("DEFAULT HOME","POSTLAIN is already the selected HOME launcher.")

                    return

                }
                startActivityForResult(
                    manager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME),
                    REQUEST_HOME_ROLE_CORE)

                return

            }
            startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS))

        } catch (error: RuntimeException) {
            showInfo("DEFAULT HOME","The device could not open the Home selector. Please use Android Settings > Default apps.")

        }
    }
override fun requestCoreNotifications(): Unit {
        if(android.os.Build.VERSION.SDK_INT<33) {
            showInfo("NOTIFICATIONS","Android notification runtime permission is not required on this OS version.")

            return

        }
        if(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) {
            showInfo("NOTIFICATIONS","Notification permission already granted.")

            return

        }
        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),REQUEST_NOTIFICATION_CORE)

    }
public override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, results: IntArray): Unit {
        super.onRequestPermissionsResult(requestCode,permissions,results)

        if(requestCode==REQUEST_NOTIFICATION_CORE) {
            if(::corePro.isInitialized)corePro.refreshNow()

            if("PERMISSIONS".equals(systemSection)&&::stage.isInitialized)showTab("SYSTEM")

        }
    }
override fun coreDiagnosticReport(): String {
        if(!::corePro.isInitialized)return "CORE PRO+ not initialized"

        var b: StringBuilder = StringBuilder(corePro.diagnosticReport())

        b.append("Frame timing is Window FrameMetrics, not a GPU benchmark.\n\n")

        b.append("ANDROID CAPABILITIES (read-only)\n")

        for (entry in corePro.capabilities().values) {
            b.append(entry.key).append(": ").append(entry.status).append("\n")

            if(!entry.reason.isEmpty())b.append("  ").append(entry.reason).append("\n")

        }
        b.append("\nNo root/system privileges. Permissions require user/OS approval.")

        return b.toString()

    }
abstract override fun showAndroidAppPicker(): Unit
override fun panel(heading: String, content: View): android.app.Dialog {return panel(heading,content,false)
}
override fun compactPanel(heading: String, content: View): android.app.Dialog {return panel(heading,content,true)
}
private fun panel(heading: String, content: View, compact: Boolean): android.app.Dialog {
    val priorFocus = currentFocus
    val dialog = android.app.Dialog(this)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val body = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(ux(30f), uy(18f), ux(30f), uy(18f))
        background = v3Glass(0xef18293e.toInt(), 0xf10a1425.toInt(), 0x607ea5c9, 16)
    }
    val title = cinematicText(heading, 38f, false)
    body.addView(title, LinearLayout.LayoutParams(-1, uy(64f)))
    if (compact) {
        val scroll = object : ScrollView(this) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val limit = (resources.displayMetrics.heightPixels * .48f).toInt()
                super.onMeasure(widthMeasureSpec,
                    View.MeasureSpec.makeMeasureSpec(limit, View.MeasureSpec.AT_MOST))
            }
        }
        scroll.addView(content, FrameLayout.LayoutParams(-1, -2))
        body.addView(scroll, LinearLayout.LayoutParams(-1, -2))
    } else {
        body.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
    }
    val close = v3Action(L("system.close"), false)
    val closeParams = LinearLayout.LayoutParams(ux(210f), uy(65f)).apply {
        gravity = Gravity.RIGHT
        topMargin = uy(19f)
    }
    body.addView(close, closeParams)
    close.setOnClickListener { cue(2); dialog.dismiss() }
    dialog.setContentView(body)
    dialog.setOnDismissListener {
        if (priorFocus?.isAttachedToWindow == true && !priorFocus.isInTouchMode)
            priorFocus.requestFocus()
    }
    dialog.setOnKeyListener { _, code, event ->
        when (code) {
            KeyEvent.KEYCODE_BUTTON_B -> {
                if (event.action == KeyEvent.ACTION_UP) dialog.dismiss()
                true
            }
            KeyEvent.KEYCODE_BUTTON_A -> {
                val focused = dialog.currentFocus
                if (event.action == KeyEvent.ACTION_UP && focused?.isClickable == true)
                    focused.performClick()
                true
            }
            else -> false
        }
    }
    dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
    dialog.setOnShowListener {
        dialog.window?.apply {
            val width = (resources.displayMetrics.widthPixels *
                (if (compact) .52f else .70f)).toInt()
            val height = if (compact) WindowManager.LayoutParams.WRAP_CONTENT
                else (resources.displayMetrics.heightPixels * .87f).toInt()
            setLayout(width, height)
            decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
    }
    return dialog
}
fun immersive(): Unit {
        if(android.os.Build.VERSION.SDK_INT>=28){val p = window.attributes
p.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
getWindow().setAttributes(p)
 }
        getWindow().setFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN,android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN)

        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or 
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or 
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE)

        getWindow().setStatusBarColor(Color.TRANSPARENT)
getWindow().setNavigationBarColor(Color.TRANSPARENT)

    }
public override fun onWindowFocusChanged(hasFocus: Boolean): Unit {super.onWindowFocusChanged(hasFocus)
if(hasFocus)immersive()
}
var experienceConfig: PostlainExperienceConfig = PostlainExperienceConfig.DEFAULT
private var lastExperienceVersion: String = ""
private fun applySignedExperience(): Unit {
    val version = com.postlain.kl7gpusystem.lingua.CoreModuleCatalog.moduleVersion(this, "experience-postlain")
    if (version == lastExperienceVersion) return
    val payload = com.postlain.kl7gpusystem.lingua.CoreModuleCatalog.dataModule(this, "experience-postlain")
    var candidate = PostlainExperienceConfig.DEFAULT
    if (payload != null) {
        try { candidate = PostlainExperienceConfig.from(payload) }
        catch (invalid: Exception) {
            PostlainLogger.error("modules", "EXPERIENCE_PAYLOAD_REJECTED", invalid)
        }
    }
    experienceConfig = candidate
    lastExperienceVersion = version
    if (::nav.isInitialized) {
        val focused = currentFocus
        val index = if (focused?.parent === nav) nav.indexOfChild(focused) else -1
        buildNav()
        if (index >= 0 && index < nav.childCount) nav.getChildAt(index).requestFocus()
    }
    if (::stage.isInitialized && tab == "HOME") {
        val hero = stage.findViewWithTag<View>("postlain-home-hero")
        (hero?.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
            params.leftMargin = ux(candidate.homeHeroLeft.toFloat())
            params.topMargin = uy(candidate.homeHeroTop.toFloat())
            hero.layoutParams = params
        }
        val rail = stage.findViewWithTag<View>("postlain-home-rail")
        (rail?.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
            params.height = uy(candidate.homeRailHeight.toFloat())
            params.bottomMargin = uy(candidate.homeRailBottom.toFloat())
            rail.layoutParams = params
        }
        val title = stage.findViewWithTag<View>("postlain-home-title")
        if (title is TextView) title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
            dp(candidate.homeHeroTitleSize.toFloat()).toFloat())
    }
    if (::stage.isInitialized && tab != "HOME" &&
        com.postlain.foundation.PortableCorePolicy.activationDecision(
            true, true, !features().updaterSafeForModuleActivation()) ==
            com.postlain.foundation.ActivationDecision.HOT_RELOAD) {
        showTab(tab)
    }
    PostlainLogger.info("modules", "EXPERIENCE_APPLIED",
        if (payload == null) "bundled" else version)
}
private fun safeThemeFont(theme: org.json.JSONObject, name: String, fallback: String): String {
        var font: String = theme.optString(name,fallback)

        return if (font.matches(Regex("[a-z][a-z0-9-]{2,32}"))) font else fallback

    }
private fun applySignedTheme(): Unit {
        if(!::lingua.isInitialized || !com.postlain.kl7gpusystem.prism.PrismTheme.DEFAULT_ID.equals(
            lingua.experiencePreferences().theme().id))return

        val theme = com.postlain.kl7gpusystem.lingua.CoreModuleCatalog.dataModule(this,"theme-postlain")

        if(theme==null||theme.optInt("schema")!=1||!"postlain.default".equals(theme.optString("id")))return

        try{
            val updated =
                com.postlain.kl7gpusystem.prism.PrismTheme("postlain.default",
                Color.parseColor(theme.getString("background")),
                Color.parseColor(theme.getString("text")),
                Color.parseColor(theme.getString("muted")),
                Color.parseColor(theme.getString("accent")),
                safeThemeFont(theme,"fontFamily","sans-serif"),
                safeThemeFont(theme,"lightFontFamily","sans-serif-light"),
                safeThemeFont(theme,"mediumFontFamily","sans-serif-medium"),
                theme.optBoolean("motion",true),theme.optBoolean("sounds",true))

            prism.activate(updated)

            if(::stage.isInitialized){buildNav()
if("SYSTEM".equals(tab))rebuildSystemWithFocus()
}
        }catch (invalid: Exception){
            PostlainLogger.error("modules","THEME_PAYLOAD_REJECTED",invalid)

        }
    }
public override fun onCreate(state: Bundle?): Unit {
        super.onCreate(state)

        lingua=com.postlain.kl7gpusystem.lingua.AndroidLinguaController(this)

        prism.activate(lingua.experiencePreferences().theme())

        applySignedExperience()

        applySignedTheme()

        features().observeModuleActivation({
            if(::lingua.isInitialized)lingua.refreshModuleCatalogs()

            applySignedTheme()

            applySignedExperience()

        })

        lingua.runtime().addListener { localeTag, revision -> handler.post { onLinguaRevision(localeTag, revision) } }
        lingua.startRemoteUpdate()

        corePro=com.postlain.kl7gpusystem.corepro.AndroidCoreProBridge(this)

        corePro.start()

        diagnostics.install()

        firmware.boot()

        storeInstall=StoreInstallCoordinator(this)

        storeInstall.register()

        features().updaterResult(getIntent())

        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC)

        homeAudio=features().createAudio()

        homeAudio.setVolume(getSharedPreferences(PREFS,MODE_PRIVATE).getInt("home_ambient_volume",55))

        sounds=android.media.SoundPool.Builder().setMaxStreams(1).setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()).build()

        val files = intArrayOf(resources.getIdentifier("move","raw",packageName), resources.getIdentifier("confirm","raw",packageName), resources.getIdentifier("back","raw",packageName))

        for (i in files.indices)cues[i]=sounds.load(this,files[i],1)

        sounds.setOnLoadCompleteListener { _, sampleId, status ->
            if(status!=0)android.util.Log.w("PostlainAudio","UI sample load failed: "+sampleId)
        }

        getWindow().addOnFrameMetricsAvailableListener({ _,metrics,_ ->
            var duration: Long =metrics.getMetric(FrameMetrics.TOTAL_DURATION)

            frames[frameCount++ % frames.size]=duration

            if(::corePro.isInitialized)corePro.recordFrame(duration)

            val deadline: Long = if (android.os.Build.VERSION.SDK_INT>=31) metrics.getMetric(FrameMetrics.DEADLINE) else 0L

            if(deadline>0 && duration>deadline)lateFrames++

        },handler)

        immersive()
 installAssets()
 scanApps()
 loadSelectedApps()
 if(getPreferences(MODE_PRIVATE).getBoolean("phone_mode",false)){phoneMode(true)
features().updaterInit()
}else showWelcome()

    }


    // Original synthesized startup signature. No copyrighted console audio is used.
fun playStartupSound(): Unit {
        // Original stereo boot chime with warm chord, stereo air and decaying tail.
        Thread({
            val rate = 32000
            val frameSamples = Math.round(rate * 1.45f)

            var pcm: ShortArray =ShortArray(frameSamples * 2)

            for (i in 0 until frameSamples) {
                var t: Double =(i).toDouble()/rate

                var env: Double =Math.min(1.0,t*17)*Math.exp(-2.7*t)

                var chord: Double =Math.sin(2*Math.PI*146.83*t)*.36
                    +Math.sin(2*Math.PI*220*t)*.33
                    +Math.sin(2*Math.PI*293.66*t)*.23
                    +Math.sin(2*Math.PI*440*t)*.09

                var shine: Double =Math.sin(2*Math.PI*(650+180*t)*t)*.07*Math.exp(-8*t)

                pcm[2*i] = ((chord+shine)*env*10500).toInt().toShort()

                pcm[2*i+1] = ((chord+shine*.8+Math.sin(2*Math.PI*329.63*t+.3)*.09)*env*9500).toInt().toShort()

            }
            var track: AudioTrack? = null

            try{
                track=AudioTrack.Builder().setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setBufferSizeInBytes(pcm.size*2).setTransferMode(AudioTrack.MODE_STATIC).build()

                track?.write(pcm,0,pcm.size)

                track?.play()
Thread.sleep(1540)

            }catch (ignored: Exception){}finally{
                if(track!=null)try{track?.release()
}catch (ignored: Exception){}
            }
        },"POSTLAIN-Boot-Chime").start()

    }
fun showWelcome(): Unit {
        features().showWelcome(handler,
            getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("startup_sound",true),
            Runnable { playStartupSound() },
            {
                buildConsole()

                showTab(corePro.lastConsoleTab())

                if(::storeInstall.isInitialized)storeInstall.afterConsoleReady()

                shell.setAlpha(1f)

                header.setAlpha(0f)
header.setTranslationY(-uy(30).toFloat())
header.animate().alpha(1f).translationY(0f).setStartDelay(480).setDuration(650).start()

                stage.animate().cancel()
stage.setAlpha(0f)
stage.setTranslationY(uy(22).toFloat())
stage.animate().alpha(1f).translationY(0f).setStartDelay(550).setDuration(850).start()

                handler.postDelayed({
                    if(isFinishing()||isDestroyed())return@postDelayed

                    features().storageFirstRun()

                    features().updaterInit()

                },1700)

                homeFooter.setAlpha(0f)
homeFooter.animate().alpha(1f).setStartDelay(1150).setDuration(400).start()

            },java.util.function.Function<String, String> { L(it) })

    }
inner class SegmentedSpinner : View(this@ConsoleHost) {
var p: Paint = Paint(3)
var angle: Float = 0f
var running: Boolean = true
init {
setAlpha(0f)
post(object : Runnable {
 override fun run() { if (!running) return
  angle += 7f
  invalidate()
  postDelayed(this, 16)
 }
})
}
protected override fun onDraw(c: Canvas): Unit {super.onDraw(c)
val x = width / 2f
 val y = height / 2f
 val r = dp(11f).toFloat()
p.setStyle(Paint.Style.STROKE)
p.setStrokeWidth(dp(2f).toFloat())
p.setStrokeCap(Paint.Cap.ROUND)

            for (i in 0 until 8) { p.setColor(Color.argb(55+i*22,150,198,244))
c.drawArc(x-r,y-r,x+r,y+r,(angle+i*45).toFloat(),24f,false,p)
}}
}
lateinit var shell: FrameLayout
lateinit var mainBackground: CoreFeaturePort.Background
lateinit var tabTransition: ConsoleTabTransition
lateinit var header: View
lateinit var homeFooter: View
var quickReturn: View? = null
fun buildConsole(): Unit {
        shell=FrameLayout(this)

        shell.setBackgroundColor(Color.BLACK)

        mainBackground=features().createBackground(v3MotionEnabled())

        mainBackground.setSceneAnimated(v3MotionEnabled()&&"HOME".equals(tab))

        shell.addView(mainBackground.view(),FrameLayout.LayoutParams(-1,-1))

        tabTransition=ConsoleTabTransition({ palette, phase, energy -> mainBackground.setEnvironment(palette,phase,energy) },uy(14).toFloat())

        stage=FrameLayout(this)

        shell.addView(stage,FrameLayout.LayoutParams(-1,-1))

        var bar: FrameLayout = FrameLayout(this)

        bar.setBackground(GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x8f07101d.toInt(),0x2007101d,0x0007101d)))

        var logo: ImageView = ImageView(this)

        logo.setImageResource(getResources().getIdentifier("postlain_master","drawable",getPackageName()))

        logo.setScaleType(ImageView.ScaleType.FIT_CENTER)

        val brand = FrameLayout.LayoutParams(ux(92f),uy(84f),Gravity.LEFT or Gravity.CENTER_VERTICAL)

        brand.leftMargin=ux(45)

        bar.addView(logo,brand)

        var wordmark: TextView = cinematicText("POSTLAIN",24,false)
wordmark.setLetterSpacing(.25f)
wordmark.setTextColor(0xffc1ccdc.toInt())
val wp = FrameLayout.LayoutParams(ux(240f),-1,Gravity.LEFT)
wp.leftMargin=ux(151)
wordmark.setGravity(Gravity.CENTER_VERTICAL)
bar.addView(wordmark,wp)

        nav=LinearLayout(this)

        nav.setGravity(Gravity.CENTER)

        bar.addView(nav,FrameLayout.LayoutParams(-2,-1,Gravity.CENTER))

        var clock: TextClock = TextClock(this)

        clock.setTextColor(Color.WHITE)

        clock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(23).toFloat())

        clock.setFormat24Hour("HH:mm")

        clock.setFormat12Hour("h:mm")

        clock.setGravity(Gravity.CENTER_VERTICAL or Gravity.RIGHT)

        val c = FrameLayout.LayoutParams(ux(120f),-1,Gravity.RIGHT or Gravity.TOP)

        c.rightMargin=ux(44)

        bar.addView(clock,c)

        var hud: ConsoleStatusIcons = ConsoleStatusIcons(this)

        val hudPos = FrameLayout.LayoutParams(ux(210f),uy(67f),Gravity.RIGHT or Gravity.CENTER_VERTICAL)

        hudPos.rightMargin=ux(186)
bar.addView(hud,hudPos)

        var hints: TextView = cinematicText(PROMPT_DEFAULT,27,false)

        hints.setTextColor(0xffafc4d8.toInt())
hints.setGravity(Gravity.CENTER_VERTICAL)

        val hintPos = FrameLayout.LayoutParams(-1,uy(76f),Gravity.BOTTOM)

        hintPos.leftMargin=ux(92)
shell.addView(hints,hintPos)
homeFooter=hints

        header=bar

        shell.addView(bar,FrameLayout.LayoutParams(-1,uy(105),Gravity.TOP))

        overlayHost=FrameLayout(this)

        shell.addView(overlayHost,FrameLayout.LayoutParams(-1,-1))

        overlayHost.setVisibility(View.GONE)

        // Keep controller prompts above modal-style Hub overlays.
        homeFooter.bringToFront()

        setContentView(shell)

        immersive()

    }
fun buildNav() {
    nav.removeAllViews()
    val dimensions = resources.displayMetrics
    val navScale = dimensions.widthPixels.toDouble() / com.postlain.experience.ExperienceTokens.REFERENCE_WIDTH
    val verticalScale = dimensions.heightPixels.toDouble() / com.postlain.experience.ExperienceTokens.REFERENCE_HEIGHT
    for (section in com.postlain.platform.DesignContract.sections()) {
        val entry = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.VERTICAL
        }
        val padding = com.postlain.experience.ExperienceLayout.px(experienceConfig.navPadding.toDouble(), navScale)
        entry.setPadding(padding, 0, padding, 0)
        val key = "nav." + section.lowercase(Locale.ROOT)
        val name = cinematicText(L(key), experienceConfig.navTextSize.toFloat(), section == tab)
        name.maxLines = 2
        name.setSingleLine(false)
        name.setTextColor(if (section == tab) Color.WHITE else 0xffa5b2c4.toInt())
        name.letterSpacing = .10f
        name.gravity = Gravity.CENTER
        entry.addView(name, LinearLayout.LayoutParams(-2, 0, 1f))
        val underline = View(this)
        underline.setBackgroundColor(if (section == tab) 0xffb1d6ff.toInt() else Color.TRANSPARENT)
        val line = LinearLayout.LayoutParams(
            com.postlain.experience.ExperienceLayout.px(experienceConfig.navUnderlineWidth.toDouble(), navScale),
            com.postlain.experience.ExperienceLayout.px(experienceConfig.navUnderlineHeight.toDouble(), verticalScale))
        line.bottomMargin = dp(6f)
        entry.addView(underline, line)
        entry.isFocusable = true
        entry.isClickable = true
        entry.contentDescription = L(key)
        entry.setOnFocusChangeListener { _, focused ->
            if (focused) cue(0)
            entry.animate().alpha(if (focused || section == tab) 1f else .75f)
                .setDuration(130).start()
        }
        entry.setOnClickListener { cue(1); showTab(section) }
        nav.addView(entry, LinearLayout.LayoutParams(-2, -1))
    }
}
override fun v3MotionEnabled(): Boolean {
        return !"battery".equals(deviceProfile()) && prism.snapshot().motion && firmware.animationsEnabled()
                && !getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("reduce_motion",false)
                && getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("background_motion",true)

    }
override fun v3Glass(high: Int, low: Int, border: Int, corner: Int): GradientDrawable {
        var d: GradientDrawable = GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(prism.snapshot().resolveLegacyColor(high),prism.snapshot().resolveLegacyColor(low)))

        d.setCornerRadius(dp(corner.toFloat()).toFloat())

        if(border!=0)d.setStroke(dp(1f),border)

        return d

    }
fun v3GlassBackdrop(scene: FrameLayout, dark: Boolean) {
    val glass = features().createGlass(if (dark) 0xff080d18.toInt() else 0xff0c1726.toInt(), v3MotionEnabled())
    scene.addView(glass, FrameLayout.LayoutParams(-1, -1))
}

/** Rectangular console actions and accessible focus feedback. */
override fun v3Action(label: String, filled: Boolean): TextView {
    val button = text(label, 13f, if (filled) 0xff101923.toInt() else 0xffe2ebf6.toInt(), true)
    button.gravity = Gravity.CENTER
    button.letterSpacing = .035f
    button.isSingleLine = true
    button.ellipsize = android.text.TextUtils.TruncateAt.END
    button.setPadding(dp(12f), 0, dp(12f), 0)
    button.setAutoSizeTextTypeUniformWithConfiguration(dp(9f).coerceAtLeast(1),
        dp(13f).coerceAtLeast(2), 1, android.util.TypedValue.COMPLEX_UNIT_PX)
    val resting = if (filled) intArrayOf(0xfff0f4fb.toInt(), 0xffd9e6f4.toInt(), 0xfff8fbff.toInt())
        else intArrayOf(0x7a20354d, 0x66121e30, 0x557c91a8)
    button.background = v3Glass(resting[0], resting[1], resting[2], 8)
    button.isFocusable = true
    button.isClickable = true
    button.setOnFocusChangeListener { _, focused ->
        if (focused) cue(0)
        val highlight = if (focused) intArrayOf(0xfff5f9ff.toInt(), 0xffddeaf6.toInt(), 0xffffffff.toInt())
            else resting
        button.background = v3Glass(highlight[0], highlight[1], highlight[2], 8)
        button.setTextColor(if (focused || filled) 0xff101923.toInt() else 0xffe2ebf6.toInt())
        button.animate().cancel()
        button.animate().scaleX(if (focused) 1.035f else 1f).scaleY(if (focused) 1.035f else 1f)
            .setDuration(if (v3MotionEnabled()) 170 else 0).start()
    }
    return button
}

override fun consoleTab(label: String, active: Boolean): TextView {
    val text = cinematicText(label, 25f, active)
    text.gravity = Gravity.CENTER
    text.setTextColor(if (active) Color.WHITE else 0xff9fb3c9.toInt())
    text.letterSpacing = .09f
    text.background = v3Glass(0x00102030, 0x00102030, if (active) 0x00ffffff else 0, 2)
    text.isFocusable = true
    text.isClickable = true
    text.setOnFocusChangeListener { _, focused ->
        if (focused) cue(0)
        text.setTextColor(if (focused || active) Color.WHITE else 0xff9fb3c9.toInt())
        text.background = v3Glass(if (focused) 0x39334e69 else 0x00102030,
            if (focused) 0x15213348 else 0x00102030, 0, 4)
        text.animate().cancel()
        text.animate().alpha(if (focused || active) 1f else .78f)
            .scaleX(if (focused) 1.03f else 1f).scaleY(if (focused) 1.03f else 1f)
            .setDuration(if (v3MotionEnabled()) 140 else 0).start()
    }
    return text
}
override fun v3Toggle(body: LinearLayout, name: String, key: String, defaultValue: Boolean) {
    val control = Switch(this)
    control.text = name
    control.tag = name
    control.setTextColor(0xffedf5ff.toInt())
    control.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, ux(25f).coerceAtLeast(16).toFloat())
    control.setPaddingRelative(ux(17f), 0, ux(17f), 0)
    control.minimumHeight = Math.max(dp(48f), uy(72f))
    control.isChecked = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(key, defaultValue)
    control.setOnFocusChangeListener { view, focused -> styleSystemRow(view, focused) }
    styleSystemRow(control, false)
    body.addView(control, LinearLayout.LayoutParams(-1, -2))
    control.setOnCheckedChangeListener { _, enabled ->
        cue(1)
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(key, enabled).apply()
        if (key == "ui_sound" && ::homeAudio.isInitialized) homeAudio.setAmbient(enabled)
    }
}
override fun v3Option(body: LinearLayout, title: String, value: String, description: String, action: Runnable) {
    addSystemOption(body, title, value, description, action)
}
override fun addSystemOption(body: LinearLayout, title: String, value: String, description: String,
                             action: Runnable): TextView {
    val row = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(ux(17f), uy(7f), ux(17f), uy(7f))
        minimumHeight = Math.max(dp(48f), uy(72f))
        tag = title
        isFocusable = true
        isClickable = true
    }
    styleSystemRow(row, false)
    val copy = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val heading = cinematicText(title, 25f, false)
    heading.maxLines = 2
    copy.addView(heading, LinearLayout.LayoutParams(-1, -2))
    if (description.isNotEmpty()) {
        val detail = cinematicText(description, 17f, false)
        detail.setTextColor(0xffb9c8dc.toInt())
        copy.addView(detail, LinearLayout.LayoutParams(-1, -2))
    }
    row.addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
    val side = cinematicText(value, 21f, false)
    side.setTextColor(0xffb7d7ee.toInt())
    side.gravity = Gravity.END or Gravity.CENTER_VERTICAL
    side.maxWidth = ux(235f)
    side.setPaddingRelative(ux(12f), 0, 0, 0)
    row.addView(side, LinearLayout.LayoutParams(-2, -2))
    val layout = LinearLayout.LayoutParams(-1, -2)
    layout.bottomMargin = uy(3f)
    body.addView(row, layout)
    row.setOnClickListener { cue(1); action.run() }
    row.setOnFocusChangeListener { view, focused -> styleSystemRow(view, focused) }
    return side
}
private fun styleSystemRow(row: View, focused: Boolean) {
    if (focused) cue(0)
    row.background = v3Glass(if (focused) 0x3a7799b6 else 0x0c7699bb,
        0x061b2c43, if (focused) 0xffbedfff.toInt() else 0, 8)
}
override fun refreshSystemSetting(body: LinearLayout): Unit {
        val focused = body.findFocus()

        val tag = focused?.tag

        v3SystemRight(body,v3SystemCategory)

        restoreSystemFocus(tag)

    }
override fun rebuildSystemWithFocus(): Unit {
        val focused = currentFocus

        val tag = focused?.tag

        showTab("SYSTEM")

        restoreSystemFocus(tag)

    }
private fun restoreSystemFocus(tag: Any?): Unit {
        if(tag==null || !::stage.isInitialized)return

        val row = stage.findViewWithTag<View>(tag)

        if(row!=null)row.post({
            if(row.isAttachedToWindow && !row.isInTouchMode)row.requestFocus()

        })

    }
override fun backFromSystemDetail(): Unit {
        var section: String = systemSection

        systemSection = if (section == "CORE PRO+" || section == "GRAPHICS & ENGINE") "ADVANCED DIAGNOSTICS" else ""

        showTab("SYSTEM")

        restoreSystemFocus(systemDetailFocus.remove(section))

    }
val systemDetailFocus: MutableMap<String, Any> = HashMap()
var v3SystemCategory: String = "APPEARANCE"
fun stopGlassRecursive(view: View): Unit {
        if(features().stopGlass(view))return

        if(view is ViewGroup){
            var group: ViewGroup = (view as ViewGroup)

            for (i in 0 until (group.getChildCount()))stopGlassRecursive(group.getChildAt(i))

        }
    }
override fun showTab(name: String): Unit {
        if(::overlayHost.isInitialized && overlayHost.tag is Runnable)
            ((overlayHost.getTag() as Runnable)).run()

        firmware.activateIfIdle()

        diagnostics.tab(name)

        PostlainLogger.info("launcher","TAB_OPEN",name)

        homeCards.clear()

        if(!name.equals(tab))cue(1)

        if(quickOpen){
            stage.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS)

            nav.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS)

            overlayHost.removeAllViews()
quickReturn=null

        }
        if(!"SYSTEM".equals(name)){systemSection=""
systemDetailFocus.clear()
}
        tab=name
quickOpen=false
if(::corePro.isInitialized)corePro.recordView(name)
buildNav()

        if(::mainBackground.isInitialized)mainBackground.setSceneAnimated(v3MotionEnabled()&&"HOME".equals(name))

        features().updaterActivityState(false,false)

        if(homeFooter is TextView)((homeFooter as TextView)).setText(PROMPT_DEFAULT)

        if(::homeAudio.isInitialized)homeAudio.setAmbient(getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true))

        for (i in 0 until (stage.getChildCount()))stopGlassRecursive(stage.getChildAt(i))

        var changing: Boolean = ::tabTransition.isInitialized&&!tabTransition.isCurrent(name)

        // Keep HOME game artwork out of non-HOME environments. A HOME hero
        // supplies its own actual artwork after content is mounted.
        if(changing && !"HOME".equals(name)){
            mainBackground.clearArtwork()

        }
        stage.animate().cancel()

        stage.setAlpha(1f)

        stage.removeAllViews()

        stage.setPadding(0,0,0,0)

        if("HOME".equals(name))home()

        else if("LIBRARY".equals(name))library()

        else system()

        overlayHost.setVisibility(View.GONE)

        if(::tabTransition.isInitialized)tabTransition.enter(name,stage,v3MotionEnabled(),changing)

        else stage.setAlpha(1f)

    }
fun heroArtKey(): String {
        val a = selected ?: firstGame()

        return a?.activityInfo?.packageName ?: ""

    }
fun heroArtUri(): String {
        var key: String = heroArtKey()
if(key.isEmpty())return ""

        return getSharedPreferences(PREFS, MODE_PRIVATE).getString("hero_art_" + key, "") ?: ""

    }
override fun chooseHeroArtwork(): Unit {
        if (heroArtKey().isEmpty()) {
 showInfo("CHOOSE A GAME", "Add a game to your library first, then assign its own artwork.")
 return
}
        var pick: Intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
pick.setType("image/*")

        pick.addCategory(Intent.CATEGORY_OPENABLE)

        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)

        startActivityForResult(pick,REQUEST_HERO_ART)

    }
override fun iconEdgeColor(icon: android.graphics.drawable.Drawable): Int {
        if(icon==null)return 0xff283b59.toInt()

        var bitmap: Bitmap = Bitmap.createBitmap(72,72,Bitmap.Config.ARGB_8888)

        var canvas: Canvas = Canvas(bitmap)
var previous: Rect = Rect(icon.getBounds())

        icon.setBounds(0,0,72,72)
icon.draw(canvas)
icon.setBounds(previous)

        val rgb = longArrayOf(0L, 0L, 0L)
var count: Int =0

        for (y in 0 until 72 step 2) for (x in 0 until 72 step 2) {
            if(x>=12&&x<60&&y>=12&&y<60)continue

            var color: Int =bitmap.getPixel(x,y)
if(Color.alpha(color)<220)continue

            rgb[0]+=Color.red(color)
rgb[1]+=Color.green(color)
rgb[2]+=Color.blue(color)
count++

        }
        bitmap.recycle()

        return if (count == 0) 0xff283b59.toInt() else Color.rgb((rgb[0]/count).toInt(), (rgb[1]/count).toInt(), (rgb[2]/count).toInt())

    }
fun ambientColor(icon: android.graphics.drawable.Drawable): Int {
        var sample: Int =iconEdgeColor(icon)

        return Color.rgb(Math.min(34,8+Color.red(sample)/12),
            Math.min(49,12+Color.green(sample)/10),
            Math.min(75,19+Color.blue(sample)/7))

    }
override fun adaptiveCard(icon: android.graphics.drawable.Drawable, focused: Boolean): GradientDrawable {
        var edge: Int =iconEdgeColor(icon)

        var end: Int =Color.rgb((Color.red(edge)*3+100)/4,(Color.green(edge)*3+120)/4,(Color.blue(edge)*3+150)/4)

        var g: GradientDrawable = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,intArrayOf(edge,edge,end))

        g.setCornerRadius(ux(22f).toFloat())
g.setStroke(Math.max(1,ux(1f)),if (focused) 0xffe5f2ff.toInt() else 0x33ffffff)

        return g

    }

    // Full-HD design coordinates, scaled to the actual viewport.
override fun ux(x: Int): Int = ux(x.toFloat())
override fun ux(x: Float): Int {return Math.round(getResources().getDisplayMetrics().widthPixels*x/1920f)
}
override fun uy(y: Int): Int = uy(y.toFloat())
override fun uy(y: Float): Int {return Math.round(getResources().getDisplayMetrics().heightPixels*y/1080f)
}
override fun cinematicText(content: String, designSize: Int, medium: Boolean): TextView = cinematicText(content, designSize.toFloat(), medium)
override fun cinematicText(content: String, designSize: Float, medium: Boolean): TextView {
        var v: TextView = text(content,12f,Color.WHITE,false)

        var factor: Float =Math.min(getResources().getDisplayMetrics().widthPixels/1920f,
            getResources().getDisplayMetrics().heightPixels/1080f)

        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.max(1f,designSize*factor))

        var rtl: Boolean = ::lingua.isInitialized&&lingua.runtime().isRtl()

        // System font fallback handles complex scripts; do not force a Latin-only theme face.
        val themed = if (medium) prism.snapshot().mediumFontFamily else prism.snapshot().lightFontFamily

        v.setTypeface(Typeface.create(if (rtl) "sans-serif" else themed, Typeface.NORMAL))

        v.setTextLocale(java.util.Locale.forLanguageTag(linguaLocaleTag()))

        v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG)

        v.setLayoutDirection(if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR)

        v.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY)

        v.setSingleLine(true)
v.setEllipsize(android.text.TextUtils.TruncateAt.END)

        return v

    }
abstract fun home(): Unit
val images: android.util.LruCache<String,Bitmap> = object : android.util.LruCache<String,Bitmap>(16*1024*1024) {
        override fun sizeOf(key: String, image: Bitmap): Int = image.allocationByteCount
    }
val artworkWorker: java.util.concurrent.ExecutorService = java.util.concurrent.Executors.newFixedThreadPool(2)
abstract override fun loadHomeArtwork(target: ImageView, previous: ImageView, source: String): Unit
abstract override fun loadCover(target: ImageView, source: String, width: Int, fade: Boolean): Unit
protected override fun onPause(): Unit {if(::mainBackground.isInitialized)mainBackground.setSceneAnimated(false)
if(::corePro.isInitialized)corePro.background()
features().updaterForeground(false)
firmware.pause()
diagnostics.pause()
if(::storeInstall.isInitialized)storeInstall.onPause()
if(::homeAudio.isInitialized)homeAudio.setAmbient(false)
super.onPause()
}
protected override fun onNewIntent(i: Intent): Unit {
        super.onNewIntent(i)
setIntent(i)
features().updaterResult(i)

    }
public override fun onConfigurationChanged(configuration: android.content.res.Configuration): Unit {
        super.onConfigurationChanged(configuration)

        if(::lingua.isInitialized){lingua.syncPlatformLocale(false)
lingua.refreshSystemLocale()
}
    }
protected override fun onResume(): Unit {super.onResume()
if(::lingua.isInitialized)lingua.refreshModuleCatalogs()
applySignedTheme()
applySignedExperience()
features().storageResume()
PostlainLogger.syncPublic()
applyDeviceConfiguration()
if(::lingua.isInitialized)lingua.refreshSystemLocale()
if(::mainBackground.isInitialized)mainBackground.setSceneAnimated(v3MotionEnabled()&&"HOME".equals(tab))
if(::corePro.isInitialized)corePro.foreground()
features().updaterForeground(true)
firmware.start()
diagnostics.resume()
if(::storeInstall.isInitialized)storeInstall.onResume()
if(::homeAudio.isInitialized&&::stage.isInitialized&&getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true))homeAudio.setAmbient(true)
features().updaterCheck(false)
}
protected override fun onDestroy(): Unit {
        features().stopModuleObserving()

        if(::corePro.isInitialized)corePro.stop()

        if(::lingua.isInitialized)lingua.shutdown()

        diagnostics.shutdown()

        firmware.shutdown()

        features().updaterStop()

        if(::storeInstall.isInitialized)storeInstall.dispose()

        if(::homeAudio.isInitialized)homeAudio.close()

        features().cancelWelcome()

        if(::tabTransition.isInitialized)tabTransition.cancel()

        handler.removeCallbacksAndMessages(null)

        if(::sounds.isInitialized)sounds.release()

        artworkWorker.shutdownNow()

        super.onDestroy()

    }
fun heroAction(label: String, primary: Boolean): TextView {
    val button = text(label, 12f, if (primary) Color.WHITE else TEXT, true)
    button.minimumHeight = dp(34f)
    button.gravity = Gravity.CENTER
    button.setPadding(dp(20f), 0, dp(20f), 0)
    val normal = if (primary) Color.rgb(35, 105, 170) else 0xB51A2635.toInt()
    val stroke = if (primary) Color.rgb(135, 194, 242) else Color.rgb(104, 125, 151)
    button.background = shape(normal, stroke, 4f)
    button.isFocusable = true
    button.isClickable = true
    button.setOnFocusChangeListener { _, focused ->
        button.animate().scaleX(if (focused) 1.045f else 1f)
            .scaleY(if (focused) 1.045f else 1f).setDuration(130).start()
        button.background = shape(if (focused) Color.rgb(43, 119, 188) else normal,
            if (focused) Color.WHITE else stroke, 4f)
    }
    return button
}
abstract override fun showHomeOptions(game: ResolveInfo): Unit
abstract override fun openHomeOverlay(): Unit
abstract override fun closeHomeOverlay(): Unit
abstract override fun homeSheet(title: String, w: Int): LinearLayout
abstract override fun homeAction(parent: LinearLayout, title: String, subtitle: String, action: Runnable): Unit
abstract override fun showGameDetails(game: ResolveInfo): Unit
abstract fun dismissGameHubDrawer(): Boolean
abstract fun isGameHubShowing(): Boolean
override fun launch(a: ResolveInfo): Unit {
        features().updaterActivityState(false,true)

        try{var i: Intent = Intent(Intent.ACTION_MAIN)
i.addCategory(Intent.CATEGORY_LAUNCHER)
i.setClassName(a.activityInfo.packageName,a.activityInfo.name)
i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
cue(1)
startActivity(i)
getPreferences(MODE_PRIVATE).edit().putLong("played_"+a.activityInfo.packageName,System.currentTimeMillis()).apply()
}catch (unavailable: Exception){Toast.makeText(this,"Game unavailable",Toast.LENGTH_SHORT).show()
scanApps()
loadSelectedApps()
showTab("HOME")
}
    }
lateinit var sounds: android.media.SoundPool
lateinit var homeAudio: CoreFeaturePort.Audio
val cues: IntArray = IntArray(3)
var lastMove: Long = 0L
override fun cue(index: Int): Unit {
        if(::homeAudio.isInitialized && getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true) && homeAudio.cue(index))return

        if(!::sounds.isInitialized || !getSharedPreferences(PREFS,MODE_PRIVATE).getBoolean("ui_sound",true))return

        var now: Long =android.os.SystemClock.uptimeMillis()

        if(index==0 && now-lastMove<90)return

        if(index==0)lastMove=now

        if(index<0||index>=cues.size||cues[index]==0)return

        sounds.play(cues[index],.60f,.60f,1,0,1f)

    }
var search: String = ""
abstract fun features(): CoreFeaturePort
abstract fun library(): Unit
fun startStoreInstall(packageName: String): Unit {if(::storeInstall.isInitialized)storeInstall.openStore(packageName)
}
protected override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Unit {
        super.onActivityResult(requestCode,resultCode,data)

        if(requestCode==REQUEST_HOME_ROLE_CORE) {
            if(::corePro.isInitialized)corePro.refreshNow()

            if("PERMISSIONS".equals(systemSection)&&::stage.isInitialized)showTab("SYSTEM")

            return

        }
        if(features().storageResult(requestCode,resultCode,data)){
            if(resultCode==RESULT_OK&&"SYSTEM".equals(tab))rebuildSystemWithFocus()

            return

        }
        if(requestCode==REQUEST_HERO_ART&&resultCode==RESULT_OK&&data!=null&&data.getData()!=null){
            val uri = data.data ?: return

            try{getContentResolver().takePersistableUriPermission(uri,data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
}catch (ignored: Exception){}
            var key: String = heroArtKey()

            if(!key.isEmpty())getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString("hero_art_"+key,uri.toString()).apply()

            showTab("HOME")
return

        }
    }
override fun phoneMode(phone: Boolean): Unit {
        getPreferences(MODE_PRIVATE).edit().putBoolean("phone_mode", phone).apply()

        if(phone&&::corePro.isInitialized)corePro.recordView("PHONE")

        features().updaterActivityState(false,false)

        requestedOrientation = if (phone) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        if (!phone) {buildConsole()
 showTab("HOME")
 return
}
        var page: LinearLayout = LinearLayout(this)

        page.setOrientation(LinearLayout.VERTICAL)

        page.setBackgroundColor(BG)

        page.setPadding(dp(16), dp(22), dp(16), dp(12))

        setContentView(page)

        settingRow(page, "KL7 Console", "Switch to landscape", Runnable { phoneMode(false) })
        var scroll: ScrollView = ScrollView(this)

        page.addView(scroll)

        var list: LinearLayout = LinearLayout(this)

        list.setOrientation(LinearLayout.VERTICAL)

        scroll.addView(list)

        for (app in apps) settingRow(list, app.loadLabel(getPackageManager()).toString(),
                app.activityInfo.packageName, Runnable { launch(app) })
    }
abstract fun system(): Unit
abstract override fun v3SystemRight(right: LinearLayout, category: String): Unit
val frames: LongArray = LongArray(1800)
var frameCount: Int = 0
var lateFrames: Int = 0
abstract override fun showTimings(): Unit
abstract override fun openSystemSection(section: String): Unit
abstract override fun systemDetail(): Unit
abstract override fun showScaleChoices(): Unit
abstract override fun settingRow(parent: LinearLayout, heading: String, detail: String, action: Runnable): Unit
override fun showInfo(title: String, message: String): Unit {
        var detail: TextView = cinematicText(message,25,false)

        detail.setTextColor(0xffd3e0ee.toInt())

        compactPanel(title,detail).show()

    }
open fun showMediaSources(): Unit = Unit
abstract fun systemPanel(): LinearLayout
override fun benchmark(privateDriver: Boolean) {
    if (probeRunning) return
    val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val surface = SurfaceView(this)
    body.addView(surface, LinearLayout.LayoutParams(-1, 0, 1f))
    val run = heroAction("Run at 960 × 540", true)
    val high = heroAction("Run at 1280 × 720", false)
    body.addView(run)
    body.addView(high)
    val dialog = panel(if (privateDriver) "Private PanVK" else "Stock Vulkan", body)
    val requestedWidth = intArrayOf(0)
    surface.holder.addCallback(object : android.view.SurfaceHolder.Callback {
        override fun surfaceCreated(holder: android.view.SurfaceHolder) = Unit
        override fun surfaceDestroyed(holder: android.view.SurfaceHolder) = Unit
        override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, w: Int, h: Int) {
            if (requestedWidth[0] == 0 || w != requestedWidth[0] || probeRunning) return
            requestedWidth[0] = 0
            probeRunning = true
            val target = holder.surface
            val dir = features().driverDirectory() ?: applicationInfo.nativeLibraryDir
            Thread({
                val result = try {
                    if (privateDriver) nativePanvkReport(dir, computePath, vertexPath, fragmentPath, target)
                    else nativeStockSurfaceReport(vertexPath, fragmentPath, target)
                } catch (error: Exception) {
                    PostlainLogger.error("gpu", "BENCHMARK_JNI_EXCEPTION", error)
                    error.javaClass.simpleName
                }
                PostlainLogger.captureReport("gpu",
                    if (privateDriver) "PANVK_BENCHMARK" else "STOCK_VULKAN_BENCHMARK", result)
                val report = (if (privateDriver) "Private PanVK" else "Stock Vulkan") +
                    " · " + w + " × " + h + "\n" + result
                runOnUiThread {
                    probeRunning = false
                    if (isDestroyed || isFinishing) return@runOnUiThread
                    dialog.dismiss()
                    val scroll = ScrollView(this@ConsoleHost)
                    val output = text(report, 12f, TEXT, false)
                    output.setTextIsSelectable(true)
                    scroll.addView(output)
                    val results = panel("Benchmark report", scroll)
                    output.setOnLongClickListener {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, report)
                        startActivity(Intent.createChooser(send, "Share report"))
                        true
                    }
                    results.show()
                }
            }, "Vulkan benchmark").start()
        }
    })
    run.setOnClickListener { requestedWidth[0] = 960; surface.holder.setFixedSize(960, 540) }
    high.setOnClickListener { requestedWidth[0] = 1280; surface.holder.setFixedSize(1280, 720) }
    dialog.show()
}
fun toggleQuick() {
    if (quickOpen) { closeHomeOverlay(); return }
    openHomeOverlay()
    val sheet = homeSheet("CONTROL CENTER", 1050)
    val audio = getSystemService(android.media.AudioManager::class.java)
    val volumeRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    sheet.addView(volumeRow, LinearLayout.LayoutParams(-1, uy(75f)))
    volumeRow.addView(cinematicText("VOLUME", 22f, false), LinearLayout.LayoutParams(ux(235f), -1))
    val volume = SeekBar(this)
    volume.max = audio?.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC) ?: 100
    volume.progress = audio?.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) ?: 0
    volumeRow.addView(volume, LinearLayout.LayoutParams(0, -1, 1f))
    volume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
            if (fromUser) audio?.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, value, 0)
        }
        override fun onStartTrackingTouch(bar: SeekBar) = Unit
        override fun onStopTrackingTouch(bar: SeekBar) = Unit
    })
    val brightnessRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    sheet.addView(brightnessRow, LinearLayout.LayoutParams(-1, uy(75f)))
    brightnessRow.addView(cinematicText("BRIGHTNESS", 22f, false), LinearLayout.LayoutParams(ux(235f), -1))
    val brightness = SeekBar(this)
    brightness.max = 100
    val current = window.attributes.screenBrightness
    brightness.progress = if (current < 0f) 65 else Math.round(current * 100)
    brightnessRow.addView(brightness, LinearLayout.LayoutParams(0, -1, 1f))
    brightness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
            if (!fromUser) return
            val params = window.attributes
            params.screenBrightness = Math.max(.05f, value / 100f)
            window.attributes = params
        }
        override fun onStartTrackingTouch(bar: SeekBar) = Unit
        override fun onStopTrackingTouch(bar: SeekBar) = Unit
    })
    val battery = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = battery?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = battery?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
    val controllers = InputDevice.getDeviceIds().count { id ->
        val device = InputDevice.getDevice(id)
        device != null && device.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD
    }
    val batteryLabel = if (level < 0) "--" else (level * 100 / scale.coerceAtLeast(1)).toString()
    val statusLabel = cinematicText("BATTERY  " + batteryLabel + "%     CONTROLLERS  " + controllers, 19f, false)
    statusLabel.setTextColor(0xffadc9e4.toInt())
    sheet.addView(statusLabel, LinearLayout.LayoutParams(-1, uy(51f)))
    homeAction(sheet, "▦  Library", "Manage installed games", Runnable {
        closeHomeOverlay()
        showTab("LIBRARY")
    })
    homeAction(sheet, "⚙  System", "Audio and controller settings", Runnable {
        closeHomeOverlay()
        showTab("SYSTEM")
    })
    homeAction(sheet, "▣  Phone mode", "Switch to portrait launcher", Runnable {
        closeHomeOverlay()
        phoneMode(true)
    })
    homeAction(sheet, "○  Back", "Return to the console", Runnable { closeHomeOverlay() })
    firstFocusable(sheet)?.requestFocus()
}
fun quickItem(parent: LinearLayout, label: String, action: Runnable): Unit {
        var item: TextView = cinematicText(label,28,false)

        item.setPadding(ux(23),0,ux(12),0)

        item.setBackground(v3Glass(0x224e6a84,0x1b14253b,0,11))

        val lp = LinearLayout.LayoutParams(-1,uy(86f))
lp.bottomMargin=uy(10)

        parent.addView(item,lp)
item.setFocusable(true)
item.setClickable(true)

        item.setOnClickListener({ v ->cue(1)
action.run()
})

        item.setOnFocusChangeListener({ v,focused ->
            if(focused)cue(0)

            item.setBackground(v3Glass(if (focused) 0x9d748eaa.toInt() else 0x224e6a84, 0x1b14253b,
                if (focused) 0xffc5e3ff.toInt() else 0, 11))

        })

    }
public override fun onKeyDown(key: Int, e: KeyEvent): Boolean {
        if(!::stage.isInitialized || getPreferences(MODE_PRIVATE).getBoolean("phone_mode",false))return super.onKeyDown(key,e)

        if((key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_ESCAPE||
                key==KeyEvent.KEYCODE_BUTTON_B)&&dismissGameHubDrawer())return true

        if(key==KeyEvent.KEYCODE_DPAD_UP&&quickOpen&&isGameHubShowing()&&
                getCurrentFocus()!=null&&"postlain-hub-header".equals(currentFocus?.tag)){
            closeHomeOverlay()
return true

        }
        if(key==KeyEvent.KEYCODE_ESCAPE){
            if(quickOpen){cue(2)
closeHomeOverlay()
return true
}
            if(!"HOME".equals(tab)){cue(2)
showTab("HOME")
return true
}
        }
        if(key==KeyEvent.KEYCODE_BUTTON_B || key==KeyEvent.KEYCODE_BACK)cue(2)

        if((key==KeyEvent.KEYCODE_BUTTON_B || key==KeyEvent.KEYCODE_BACK) && !quickOpen && "SYSTEM".equals(tab) && !systemSection.isEmpty()){backFromSystemDetail()
return true
}
        if(key==KeyEvent.KEYCODE_BUTTON_B && quickOpen){closeHomeOverlay()
return true
}
        if(key==KeyEvent.KEYCODE_BUTTON_START||key==KeyEvent.KEYCODE_MENU||key==KeyEvent.KEYCODE_BUTTON_MODE||key==KeyEvent.KEYCODE_SETTINGS){toggleQuick()
return true
}
        if(key==KeyEvent.KEYCODE_BACK){if(quickOpen){closeHomeOverlay()
return true
}
            if(!"HOME".equals(tab)){showTab("HOME")
return true
}}
        if(key==KeyEvent.KEYCODE_BUTTON_A||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_DPAD_CENTER){return super.onKeyDown(key,e)
}
        if(key==KeyEvent.KEYCODE_BUTTON_B){if(!"HOME".equals(tab)){showTab("HOME")
return true
}
            return super.onKeyDown(key,e)
}
        if(key==KeyEvent.KEYCODE_BUTTON_X){if(selected!=null&&"HOME".equals(tab)){showHomeOptions(selected!!)
return true
}
            if(selected!=null&&"LIBRARY".equals(tab)){showGameDetails(selected!!)
return true
}}
        if(key==KeyEvent.KEYCODE_BUTTON_Y){if(selected!=null&&("HOME".equals(tab)||"LIBRARY".equals(tab))){showGameDetails(selected!!)
return true
}
            toggleQuick()
return true
}
        if(key==KeyEvent.KEYCODE_DPAD_DOWN&&"HOME".equals(tab)&&!quickOpen&&homeCards.contains(getCurrentFocus())&&selected!=null){showGameDetails(selected!!)
return true
}
        if(key==KeyEvent.KEYCODE_BUTTON_L2||key==KeyEvent.KEYCODE_BUTTON_R2){
            if("HOME".equals(tab)&&!quickOpen){
                val i = homeCards.indexOf(currentFocus)
if (i>=0 && homeCards.isNotEmpty()) {
                    val jump = if (key==KeyEvent.KEYCODE_BUTTON_R2) 3 else -3
                    homeCards[(i+jump).coerceIn(0,homeCards.lastIndex)].requestFocus()
                }

                return true

            }
        }
        
        return super.onKeyDown(key,e)

    }
var heldDirection: Int = 0
var lastNavigation: Long = 0L
public override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return super.onGenericMotionEvent(event)

        var x: Float = event.getAxisValue(MotionEvent.AXIS_HAT_X)

        var y: Float = event.getAxisValue(MotionEvent.AXIS_HAT_Y)

        if (x == 0f && y == 0f) { x = event.getAxisValue(MotionEvent.AXIS_X)
 y = event.getAxisValue(MotionEvent.AXIS_Y)
 }
        if (Math.max(Math.abs(x), Math.abs(y)) < .55f) { heldDirection=0
 return true
 }
        val direction: Int = if (Math.abs(x)>Math.abs(y)) (if (x>0f) View.FOCUS_RIGHT else View.FOCUS_LEFT) else (if (y>0f) View.FOCUS_DOWN else View.FOCUS_UP)

        if (heldDirection!=direction || event.getEventTime()-lastNavigation>=180) {
            val focus: View? = currentFocus

            if(focus==null){
                var initial: View? = firstFocusable(stage)

                if(initial==null)initial=firstFocusable(nav)

                if(initial!=null){initial.requestFocus()
heldDirection=direction
lastNavigation=event.getEventTime()
return true
}
            }
            if(direction==View.FOCUS_DOWN&&"HOME".equals(tab)&&!quickOpen&&homeCards.contains(focus)&&selected!=null){showGameDetails(selected!!)
heldDirection=direction
lastNavigation=event.getEventTime()
return true
}
            if(direction==View.FOCUS_UP&&quickOpen&&isGameHubShowing()&&focus!=null&&
                    "postlain-hub-header".equals(focus.getTag())){
                closeHomeOverlay()
heldDirection=direction
lastNavigation=event.getEventTime()
return true

            }
            val next = focus?.focusSearch(direction)

            if(next!=null)next.requestFocus()

            heldDirection=direction

            lastNavigation=event.getEventTime()

        }
        return true

    }
override fun firstFocusable(view: View): View? {
        if(view.visibility!=View.VISIBLE||!view.isEnabled)return null

        if(view.isFocusable())return view

        if(view is ViewGroup){
            var group: ViewGroup = (view as ViewGroup)

            for (i in 0 until (group.getChildCount())){
                val candidate = firstFocusable(group.getChildAt(i))

                if(candidate!=null)return candidate

            }
        }
        return null

    }
public override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        diagnostics.touch(event)

        return super.dispatchTouchEvent(event)

    }
public override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        diagnostics.key(event)

        // Full-canvas runtime Hub owns controller input. Do not let L1/R1
        // navigate away or B dispatch to the HOME tab while the Hub is open.
        if(::overlayHost.isInitialized&&overlayHost.getVisibility()==View.VISIBLE&&
            overlayHost.getTag() is Runnable){
            var code: Int =event.getKeyCode()

            if(code==KeyEvent.KEYCODE_BACK||code==KeyEvent.KEYCODE_BUTTON_B||
               code==KeyEvent.KEYCODE_ESCAPE){
                if(event.getAction()==KeyEvent.ACTION_UP)
                    ((overlayHost.getTag() as Runnable)).run()

                return true

            }
            if(code==KeyEvent.KEYCODE_BUTTON_A||
               code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER){
                val current: View? = currentFocus

                if(current!=null&&current.isEnabled()&&current.isClickable()){
                    if(event.getAction()==KeyEvent.ACTION_UP)current.performClick()

                    return true

                }
            }
            if(code==KeyEvent.KEYCODE_BUTTON_L1||code==KeyEvent.KEYCODE_BUTTON_R1)
                return true

        }
        if(features().handleWelcomeKey(event))return true

        if("SYSTEM".equals(tab)&&!quickOpen&&event.getKeyCode()==KeyEvent.KEYCODE_BUTTON_A
            &&!getPreferences(MODE_PRIVATE).getBoolean("phone_mode",false)){
            val current: View? = currentFocus

            if(current!=null&&current.isClickable()&&current.isEnabled()){
                if(event.getAction()==KeyEvent.ACTION_UP)current.performClick()

                return true

            }
        }
        if(event.getAction()==KeyEvent.ACTION_DOWN && !getPreferences(MODE_PRIVATE).getBoolean("phone_mode",false)){
            var key: Int =event.getKeyCode()

            if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT
                ||key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){
                if(::stage.isInitialized&&getCurrentFocus()==null){
                    var initial: View? = firstFocusable(stage)

                    if(initial==null)initial=firstFocusable(nav)

                    if(initial!=null){initial.requestFocus()
return true
}
                }
            }
            if(event.getRepeatCount()==0&&(key==KeyEvent.KEYCODE_BUTTON_L1||key==KeyEvent.KEYCODE_BUTTON_R1)){
                if(::corePro.isInitialized){
                    var next: String = corePro.navigateInput(
                        com.postlain.kl7gpusystem.corepro.CoreProInputContract.Source.CONTROLLER,
                        (if (key==KeyEvent.KEYCODE_BUTTON_R1) com.postlain.kl7gpusystem.corepro.CoreProInputContract.Action.NEXT_SECTION else com.postlain.kl7gpusystem.corepro.CoreProInputContract.Action.PREVIOUS_SECTION))

                    cue(1)
showTab(next)
return true

                }
            }
        }
        return super.dispatchKeyEvent(event)

    }



    /** GPU atmosphere uses the original AGSL scene and honors reduced motion. */
    class HomeAtmosphere(context: android.content.Context, var motion: Boolean) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val started = android.os.SystemClock.uptimeMillis()
        private val shader: android.graphics.RuntimeShader? =
            if (android.os.Build.VERSION.SDK_INT >= 33) try {
                android.graphics.RuntimeShader(
                    "uniform float2 resolution; uniform float time; " +
                    "half4 main(float2 frag){float2 p=frag/resolution; float x=p.x; float y=p.y; " +
                    "float3 col=float3(0.0); float a=0.0; " +
                    "for(int i=0;i<3;i++){float k=float(i); float edge=0.85+k*0.095-0.19*x+0.105*sin(x*4.5+k*0.8+time*0.13); " +
                    "float d=y-edge; float glow=exp(-abs(d)*65.0); float core=exp(-abs(d)*480.0); " +
                    "float sweep=0.35+0.65*pow(0.5+0.5*cos(x*7.0-time*0.25+k),4.0); " +
                    "float body=smoothstep(0.0,0.025,d)*(1.0-smoothstep(0.035,0.17,d)); " +
                    "float3 hue=mix(float3(0.28,0.48,0.95),float3(0.67,0.40,0.94),0.5+0.5*sin(x*4.0+k)); " +
                    "col+=hue*(glow*0.19+core*0.52*sweep+body*0.07); a+=glow*0.18+core*0.52*sweep+body*0.08;} " +
                    "return half4(half3(min(col,float3(1.0))),half(clamp(a,0.0,1.0))); }")
            } catch (_: RuntimeException) { null } else null

        override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
            super.onWindowFocusChanged(hasWindowFocus)
            if (hasWindowFocus) invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val effect = shader ?: return
            if (width == 0 || height == 0 || !canvas.isHardwareAccelerated) return
            effect.setFloatUniform("resolution", width.toFloat(), height.toFloat())
            effect.setFloatUniform("time", if (motion) (android.os.SystemClock.uptimeMillis()-started)/1000f else 0f)
            paint.shader = effect
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            if (motion && isShown && hasWindowFocus()) postInvalidateDelayed(33)
        }
    }

    // Android UI contract implementation; all mutable state stays in the concrete host.
override fun featureStage(): FrameLayout {return stage
}
override fun featureOverlayHost(): FrameLayout {return overlayHost
}
override fun featureExperienceConfig(): PostlainExperienceConfig {return experienceConfig
}
override fun featureHomeCards(): ArrayList<View> {return homeCards
}
override fun featureSelected(): ResolveInfo? {return selected
}
override fun featureSetSelected(value: ResolveInfo?): Unit {selected=value
}
override fun featureQuickOpen(): Boolean {return quickOpen
}
override fun featureSetQuickOpen(value: Boolean): Unit {quickOpen=value
}
override fun featureQuickReturn(): View? {return quickReturn
}
override fun featureSetQuickReturn(value: View?): Unit {quickReturn=value
}
override fun featureHomeFooter(): View {return homeFooter
}
override fun featureNav(): LinearLayout {return nav
}
override fun featureApps(): MutableList<ResolveInfo> {return apps
}
override fun featureSelectedPackages(): MutableSet<String> {return selectedPackages
}
override fun featureTab(): String {return tab
}
override fun featureFilter(): String {return filter
}
override fun featureSetFilter(value: String): Unit {filter=value
}
override fun featureSearch(): String {return search
}
override fun featureSetSearch(value: String): Unit {search=value
}
override fun featureSystemSection(): String {return systemSection
}
override fun featureSetSystemSection(value: String): Unit {systemSection=value
}
override fun featureV3SystemCategory(): String {return v3SystemCategory
}
override fun featureSetV3SystemCategory(value: String): Unit {v3SystemCategory=value
}
override fun featureSystemDetailFocus(): MutableMap<String,Any> {return systemDetailFocus
}
override fun featureFrameCount(): Int {return frameCount
}
override fun featureFrames(): LongArray {return frames
}
override fun featureLateFrames(): Int {return lateFrames
}
override fun featureImages(): android.util.LruCache<String,Bitmap> {return images
}
override fun featureArtworkWorker(): java.util.concurrent.ExecutorService {return artworkWorker
}
override fun featurePrefs(): String {return PREFS
}
override fun featureMuted(): Int {return MUTED
}
override fun featureTextColor(): Int {return TEXT
}
override fun featureBackgroundView(): View {return if (::mainBackground.isInitialized) mainBackground.view() else window.decorView
}
override fun featureDiagnosticsEnabled(): Boolean {return diagnostics.enabled()
}
override fun featureSetDiagnosticsEnabled(enabled: Boolean): Unit {diagnostics.setEnabled(enabled)
}
override fun featureDiagnosticsStatus(): String {return diagnostics.status()
}
override fun featureDiagnosticsDetail(): String {return diagnostics.detailStatus()
}
override fun featureDiagnosticsDeviceId(): String {return diagnostics.deviceId()
}
override fun featureDiagnosticsCheck(): Unit {diagnostics.checkNow()
}
override fun featureDiagnosticsManualReport(callback: java.util.function.Consumer<ReportResult>): Unit {
        diagnostics.manualReport(java.util.function.Consumer { result -> callback.accept(ReportResult.valueOf(result.name)) })
    }
override fun featureCorePermissionStatus(capability: String): String {
        return corePermissionStatus(com.postlain.kl7gpusystem.corepro.CoreProCapabilities.Key.valueOf(capability))

    }
companion object {
init  { System.loadLibrary("kl7probe")
 }
@JvmField val BG: Int = Color.rgb(3,6,12)
@JvmField val TEXT: Int = Color.rgb(242,246,252)
@JvmField val MUTED: Int = Color.rgb(151,164,183)
@JvmField val ACCENT: Int = Color.rgb(126,190,255)
val PREFS: String = "postlain_console"
val KEY_SELECTED_APPS: String = "selected_android_apps"
private val REQUEST_HOME_ROLE_CORE: Int = 4211
private val REQUEST_NOTIFICATION_CORE: Int = 4212
val PROMPT_DEFAULT: String = "✥  Navigate       ⓧ  Select       ◯  Back       □  Options       △  Details       L1 / R1  Tabs"
val REQUEST_HERO_ART: Int = 4103
}

}


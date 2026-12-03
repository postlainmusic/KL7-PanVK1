package com.postlain.launcher

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.text.InputFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.util.Log
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import android.widget.FrameLayout
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.abs

/** Android-only developer harness for the native reference Launcher.
 * Scoped activity discovery; not a registered HOME role or commercial shell. */
class MainActivity : Activity() {
    companion object { init { System.loadLibrary("postlain_android") } }
    private external fun nativeCreate(): Long
    private external fun nativeDestroy(handle: Long)
    private external fun nativeSetLibraryCount(handle: Long, count: Int): Int
    private external fun nativeTick(handle: Long, dt: Float): Int
    private external fun nativeInput(handle: Long, action: Int): Int
    private external fun nativeSnapshot(handle: Long): IntArray?

    private val controllerThread=HandlerThread("PostlainNativeController").apply {start()}
    private val controller=Handler(controllerThread.looper)
    // Only controllerThread accesses the C ABI session. Android Views never call native directly.
    private var nativeHandle=0L
    private var lastNativeTickNs=0L
    @Volatile private var nativeError=0
    private lateinit var overlay: LegacyConsoleOverlay
    private val sonic = PostlainSonicEngine()
    private val uiHandler = Handler(Looper.getMainLooper())
    private var polling = false
    @Volatile private var catalogReady = false
    private var scanGeneration = 0
    private val frameMetricsThread = HandlerThread("PostlainUiMetrics").apply { start() }
    @Volatile private var measuredUiFrameMs = 0f
    private val frameMetricsListener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
        val ns = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        if (ns > 0L && ns < 500_000_000L) {
            val ms = ns / 1_000_000f
            measuredUiFrameMs = if (measuredUiFrameMs <= 0f) ms else measuredUiFrameMs * .90f + ms * .10f
        }
    }
    @Volatile private var installedApps: List<LauncherItem> = emptyList()
    @Volatile private var allInstalledApps: List<LauncherItem> = emptyList()
    private var searchQuery = ""
    private var libraryFilter = "NAME"
    private var currentSnapshot: IntArray? = null
    @Volatile private var restoredMotionPreference = false
    private var lastAnalogMs = 0L
    private var touchX = 0f
    private var touchY = 0f
    private fun publishNativeState(handle:Long) {
        if(handle==0L)return
        var snap=nativeSnapshot(handle)
        if(!restoredMotionPreference && snap?.getOrNull(0)==1) {
            val enabled=getSharedPreferences("postlain_system",MODE_PRIVATE).getBoolean("reduce_motion",false)
            if(enabled) {
                // Restore only through the native SYSTEM preference contract, on the GL thread.
                nativeInput(handle,3) // HOME -> SYSTEM
                nativeInput(handle,5) // set reduced motion
                nativeInput(handle,6) // SYSTEM -> HOME
            }
            restoredMotionPreference=true
            snap=nativeSnapshot(handle)
        }
        val snapshot=snap
        val error=nativeError
        runOnUiThread {
            if(!polling || isFinishing || isDestroyed)return@runOnUiThread
            currentSnapshot=snapshot
            if(snapshot?.getOrNull(0)==3)
                getSharedPreferences("postlain_system",MODE_PRIVATE).edit()
                    .putBoolean("reduce_motion",snapshot.getOrNull(5)==1).apply()
            overlay.render(snapshot,error,installedApps,searchQuery,measuredUiFrameMs,
                android.os.Build.MODEL,getSharedPreferences("postlain_system",MODE_PRIVATE)
                    .getBoolean("navigation_audio",true))
        }
    }
    private val snapshotPoll = object : Runnable {
        override fun run() {
            if(!polling)return
            controller.post {
                val handle=nativeHandle
                if(handle!=0L){
                    val now=System.nanoTime()
                    val delta=if(lastNativeTickNs==0L)0f
                        else ((now-lastNativeTickNs)/1_000_000_000f).coerceIn(0f,1f)
                    lastNativeTickNs=now
                    nativeError=nativeTick(handle,delta)
                    publishNativeState(handle)
                }
            }
            uiHandler.postDelayed(this,125L)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        if(Build.VERSION.SDK_INT>=28) {
            val attributes=window.attributes
            attributes.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes=attributes
        }
        val root = FrameLayout(this)
        overlay = LegacyConsoleOverlay(this, { destination -> openTab(destination) }, { send(5) },
            { index -> launchAppAt(index) }, { index -> moveSelectionTo(index) },
            { index -> showHubAt(index) }, { send(6) },
            { PostlainUpdater.check(this, true) }, { showSearch() }, { exportDiagnosticReport() },
            { toggleNavigationAudio() }, { mode -> setLibraryFilter(mode) },
            { scanLaunchableApps() })
        overlay.root.setOnTouchListener { _, event -> handleTouch(event) }
        root.addView(overlay.root, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
    }
    override fun onResume() {
        super.onResume()
        polling=true
        controller.post {
            if(nativeHandle==0L){
                nativeHandle=nativeCreate()
                restoredMotionPreference=false
            }
            if(nativeHandle!=0L){
                if(catalogReady)nativeSetLibraryCount(nativeHandle,installedApps.size)
                lastNativeTickNs=System.nanoTime()
                publishNativeState(nativeHandle)
            }else nativeError=-1
        }
        window.addOnFrameMetricsAvailableListener(frameMetricsListener,Handler(frameMetricsThread.looper))
        uiHandler.post(snapshotPoll)
        scanLaunchableApps()
        PostlainUpdater.check(this,false)
    }
    override fun onPause() {
        polling=false
        scanGeneration++
        currentSnapshot=null
        uiHandler.removeCallbacks(snapshotPoll)
        window.removeOnFrameMetricsAvailableListener(frameMetricsListener)
        super.onPause()
    }
    override fun onDestroy() {
        // JNI destruction is ordered after every queued input on its owning native thread.
        polling=false
        uiHandler.removeCallbacks(snapshotPoll)
        controller.post {
            val handle=nativeHandle
            nativeHandle=0L
            if(handle!=0L)nativeDestroy(handle)
        }
        controllerThread.quitSafely()
        sonic.close()
        frameMetricsThread.quitSafely()
        super.onDestroy()
    }
    private fun sampleIconColor(icon:Drawable?):Int {
        if(icon==null)return Color.rgb(70,93,133)
        return try {
            val image=Bitmap.createBitmap(24,24,Bitmap.Config.ARGB_8888)
            val previous=Rect(icon.bounds)
            icon.setBounds(0,0,24,24)
            icon.draw(Canvas(image))
            icon.setBounds(previous)
            var red=0L;var green=0L;var blue=0L;var count=0
            for(y in 0 until 24)for(x in 0 until 24){
                if(x>4 && x<19 && y>4 && y<19)continue
                val px=image.getPixel(x,y)
                if(Color.alpha(px)<170)continue
                red+=Color.red(px);green+=Color.green(px);blue+=Color.blue(px);count++
            }
            if(count<8)for(y in 6..17)for(x in 6..17){
                val px=image.getPixel(x,y)
                if(Color.alpha(px)<170)continue
                red+=Color.red(px);green+=Color.green(px);blue+=Color.blue(px);count++
            }
            image.recycle()
            if(count==0)Color.rgb(70,93,133)
            else Color.rgb((red/count).toInt(),(green/count).toInt(),(blue/count).toInt())
        }catch(e:Exception){Color.rgb(70,93,133)}
    }
    private fun selectedApps():List<LauncherItem> {
        val items=allInstalledApps.filter {
            searchQuery.isBlank() || it.label.contains(searchQuery,true) ||
                it.packageId.contains(searchQuery,true)
        }
        if(libraryFilter!="RECENT")return items
        val prefs=getSharedPreferences("postlain_recent",MODE_PRIVATE)
        return items.sortedWith(compareByDescending<LauncherItem> {
            prefs.getLong("played_"+it.packageId+"/"+it.activityName,0L)
        }.thenBy {it.label.lowercase(java.util.Locale.ROOT)})
    }
    private fun setLibraryFilter(mode:String) {
        if(mode!="NAME" && mode!="RECENT")return
        libraryFilter=mode
        val filtered=selectedApps()
        if(filtered.size==installedApps.size &&
            filtered.indices.all {filtered[it]===installedApps[it]})return
        installedApps=filtered
        controller.post {
            val handle=nativeHandle
            if(handle!=0L) {
                nativeSetLibraryCount(handle,filtered.size)
                publishNativeState(handle)
            }
        }
    }
    private fun scanLaunchableApps() {
        val generation=++scanGeneration
        val known=allInstalledApps.associateBy { it.packageId+"/"+it.activityName }
        Thread {
            val apps = try {
                val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                packageManager.queryIntentActivities(query, 0).mapNotNull { result ->
                    val info = result.activityInfo ?: return@mapNotNull null
                    if (!info.exported || info.packageName == packageName) return@mapNotNull null
                    val name = result.loadLabel(packageManager)?.toString()?.trim().orEmpty()
                    if(name.isEmpty())null else {
                        val old=known[info.packageName+"/"+info.name]
                        if(old!=null && old.label==name)old else {
                            val icon=runCatching { result.loadIcon(packageManager) }.getOrNull()
                            LauncherItem(name,info.packageName,info.name,icon,sampleIconColor(icon))
                        }
                    }
                }.distinctBy { it.packageId + "/" + it.activityName }
                    .sortedWith(compareBy({ it.label.lowercase() }, { it.packageId }))
            } catch (error: RuntimeException) {
                Log.w("PostlainNative", "Launcher app discovery unavailable", error)
                emptyList()
            }
            runOnUiThread {
                if(isFinishing || isDestroyed || !polling || generation!=scanGeneration)
                    return@runOnUiThread
                val unchanged=apps.size==allInstalledApps.size &&
                    apps.indices.all { apps[it]===allInstalledApps[it] }
                if(!unchanged)allInstalledApps=apps
                val newVisible=selectedApps()
                if(!catalogReady || newVisible.size!=installedApps.size ||
                    newVisible.indices.any {newVisible[it]!==installedApps[it]})installedApps=newVisible
                catalogReady=true
                controller.post {
                    val handle=nativeHandle
                    if(handle!=0L) {
                        nativeSetLibraryCount(handle,installedApps.size)
                        publishNativeState(handle)
                    }
                }

            }
        }.start()
    }
    private fun soundCue(action:Int) {
        if(getSharedPreferences("postlain_system",MODE_PRIVATE)
                .getBoolean("navigation_audio",true))sonic.cue(action)
    }
    private fun toggleNavigationAudio() {
        val p=getSharedPreferences("postlain_system",MODE_PRIVATE)
        val enabled=!p.getBoolean("navigation_audio",true)
        p.edit().putBoolean("navigation_audio",enabled).apply()
        if(enabled)sonic.cue(5)
        overlay.root.invalidate()
    }
    private fun exportDiagnosticReport() {
        val report = buildString {
            appendLine("POSTLAIN / LOCAL DIAGNOSTIC REPORT")
            appendLine("Build: "+BuildConfig.VERSION_NAME+" ("+BuildConfig.VERSION_CODE+")")
            appendLine("Source: "+BuildConfig.POSTLAIN_SOURCE_SHA)
            appendLine("Device: "+android.os.Build.MANUFACTURER+" / "+android.os.Build.MODEL)
            appendLine("Android SDK: "+android.os.Build.VERSION.SDK_INT)
            appendLine("Visible renderer: Android View, original console design")
            appendLine("Native reference renderer: GLES2 (on-demand, hidden)")
            appendLine("Average UI frame duration: "+String.format(java.util.Locale.US,
                "%.2f ms",measuredUiFrameMs))
            appendLine("Last renderer error code: "+nativeError)
            appendLine("Visible launchable apps: "+installedApps.size)
            appendLine("Reduced motion: "+(currentSnapshot?.getOrNull(5)==1))
            appendLine("No credentials, app inventory or personal file paths are included.")
        }
        val intent=Intent(Intent.ACTION_SEND).apply {
            type="text/plain"
            putExtra(Intent.EXTRA_TEXT,report)
        }
        startActivity(Intent.createChooser(intent,"Share POSTLAIN diagnostics"))
    }
    private fun showSearch() {
        if(isFinishing||isDestroyed)return
        val dp=resources.displayMetrics.density
        val box=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding((24*dp).toInt(),(24*dp).toInt(),(24*dp).toInt(),(20*dp).toInt())
            background=GradientDrawable().apply {
                setColor(Color.rgb(16,26,45));cornerRadius=18f*dp
                setStroke((1*dp).toInt(),Color.rgb(124,157,201))
            }
        }
        val label=TextView(this).apply {
            text="POSTLAIN  /  SEARCH LIBRARY"
            textSize=15f;setTextColor(Color.rgb(212,225,246))
        }
        box.addView(label)
        val input=EditText(this).apply {
            setSingleLine(true)
            hint="Search installed applications"
            setText(searchQuery)
            filters=arrayOf(InputFilter.LengthFilter(60))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(143,165,193))
            textSize=18f
            setPadding(0,(18*dp).toInt(),0,(15*dp).toInt())
        }
        box.addView(input)
        val actions=TextView(this).apply {
            text="SEARCH  →";gravity=android.view.Gravity.END
            setTextColor(Color.rgb(226,234,248))
            textSize=18f
            setPadding(0,(15*dp).toInt(),0,0)
        }
        box.addView(actions)
        val dialog=Dialog(this)
        dialog.setContentView(box)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        dialog.window?.setLayout(
            minOf(resources.displayMetrics.widthPixels-(30*dp).toInt(),(650*dp).toInt()),-2)
        fun apply(){
            searchQuery=input.text.toString().trim()
            installedApps=selectedApps()
            controller.post {
                val handle=nativeHandle
                if(handle!=0L){
                    nativeSetLibraryCount(handle,installedApps.size)
                    publishNativeState(handle)
                }
            }
            dialog.dismiss()
            openTab(2)
        }
        actions.setOnClickListener { apply() }
        input.setOnEditorActionListener { _,_,_->apply();true}
        input.requestFocus()
    }
    private fun launchAppAt(index: Int) {
        val app = installedApps.getOrNull(index) ?: return
        try {
            soundCue(5)
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(app.packageId, app.activityName))
            getSharedPreferences("postlain_recent",MODE_PRIVATE).edit()
                .putLong("played_"+app.packageId+"/"+app.activityName,
                    System.currentTimeMillis()).apply()
        } catch (error: RuntimeException) {
            Log.w("PostlainNative", "Selected application could not be launched", error)
            Toast.makeText(this, "Unable to open the selected app", Toast.LENGTH_SHORT).show()
        }
    }
    private fun openTab(target: Int) {
        soundCue(2)
        controller.post {
            val handle = nativeHandle
            val snap = if (handle != 0L) nativeSnapshot(handle) else null
            if(snap!=null && snap[0]!=0) {
                if(snap.getOrNull(6)==1)nativeInput(handle,6) // leave native Hub first
                when(target){
                    1 -> nativeInput(handle,6)
                    2 -> when(snap[0]){1->nativeInput(handle,4);3->nativeInput(handle,3)}
                    3 -> when(snap[0]){1->nativeInput(handle,3);2->nativeInput(handle,4)}
                }
                publishNativeState(handle)
            }
        }
    }
    private fun moveSelectionTo(index:Int) {
        controller.post {
            val handle=nativeHandle
            if(handle==0L)return@post
            val snap=nativeSnapshot(handle)?:return@post
            if(snap[0]!=1 && snap[0]!=2)return@post
            val count=snap.getOrNull(4)?:0
            if(count<=0)return@post
            val current=snap.getOrNull(2)?:0
            val wanted=index.coerceIn(0,count-1)
            val action=if(wanted>=current)2 else 1
            repeat(kotlin.math.abs(wanted-current)){nativeInput(handle,action)}
            publishNativeState(handle)
        }
    }
    private fun showHubAt(index:Int) {
        controller.post {
            val handle=nativeHandle
            if(handle==0L)return@post
            val snap=nativeSnapshot(handle)?:return@post
            if((snap[0]!=1 && snap[0]!=2) || (snap.getOrNull(4)?:0)<=0)return@post
            val current=snap.getOrNull(2)?:0
            val target=index.coerceIn(0,(snap[4]-1).coerceAtLeast(0))
            repeat(kotlin.math.abs(target-current)) {
                nativeInput(handle,if(target>current)2 else 1)
            }
            nativeInput(handle,5) // same native preview flag for both HOME and LIBRARY
            publishNativeState(handle)
        }
    }
    private fun send(action: Int) {
        soundCue(action)
        val state=currentSnapshot
        val libraryRow = state?.getOrNull(0)==2 && state.getOrNull(6)!=1 &&
            (action==3||action==4)
        controller.post {
            val handle=nativeHandle
            if(handle!=0L){
                if(libraryRow)repeat(7){nativeInput(handle,if(action==3)1 else 2)}
                else nativeInput(handle,action)
                publishNativeState(handle)
            }
        }
    }
    private fun sendSteps(action:Int,count:Int) {
        soundCue(action)
        controller.post {
            val handle=nativeHandle
            if(handle==0L)return@post
            repeat(count.coerceIn(1,10)){nativeInput(handle,action)}
            publishNativeState(handle)
        }
    }
    private fun handleTouch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {touchX = e.x; touchY = e.y; return true}
            MotionEvent.ACTION_UP -> {
                val dx = e.x - touchX; val dy = e.y - touchY
                val threshold = 42f * resources.displayMetrics.density
                if (abs(dx) < threshold && abs(dy) < threshold) send(5)
                else if (abs(dx) >= abs(dy)) send(if (dx < 0) 2 else 1)
                else send(if (dy < 0) 3 else 4)
                return true
            }
        }
        return true
    }
    override fun onGenericMotionEvent(event:MotionEvent):Boolean {
        if((event.source and InputDevice.SOURCE_JOYSTICK)==InputDevice.SOURCE_JOYSTICK &&
            event.action==MotionEvent.ACTION_MOVE){
            val now=android.os.SystemClock.uptimeMillis()
            if(now-lastAnalogMs<135L)return true
            val hx=event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val hy=event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            val x=if(abs(hx)>.3f)hx else event.getAxisValue(MotionEvent.AXIS_X)
            val y=if(abs(hy)>.3f)hy else event.getAxisValue(MotionEvent.AXIS_Y)
            if(abs(x)>.55f || abs(y)>.55f){
                lastAnalogMs=now
                send(if(abs(x)>abs(y)) {if(x>0)2 else 1} else {if(y>0)4 else 3})
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // The native Controller owns navigation; Android view focus must not swallow D-Pad keys.
        val controlled = event.keyCode in intArrayOf(
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
            KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_PAGE_DOWN)
        if (controlled) {
            if (event.action == KeyEvent.ACTION_DOWN) return onKeyDown(event.keyCode,event)
            if (event.action == KeyEvent.ACTION_UP) return true
        }
        return super.dispatchKeyEvent(event)
    }
    override fun onKeyDown(code: Int, event: KeyEvent?): Boolean {
        if(code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_BACK) {
            if(overlay.handleBack()) return true
        }
        if((code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_BUTTON_X) &&
            currentSnapshot?.getOrNull(0) == 1) {
            showHubAt(currentSnapshot?.getOrNull(2)?:0)
            return true
        }
        when(code){
            KeyEvent.KEYCODE_BUTTON_L1,KeyEvent.KEYCODE_PAGE_UP -> {
                sendSteps(1,5);return true
            }
            KeyEvent.KEYCODE_BUTTON_R1,KeyEvent.KEYCODE_PAGE_DOWN -> {
                sendSteps(2,5);return true
            }
            KeyEvent.KEYCODE_BUTTON_L2 -> {sendSteps(1,10);return true}
            KeyEvent.KEYCODE_BUTTON_R2 -> {sendSteps(2,10);return true}
            KeyEvent.KEYCODE_BUTTON_X -> {showHubAt(currentSnapshot?.getOrNull(2)?:0);return true}
            KeyEvent.KEYCODE_BUTTON_Y -> {showSearch();return true}
        }
        val snapshot = currentSnapshot
        if (snapshot != null && snapshot.size >= 7 && ((snapshot[0] == 2 && snapshot[6] == 1) || snapshot[0] == 1) &&
            code in intArrayOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER)) {
            launchAppAt(snapshot[2]); return true
        }
        val action = when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> 1
            KeyEvent.KEYCODE_DPAD_RIGHT -> 2
            KeyEvent.KEYCODE_DPAD_UP -> 3
            KeyEvent.KEYCODE_DPAD_DOWN -> 4
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> 5
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> 6
            else -> 0
        }
        if (action != 0) {send(action); return true}
        return super.onKeyDown(code, event)
    }
}

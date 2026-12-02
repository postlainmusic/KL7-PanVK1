package com.postlain.kl7gpusystem

import android.content.SharedPreferences
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.app.ActivityManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.ArrayDeque
import java.util.Arrays
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * In-app, owner-approved diagnostics. No Android-wide automation or arbitrary code.
 * Device credentials are install-scoped and never enter repository files or logcat.
 */
class DiagnosticsAgent {
private lateinit var host: ConsoleHost
private val ui: Handler = Handler(Looper.getMainLooper())
private val io: ExecutorService = Executors.newSingleThreadExecutor()
private val busy: AtomicBoolean = AtomicBoolean(false)
private val events: ArrayDeque<JSONObject> = ArrayDeque<>()
private val poller: Runnable = this::poll
@Volatile private var status: String = "NOT CHECKED"
@Volatile private var lastFailure: String = ""
@Volatile private var gatewayStatus: String = ""
@Volatile private var lastSuccessfulCheck: String = "NEVER"
@Volatile private var pairingIssue: Int = 0
@Volatile private var running: Boolean = false
private lateinit var deviceId: String
private lateinit var deviceSecret: String
private lateinit var focusListener: ViewTreeObserver.OnGlobalFocusChangeListener
private lateinit var previousCrashHandler: Thread.UncaughtExceptionHandler
constructor(activity: ConsoleHost) {host=activity
}
public fun enabled(): Boolean {return prefs().getBoolean("enabled",false)
}
private fun prefs(): SharedPreferences {return host.getSharedPreferences(PREF,0)
}
public fun status(): String {
        if(!enabled())return "Off"

        if("NOT CHECKED".equals(status)||"DISABLED".equals(status))return "Connecting…"

        if("APPROVED".equals(status))return "Connected"

        if("PENDING".equals(status))return "Awaiting approval"

        return status

    }
public fun detailStatus(): String {
        if(!enabled())return "Remote diagnostics off; local logs stay active. "+PostlainLogger.location()

        return "Logs: "+PostlainLogger.location()+"\n"+
                (if ((pairingIssue>0) "GitHub pairing #"+pairingIssue+"\n" else "")+)
                "Last successful check: "+lastSuccessfulCheck+
                ("PENDING".equals(status)?"\nThe project owner must approve pairing.":"")+
                (lastFailure.isEmpty()?"":"\n"+lastFailure)+
                (gatewayStatus.isEmpty()?"":"\n"+gatewayStatus)

    }
public fun deviceId(): String {return (if (deviceId==null) "Not initialized" else deviceId)
}
fun install(): Unit {
        pairingIssue=prefs().getInt("pairing_issue",0)

        lastFailure=prefs().getString("last_failure","")

        lastSuccessfulCheck=prefs().getString("last_success","NEVER")

        deviceId=prefs().getString("device_id","")

        deviceSecret=prefs().getString("device_secret","")

        if(deviceId.isEmpty()||deviceSecret.length()!=64){
            deviceId=UUID.randomUUID().toString()

            var bytes: ByteArray =ByteArray(32)
SecureRandom().nextBytes(bytes)

            var sb: StringBuilder = StringBuilder()

            for (b in bytes)sb.append(String.format(java.util.Locale.ROOT,"%02x",b&255))

            deviceSecret=sb.toString()

            prefs().edit().putString("device_id",deviceId).putString("device_secret",deviceSecret).apply()

        }
        final Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler()

        previousCrashHandler=previous

        Thread.setDefaultUncaughtExceptionHandler({ thread,exception ->
            if(enabled())try{
                var crash: JSONObject = JSONObject()

                crash.put("kind","crash")

                crash.put("summary",exception.javaClass.simpleName)

                var stack: JSONArray = JSONArray()

                var frames: Array<StackTraceElement> = exception.getStackTrace()

                for (i in 0 until (Math.min(12,frames.length)))
                    stack.put(frames[i].getClassName()+"."+frames[i].getMethodName()+":"+frames[i].getLineNumber())

                var detail: JSONObject = JSONObject()
detail.put("stack",stack)

                crash.put("detail",detail)

                prefs().edit().putString("pending_crash",crash.toString()).commit()

            }catch (ignored: Exception){}
            if(previous!=null)previous.uncaughtException(thread,exception)

            else android.os.Process.killProcess(android.os.Process.myPid())

        })

    }
fun resume(): Unit {
        if(!enabled())return

        running=true

        if(focusListener==null){
            focusListener=(oldView,newView)->event("focus",className(newView))

            try{host.getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener(focusListener)
}catch (ignored: Exception){}
        }
        ui.removeCallbacks(poller)
ui.postDelayed(poller,3500)

    }
fun pause(): Unit {running=false
ui.removeCallbacks(poller)
}
fun shutdown(): Unit {
        pause()

        if(focusListener!=null){
            try{host.getWindow().getDecorView().getViewTreeObserver().removeOnGlobalFocusChangeListener(focusListener)
}catch (ignored: Exception){}
        }
        if(Thread.getDefaultUncaughtExceptionHandler()!=previousCrashHandler)
            Thread.setDefaultUncaughtExceptionHandler(previousCrashHandler)

        io.shutdownNow()

    }
public fun setEnabled(value: Boolean): Unit {
        prefs().edit().putBoolean("enabled",value).apply()

        if(value){resume()
checkNow()
}else{pause()
status="DISABLED"
}
    }
private fun event(kind: String, value: String): Unit {
        if(!enabled())return

        try{
            var e: JSONObject = JSONObject().put("t",SystemClock.uptimeMillis()).put("type",kind).put("value",value)

            synchronized(events){if(events.size()>=60)events.removeFirst()
events.addLast(e)
}
        }catch (ignored: Exception){}
    }
fun tab(tab: String): Unit {event("tab",tab)
}
fun key(e: KeyEvent): Unit {
        if(e.getAction()!=KeyEvent.ACTION_DOWN||e.getRepeatCount()!=0)return

        // Keycode only: never record typed characters, IME data or input field contents.
        event("key",String.valueOf(e.getKeyCode()))

    }
fun touch(e: MotionEvent): Unit {
        if(e.getActionMasked()!=MotionEvent.ACTION_UP)return

        var w: Int =Math.max(1,host.getResources().getDisplayMetrics().widthPixels)

        var h: Int =Math.max(1,host.getResources().getDisplayMetrics().heightPixels)

        var x: Int =(int)(100*e.getX()/w),y=(int)(100*e.getY()/h)

        event("touch",Math.max(0,Math.min(100,x))+","+Math.max(0,Math.min(100,y)))

    }
private fun className(v: View): String {
        if(v==null)return "none"

        var name: String = v.javaClass.simpleName

        return name.length()>55?name.substring(0,55):name

    }
public fun checkNow(): Unit {
        if(!enabled()||!running)return

        ui.removeCallbacks(poller)

        ui.post(poller)

    }
private fun recordSuccess(): Unit {
        lastFailure=""
gatewayStatus="Gateway reachable"

        lastSuccessfulCheck=java.text.DateFormat.getDateTimeInstance().format(java.util.Date())

        prefs().edit().putInt("pairing_issue",pairingIssue).putString("last_success",lastSuccessfulCheck).remove("last_failure").apply()

    }
private fun poll(): Unit {
        if(!running||!enabled())return

        if(!busy.compareAndSet(false,true)){ui.postDelayed(poller,30000)
return
}
        io.execute({
            try{
                if(!enabled()||!running)return

                if(!prefs().getBoolean("enrolled",false)){
                    var request: JSONObject = JSONObject().put("id",deviceId).put("secret",deviceSecret)
                        .put("build",host.features().updaterVersion()+" / "+host.features().updaterCode()).put("platform","android")

                    var reply: JSONObject = call("POST","/v1/enroll",request,false)

                    pairingIssue=reply.optInt("issue",0)

                    prefs().edit().putBoolean("enrolled",true).apply()

                    status=reply.optString("status","PENDING").toUpperCase(java.util.Locale.ROOT)

                    recordSuccess()

                }else{
                    var answer: JSONObject = call("GET","/v1/commands",null,true)

                    status=answer.optString("status","UNKNOWN").toUpperCase(java.util.Locale.ROOT)

                    pairingIssue=answer.optInt("issue",pairingIssue)

                    recordSuccess()

                    if(!"APPROVED".equals(status)||!enabled()||!running)return

                    uploadQueuedLogs()

                    var waiting: String = prefs().getString("pending_result","")

                    var completedIssue: Int =0

                    if(!waiting.isEmpty()){
                        var result: JSONObject = JSONObject(waiting)

                        completedIssue=result.optInt("issue")

                        call("POST","/v1/result",result,true)

                        prefs().edit().remove("pending_result").apply()

                    }
                    var crash: String = prefs().getString("pending_crash","")

                    if(!crash.isEmpty()){
                        call("POST","/v1/report",JSONObject(crash),true)

                        prefs().edit().remove("pending_crash").apply()

                    }
                    var commands: JSONArray = answer.optJSONArray("commands")

                    if(commands!=null&&commands.length()>0){
                        var cmd: JSONObject = commands.getJSONObject(0)

                        var issue: Int =cmd.optInt("issue")

                        if(issue>0 && issue!=completedIssue && issue!=prefs().getInt("executing_issue",0)){
                            prefs().edit().putInt("executing_issue",issue).apply()

                            ui.post({if(enabled()&&running)execute(cmd)
else prefs().edit().remove("executing_issue").apply()
})

                        }
                    }
                }
            }catch (ex: Exception){
                var reason: String = String.valueOf(ex.getMessage())

                if(reason.startsWith("HTTP_401_")){prefs().edit().putBoolean("enrolled",false).apply()
status="Pairing required"
}
                else if(reason.startsWith("HTTP_503_github_http_"))status="GitHub API rejected request"

                else if(reason.startsWith("HTTP_503_github_credentials_missing"))status="GitHub credentials missing"

                else if(reason.startsWith("HTTP_409_"))status="Device slot occupied"

                else if(reason.startsWith("HTTP_403_"))status="Approval required"

                else if(ex is java.net.UnknownHostException)status="DNS lookup failed"

                else if(ex is javax.net.ssl.SSLException)status="Secure connection failed"

                else if(ex is java.net.SocketTimeoutException)status="Connection timed out"

                else if(reason.startsWith("HTTP_"))status="Gateway rejected request"

                else status="Connection failed"

                lastFailure=reason.matches("HTTP_[0-9]{3}_[a-zA-Z0-9_-]{1,64}")?reason.replace('_',' '):ex.javaClass.simpleName

                prefs().edit().putString("last_failure",lastFailure).apply()

                gatewayStatus=""

                try{
                    var health: JSONObject = call("GET","/health",null,false)

                    gatewayStatus=health.optBoolean("githubConfigured")&&health.optBoolean("storageConfigured")
                        ?"Gateway reachable · pairing/API failed":"Gateway configuration incomplete"

                }catch (ignored: Exception){gatewayStatus="Gateway health check failed"
}
                android.util.Log.w("POSTLAIN_DIAG","Network diagnostics failed: "+(reason.startsWith("HTTP_")?reason:ex.javaClass.simpleName))

                if(!reason.startsWith("HTTP_403_pending_approval"))
                    PostlainLogger.warn("diagnostics","GATEWAY_CHECK_FAILED",
                        reason.startsWith("HTTP_")?reason:ex.javaClass.simpleName)

            }finally{
                busy.set(false)

                if(running){ui.removeCallbacks(poller)
ui.postDelayed(poller,30000)
}
            }
        })

    }


    /** Relay only sanitized, private, acknowledged error batches to GitHub. */private fun uploadQueuedLogs(): Unit {
        var batch: JSONArray = PostlainLogger.pendingBatch(16)

        if(batch.length()==0)return

        try{
            var detail: JSONObject = JSONObject()
                .put("source","POSTLAIN local persistent journal")
                .put("app_version",host.features().updaterVersion())
                .put("app_build",host.features().updaterCode())
                .put("events",batch)

            var report: JSONObject = JSONObject().put("kind","warning")
                .put("summary","Automatic POSTLAIN runtime/launcher error batch: "+
                    batch.length()+" event(s)")
                .put("detail",detail)

            var response: JSONObject = call("POST","/v1/report",report,true)

            if("stored".equals(response.optString("status")))
                PostlainLogger.acknowledge(batch)

            // "throttled" is NOT an acknowledgement. Keep the on-disk queue.
        }catch (failure: Exception){
            android.util.Log.w("POSTLAIN_DIAG","Diagnostic batch retry: "+
                failure.javaClass.simpleName)

        }
    }
private fun call(method: String, path: String, body: JSONObject, authorized: Boolean): JSONObject {
        var c: HttpURLConnection = (URL(ENDPOINT+path) as HttpURLConnection).openConnection()

        try{
        c.setRequestMethod(method)
c.setConnectTimeout(10000)
c.setReadTimeout(15000)

        c.setInstanceFollowRedirects(false)

        c.setUseCaches(false)

        c.setRequestProperty("User-Agent","POSTLAIN-Android/Diagnostics-v1")

        c.setRequestProperty("Accept","application/json")

        if(authorized){
            c.setRequestProperty("X-Postlain-Device",deviceId)

            c.setRequestProperty("Authorization","Bearer "+deviceSecret)

        }
        if(body!=null){
            c.setDoOutput(true)
c.setRequestProperty("Content-Type","application/json; charset=utf-8")

            var data: ByteArray =body.toString().getBytes(StandardCharsets.UTF_8)

            c.setFixedLengthStreamingMode(data.length)

            try { val out = c.getOutputStream()
 out.write(data)
}
        }
        var status: Int =c.getResponseCode()

        try { val input = (if (status>=400) c.getErrorStream() else c.getInputStream())
 
            var bytes: ByteArrayOutputStream = ByteArrayOutputStream()

            if(input!=null){var buf: ByteArray =ByteArray(4096)

var n: Int = 0
while((n=input.read(buf))!=-1){if(bytes.size()+n>65536)throw IllegalStateException("response_too_big")
bytes.write(buf,0,n)
}}
            var payload: String = bytes.toString(StandardCharsets.UTF_8.name())

            if(status<200||status>=300){
                var code: String = "unavailable"

                try{var candidate: String = JSONObject(payload).optString("error","unavailable")
if(candidate.matches("[a-zA-Z0-9_-]{1,64}"))code=candidate
}catch (ignored: org.json.JSONException){}
                throw IllegalStateException("HTTP_"+status+"_"+code)

            }
            return JSONObject(payload)

        }
        }finally{c.disconnect()
}
    }
private fun timeline(): JSONArray {
        var a: JSONArray = JSONArray()

        synchronized(events){for (item in events)a.put(item)
}
        return a

    }
private fun performance(): JSONObject {
        var n: Int =Math.min(host.frameCount,host.frames.length)

        var values: LongArray =Arrays.copyOf(host.frames,n)

        Arrays.sort(values)

        var rt: Runtime = Runtime.getRuntime()

        var out: JSONObject = JSONObject()

        out.put("frames",n)

        out.put("p95_ms",n>0?Math.round(values[Math.max(0,(Math.ceil(n*.95)).toInt()-1)]/100000d)/10d:-1)

        out.put("late_frames",host.lateFrames)

        out.put("java_heap_mb",Math.round((rt.totalMemory()-rt.freeMemory())/1048576d))

        out.put("uptime_ms",SystemClock.uptimeMillis())

        return out

    }
private fun snapshot(): JSONObject {
        var result: JSONObject = JSONObject()

        result.put("tab",host.tab)

        result.put("ota",host.features().updaterState())

        result.put("firmware_generation",host.firmware.generation())

        result.put("firmware_status",host.firmware.state())

        result.put("focus",className(host.getCurrentFocus()))

        var elements: JSONArray = JSONArray()
var total: IntArray ={0},offscreen={0},zero={0}

        var root: View = host.stage

        if(root!=null){
            var origin: IntArray =IntArray(2)
root.getLocationOnScreen(origin)

            visit(root,elements,total,offscreen,zero,0,root.getWidth(),root.getHeight(),origin)

        }
        result.put("nodes",total[0])
result.put("offscreen",offscreen[0])
result.put("zero_size",zero[0])
result.put("elements",elements)

        result.put("performance",performance())
result.put("events",timeline())

        return result

    }
private fun visit(view: View, out: JSONArray, total: IntArray, offscreen: IntArray, zero: IntArray, depth: Int, width: Int, height: Int, origin: IntArray): Unit {
        if(depth>10||total[0]>=350||view.getVisibility()!=View.VISIBLE)return

        total[0]++

        var xy: IntArray =IntArray(2)
view.getLocationOnScreen(xy)

        var x: Int =xy[0]-origin[0],y=xy[1]-origin[1],w=view.getWidth(),h=view.getHeight()

        if(w<=0||h<=0)zero[0]++

        if(x+w<0||y+h<0||x>width||y>height)offscreen[0]++

        if(out.length()<110){
            var entry: JSONObject = JSONObject().put("class",className(view)).put("x",x).put("y",y).put("w",w).put("h",h).put("focused",view.isFocused())

            if(view.getId()!=View.NO_ID){
                try{entry.put("id",host.getResources().getResourceEntryName(view.getId()))
}catch (ignored: Exception){}
            }
            out.put(entry)

        }
        if(view is ViewGroup){
            var group: ViewGroup = (view as ViewGroup)

            for (i in 0 until (group.getChildCount()))visit(group.getChildAt(i),out,total,offscreen,zero,depth+1,width,height,origin)

        }
    }
private fun execute(cmd: JSONObject): Unit {
        val var issue: Int =cmd.optInt("issue")

        val var action: String = cmd.optString("action","")

        val var args: JSONObject = cmd.optJSONObject("args"(if ()==null) JSONObject() else cmd.optJSONObject("args"))

        try{
            event("remote",action)

            var summary: String = "Executed "+action

            switch(action){
                case "PING":break

                case "SNAPSHOT":break

                case "PERFORMANCE":break

                case "FOCUS":{
                    var view: View = host.getCurrentFocus()

                    if(view==null)throw IllegalStateException("no_focus")

                    summary="Focused view: "+className(view)
break

                }
                case "NAVIGATE":{
                    var tab: String = args.optString("tab","")

                    if(!validTab(tab))throw IllegalArgumentException("tab_not_allowed")

                    if(host.stage==null)throw IllegalStateException("stage_not_ready")

                    host.showTab(tab)
summary="Navigated to "+tab
break

                }
                case "KEY":{
                    var key: String = args.optString("key","")

                    var code: Int =keyCode(key)

                    if(code<0)throw IllegalArgumentException("key_not_allowed")

                    host.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,code))

                    host.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP,code))

                    summary="Dispatched "+key
break

                }
                case "SCENARIO":{
                    var name: String = args.optString("name","")

                    var tab: String = scenarioTab(name)

                    if(tab==null)throw IllegalArgumentException("scenario_not_allowed")

                    if(host.stage==null)throw IllegalStateException("stage_not_ready")

                    host.showTab(tab)
summary="Scenario "+name+" opened "+tab
break

                }
                default:throw IllegalArgumentException("action_not_allowed")

            }
            val var text: String = summary

            ui.postDelayed({ finish(issue,action,"passed",text,null),action.equals("NAVIGATE")||action.equals("SCENARIO")?450:40) }
        }catch (failure: Exception){
            finish(issue,action,"failed",failure.javaClass.simpleName+": "+failure.getMessage(),null)

        }
    }
private fun finish(issue: Int, action: String, state: String, summary: String, extra: JSONObject): Unit {
        try{
            var detail: JSONObject = snapshot()

            if(extra!=null)detail.put("extra",extra)

            var result: JSONObject = JSONObject().put("issue",issue).put("action",action).put("status",state)
                .put("summary",summary).put("detail",detail)

            prefs().edit().putString("pending_result",result.toString()).putInt("executing_issue",0).apply()

            if(running){ui.removeCallbacks(poller)
ui.post(poller)
}
        }catch (ex: Exception){
            prefs().edit().putInt("executing_issue",0).apply()

        }
    }
enum class ReportResult {
SENT, PAIRING_REQUIRED, THROTTLED, FAILED
}
fun manualReport(completed: java.util.function.Consumer<ReportResult>): Unit {
        if(!enabled()||!prefs().getBoolean("enrolled",false)){
            completed.accept(ReportResult.PAIRING_REQUIRED)

            return

        }
        try{
            var detail: JSONObject = snapshot()

            detail.put("recent_errors",PostlainLogger.pendingBatch(12))

            var report: JSONObject = JSONObject().put("kind","manual")
                .put("summary","Manual POSTLAIN diagnostics snapshot and journal")
                .put("detail",detail)

            io.execute({
                ReportResult outcome

                try{
                    if(!enabled()){ui.post({ completed.accept(ReportResult.PAIRING_REQUIRED)) }return
}
                    var response: String = call("POST","/v1/report",report,true).optString("status")

                    if("stored".equals(response))outcome=ReportResult.SENT

                    else if("throttled".equals(response))outcome=ReportResult.THROTTLED

                    else outcome=ReportResult.FAILED

                }catch (failure: Exception){
                    outcome="HTTP_403_pending_approval".equals(failure.getMessage())
                        ?ReportResult.PAIRING_REQUIRED:ReportResult.FAILED

                }
                var result: ReportResult = outcome

                ui.post({ completed.accept(result)) }
            })

        }catch (failure: Exception){completed.accept(ReportResult.FAILED)
}
    }
companion object {
private val ENDPOINT: String = "https://postlain-diagnostics.postlain-music.workers.dev"
private val PREF: String = "postlain_diag"
@JvmStatic private fun validTab(tab: String): Boolean {
        return "HOME".equals(tab)||"CINEMA".equals(tab)||"LIBRARY".equals(tab)||"SYSTEM".equals(tab)

    }
@JvmStatic private fun scenarioTab(name: String): String {
        if("HOME_NAV".equals(name))return "HOME"

        if("CINEMA_OVERVIEW".equals(name))return "CINEMA"

        if("LIBRARY_GRID".equals(name))return "LIBRARY"

        if("SYSTEM_OVERVIEW".equals(name))return "SYSTEM"

        return null

    }
@JvmStatic private fun keyCode(key: String): Int {
        switch(key){
            case "UP":return KeyEvent.KEYCODE_DPAD_UP

            case "DOWN":return KeyEvent.KEYCODE_DPAD_DOWN

            case "LEFT":return KeyEvent.KEYCODE_DPAD_LEFT

            case "RIGHT":return KeyEvent.KEYCODE_DPAD_RIGHT

            case "SELECT":return KeyEvent.KEYCODE_DPAD_CENTER

            default:return -1

        }
    }
}

}


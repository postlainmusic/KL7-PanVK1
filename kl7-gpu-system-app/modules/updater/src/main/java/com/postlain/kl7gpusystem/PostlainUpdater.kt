package com.postlain.kl7gpusystem

import android.app.*
import java.io.*

import android.content.*;import android.content.pm.*;import android.net.Uri;import android.os.*;import android.provider.Settings;import android.widget.Toast;
import java.net.*;import java.security.*;import java.util.Locale;import java.util.concurrent.*;import java.util.regex.*;import org.json.*;
/** Signed GitHub Release updater. Downloaded APK stays in private scoped storage until confirmed installed. */
class PostlainUpdater private constructor() {
private class ReleaseStream(private val connection: HttpURLConnection) : FilterInputStream(connection.inputStream) {
    val size: Long = connection.contentLengthLong
    override fun close() { try { super.close() } finally { connection.disconnect() } }
}
companion object {
private val API: String = "https://postlain-continuum.postlain-music.workers.dev/v2/android/developer/release"
private val FALLBACK_API: String = "https://github.com/postlainmusic/KL7-PanVK1/releases/download/console-dev/latest.json"
private val CLOUDFLARE_APK: String = "https://postlain-continuum.postlain-music.workers.dev/v2/android/developer/"
private val CHECK_INTERVAL_MS: Long = 2L*60*1000
private val BACKOFF_MS: Long = 60L*1000
private val SAFE_RECHECK_MS: Long = 3000L
private val KEY_IGNORED: String = "ignored_version"
@Volatile private var activeUi: PostlainUpdateDialog? = null
@Volatile private var foreground: Boolean = false
@Volatile private var installRequested: Boolean = false
@Volatile private var manualRequested: Boolean = false
@Volatile private var inPlayback: Boolean = false
@Volatile private var outsideLauncher: Boolean = false
@Volatile private var ready: Boolean = false
private val LOOP: Runnable = object : Runnable {
    override fun run() {
        val activity = activeActivity ?: return
        if (foreground && enabled(activity)) {
            check(activity, false)
            PostlainModuleManager.check(activity, false)
            MAIN.postDelayed(this, CHECK_INTERVAL_MS)
        }
    }
}
private var activeActivity: Activity? = null
private val KEY_CHECKED_AT: String = "checked_at"
private val ORIGIN: String = "https://github.com/postlainmusic/KL7-PanVK1/releases/download/"
private val IO: ExecutorService = Executors.newSingleThreadExecutor()
private val MAIN: Handler = Handler(Looper.getMainLooper())
private val PREF: String = "postlain_ota"
@Volatile private var busy: Boolean = false
@JvmStatic private fun pref(c: Context): SharedPreferences {return c.getSharedPreferences(PREF,0)
}
@JvmStatic public fun state(c: Context): String {return pref(c).getString("state","IDLE") ?: "IDLE"
}
@JvmStatic public fun observeState(c: Context, listener: SharedPreferences.OnSharedPreferenceChangeListener): Unit {
  pref(c).registerOnSharedPreferenceChangeListener(listener)

 }
@JvmStatic public fun stopObservingState(c: Context, listener: SharedPreferences.OnSharedPreferenceChangeListener): Unit {
  pref(c).unregisterOnSharedPreferenceChangeListener(listener)

 }
@JvmStatic private fun stage(c: Context, stage: String): Unit {
  pref(c).edit().putString("state",stage).putLong("state_at",System.currentTimeMillis()).apply()

  android.util.Log.i("POSTLAIN_OTA","stage="+stage)

 }
@JvmStatic public fun code(c: Context): Int {try{return c.packageManager.getPackageInfo(c.packageName,0).longVersionCode.toInt()
}catch (ex: Exception){return 0
}}
@JvmStatic public fun version(c: Context): String {try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName ?: "unknown"
}catch (ex: Exception){return "unknown"
}}
@JvmStatic public fun enabled(c: Context): Boolean {return pref(c).getBoolean("enabled",true)
}
@JvmStatic public fun toggle(c: Context): Unit {
  val on = !enabled(c)
if(!on)manualRequested=false
pref(c).edit().putBoolean("enabled",on).putLong(KEY_CHECKED_AT,0L).apply()

  if(c is Activity){var a: Activity = (c as Activity)
if(on){foreground(a,true)
check(a,false)
}else{MAIN.removeCallbacks(LOOP)
if(activeUi!=null){activeUi?.dismiss()
activeUi=null
}}}
 }
@JvmStatic public fun cleanup(c: Context): Unit {var pending: Int =pref(c).getInt("pending",0)
val filename = pref(c).getString("file","") ?: ""

  if(pending>0&&code(c)>=pending){val folder = c.getExternalFilesDir("updates")
if(folder!=null&&!filename.isEmpty())File(folder,filename).delete()

   pref(c).edit().remove("pending").remove("file").apply()
}
 }
@JvmStatic public fun init(a: Activity): Unit {
  cleanup(a)
ready=true
activeActivity=a

  PostlainModuleBackgroundJob.schedule(a)

  if(enabled(a)){check(a,false)
PostlainModuleManager.check(a,false)
}
 }
@JvmStatic public fun foreground(a: Activity, value: Boolean): Unit {
  activeActivity=a
foreground=value

  if(value){
   PostlainUpdateRecovery.recoveredInForeground(a)

   outsideLauncher=false

   PostlainUpdateNotice.showPending(a)

   PostlainModuleManager.check(a,false)

   MAIN.removeCallbacks(LOOP)
MAIN.postDelayed(LOOP,10000)

   if(ready){resumePrepared(a)
check(a,false)
}
  }else MAIN.removeCallbacks(LOOP)

 }
@JvmStatic public fun activityState(a: Activity, playback: Boolean, leftLauncher: Boolean): Unit {
  activeActivity=a
inPlayback=playback
outsideLauncher=leftLauncher

  if(!playback&&!leftLauncher&&ready&&foreground){
    MAIN.postDelayed({if(!a.isDestroyed()&&foreground&&ready){
       PostlainUpdateNotice.showPending(a)
resumePrepared(a)
check(a,false)

       PostlainModuleManager.check(a,true)

      }},SAFE_RECHECK_MS)

  }
 }
@JvmStatic public fun stop(a: Activity): Unit {if(activeActivity==a){activeActivity=null
foreground=false
MAIN.removeCallbacks(LOOP)
activeUi=null
}}
@JvmStatic public fun isSafeForModuleActivation(): Boolean {
  val a = activeActivity

  return a!=null&&foreground&&ready&&!a.isDestroyed()&&!a.isFinishing()&&!inPlayback&&!outsideLauncher

 }
@JvmStatic private fun safe(a: Activity): Boolean {return (enabled(a)||manualRequested)&&foreground&&ready&&!a.isDestroyed()&&!a.isFinishing()&&!inPlayback&&!outsideLauncher
}
@JvmStatic private fun resumePrepared(a: Activity): Unit {
  if(!safe(a)||installRequested)return

  var pending: Int =pref(a).getInt("pending",0)

  if(pending<=code(a))return

  val name = pref(a).getString("file","") ?: ""

  if(!name.matches(Regex("postlain-[0-9]+[.]apk")))return

  val folder = a.getExternalFilesDir("updates")

  val apk = folder?.let { File(it, name) }

  if(apk==null||!apk.isFile()){
   pref(a).edit().remove("pending").remove("file").putLong(KEY_CHECKED_AT,0L).apply()

   stage(a,"UPDATE_AVAILABLE")
check(a,manualRequested)
return

  }
  installRequested=true

  IO.execute({
   try{
    verifySignedApk(a,apk,pending)

    MAIN.post({
     if(!safe(a)){installRequested=false
return@post
}
     if(activeUi?.isShowing() != true){
       activeUi=PostlainUpdateDialog.showAuto(a,code(a),pending,
         pref(a).getString("pending_version","Update") ?: "Update","Verified update ready",false)

     }
     activeUi?.verified()
      activeUi?.installing()
     stage(a,"INSTALL_REQUESTED")

     install(a,apk)

    })

   }catch (fail: Exception){
    installRequested=false

    pref(a).edit().remove("pending").remove("file").apply()

    MAIN.post { val dialog = activeUi
      if (dialog != null) dialog.error("Cached update verification failed", Runnable { dialog.dismiss(); activeUi = null; check(a, true) })
      else check(a, true)
    }

   }
  })

 }
@JvmStatic private fun applyWhenSafe(a: Activity, latest: Int, versionName: String, changelog: String, mandatory: Boolean, link: String, sha: String): Unit {
  if(!safe(a)){pref(a).edit().putLong(KEY_CHECKED_AT,0).apply()
return@post
}
  if(activeUi?.isShowing() == true)return@post

  val ui = PostlainUpdateDialog.showAuto(a,code(a),latest,versionName,changelog,mandatory)

  if(ui==null)return

  activeUi=ui

  download(a,latest,link,sha,ui)

 }
@JvmStatic private fun show(a: Activity, text: String): Unit {MAIN.post({if(!a.isDestroyed())Toast.makeText(a,text,Toast.LENGTH_LONG).show()
})
}
@JvmStatic private fun fetch(link: String): InputStream {
  var u: URL = URL(link)

  for (i in 0 until (7)){if(!"https".equals(u.getProtocol(), ignoreCase = true))throw SecurityException("HTTPS only")

   var c: HttpURLConnection = (u.openConnection() as HttpURLConnection)
c.setInstanceFollowRedirects(false)

   c.setUseCaches(false)
c.setRequestProperty("Cache-Control","no-cache")

   c.setConnectTimeout(12000)
c.setReadTimeout(60000)
c.setRequestProperty("User-Agent","POSTLAIN-Console")

   var status: Int =c.getResponseCode()

   if(status>=300&&status<400){var next: String = c.getHeaderField("Location")
c.disconnect()
if(next==null)throw IOException("No redirect")
u=URL(u,next)
continue
}
   if(status!=200){c.disconnect()
throw IOException("HTTP "+status)
}
   return ReleaseStream(c)

  }
  throw IOException("Too many redirects")

 }
@JvmStatic private fun text(link: String): String = fetch(link).use { input ->
 ByteArrayOutputStream().use { out ->
  var buf: ByteArray =ByteArray(8192)

var n: Int = 0
while(true) { n=input.read(buf); if(n==-1) break;out.write(buf,0,n)
if(out.size()>512*1024)throw IOException("Metadata oversized")
}
 return@use out.toString("UTF-8")
 }
 }
@JvmStatic public fun check(a: Activity, manual: Boolean): Unit {
  var now: Long =System.currentTimeMillis()

  if(!enabled(a)&&!manual)return

  if(!PostlainModuleManager.networkAllowed(a)){
   stage(a,"WAITING_FOR_NETWORK_POLICY")

   if(manual)show(a,"Network policy: connect to Wi-Fi before updating")

   return

  }
  if(!manual&&(!foreground||!ready))return

  if(!manual&&now-pref(a).getLong(KEY_CHECKED_AT,0L)<CHECK_INTERVAL_MS)return

  if(busy||installRequested||(activeUi?.isShowing() == true)){if(manual)show(a,"Update already in progress")
return
}
  busy=true

  stage(a,"CHECKING")

  IO.execute({try{
   lateinit var manifest: JSONObject

   try{manifest=JSONObject(text(API))
}catch (gatewayUnavailable: Exception){manifest=JSONObject(text(FALLBACK_API))
}
   var latest: Int =manifest.getInt("versionCode")

   var versionName: String = manifest.getString("versionName")

   var link: String = manifest.getString("apkUrl")

   var sha: String = manifest.getString("sha256").lowercase(Locale.ROOT)

   var changelog: String = manifest.optString("changelog","")

   var mandatory: Boolean = manifest.optBoolean("mandatory",false)

   var trustedCloudflare: Boolean = link.startsWith(CLOUDFLARE_APK)&&link.substring(CLOUDFLARE_APK.length).matches(Regex("[0-9]{1,20}/[0-9]{1,10}/POSTLAIN-Console[.]apk"))

   if(latest<=0||versionName.isEmpty()||!sha.matches(Regex("[a-f0-9]{64}"))||
       !(trustedCloudflare||link.equals(ORIGIN+"console-dev/POSTLAIN-Console.apk")))throw SecurityException("Invalid OTA manifest")

   var immutable: String = manifest.optString("immutableApkUrl","")

   val downloadLink: String = if (trustedCloudflare) link else if (immutable == ORIGIN+"console-dev/POSTLAIN-Console-"+latest+"-"+sha.substring(0,16)+".apk") immutable else link

   pref(a).edit().putLong(KEY_CHECKED_AT,System.currentTimeMillis()).apply()

   if(latest<=code(a)){stage(a,"UP_TO_DATE")
if(manual)show(a,"You have the latest POSTLAIN")
return
}
   stage(a,"UPDATE_AVAILABLE")

   pref(a).edit().putString("pending_version",versionName)
    .putString("pending_changelog",changelog).apply()

   if(pref(a).getInt("pending",0)>=latest){
     MAIN.post({if(manual)manualRequested=true
resumePrepared(a)
})
return

   }
   MAIN.post({if(a.isDestroyed()||a.isFinishing())return@post

    if(manual){
      if(activeUi?.isShowing() == true)return@post

      activeUi=PostlainUpdateDialog.show(a,code(a),latest,versionName,changelog,mandatory,
       java.util.function.Consumer { dialog ->
         manualRequested = true
         download(a,latest,downloadLink,sha,dialog)
        })

    }else{
      applyWhenSafe(a,latest,versionName,changelog,mandatory,downloadLink,sha)

    }
   })

  }catch (e: Exception){
   stage(a,"CHECK_FAILED")

   if(manual)show(a,"Update check failed: "+e.message)

   else pref(a).edit().putLong(KEY_CHECKED_AT,System.currentTimeMillis()-CHECK_INTERVAL_MS+BACKOFF_MS).apply()

  }finally{busy=false
}})

 }
@JvmStatic private fun download(a: Activity, latest: Int, url: String, expected: String, ui: PostlainUpdateDialog): Unit {
  stage(a,"DOWNLOADING")

  pref(a).edit().putInt("downloading_version",latest).putString("downloading_sha",expected).apply()

  IO.execute({
   val folder = a.getExternalFilesDir("updates")

   if(folder==null||(!folder.exists()&&!folder.mkdirs())){
    stage(a,"STORAGE_UNAVAILABLE")

    MAIN.post({ui.error("Not enough storage for update", Runnable { download(a,latest,url,expected,ui) })})

    return

   }
   var apk: File = File(folder,"postlain-"+latest+".apk")

   try{
    var result: File = PostlainDownloadSession.download(url,apk,expected,object : PostlainDownloadSession.Listener {
     override fun progress(bytes: Long, total: Long, speed: Double){
      MAIN.post({if(ui!=null)ui.progress(bytes,total,speed)
})

     }
     override fun reconnect(attempt: Int, delay: Long){
      stage(a,"RECONNECTING")

      MAIN.post({if(ui!=null)ui.reconnecting(attempt,delay)
})

     }
    })

    verifySignedApk(a,result,latest)

    stage(a,"VERIFIED")

    pref(a).edit().putInt("pending",latest).putString("file",apk.getName())
     .remove("downloading_version").remove("downloading_sha").apply()

    MAIN.post({
     if(a.isDestroyed()||a.isFinishing())return

     if(!safe(a)){
      stage(a,"WAITING_FOR_IDLE")

      if(ui!=null){ui.setState("Update ready","Verified. Installation begins when gameplay ends.",true)
ui.dismiss()
activeUi=null
}
      pref(a).edit().putLong(KEY_CHECKED_AT,0).apply()
return@post

     }
     installRequested=true

     stage(a,"INSTALL_REQUESTED")

     if(ui!=null){ui.verified()
ui.installing()
}
     install(a,apk)

    })

   }catch (security: SecurityException){
    stage(a,"VERIFICATION_FAILED")

    android.util.Log.w("POSTLAIN_OTA","Verification failed for build "+latest,security)

    PostlainLogger.error("updater","APK_VERIFICATION_REJECTED",security)

    apk.delete()

    MAIN.post({ui.error("Update verification failed: "+security.message+". No APK installed.", Runnable {
     if(ui!=null)ui.dismiss()
activeUi=null
manualRequested=false
pref(a).edit().putLong(KEY_CHECKED_AT,0L).apply()
check(a,true)

    })
})

   }catch (failure: Exception){
    PostlainLogger.error("updater","DOWNLOAD_RETRY",failure)

    stage(a,"RETRY_SCHEDULED")

    MAIN.post({
     if(ui!=null)ui.reconnecting(0,45000)

     scheduleAutoResume(a,latest,url,expected,ui)

    })

   }
  })

 }
@JvmStatic private fun scheduleAutoResume(a: Activity, latest: Int, url: String, expected: String, ui: PostlainUpdateDialog): Unit {
  MAIN.postDelayed({
   if(a.isDestroyed()||a.isFinishing()||(!enabled(a)&&!manualRequested)||code(a)>=latest)return@postDelayed

   if(!safe(a)){scheduleAutoResume(a,latest,url,expected,ui)
return
}
   download(a,latest,url,expected,ui)

  },45000)

 }
@JvmStatic private fun verifySignedApk(context: Context, apk: File, expectedCode: Int): Unit {
  var pm: PackageManager = context.getPackageManager()

  var installed: PackageInfo = pm.getPackageInfo(context.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES)

  val downloaded = pm.getPackageArchiveInfo(apk.getAbsolutePath(),PackageManager.GET_SIGNING_CERTIFICATES)

  if(downloaded==null||!context.getPackageName().equals(downloaded.packageName))
   throw SecurityException("Update package name mismatch")

  if(downloaded.getLongVersionCode()!=expectedCode.toLong()||downloaded.getLongVersionCode()<=installed.getLongVersionCode())
   throw SecurityException("Update version mismatch")

  if(installed.signingInfo==null||downloaded.signingInfo==null)
   throw SecurityException("APK signing metadata unavailable")

  val current = (installed.signingInfo ?: throw SecurityException("Installed signing metadata missing")).apkContentsSigners

  val next = (downloaded.signingInfo ?: throw SecurityException("Update signing metadata missing")).apkContentsSigners

  if(current.size!=1||next.size!=1||
      !MessageDigest.isEqual(current[0].toByteArray(),next[0].toByteArray()))
   throw SecurityException("APK signing certificate mismatch")

 }
@JvmStatic private fun install(a: Activity, apk: File): Unit {
  if(a.isDestroyed()||!apk.isFile())return

  if(!a.getPackageManager().canRequestPackageInstalls()){
   installRequested=false

   stage(a,"ANDROID_PERMISSION_REQUIRED")

   activeUi?.error("Android installation permission is required.", Runnable { retry(a) })
   show(a,"Allow POSTLAIN to install its verified updates")

   a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())))
return

  }
  IO.execute({try{
   var installer: PackageInstaller = a.getPackageManager().getPackageInstaller()

   val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)

   params.setAppPackageName(a.getPackageName())

   if(Build.VERSION.SDK_INT>=31)params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)

   // Persist the target before committing: Android kills this process during replacement.
   PostlainUpdateRecovery.prepare(a,code(a),pref(a).getInt("pending",0))

   var sessionId: Int =installer.createSession(params)

   try { val session = installer.openSession(sessionId)
 
    FileInputStream(apk).use { input ->
 session.openWrite("POSTLAIN.apk",0,apk.length()).use { out ->
     var b: ByteArray =ByteArray(32768)

var n: Int = 0
while(true) { n=input.read(b); if(n==-1) break; out.write(b,0,n) }
session.fsync(out)
    }
    }
    var callback: Intent = Intent(a,a.javaClass).setAction("com.postlain.kl7gpusystem.UPDATE_RESULT").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)

    var pending: PendingIntent = PendingIntent.getActivity(a,sessionId,callback,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)

    session.commit(pending.getIntentSender())

   }
  }catch (ex: Exception){
   installRequested=false

   stage(a,"INSTALL_FAILED")

   MAIN.post { activeUi?.error("Installation failed: "+ex.javaClass.simpleName, Runnable { retry(a) }) }

   show(a,"Installation failed: "+ex.message)

  }})

 }
@JvmStatic public fun retry(a: Activity): Unit {
  var pending: Int =pref(a).getInt("pending",0)
val file = pref(a).getString("file","") ?: ""

  val folder = a.getExternalFilesDir("updates")
  val apk = folder?.let { File(it, file) }

  if(pending>code(a)&&!file.isEmpty()&&apk!=null&&apk.isFile()){
    IO.execute({try{verifySignedApk(a,apk,pending)
MAIN.post({installRequested=true
install(a,apk)
})
}
     catch (ex: Exception){show(a,"Cached update verification failed")
check(a,true)
}})

  }else check(a,true)

 }
@JvmStatic public fun result(a: Activity, i: Intent): Unit {
  if(i==null||!"com.postlain.kl7gpusystem.UPDATE_RESULT".equals(i.getAction()))return

  var status: Int =i.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE)

  if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
   stage(a,"ANDROID_CONSENT_REQUIRED")

   val consent = i.getParcelableExtra(Intent.EXTRA_INTENT,Intent::class.java)

   if(consent!=null){consent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
a.startActivity(consent)
}
  }else if(status!=PackageInstaller.STATUS_SUCCESS){
   stage(a,"INSTALL_FAILED")

   installRequested=false

   activeUi?.error("Android installation did not complete.", Runnable { retry(a) })
   show(a,"Installation incomplete. APK kept for retry.")

  }else {
   manualRequested=false

   stage(a,"INSTALL_CONFIRMED")

   PostlainUpdateRecovery.installerReportedSuccess(a)

  }
 }
}

}


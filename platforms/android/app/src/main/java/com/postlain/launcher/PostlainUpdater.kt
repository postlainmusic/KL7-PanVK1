package com.postlain.launcher

import android.app.Activity
import android.app.Dialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection

/** Conservative update coordinator for the current developer app only.
 * Auto-checks known HTTPS releases while app is foregrounded. Install requires
 * a user tap and Android OS confirmation. Never bypasses package signatures.
 */
internal object PostlainUpdater {
    private const val CATALOG = "https://launcher.postlain.com/api/releases"
    private val LINK = Regex("^https://launcher\\.postlain\\.com/download/android/[0-9a-f]{12}\\.apk$")
    private val SHA = Regex("^[0-9a-f]{64}$")
    private const val MAX_BYTES = 33554432L
    private const val SIX_HOURS = 21600000L
    private val busy = AtomicBoolean(false)
    private data class Preview(val version: String, val url: String, val sha: String, val bytes: Long)

    fun check(activity: Activity, manual: Boolean) {
        if (activity.isFinishing || activity.isDestroyed) return
        val prefs = activity.getSharedPreferences("postlain_updates", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!manual && now-prefs.getLong("last_checked",0L) < SIX_HOURS) return
        if (!busy.compareAndSet(false,true)) return
        Thread {
            try {
                val release = discover()
                prefs.edit().putLong("last_checked",System.currentTimeMillis()).apply()
                val current = BuildConfig.POSTLAIN_SOURCE_SHA.take(12)
                activity.runOnUiThread {
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    if(release == null) {
                        if(manual) Toast.makeText(activity,"No verified preview available",Toast.LENGTH_LONG).show()
                    } else if(release.version == "postlain-dev-$current") {
                        if(manual) Toast.makeText(activity,"You're on the latest preview",Toast.LENGTH_LONG).show()
                    } else {
                        showUpdate(activity,release)
                    }
                }
            } catch(e:Exception) {
                Log.w("PostlainUpdate","Release check failed",e)
                if(manual) activity.runOnUiThread {
                    if(!activity.isFinishing)Toast.makeText(activity,"Could not check updates",Toast.LENGTH_LONG).show()
                }
            } finally { busy.set(false) }
        }.start()
    }
    private fun discover(): Preview? {
        val conn = (URL(CATALOG).openConnection() as HttpsURLConnection)
        conn.connectTimeout=10000;conn.readTimeout=12000
        conn.instanceFollowRedirects=false
        try {
            if(conn.responseCode != 200)return null
            val raw = conn.inputStream.bufferedReader().use { it.readText().take(4097) }
            if(raw.length>4096)return null
            val obj=JSONObject(raw)
            if(!obj.optBoolean("available",false)||
                obj.optString("channel")!="preview"||obj.optString("signing")!="debug")return null
            val version=obj.optString("version")
            val url=obj.optString("download_url")
            val sha=obj.optString("sha256")
            val size=obj.optLong("size_bytes",0L)
            if(!version.matches(Regex("^postlain-dev-[0-9a-f]{12}$"))||
                !LINK.matches(url)||!SHA.matches(sha)||size<1024||size>MAX_BYTES||
                !url.endsWith(version.removePrefix("postlain-dev-")+".apk"))return null
            return Preview(version,url,sha,size)
        } finally {conn.disconnect()}
    }
    private fun panel(activity:Activity,title:String,body:String):Triple<Dialog,TextView,LinearLayout> {
        val frame=LinearLayout(activity).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(activity,28),dp(activity,25),dp(activity,28),dp(activity,23))
            background=GradientDrawable().apply {
                setColor(Color.rgb(15,25,43));cornerRadius=dp(activity,20).toFloat()
                setStroke(dp(activity,1),Color.rgb(108,135,178))
            }
        }
        fun text(value:String,size:Float,color:Int):TextView = TextView(activity).apply {
            this.text=value;textSize=size;setTextColor(color)
        }
        frame.addView(text("POSTLAIN  /  SYSTEM UPDATE",12f,Color.rgb(162,187,220)))
        frame.addView(text(title,27f,Color.WHITE).apply {
            typeface=Typeface.create("sans-serif-light",Typeface.NORMAL)
            setPadding(0,dp(activity,15),0,dp(activity,12))
        })
        val message=text(body,14f,Color.rgb(193,206,226))
        frame.addView(message)
        val controls=LinearLayout(activity).apply {
            orientation=LinearLayout.HORIZONTAL;gravity=Gravity.END
            setPadding(0,dp(activity,25),0,0)
        }
        frame.addView(controls)
        val dialog=Dialog(activity)
        dialog.setContentView(frame)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        dialog.window?.setLayout(minOf(activity.resources.displayMetrics.widthPixels-dp(activity,25),
            dp(activity,490)),ViewGroup.LayoutParams.WRAP_CONTENT)
        return Triple(dialog,message,controls)
    }
    private fun dp(c:Context,n:Int)=(n*c.resources.displayMetrics.density).toInt()
    private fun button(activity:Activity,controls:LinearLayout,label:String,primary:Boolean,action:()->Unit) {
        val view=TextView(activity).apply {
            text=label;textSize=13f;gravity=Gravity.CENTER
            setTextColor(if(primary)Color.rgb(14,25,44) else Color.rgb(228,238,249))
            setPadding(dp(activity,18),dp(activity,14),dp(activity,18),dp(activity,14))
            background=GradientDrawable().apply {
                setColor(if(primary)Color.rgb(220,232,249) else Color.rgb(44,58,81))
                cornerRadius=dp(activity,9).toFloat()
            }
            setOnClickListener {action()}
        }
        controls.addView(view,LinearLayout.LayoutParams(-2,-2).apply {leftMargin=dp(activity,8)})
    }
    private fun showUpdate(activity:Activity,release:Preview) {
        val (dialog,message,controls)=panel(activity,"Update available",
            "Current build: "+BuildConfig.VERSION_NAME+"\nAvailable: "+release.version+
            "\nAndroid arm64 / Developer Preview\nSHA-256 verified before installation."+
            "\n\nAn Android confirmation may be required. Installed app data is never deleted.")
        button(activity,controls,"LATER",false){dialog.dismiss()}
        button(activity,controls,"DOWNLOAD & INSTALL",true){
            controls.removeAllViews()
            message.text="Downloading verified APK...\n0%"
            Thread {
                try {
                    val file=download(activity,release){done,total ->
                        activity.runOnUiThread {
                            if(dialog.isShowing)message.text=
                                "Downloading verified APK...\n"+(done*100/total).coerceIn(0,100)+"%"+
                                "\n"+done/1024+" / "+total/1024+" KiB"
                        }
                    }
                    verifyPackage(activity,file)
                    activity.runOnUiThread {
                        if(dialog.isShowing) {
                            message.text="SHA-256 and Android signing identity verified.\nWaiting for OS installation confirmation."
                            button(activity,controls,"INSTALL",true){
                                try {install(activity,file);dialog.dismiss()}
                                catch(e:Exception){message.text="Installation error: "+(e.message?:"unknown")}
                            }
                        }
                    }
                }catch(e:Exception){
                    Log.w("PostlainUpdate","Update rejected",e)
                    activity.runOnUiThread {
                        if(dialog.isShowing) {
                            message.text="Update rejected: "+(e.message?:"verification failure")+
                                "\nYour existing installation has not been changed."
                            button(activity,controls,"CLOSE",false){dialog.dismiss()}
                        }
                    }
                }
            }.start()
        }
    }
    private fun download(activity:Activity,release:Preview,progress:(Long,Long)->Unit):File {
        val conn=(URL(release.url).openConnection() as HttpsURLConnection)
        conn.connectTimeout=12000;conn.readTimeout=30000
        conn.instanceFollowRedirects=false
        val part=File(activity.cacheDir,"postlain-preview.part")
        val apk=File(activity.cacheDir,"postlain-preview.apk")
        try{
            if(conn.responseCode!=200)throw IllegalStateException("HTTP "+conn.responseCode)
            val length=conn.contentLengthLong
            if(length!=release.bytes||length>MAX_BYTES)throw SecurityException("Unexpected file size")
            val digest=MessageDigest.getInstance("SHA-256")
            var total=0L
            conn.inputStream.use { input ->
                FileOutputStream(part).use {out ->
                    val buffer=ByteArray(32768)
                    while(true){
                        val n=input.read(buffer)
                        if(n<0)break
                        total+=n
                        if(total>MAX_BYTES||total>release.bytes)throw SecurityException("APK oversized")
                        digest.update(buffer,0,n);out.write(buffer,0,n)
                        if(total%262144<n)progress(total,release.bytes)
                    }
                    out.fd.sync()
                }
            }
            val found=digest.digest().joinToString(""){"%02x".format(it)}
            if(total!=release.bytes||found!=release.sha)throw SecurityException("SHA-256 mismatch")
            if(apk.exists()&&!apk.delete())throw IllegalStateException("Update cache unavailable")
            if(!part.renameTo(apk))throw IllegalStateException("Cache rename failed")
            return apk
        }finally {conn.disconnect();part.delete()}
    }
    private fun verifyPackage(activity:Activity,apk:File){
        val pm=activity.packageManager
        val flags=if(Build.VERSION.SDK_INT>=28)
            PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        @Suppress("DEPRECATION")
        val next=pm.getPackageArchiveInfo(apk.absolutePath,flags)
            ?:throw SecurityException("APK cannot be parsed")
        @Suppress("DEPRECATION")
        val current=pm.getPackageInfo(activity.packageName,flags)
        if(next.packageName!=activity.packageName)throw SecurityException("Wrong package ID")
        val newCode=if(Build.VERSION.SDK_INT>=28)next.longVersionCode else next.versionCode.toLong()
        val oldCode=if(Build.VERSION.SDK_INT>=28)current.longVersionCode else current.versionCode.toLong()
        if(newCode<=oldCode)throw SecurityException("APK is not newer")
        @Suppress("DEPRECATION")
        fun signatures(info:android.content.pm.PackageInfo):List<ByteArray> =
            if(Build.VERSION.SDK_INT>=28) info.signingInfo?.apkContentsSigners?.map {it.toByteArray()}?:emptyList()
            else info.signatures?.map{it.toByteArray()}?:emptyList()
        val old=signatures(current);val newer=signatures(next)
        if(old.isEmpty()||newer.isEmpty()||old.size!=newer.size||
            old.any { a -> newer.none { b -> MessageDigest.isEqual(a,b) } })
            throw SecurityException("Signing key differs from installed app; safe overwrite blocked")
    }
    private fun install(activity:Activity,apk:File){
        val installer=activity.packageManager.packageInstaller
        val params=PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(activity.packageName)
        val id=installer.createSession(params)
        try{
            installer.openSession(id).use{session ->
                session.openWrite("base.apk",0L,apk.length()).use{output ->
                    apk.inputStream().use{it.copyTo(output)}
                    session.fsync(output)
                }
                val request=Intent(activity,PostlainUpdateReceiver::class.java)
                val flags=PendingIntent.FLAG_UPDATE_CURRENT or
                    (if(Build.VERSION.SDK_INT>=31)PendingIntent.FLAG_MUTABLE else 0)
                val pending=PendingIntent.getBroadcast(activity,id,request,flags)
                session.commit(pending.intentSender)
            }
        }catch(e:Exception){installer.abandonSession(id);throw e}
    }
}
internal class PostlainUpdateReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        val status=intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE)
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
            @Suppress("DEPRECATION")
            val approval:Intent?=if(Build.VERSION.SDK_INT>=33)
                intent.getParcelableExtra(Intent.EXTRA_INTENT,Intent::class.java)
            else intent.getParcelableExtra(Intent.EXTRA_INTENT)
            approval?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if(approval!=null)context.startActivity(approval)
        }else if(status!=PackageInstaller.STATUS_SUCCESS){
            Log.e("PostlainUpdate","OS install failed status=$status")
            Toast.makeText(context,"Update was not installed",Toast.LENGTH_LONG).show()
        }
    }
}

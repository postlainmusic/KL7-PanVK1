package com.postlain.kl7gpusystem

import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.util.Base64
import android.content.SharedPreferences
import org.json.JSONObject
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Content-only firmware: signed declarative flags, two app-private slots and rollback.
 *  No Java, DEX, native libraries or arbitrary script execution from the network.
 */
class PostlainFirmware {
private lateinit var host: ConsoleHost
private val ui: Handler = Handler(Looper.getMainLooper())
private val io: ExecutorService = Executors.newSingleThreadExecutor()
private var foreground: Boolean = false
private var busy: Boolean = false
private var generation: Int = 0
private var animationsEnabled: Boolean = true
private var stopped: Boolean = false
private val loop: Runnable = object : Runnable {
        @Override public void run(){if(!foreground||stopped)return;check();ui.postDelayed(this,CHECK_INTERVAL_MS);}
    }
private fun prefs(): SharedPreferences {return host.getSharedPreferences(PREF,0)
}
constructor(host: ConsoleHost) {this.host=host
}
fun animationsEnabled(): Boolean {return animationsEnabled
}
fun generation(): Int {return generation
}
fun state(): String {return prefs().getString("last_status","DEFAULT")
}
private fun file(slot: String): File {return File(File(host.getFilesDir(),"postlain-firmware"),"slot-"+slot+".json")
}
private class Verified {
var generation: Int = 0
var animations: Boolean = false
lateinit var envelope: String
constructor(generation: Int, animations: Boolean, envelope: String) {
            this.generation=generation
this.animations=animations
this.envelope=envelope

        }
}
private fun verify(raw: String): Verified {
        if(raw==null||raw.length()>16384)throw SecurityException("firmware_size")

        var envelope: JSONObject = JSONObject(raw)

        if(envelope.getInt("schema")!=1||!"ES256".equals(envelope.getString("algorithm")))
            throw SecurityException("firmware_protocol")

        var payload: ByteArray =Base64.decode(envelope.getString("payload"),Base64.DEFAULT)

        var signature: ByteArray =Base64.decode(envelope.getString("signature"),Base64.DEFAULT)

        if(payload.length>4096||signature.length>80)throw SecurityException("firmware_payload_size")

        var publicKey: PublicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(
            Base64.decode(PUBLIC_KEY,Base64.DEFAULT)))

        var verifier: Signature = Signature.getInstance("SHA256withECDSA")

        verifier.initVerify(publicKey)
verifier.update(payload)

        if(!verifier.verify(signature))throw SecurityException("firmware_signature")

        var config: JSONObject = JSONObject(String(payload,StandardCharsets.UTF_8))

        if(config.getInt("schema")!=1||!"developer".equals(config.getString("channel"))||
           !"on_idle".equals(config.getString("apply")))
            throw SecurityException("firmware_schema")

        var next: Int =config.getInt("generation")

        if(next<=0)throw SecurityException("firmware_generation")

        if(!(config.opt("animation_enabled") is Boolean))
            throw SecurityException("firmware_flag_type")

        return Verified(next,config.getBoolean("animation_enabled"),raw)

    }
private fun load(slot: String): Verified {
        try {
            var storage: AtomicFile = AtomicFile(file(slot))

            try { val in = storage.openRead()
 
                var out: ByteArrayOutputStream = ByteArrayOutputStream()

                var buffer: ByteArray =ByteArray(2048)

var n: Int = 0

                while((n=in.read(buffer))!=-1){if(out.size()+n>16384)throw IOException("firmware_oversize")
out.write(buffer,0,n)
}
                return verify(out.toString(StandardCharsets.UTF_8.name()))

            }
        }catch (ignored: Exception){return null
}
    }
fun boot(): Unit {
        var pref: SharedPreferences = prefs()

        var current: String = pref.getString("active","A")

        if(!"A".equals(current)&&!"B".equals(current))current="A"

        if(pref.getBoolean("trial",false)){
            var failures: Int =pref.getInt("trial_boots",0)+1

            if(failures>=2){
                var fallback: String = other(current)

                var valid: Verified = load(fallback)

                if(valid!=null){
                    current=fallback

                    pref.edit().putString("active",fallback).putBoolean("trial",false)
                        .putInt("trial_boots",0).putString("last_status","ROLLBACK").commit()

                }else {
                    pref.edit().putBoolean("trial",false).putInt("trial_boots",0)
                        .putString("last_status","SAFE_DEFAULT").commit()

                }
            }else pref.edit().putInt("trial_boots",failures).commit()

        }
        var selected: Verified = load(current)

        if(selected==null){
            var fallback: String = other(current)

            selected=load(fallback)

            if(selected!=null)pref.edit().putString("active",fallback).putBoolean("trial",false).commit()

        }
        if(selected!=null){generation=selected.generation
animationsEnabled=selected.animations
}
        else{generation=0
animationsEnabled=true
}
    }
fun start(): Unit {
        if(stopped)return

        foreground=true

        ui.removeCallbacks(loop)
ui.postDelayed(loop,15000)

        activateIfIdle()

        health()

    }
fun pause(): Unit {foreground=false
ui.removeCallbacks(loop)
}
fun shutdown(): Unit {stopped=true
pause()
io.shutdownNow()
}
fun health(): Unit {
        if(prefs().getBoolean("trial",false)){
            ui.postDelayed({
                if(stopped||!foreground)return

                prefs().edit().putBoolean("trial",false).putInt("trial_boots",0)
                    .putString("last_status","HEALTHY").apply()

            },12000)

        }
    }
fun activateIfIdle(): Unit {
        if(stopped||!foreground||host.cinemaPlayerActive())return

        var slot: String = prefs().getString("staged","")

        if(!"A".equals(slot)&&!"B".equals(slot))return

        var item: Verified = load(slot)

        if(item==null||item.generation<=generation){
            prefs().edit().remove("staged").apply()
return

        }
        var current: String = prefs().getString("active","A")

        prefs().edit().putString("active",slot).remove("staged")
            .putBoolean("trial",true).putInt("trial_boots",0).putString("last_status","TRIAL").commit()

        generation=item.generation
animationsEnabled=item.animations

        health()

    }
private fun check(): Unit {
        if(stopped||busy)return

        busy=true

        io.execute({
            try{
                var conn: HttpURLConnection = (URL(URL) as HttpURLConnection).openConnection()

                conn.setConnectTimeout(7000)
conn.setReadTimeout(10000)

                conn.setRequestProperty("Accept","application/json")

var text: String = ""

                try {
                    if(conn.getResponseCode()!=200)throw IOException("HTTP_"+conn.getResponseCode())

                    try(var input: InputStream = conn.getInputStream()
var out: ByteArrayOutputStream = ByteArrayOutputStream()){
                        var bytes: ByteArray =ByteArray(2048)

var read: Int = 0

                        while((read=input.read(bytes))!=-1){if(out.size()+read>16384)throw IOException("firmware_response_oversize")
out.write(bytes,0,read)
}
                        text=out.toString(StandardCharsets.UTF_8.name())

                    }
                }finally{conn.disconnect()
}
                var incoming: Verified = verify(text)

                if(incoming.generation<=generation||incoming.generation<=prefs().getInt("highest_seen",0))return

                var active: String = prefs().getString("active","A")

                var target: String = other(active)

                var targetFile: File = file(target)

                var directory: File = targetFile.getParentFile()

                if(directory==null||(!directory.isDirectory()&&!directory.mkdirs()))throw IOException("firmware_storage_unavailable")

                var output: AtomicFile = AtomicFile(targetFile)

                var stream: FileOutputStream = null

                try{
                    stream=output.startWrite()

                    stream.write(incoming.envelope.getBytes(StandardCharsets.UTF_8))

                    output.finishWrite(stream)
stream=null

                }catch (failure: Exception){if(stream!=null)output.failWrite(stream)
throw failure
}
                prefs().edit().putString("staged",target).putInt("highest_seen",incoming.generation)
                    .putString("last_status","STAGED").commit()

                ui.post(this::activateIfIdle)

            }catch (ex: Exception){
                android.util.Log.w("POSTLAIN_FIRMWARE","Firmware check failed: "+ex.javaClass.simpleName)

            }finally{busy=false
}
        })

    }
companion object {
private val URL: String = "https://postlain-continuum.postlain-music.workers.dev/v1/firmware"
private val PUBLIC_KEY: String = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEaSjMIgL4uuSOHreUfmHnNlwm1iz+A0V/upqTc8D3zPEpmldixRa8atSRsJ02jGtlbylARBuxLBybb2wMWuEMdw=="
private val PREF: String = "postlain_firmware"
private val CHECK_INTERVAL_MS: Long = 5L*60*1000
@JvmStatic private fun other(current: String): String {return "A".equals(current)?"B":"A"
}
}

}


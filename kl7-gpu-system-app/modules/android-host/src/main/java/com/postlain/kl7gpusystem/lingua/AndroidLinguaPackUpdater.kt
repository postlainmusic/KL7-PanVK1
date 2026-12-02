package com.postlain.kl7gpusystem.lingua

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Base64
import java.util.Iterator
import java.util.LinkedHashMap
import java.util.Map
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Fail-closed OTA for translated data, not executable code or APK updates. */
class AndroidLinguaPackUpdater {
private lateinit var app: Context
private lateinit var owner: AndroidLinguaController
private lateinit var prefs: SharedPreferences
private val worker: ExecutorService = Executors.newSingleThreadExecutor()
constructor(context: Context, controller: AndroidLinguaController, preferences: SharedPreferences) {
        app=context.getApplicationContext()
owner=controller
prefs=preferences

    }


    /** Cache is revalidated on every startup, including hash, signature and version. */fun loadCached(): Unit {
        var directory: File = File(app.getFilesDir(),"lingua-packs")

        var files: Array<File> = directory.listFiles()

        if(files==null)return

        var checked: Int =0

        for (file in files){
            if(++checked>64)break

            if(!file.getName().matches("[A-Za-z0-9-]{2,64}\\.pllang") ||
               file.length()<32 || file.length()>MAX_HTTP_BYTES)continue

            try{
                var pack: PackageData = parse(String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8))

                if(!file.getName().equals(pack.locale+".pllang") || !isAllowedVersion(pack))continue

                if(android.os.Build.VERSION.SDK_INT>=33)owner.registerVerified(pack.locale,pack.messages)

            }catch (bad: Exception){Log.w(TAG,"Cached catalog rejected: "+bad.javaClass.simpleName)
}
        }
    }
fun start(): Unit {worker.execute({
        try{
            var index: JSONObject = JSONObject(get("/v1/catalogs"))

            if(index.getInt("schema")!=1)throw IllegalArgumentException("Unknown registry schema")

            var list: JSONArray = index.getJSONArray("locales")

            for (i in 0 until (Math.min(32,list.length()))){
                if(Thread.currentThread().isInterrupted())break

                try{
                    var advertised: JSONObject = list.getJSONObject(i)

                    var locale: String = LinguaRuntime.canonical(advertised.getString("locale"))

                    if(!locale.matches("[A-Za-z0-9-]{2,64}"))continue

                    var version: Int =advertised.getInt("version")

                    if(version<1 || version<=prefs.getInt(versionKey(locale),0))continue

                    var pack: PackageData = parse(get("/v1/catalog/"+locale))

                    if(!locale.equals(pack.locale) || pack.version!=version || !isAllowedVersion(pack))
                        throw SecurityException("Catalog replay or mismatch")

                    save(pack)

                    // Android presentation must only be mutated by its main-thread adapter.
                    android.os.Handler(android.os.Looper.getMainLooper()).post({ owner.registerVerified(pack.locale,pack.messages)) }
                }catch (invalid: Exception){Log.w(TAG,"Remote catalog skipped: "+invalid.javaClass.simpleName)
}
            }
        }catch (offline: Exception){Log.d(TAG,"Signed language update unavailable: "+offline.javaClass.simpleName)
}
    })
}
fun shutdown(): Unit {worker.shutdownNow()
}
private fun isAllowedVersion(pack: PackageData): Boolean {
        var old: Int =prefs.getInt(versionKey(pack.locale),0)

        if(pack.version<old)return false

        var previous: String = prefs.getString(hashKey(pack.locale),"")

        return pack.version!=old || previous.isEmpty() || previous.equals(pack.sha256)

    }
private fun get(path: String): String {
        var url: URL = URL(ENDPOINT+path)

        if(!"https".equalsIgnoreCase(url.getProtocol()) ||
           !"postlain-lingua.postlain-music.workers.dev".equalsIgnoreCase(url.getHost()))
            throw SecurityException("Untrusted pack origin")

        var connection: HttpURLConnection = (url.openConnection() as HttpURLConnection)

        connection.setInstanceFollowRedirects(false)

        connection.setConnectTimeout(5000)
connection.setReadTimeout(5000)

        connection.setRequestProperty("Accept","application/json")

        try{
            if(connection.getResponseCode()!=200)throw java.io.IOException("Catalog HTTP status")

            try(var input: InputStream = connection.getInputStream()
var data: ByteArrayOutputStream = ByteArrayOutputStream()){
                var chunk: ByteArray =ByteArray(8192)

var n: Int = 0

                while((n=input.read(chunk))!=-1){
                    if(data.size()+n>MAX_HTTP_BYTES)throw java.io.IOException("Catalog too large")

                    data.write(chunk,0,n)

                }
                return String(data.toByteArray(),StandardCharsets.UTF_8)

            }
        }finally{connection.disconnect()
}
    }
private fun parse(raw: String): PackageData {
        var envelope: JSONObject = JSONObject(raw)

        if(envelope.getInt("schema")!=1)throw SecurityException("Unknown pack schema")

        var locale: String = LinguaRuntime.canonical(envelope.getString("locale"))

        var version: Int =envelope.getInt("version")

        var payload: ByteArray =Base64.getDecoder().decode(envelope.getString("payload"))

        var digest: String = envelope.getString("sha256")

        if(!LinguaPackVerifier.verify(locale,version,payload,digest,envelope.getString("signature"),PUBLIC_KEY))
            throw SecurityException("Bad catalog signature")

        var decoded: JSONObject = JSONObject(String(payload,StandardCharsets.UTF_8))

        if(decoded.length()<1 || decoded.length()>10000)throw SecurityException("Bad entry count")

        var entries: MutableMap<String,String> = LinkedHashMap<>()

        var keys: Iterator<String> = decoded.keys()

        while(keys.hasNext()){
            var key: String = keys.next()

            var value: Any = decoded.get(key)

            if(!(value is String))throw SecurityException("Invalid value type")

            entries.put(key,(value as String))

        }
        // Validate all keys and lengths before touching an active catalog.
        LinguaRuntime().register(locale,entries)

        return PackageData(locale,version,digest,raw,entries)

    }
private fun save(pack: PackageData): Unit {
        var folder: File = File(app.getFilesDir(),"lingua-packs")

        if(!folder.isDirectory() && !folder.mkdirs())throw java.io.IOException("Pack folder unavailable")

        var target: File = File(folder,pack.locale+".pllang")

        var pending: File = File(folder,pack.locale+".pending")

        var backup: File = File(folder,pack.locale+".backup")

        var content: ByteArray =pack.envelope.getBytes(StandardCharsets.UTF_8)

        if(content.length>MAX_HTTP_BYTES)throw SecurityException("Pack too large")

        try { val out = FileOutputStream(pending)
 
            out.write(content)
out.flush()
out.getFD().sync()

        }
        if(backup.exists()&&!backup.delete())throw java.io.IOException("Stale backup")

        if(target.exists()&&!target.renameTo(backup))throw java.io.IOException("Backup failure")

        if(!pending.renameTo(target)){
            if(backup.exists())backup.renameTo(target)

            throw java.io.IOException("Atomic replacement failed")

        }
        if(!prefs.edit().putInt(versionKey(pack.locale),pack.version)
                      .putString(hashKey(pack.locale),pack.sha256).commit()){
            target.delete()
if(backup.exists())backup.renameTo(target)

            throw java.io.IOException("Version marker failed")

        }
        if(backup.exists())backup.delete()

    }
private class PackageData {
lateinit var locale: String
lateinit var sha256: String
lateinit var envelope: String
var version: Int = 0
lateinit var messages: MutableMap<String,String>
constructor(locale: String, version: Int, sha256: String, envelope: String, messages: MutableMap<String,String>) {
            this.locale=locale
this.version=version
this.sha256=sha256

            this.envelope=envelope
this.messages=messages

        }
}
companion object {
private val TAG: String = "PostlainLingua"
private val ENDPOINT: String = "https://postlain-lingua.postlain-music.workers.dev"

    // Ed25519 public SPKI. Private signing material never ships in the app or repository.
private val PUBLIC_KEY: String = "MCowBQYDK2VwAyEAR0moRq9GZ/pBk3tLdGBYe+AV09P5AWZ05xHhKZ4dD84="
private val MAX_HTTP_BYTES: Int = 512*1024
@JvmStatic private fun versionKey(tag: String): String {return "lingua.pack.version."+tag
}
@JvmStatic private fun hashKey(tag: String): String {return "lingua.pack.hash."+tag
}
}

}


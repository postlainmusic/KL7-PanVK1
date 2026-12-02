package com.postlain.kl7gpusystem

import android.app.Activity
import com.postlain.platform.VerifiedPayload
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Enumeration
import java.util.HashSet
import java.util.Locale
import java.util.Set
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import org.json.JSONArray
import org.json.JSONObject

/** Secure data/driver package provisioning. It does not grant Android execution privileges. */
class PostlainModuleManager private constructor() {
companion object {
private val ENDPOINT: String = "https://postlain-continuum.postlain-music.workers.dev/v3/android/developer/modules/manifest"
private val PREFIX: String = "https://postlain-continuum.postlain-music.workers.dev/v3/android/developer/modules/"

    // Development-channel pin. Rotate to a distinct module identity for production.
private val PUBLIC_KEY: String = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEaSjMIgL4uuSOHreUfmHnNlwm1iz+A0V/upqTc8D3zPEpmldixRa8atSRsJ02jGtlbylARBuxLBybb2wMWuEMdw=="
private val CHECK_INTERVAL: Long = 2L*60*1000
private const val MAX_PACKAGE: Long = 128L * 1024 * 1024
private const val MAX_PAYLOAD: Long = 110L * 1024 * 1024
private val IO: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "POSTLAIN-ModuleManager").apply { isDaemon = true }
    }
private val MAIN: Handler = Handler(Looper.getMainLooper())
@Volatile private var busy: Boolean = false
@Volatile private var callbackOwner: java.lang.ref.WeakReference<Activity> = java.lang.ref.WeakReference(null)
@Volatile private var activationCallback: Runnable? = null
@JvmStatic public fun observeActivation(activity: Activity, callback: Runnable): Unit {
        callbackOwner=java.lang.ref.WeakReference(activity)

        activationCallback=callback

    }
@JvmStatic public fun stopObserving(activity: Activity): Unit {
        if(callbackOwner.get()==activity){callbackOwner.clear()
activationCallback=null
}
    }
@JvmStatic private fun pref(c: Context): SharedPreferences {
        return c.getApplicationContext().getSharedPreferences("postlain_modules",Context.MODE_PRIVATE)

    }
@JvmStatic public fun wifiOnly(c: Context): Boolean {return pref(c).getBoolean("wifi_only",false)
}
@JvmStatic public fun toggleWifiOnly(c: Context): Unit {
        pref(c).edit().putBoolean("wifi_only",!wifiOnly(c)).putLong("last_check",0).apply()

        PostlainModuleBackgroundJob.schedule(c)

    }
@JvmStatic public fun status(c: Context): String {
        var p: SharedPreferences = pref(c)

        var stored: JSONObject = installed(c)

        return p.getString("state","NOT_INITIALIZED")+" · "+stored.length()+" installed · generation "+p.getInt("generation",0)

    }

    /** Read-only inventory of signed, installed modules. */@JvmStatic public fun inventory(context: Context): String {
        var entries: JSONObject = installed(context)

        val ids = arrayOf("panvk-kl7", "analyzer-rules", "lingua-en", "lingua-vi", "theme-postlain", "experience-postlain")

        var out: StringBuilder = StringBuilder(status(context)).append("\n")

        out.append("Device: ").append(deviceDescription()).append("\n")

        out.append("PanVK target: Mali-G57 MC2 / 0x90930010.toInt(); GPU probe NOT VERIFIED\n\n")

        for (id in ids){
            val item = entries.optJSONObject(id)

            if(item==null){
                out.append(id).append(" · NOT INSTALLED")

                if("panvk-kl7".equals(id))out.append(" · TECNO KL7 target")

                out.append("\n")
continue

            }
            var path: File = File(item.optString("path",""))

            var data: File = File(path,if ("driver" == item.optString("kind")) "libvulkan_panfrost.so" else "data.json")

            out.append(id).append(" · ").append(item.optString("version","unknown"))
                .append(if (integrityHealthy(context,id,item)) " · INTEGRITY OK" else " · REPAIR REQUIRED").append("\n")

        }
        return out.toString()

    }
@JvmStatic private fun state(c: Context, value: String): Unit {
        pref(c).edit().putString("state",value).apply()

        PostlainLogger.info("modules","STATE",value)

    }
@JvmStatic public fun networkAllowed(context: Context): Boolean {
        if(!wifiOnly(context))return true

        var manager: ConnectivityManager = context.getSystemService(ConnectivityManager::class.java)

        if(manager==null)return false

        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)

        return capabilities!=null&&capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)

    }
@JvmStatic private fun installed(context: Context): JSONObject {
        try{return JSONObject(pref(context).getString("installed","{}"))
}
        catch (error: Exception){return JSONObject()
}
    }
@JvmStatic private fun readLimited(url: String): String {
        var target: URL = URL(url)

        if(!"https".equals(target.getProtocol())||
           !"postlain-continuum.postlain-music.workers.dev".equals(target.getHost())||
           !"/v3/android/developer/modules/manifest".equals(target.getPath()))
            throw SecurityException("Untrusted module catalog endpoint")

        var connection: HttpURLConnection = (target.openConnection() as HttpURLConnection)

        connection.setConnectTimeout(12000)
connection.setReadTimeout(25000)

        connection.setInstanceFollowRedirects(false)

        connection.setRequestProperty("Cache-Control","no-cache")

        connection.setRequestProperty("User-Agent","POSTLAIN-Console/Modules")

        try{
            if(connection.getResponseCode()!=200)throw IOException("Module catalog HTTP "+connection.getResponseCode())

            BufferedInputStream(connection.inputStream).use { input ->
            ByteArrayOutputStream().use { out ->
                var buffer: ByteArray =ByteArray(4096)

var n: Int = 0

                while (true) {
                    n = input.read(buffer)
                    if (n == -1) break
                    out.write(buffer,0,n)

                    if(out.size()>128*1024)throw IOException("Module catalog too large")

                }
                return out.toString(StandardCharsets.UTF_8.name())

            }
            }
        }finally{connection.disconnect()
}
    }
@JvmStatic private fun authenticatedManifest(encoded: String): JSONObject {
        var envelope: JSONObject = JSONObject(encoded)

        if(envelope.getInt("schema")!=1||!"ES256".equals(envelope.getString("algorithm"))||
           !"postlain-modules-v1".equals(envelope.getString("purpose")))
            throw SecurityException("Wrong module envelope")

        var payload: ByteArray =Base64.decode(envelope.getString("payload"),Base64.DEFAULT)

        var signed: ByteArray =Base64.decode(envelope.getString("signature"),Base64.DEFAULT)

        if(payload.size>65536||signed.size>100)throw SecurityException("Oversized signature envelope")

        var key: PublicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(
            Base64.decode(PUBLIC_KEY,Base64.DEFAULT)))

        var verifier: Signature = Signature.getInstance("SHA256withECDSA")

        verifier.initVerify(key)
verifier.update(payload)

        if(!verifier.verify(signed))throw SecurityException("Module manifest signature rejected")

        var manifest: JSONObject = JSONObject(String(payload,StandardCharsets.UTF_8))

        if(manifest.getInt("schema")!=1||!"postlain-modules-v1".equals(manifest.getString("purpose"))||
           !"developer".equals(manifest.getString("channel"))||
           manifest.getLong("generation")<0||manifest.getLong("generation")>Integer.MAX_VALUE||
           manifest.getJSONArray("modules").length()>64)
            throw SecurityException("Malformed signed module catalog")

        return manifest

    }
private val PANVK_PROFILE: String = "tecno-kl7-mali-g57-mc2-v1"
@JvmStatic private fun hardwareIdentity(input: String): String {
        return input.uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")

    }
@JvmStatic private fun hardwareStatus(module: JSONObject): String {
        if(!"panvk-kl7".equals(module.optString("id")))return "SUPPORTED"

        val hw = module.optJSONObject("hardware")

        if(hw==null)return "DRIVER_METADATA_MISSING"

        if(!PANVK_PROFILE.equals(hw.optString("profile"))||
           !"TECNO".equals(hw.optString("manufacturer"))||
           !"KL7".equals(hw.optString("device"))||
           !"Mali-G57 MC2".equals(hw.optString("gpu"))||
           !"0x90930010".equals(hw.optString("gpuId"), ignoreCase = true)||
           !"Valhall".equals(hw.optString("architecture"))||
           !"Mali JM".equals(hw.optString("kernelInterface"))||
           !"r54p1".equals(hw.optString("uapiReference"))||
           !"unverified".equals(hw.optString("qualification")))
           return "DRIVER_METADATA_INVALID"

        if(!"TECNO".equals(hardwareIdentity(Build.MANUFACTURER)))return "MANUFACTURER_MISMATCH"

        if(!"KL7".equals(hardwareIdentity(Build.DEVICE))&&
           !"KL7".equals(hardwareIdentity(Build.PRODUCT))&&
           !"KL7".equals(hardwareIdentity(Build.MODEL))&&
           !"TECNOKL7".equals(hardwareIdentity(Build.MODEL))&&
           !"TECNOSPARK30PRO".equals(hardwareIdentity(Build.MODEL)))
           return "DEVICE_MISMATCH"

        // GPU-ID is a target declaration, not proof of GPU or kernel support.
        return "TARGET_MATCH_NATIVE_GPU_UNVERIFIED"

    }
@JvmStatic private fun deviceDescription(): String {
        return Build.MANUFACTURER+" "+Build.MODEL+"; device="+Build.DEVICE+
            "; product="+Build.PRODUCT+"; sdk="+Build.VERSION.SDK_INT

    }
@JvmStatic private fun compatibilityStatus(module: JSONObject): String {
        if(Build.VERSION.SDK_INT<module.optInt("minSdk",Integer.MAX_VALUE))return "SDK_TOO_OLD"

        var arm64: Boolean = false

        for (abi in Build.SUPPORTED_ABIS)if("arm64-v8a".equals(abi))arm64=true

        if(!arm64||!"arm64-v8a".equals(module.optString("abi")))return "ABI_MISMATCH"

        if("runtime".equals(module.optString("kind")))return "RUNTIME_NOT_SUPPORTED"

        return hardwareStatus(module)

    }
@JvmStatic private fun supported(module: JSONObject): Boolean {
        var reason: String = compatibilityStatus(module)

        if("panvk-kl7".equals(module.optString("id"))){
            if(reason.startsWith("TARGET_MATCH"))PostlainLogger.info("gpu","DRIVER_TARGET_MATCH",reason+" "+deviceDescription())

            else PostlainLogger.warn("gpu","DRIVER_TARGET_REJECTED",reason+" "+deviceDescription())

        }
        return "SUPPORTED".equals(reason)||"TARGET_MATCH_NATIVE_GPU_UNVERIFIED".equals(reason)

    }
@JvmStatic private fun requireId(module: JSONObject): String {
        val id = module.getString("id")
        val version = module.getString("version")

        if(!id.matches(Regex("[a-z][a-z0-9-]{2,63}"))||
           !version.matches(Regex("[0-9]{1,7}\\.[0-9]{1,7}\\.[0-9]{1,7}(?:-[a-z0-9.-]{1,24})?")))
            throw SecurityException("Invalid module identifier")

        var url: String = module.getString("url")

        if(!url.startsWith(PREFIX)||!url.substring(PREFIX.length).matches(Regex(
            "[0-9]{1,20}/[0-9]{1,10}/"+id+"/"+java.util.regex.Pattern.quote(version)+"\\.pkg")))
            throw SecurityException("Untrusted module artifact URL")

        if(!module.getString("sha256").matches(Regex("[a-f0-9]{64}"))||
           module.getLong("size")<256||module.getLong("size")>MAX_PACKAGE)
            throw SecurityException("Invalid module artifact metadata")

        return id

    }
@JvmStatic private fun hex(digest: ByteArray): String {
        var result: StringBuilder = StringBuilder()

        for (b in digest)result.append(String.format(Locale.ROOT,"%02x",b.toInt() and 255))

        return result.toString()

    }
@JvmStatic private fun streamPayload(source: InputStream, destination: File, limit: Long): String {
        var sha: MessageDigest = MessageDigest.getInstance("SHA-256")
var total: Long =0

        FileOutputStream(destination).use { out ->
 
            var buffer: ByteArray =ByteArray(32768)

var n: Int = 0

            while (true) {
                n = source.read(buffer)
                if (n == -1) break
                total+=n
if(total>limit)throw IOException("Module payload too large")

                sha.update(buffer,0,n)
out.write(buffer,0,n)

            }
            out.getFD().sync()

        }
        if(total<1)throw IOException("Empty module payload")

        return hex(sha.digest())

    }
@JvmStatic private fun deleteOwned(folder: File): Unit {
        if(!folder.exists())return

        if(java.nio.file.Files.isSymbolicLink(folder.toPath()))
            throw IOException("Cannot clean linked module directory")

        if(folder.isDirectory()){
            val children = folder.listFiles()

            if(children==null)throw IOException("Cannot enumerate module directory")

            for (child in children)deleteOwned(child)

        }
        if(!folder.delete())throw IOException("Cannot clean module path")

    }
@JvmStatic private fun preparePayload(archive: File, parent: File, module: JSONObject): File {
        val id = module.getString("id")
        val version = module.getString("version")

        var candidate: File = File(parent,id+"-"+version+".candidate")

        if(candidate.exists())deleteOwned(candidate)

        if(!candidate.mkdir())throw IOException("Unable to stage extracted module")

        try { ZipFile(archive).use { zip ->
 
            if(zip.size()!=2)throw SecurityException("Unexpected module ZIP entries")

            var entries: MutableSet<String> = HashSet()

            var enumeration: Enumeration<out ZipEntry> = zip.entries()

            while(enumeration.hasMoreElements()){
                var entry: ZipEntry = enumeration.nextElement()

                if(entry.isDirectory()||!entries.add(entry.getName())||
                   entry.getName().startsWith("/")||entry.getName().contains(".."))
                    throw SecurityException("Untrusted module ZIP path")

            }
            val metadata = zip.getEntry("module.json")

            if(metadata==null||metadata.getSize()>8192||metadata.getSize()<1)
                throw SecurityException("Missing module metadata")

            var internal: JSONObject

            zip.getInputStream(metadata).use { input ->
            ByteArrayOutputStream().use { output ->
                var buf: ByteArray =ByteArray(1024)

var n: Int = 0
while (true) {
                n = input.read(buf)
                if (n == -1) break
                    output.write(buf,0,n)
if(output.size()>8192)throw SecurityException("Module metadata oversized")

                }
                internal=JSONObject(output.toString(StandardCharsets.UTF_8.name()))

            }
            }
            if(internal.getInt("schema")!=1||!id.equals(internal.getString("id"))||
               !version.equals(internal.getString("version"))||
               !module.getString("kind").equals(internal.getString("kind"))||
               !module.getString("activation").equals(internal.getString("activation")))
                throw SecurityException("Module metadata mismatch")

            var driver: Boolean = "driver".equals(module.getString("kind"))

            var payload: String = if (driver) "payload/libvulkan_panfrost.so" else "payload/data.json"

            if(!payload.equals(internal.getString("payload")))
                throw SecurityException("Unsupported module payload")

            val entry = zip.getEntry(payload)

            if(entry==null||entry.getSize()>MAX_PAYLOAD||entry.getSize()<1||
               !entries.contains(payload))throw SecurityException("Missing module payload")

            var target: File = File(candidate,if (driver) "libvulkan_panfrost.so" else "data.json")

var actual: String = ""

            zip.getInputStream(entry).use { input ->
                actual = streamPayload(input,target,MAX_PAYLOAD)
            }
            if(!actual.equals(internal.getString("payloadSha256"))||
               target.length()!=internal.getLong("payloadBytes"))
                throw SecurityException("Module contents differ from package metadata")

            if(!driver){
                if(target.length()>8*1024*1024)throw SecurityException("Data module too large")

                FileInputStream(target).use { input ->
                    val data = input.readNBytes(target.length().toInt())
                    JSONObject(String(data,StandardCharsets.UTF_8))
                }
            }
            if(driver){
                val outer = module.optJSONObject("hardware")

                val inner = internal.optJSONObject("hardware")

                if(outer==null||inner==null||!outer.toString().equals(inner.toString()))
                    throw SecurityException("Driver hardware metadata mismatch")

                FileInputStream(target).use { elf ->
 
                    var header: ByteArray =elf.readNBytes(20)

                    if(header.size != 20 || (header[0].toInt() and 255) != 0x7f ||
                        header[1] != 'E'.code.toByte() || header[2] != 'L'.code.toByte() ||
                        header[3] != 'F'.code.toByte() || header[4].toInt() != 2 ||
                        header[5].toInt() != 1 || (header[16].toInt() and 255) != 3 ||
                        (header[18].toInt() and 255) != 183)
                        throw SecurityException("PanVK driver must be AArch64 ET_DYN ELF")

                }
            }
            if(!target.setReadOnly())throw IOException("Module payload must be immutable")

            if(!candidate.setReadable(true,true))throw IOException("Module directory not accessible")

            return candidate
            }
        }catch (failure: Exception){
            try{deleteOwned(candidate)
}catch (ignored: IOException){}
            throw failure

        }
    }
@JvmStatic private fun copyFile(input: File, output: File): Unit {
        FileInputStream(input).use { src ->
            FileOutputStream(output).use { dst ->
            var bytes: ByteArray =ByteArray(65536)

var n: Int = 0
while (true) {
                n = src.read(bytes)
                if (n == -1) break
                dst.write(bytes, 0, n)
            }

            dst.getFD().sync()

            }
        }
    }
@JvmStatic private fun sharedFolder(module: JSONObject): String {
        var type: String = module.optString("kind")

        if("driver".equals(type))return "Drivers"

        if("runtime".equals(type))return "Runtimes"

        if(module.optString("id").startsWith("lingua-"))return "Languages"

        if(module.optString("id").startsWith("theme-"))return "Themes"

        if(module.optString("id").startsWith("analyzer-"))return "Analyzer"

        return "Modules"

    }
@JvmStatic private fun mirror(context: Context, archive: File, module: JSONObject, all: JSONObject): Unit {
        if(!PostlainStorage.hasAllFilesAccess())return

        try{
            PostlainStorage.ensure(context)

            var folder: File = File(PostlainStorage.publicDataPath(),sharedFolder(module))

            if(!folder.isDirectory()&&!folder.mkdirs())throw IOException("Module mirror directory missing")

            val id = module.getString("id")
            val filename = id + "-" + module.getString("version") + ".pkg"

            val target = File(folder, filename)
            val temp = File(folder, filename + ".tmp")

            copyFile(archive,temp)

            if(target.exists()&&!target.delete())throw IOException("Cannot replace module mirror")

            if(!temp.renameTo(target))throw IOException("Cannot activate module mirror")

            val old = folder.listFiles()

            if(old!=null)for (file in old)if(file.isFile()&&
                file.getName().startsWith(id+"-")&&file.getName().endsWith(".pkg")&&
                !file.getName().equals(filename))file.delete()

            var manifests: File = File(PostlainStorage.publicDataPath(),"Manifests")

            if(!manifests.isDirectory())manifests.mkdirs()

            var tempManifest: File = File(manifests,"installed.json.tmp")

            FileOutputStream(tempManifest).use { out ->
 
                out.write(all.toString(2).toByteArray(StandardCharsets.UTF_8))
out.getFD().sync()

            }
            var finalManifest: File = File(manifests,"installed.json")

            if(finalManifest.exists()&&!finalManifest.delete())throw IOException("Unable to replace installed manifest")

            if(!tempManifest.renameTo(finalManifest))throw IOException("Unable to commit installed manifest")

        }catch (failure: Exception){
            PostlainLogger.error("modules","MODULE_MIRROR_FAILED",failure)

        }
    }

    /** Only use app-owned, bounded, digest-verified payloads; metadata alone is not trust. */@JvmStatic private fun integrityHealthy(context: Context, id: String, entry: JSONObject): Boolean {
        if(entry==null||id==null||!id.matches(Regex("[a-z][a-z0-9-]{2,63}")))return false

        var version: String = entry.optString("version","")

        var digest: String = entry.optString("payloadSha256","")

        if(!version.matches(Regex("[0-9]{1,7}\\.[0-9]{1,7}\\.[0-9]{1,7}(?:-[a-z0-9.-]{1,24})?"))||
           !digest.matches(Regex("[a-f0-9]{64}")))return false

        try{
            var owned: File = context.getDir("postlain-module-code",Context.MODE_PRIVATE).getCanonicalFile()

            var expected: File = File(owned,id+"-"+version).getCanonicalFile()

            var configured: File = File(entry.optString("path","")).getCanonicalFile()

            if(!owned.equals(expected.getParentFile())||!expected.equals(configured))
                return false

            var payload: File = File(expected,if ("driver" == entry.optString("kind")) "libvulkan_panfrost.so" else "data.json")

            return VerifiedPayload.matches(payload,digest,MAX_PAYLOAD)

        }catch (failure: Exception){
            PostlainLogger.warn("modules","MODULE_INTEGRITY_INVALID",id)

            return false

        }
    }
@JvmStatic private fun verifiedActive(context: Context, module: JSONObject): Boolean {
        val current = installed(context).optJSONObject(module.optString("id"))

        if(current==null||!module.optString("sha256").equals(current.optString("sha256")))return false

        var dir: File = File(current.optString("path",""))

        var data: File = File(dir,if ("driver" == module.optString("kind")) "libvulkan_panfrost.so" else "data.json")

        return integrityHealthy(context,module.optString("id"),current)

    }
@JvmStatic private fun stagedArchive(context: Context, module: JSONObject): File {
        val id = requireId(module)
        val version = module.getString("version")

        var folder: File = context.getDir("postlain-module-staging",Context.MODE_PRIVATE)

        var archive: File = File(folder,id+"-"+version+".pkg")

        if(archive.isFile()){
            var valid: Boolean = false

            if(archive.length()==module.getLong("size")){
                var hash: MessageDigest = MessageDigest.getInstance("SHA-256")

                FileInputStream(archive).use { input ->
 
                    var buffer: ByteArray =ByteArray(65536)

var read: Int = 0

                    while (true) {
                        read = input.read(buffer)
                        if (read == -1) break
                        hash.update(buffer, 0, read)
                    }

                }
                valid=hex(hash.digest()).equals(module.getString("sha256"))

            }
            if(valid)return archive

            if(!archive.delete())throw IOException("Cannot remove corrupt staged module")

        }
        PostlainDownloadSession.download(module.getString("url"),archive,module.getString("sha256"),
            object : PostlainDownloadSession.Listener {
                override fun progress(bytes: Long, total: Long, speed: Double) {}
                override fun reconnect(attempt: Int, delay: Long) {}
            })

        return archive

    }
@JvmStatic private fun install(context: Context, module: JSONObject, archive: File, generation: Int): Unit {
        val id = requireId(module)
        val version = module.getString("version")

        var modules: File = context.getDir("postlain-module-code",Context.MODE_PRIVATE)

        if("panvk-kl7".equals(id)&&
           !"TARGET_MATCH_NATIVE_GPU_UNVERIFIED".equals(hardwareStatus(module)))
            throw SecurityException("PanVK target rejected: "+hardwareStatus(module))

        var candidate: File = preparePayload(archive,modules,module)

        var candidatePayload: File = File(candidate,if ("driver" == module.getString("kind")) "libvulkan_panfrost.so" else "data.json")

        var payloadDigest: String = VerifiedPayload.sha256(candidatePayload,MAX_PAYLOAD)

        var active: File = File(modules,id+"-"+version)

        val all = installed(context)
        val previous = all.optJSONObject(id)

        var backup: File = File(modules,id+"-"+version+".rollback")

        if(backup.exists())deleteOwned(backup)

        if(active.exists()&&!active.renameTo(backup))throw IOException("Cannot protect previous module")

        if(!candidate.renameTo(active)){
            if(backup.exists()&&!backup.renameTo(active))
                PostlainLogger.warn("modules","RESTORE_FAILED",id)

            throw IOException("Module activation rename failed")

        }
        var value: JSONObject = JSONObject()

        value.put("version",version)
value.put("sha256",module.getString("sha256"))

        value.put("kind",module.getString("kind"))
value.put("path",active.getAbsolutePath())

        value.put("payloadSha256",payloadDigest)

        value.put("generation",generation)

        all.put(id,value)

        if(!pref(context).edit().putString("installed",all.toString())
            .putInt("generation",Math.max(pref(context).getInt("generation",0),generation)).commit()){
            deleteOwned(active)

            if(backup.exists()&&!backup.renameTo(active))
                PostlainLogger.warn("modules","RESTORE_FAILED",id)

            throw IOException("Module registry could not be committed")

        }
        mirror(context,archive,module,all)

        // A committed registry is not runtime qualification. Retain the previous
        // installed payload so a later recovery path can restore it.
        val leftovers = modules.listFiles()

        if(leftovers!=null)for (dir in leftovers){
            if(!dir.isDirectory()||java.nio.file.Files.isSymbolicLink(dir.toPath())||
               !dir.getName().startsWith(id+"-")||dir.equals(active))continue

            if(previous!=null&&dir.getAbsolutePath().equals(previous.optString("path","")))continue

            if(dir.getName().endsWith(".candidate")){
                try{deleteOwned(dir)
}catch (error: IOException){PostlainLogger.error("modules","MODULE_CLEANUP_FAILED",error)
}
            }
        }
        val old = if (previous == null) "not installed" else previous.optString("version", "unknown")

        PostlainUpdateNotice.recordModule(context,id,old,version,module.optString("changelog",""))

        if(!archive.delete())PostlainLogger.warn("modules","STAGING_CLEANUP","Package retained for later cleanup")

        PostlainLogger.info("modules","ACTIVATED",id+" version "+version+" (driver gameplay unverified)")

    }
@JvmStatic public fun dataModule(context: Context, id: String): JSONObject? {
        if(id==null||!id.matches(Regex("[a-z][a-z0-9-]{2,63}")))return null

        val active = installed(context).optJSONObject(id)

        if(active==null||"driver".equals(active.optString("kind")))return null

        var dir: File = File(active.optString("path",""))

        var file: File = File(dir,"data.json")

        if(!file.isFile()||file.length()<1||file.length()>8L*1024*1024)return null

        if(!integrityHealthy(context,id,active)){
            PostlainLogger.warn("modules","DATA_MODULE_REPAIR_REQUIRED",id)

            return null

        }
        try {
            FileInputStream(file).use { input ->
                val data = input.readNBytes(file.length().toInt())
                return JSONObject(String(data, StandardCharsets.UTF_8))
            }

        }catch (error: Exception){
            PostlainLogger.error("modules","DATA_MODULE_READ_FAILED",error)

            return null

        }
    }
@JvmStatic public fun moduleVersion(context: Context, id: String): String {
        val active = installed(context).optJSONObject(id)

        return if (active == null) "bundled" else active.optString("version", "bundled")

    }
@JvmStatic public fun driverDirectory(context: Context): String? {
        val entry = installed(context).optJSONObject("panvk-kl7")

        if(entry==null)return null

        var folder: File = File(entry.optString("path",""))

        var library: File = File(folder,"libvulkan_panfrost.so")

        return if (integrityHealthy(context,"panvk-kl7",entry)) folder.absolutePath else null

    }
@JvmStatic public fun prefetch(context: Context, completion: Runnable): Unit {
        if(context==null){completion.run()
return
}
        if(busy||!PostlainUpdater.enabled(context)||!networkAllowed(context)){
            completion.run()
return

        }
        busy=true

        IO.execute({
            try{
                var manifest: JSONObject = authenticatedManifest(readLimited(ENDPOINT))

                var generation: Int =manifest.getInt("generation")

                if(generation<pref(context).getInt("generation",0))
                    throw SecurityException("Background manifest rollback")

                var modules: JSONArray = manifest.getJSONArray("modules")

                var pending = false
                var driverSeen = false
                var driverAccepted = false

                for (i in 0 until (modules.length()))
                    if("panvk-kl7".equals(modules.getJSONObject(i).optString("id")))driverSeen=true

                for (i in 0 until (modules.length())){
                    var module: JSONObject = modules.getJSONObject(i)

                    if(!supported(module))continue

                    var id: String = requireId(module)

                    if("panvk-kl7".equals(id))driverAccepted=true

                    if(verifiedActive(context,module))continue

                    stagedArchive(context,module)

                    pending=true

                }
                if(!driverSeen)PostlainLogger.warn("gpu","DRIVER_NOT_PUBLISHED","panvk-kl7 not in signed manifest")

                if(driverSeen&&!driverAccepted)PostlainLogger.warn("gpu","DRIVER_NOT_ELIGIBLE",deviceDescription())

                state(context, if (pending) "WAITING_FOR_IDLE" else if (!driverSeen) "DRIVER_NOT_PUBLISHED" else if (!driverAccepted) "DRIVER_NOT_ELIGIBLE" else "UP_TO_DATE")

            }catch (error: Exception){
                PostlainLogger.error("modules","BACKGROUND_PREFETCH_FAILED",error)

                state(context,"BACKGROUND_RETRY")

            }finally{
                busy=false
completion.run()

            }
        })

    }
@JvmStatic public fun check(activity: Activity, manual: Boolean): Unit {
        if(activity==null||activity.isDestroyed()||activity.isFinishing()||busy||
           !PostlainUpdater.enabled(activity))return

        if(!networkAllowed(activity)){state(activity,"WAITING_FOR_NETWORK_POLICY")
return
}
        var now: Long =System.currentTimeMillis()

        if(!manual&&now-pref(activity).getLong("last_check",0)<CHECK_INTERVAL)return

        busy=true

        var context: Context = activity.getApplicationContext()

        IO.execute({
            try{
                state(context,"CHECKING")

                var manifest: JSONObject = authenticatedManifest(readLimited(ENDPOINT))

                var generation: Int =manifest.getInt("generation")

                if(generation<pref(context).getInt("generation",0))
                    throw SecurityException("Module catalog generation rollback")

                var modules: JSONArray = manifest.getJSONArray("modules")

                var activated = false
                var driverSeen = false
                var driverAccepted = false
                var driverReady = false

                for (i in 0 until (modules.length()))
                    if("panvk-kl7".equals(modules.getJSONObject(i).optString("id")))driverSeen=true

                for (i in 0 until (modules.length())){
                    var module: JSONObject = modules.getJSONObject(i)

                    if(!supported(module))continue

                    var id: String = requireId(module)

                    if("panvk-kl7".equals(id))driverAccepted=true

                    if(verifiedActive(context,module)){
                        if("panvk-kl7".equals(id))driverReady=true

                        continue

                    }
                    state(context,"DOWNLOADING_"+id)

                    var archive: File = stagedArchive(context,module)

                    if(!PostlainUpdater.isSafeForModuleActivation()){
                        state(context,"WAITING_FOR_IDLE")
                        return@execute

                    }
                    state(context,"VERIFYING_"+id)

                    install(context,module,archive,generation)

                    if("panvk-kl7".equals(id))driverReady=true

                    activated=true

                }
                val changed: Boolean = activated

                pref(context).edit().putLong("last_check",System.currentTimeMillis()).apply()

                if(!driverSeen)PostlainLogger.warn("gpu","DRIVER_NOT_PUBLISHED","panvk-kl7 not in signed manifest")

                if(driverSeen&&!driverAccepted)PostlainLogger.warn("gpu","DRIVER_NOT_ELIGIBLE",deviceDescription())

                state(context, if (!driverSeen) "DRIVER_NOT_PUBLISHED" else if (!driverAccepted) "DRIVER_NOT_ELIGIBLE" else if (!driverReady) "DRIVER_NOT_INSTALLED" else "UP_TO_DATE")

                MAIN.post({
                    if(!activity.isDestroyed()&&PostlainUpdater.isSafeForModuleActivation()){
                        if(changed&&callbackOwner.get()==activity&&activationCallback!=null)
                            activationCallback?.run()

                        PostlainUpdateNotice.showPending(activity)

                    }
                })

            }catch (error: Exception){
                state(context,"MODULE_UPDATE_FAILED")

                PostlainLogger.error("modules","MODULE_UPDATE_FAILED",error)

            }finally{busy=false
}
        })

    }
}

}


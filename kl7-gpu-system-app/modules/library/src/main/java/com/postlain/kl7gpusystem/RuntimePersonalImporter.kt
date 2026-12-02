package com.postlain.kl7gpusystem

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.ArrayList
import java.util.List
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Personal-only import of a user-selected local APK. Never uploads, publishes,
 * installs or executes third-party code. Native integration requires the original
 * Android lifecycle/JNI bridge and independent compatibility validation.
 */
class RuntimePersonalImporter {
private constructor() {}
companion object {
val REQUEST_APK: Int = 4931
private val MAX_APK: Long = 200L*1024L*1024L

    // This exact baseline was SHA-256 verified from the user-supplied APK.
private val AUDITED_APK_SHA256: String = "40e574286ea7123302807cc7989b66d980943df25861e5db28a780216daaab14"
private val MAX_ENTRY: Long = 110L*1024L*1024L
private val LIBRARIES: Array<String> = arrayOf(
        "libgtav.so","libfzvulkan.so","libngtr.so","libhook_impl.so",
        "libfile_redirect_hook.so","libgsl_alloc_hook.so","libmain_hook.so"
    )
@JvmStatic fun pick(host: FeatureHost): Unit {
        var intent: Intent = Intent(Intent.ACTION_OPEN_DOCUMENT)

        intent.setType("application/vnd.android.package-archive")

        intent.addCategory(Intent.CATEGORY_OPENABLE)

        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        try{host.startActivityForResult(intent,REQUEST_APK)
}
        catch (unavailable: RuntimeException){
            host.showInfo("GAME RUNTIME","Android cannot select the local APK file.")

        }
    }
@JvmStatic fun onResult(host: FeatureHost, requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if(requestCode!=REQUEST_APK)return false

        if(resultCode!=Activity.RESULT_OK||data==null||data.getData()==null)return true

        val source: Uri = data.data ?: return true

        Thread({
            var result: String = importLocal(host,source)

            host.runOnUiThread({
                if(!host.isDestroyed()&&!host.isFinishing())host.showInfo("PERSONAL RUNTIME",result)

            })

        },"Postlain-Local-Runtime-Importer").start()

        return true

    }
@JvmStatic private fun fingerprint(source: InputStream, limit: Long): String {
        var md: MessageDigest = MessageDigest.getInstance("SHA-256")

        var buffer: ByteArray =ByteArray(65536)
var bytes: Long =0

var amount: Int = 0

        while (true) {
            amount = source.read(buffer)
            if (amount == -1) break
            bytes+=amount

            if(bytes>limit)throw IllegalArgumentException("File exceeds import limit")

            md.update(buffer,0,amount)

        }
        var out: StringBuilder = StringBuilder(64)

        for (b in md.digest())out.append(String.format(Locale.ROOT,"%02x",b.toInt() and 0xff))

        return out.toString()

    }
@JvmStatic fun importLocal(host: FeatureHost, source: Uri): String {
        var folder: File = File(host.getNoBackupFilesDir(),"runtime-import")

        var staging: File = File(folder,"gtav-personal.apk.staging")

        var target: File = File(folder,"gtav-personal.apk")

        try {
            if(!folder.isDirectory()&&!folder.mkdirs())throw IllegalStateException("Cannot create private folder")

            var md: MessageDigest = MessageDigest.getInstance("SHA-256")

            var buf: ByteArray =ByteArray(65536)

            var size: Long =0

            (host.contentResolver.openInputStream(source) ?: throw IllegalArgumentException("APK unavailable")).use { input ->
                FileOutputStream(staging).use { out ->


var n: Int = 0

                while (true) {
                    n = input.read(buf)
                    if (n == -1) break
                    size+=n

                    if(size>MAX_APK)throw IllegalArgumentException("APK exceeds 200MB")

                    out.write(buf,0,n)
md.update(buf,0,n)

                }
            }
            }
            if(size<1000000)throw IllegalArgumentException("APK unexpectedly small")

            var hex: StringBuilder = StringBuilder()

            for (b in md.digest())hex.append(String.format(Locale.ROOT,"%02x",b.toInt() and 0xff))

            if(!AUDITED_APK_SHA256.equals(hex.toString()))
                throw IllegalArgumentException(
                    "Different APK build. Expected the exact NGLauncher version audited for POSTLAIN.")

            var libraries: JSONObject = JSONObject()

            ZipFile(staging).use { archive ->
 
                if(archive.getEntry("AndroidManifest.xml")==null||
                   archive.getEntry("classes.dex")==null)
                    throw IllegalArgumentException("Not a complete Android APK")

                for (library in LIBRARIES) {
                    var entryName: String = "lib/arm64-v8a/"+library

                    var entry: ZipEntry = archive.getEntry(entryName)

                    if(entry==null||entry.isDirectory())
                        throw IllegalArgumentException("Missing required native library: "+library)

                    if(entry.getSize()<64||entry.getSize()>MAX_ENTRY)
                        throw IllegalArgumentException("Invalid native library size: "+library)

                    // ELF64, little endian, var e_machine: AArch64 = 183.
                    archive.getInputStream(entry).use { input ->
 
                        var header: ByteArray =ByteArray(20)

                        var used: Int =0

                        while(used<header.size){
                            var n: Int =input.read(header,used,header.size-used)

                            if(n<0)break

                            used+=n

                        }
                        if(used!=header.size||header[0]!=0x7f.toByte()||
                           header[1]!='E'.code.toByte()||header[2]!='L'.code.toByte()||header[3]!='F'.code.toByte()||
                           header[4]!=2.toByte()||header[5]!=1.toByte()||
                           (header[18].toInt() and 0xff)!=183||header[19]!=0.toByte())
                            throw IllegalArgumentException("Not ARM64 ELF: "+library)

                    }
                    // Hash each member with bounded streaming; never extract executable code.
                    archive.getInputStream(entry).use { input ->
 
                        libraries.put(library,JSONObject()
                            .put("sha256",fingerprint(input,MAX_ENTRY))
                            .put("bytes",entry.getSize()))

                    }
                }
            }
            // Keep original libraries byte-for-byte, in app-private read-only storage.
            // Android's standard NativeActivity loader can resolve the user's own
            // libraries through a dedicated class-loader search path.
            val nativeDir = File(folder,"native")

            if(!nativeDir.isDirectory()&&!nativeDir.mkdirs())
                throw IllegalStateException("Cannot create private native directory")

            ZipFile(staging).use { archive ->
 
                for (library in LIBRARIES){
                    var destination: File = File(nativeDir,library)

                    var temp: File = File(nativeDir,library+".new")

                    var entry: ZipEntry = archive.getEntry("lib/arm64-v8a/"+library)

                    archive.getInputStream(entry).use { input ->
                        FileOutputStream(temp).use { out ->
                        var data: ByteArray =ByteArray(65536)
var length: Long =0

var amount: Int = 0

                        while (true) {
                            amount=input.read(data)
                            if (amount == -1) break
                            length+=amount

                            if(length>MAX_ENTRY)
                                throw IllegalArgumentException("Oversized engine library")

                            out.write(data,0,amount)

                        }
                        if(length!=entry.getSize())
                            throw IllegalArgumentException("Truncated native library: "+library)

                        }
                    }
                    if(!temp.setReadOnly())
                        throw IllegalStateException("Cannot make engine read-only")

                    if(!temp.renameTo(destination))
                        throw IllegalStateException("Cannot stage private library: "+library)

                }
            }
            // Keep original artwork in personal private storage. No game art
            // or copyrighted runtime is committed or redistributed by POSTLAIN.
            try {
                ZipFile(staging).use { artworkZip ->
 
                var artDir: File = File(folder,"artwork")

                if(artDir.isDirectory()||artDir.mkdirs()){
                    extractArtwork(artworkZip,"assets/t2/flat-art/michael.webp",
                        File(artDir,"michael.webp"))

                    extractArtwork(artworkZip,"assets/t2/img/gtav-title.png",
                        File(artDir,"title.png"))

                }
                }
            } catch (artworkError: Exception){
                PostlainLogger.warn("runtime","ARTWORK_IMPORT",
                    "Original personal cover unavailable: "+artworkError.javaClass.simpleName)

            }
            if(!staging.setReadOnly())throw IllegalStateException("Cannot protect imported APK")

            if(!staging.renameTo(target))throw IllegalStateException("Cannot activate imported APK")

            var manifest: JSONObject = JSONObject()
                .put("format","POSTLAIN_PERSONAL_GTA_NATIVE_INVENTORY_V1")
                .put("apkSha256",hex.toString())
                .put("size",size)
                .put("nativeLibraries",libraries)
                .put("nativeActivityBootstrap",true)
                .put("executableReady",false)
                .put("reason","NativeActivity bootstrap integrated; GTA gameplay on KL7 not yet verified")

            var tmp: File = File(folder,"manifest.json.staging")

            FileOutputStream(tmp).use { out ->
 
                out.write(manifest.toString(2).toByteArray(java.nio.charset.StandardCharsets.UTF_8))

            }
            if(!tmp.renameTo(File(folder,"manifest.json")))
                throw IllegalStateException("Could not write runtime manifest")

            PostlainLogger.info("runtime","PERSONAL_IMPORT","source APK inventoried in private storage; execution not enabled")

            return "Personal APK imported, all seven native libraries verified.\n"+
                "POSTLAIN NativeActivity bridge is ready for experimental Play. "+
                "Actual GTA V gameplay on KL7 remains unverified. No game binary was uploaded."

        }catch (failure: Exception){
            PostlainLogger.error("runtime","PERSONAL_IMPORT_FAILED",failure)

            return "Local APK import failed: "+failure.message

        }finally{if(staging.exists())staging.delete()
}
    }
@JvmStatic fun launch(host: FeatureHost, gameFolder: Uri, gameType: String): Unit {
        if(!imported(host)){
            host.showInfo("GAME RUNTIME","Import the personal engine APK first.")

            return

        }
        if(!RuntimeHostFolderAccess.allowed(gameFolder)){
            host.showInfo("GAME RUNTIME","Grant access to your GTA V game folder.")

            return

        }
        val intent = android.content.Intent()

        intent.setClassName(host.getPackageName(),
            "com.thegwchr.fuzzy.GTAVNativeActivity")

        if("content".equals(gameFolder.scheme, ignoreCase = true)){
            intent.setData(gameFolder)

            intent.setClipData(android.content.ClipData.newUri(
                host.getContentResolver(),"GTA V game data",gameFolder))

            intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)

        }else{
            // Never send file:// URIs between Android processes (StrictMode).
            intent.putExtra("com.postlain.runtime.GAME_FOLDER_PATH",gameFolder.getPath())

        }
        intent.putExtra("com.postlain.runtime.GAME_TYPE",gameType)

        try{
            PostlainLogger.info("runtime","NATIVE_BOOTSTRAP","Original personal engine NativeActivity requested")

            host.startActivity(intent)

        }catch (failure: RuntimeException){
            PostlainLogger.error("runtime","NATIVE_ACTIVITY_FAILED",failure)

            host.showInfo("GAME RUNTIME",
                "Original engine could not be started: "+failure.javaClass.simpleName)

        }
    }
@JvmStatic private fun extractArtwork(archive: ZipFile, key: String, destination: File): Unit {
        var entry: ZipEntry = archive.getEntry(key)

        if(entry==null||entry.isDirectory()||entry.getSize()<1024||
           entry.getSize()>3L*1024*1024)return

        archive.getInputStream(entry).use { input ->
            FileOutputStream(destination).use { out ->
            var buffer: ByteArray =ByteArray(8192)
var count: Long =0

var n: Int = 0

            while (true) {
                n=input.read(buffer)
                if (n == -1) break
                count+=n

                if(count>3L*1024*1024)
                    throw IllegalArgumentException("Original artwork exceeds limit")

                out.write(buffer,0,n)

            }
            if(count!=entry.getSize())
                throw IllegalArgumentException("Original artwork is incomplete")

            }
        }
    }
@JvmStatic fun imported(host: android.content.Context): Boolean {
        var base: File = File(host.getNoBackupFilesDir(),"runtime-import")

        if(!File(base,"gtav-personal.apk").isFile()||
           !File(base,"manifest.json").isFile())return false

        var nativeDir: File = File(base,"native")

        for (lib in LIBRARIES){
            var file: File = File(nativeDir,lib)

            if(!file.isFile()||file.length()<64||file.canWrite())return false

        }
        return true

    }
}

}


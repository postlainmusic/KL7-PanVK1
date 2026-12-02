package com.postlain.kl7gpusystem

import android.content.Context
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipFile

/** Fingerprinting does not qualify PanVK for real gameplay. */
internal object RuntimeDriverInventory {
    private const val LIMIT=256L*1024*1024
    private const val NAME="libvulkan_panfrost.so"
    private const val ZIP_NAME="lib/arm64-v8a/$NAME"
    private fun digest(stream:InputStream):String {
        val sha=MessageDigest.getInstance("SHA-256")
        val block=ByteArray(16384)
        var total=0L
        while(true) {
            val n=stream.read(block)
            if(n<0)break
            total+=n
            check(total<=LIMIT){"Driver exceeds inventory limit"}
            sha.update(block,0,n)
        }
        check(total>=1024){"Driver file unexpectedly small"}
        val hex="0123456789abcdef"
        val value=buildString {
            for(b in sha.digest()){
                append(hex[(b.toInt() ushr 4) and 15])
                append(hex[b.toInt() and 15])
            }
        }
        return "$value ($total bytes)"
    }
    @JvmStatic fun inspect(context:Context):String {
        val out=StringBuilder("POSTLAIN GPU DRIVER INVENTORY\n")
        out.append("Hardware: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
        out.append("Drivers are not installed or executed by this check.\n")
        val modular=PostlainModuleManager.driverDirectory(context)
        if(modular!=null) {
            try {
                FileInputStream(File(modular,NAME)).use {
                    out.append("PanVK source: signed POSTLAIN private module\n")
                    out.append("PanVK SHA-256: ").append(digest(it)).append('\n')
                }
                out.append("PanVK GTA V qualification: NOT VERIFIED\nStock Android Vulkan remains available.\n")
                return out.toString()
            }catch(error:Exception){PostlainLogger.error("gpu","MODULAR_DRIVER_INVENTORY",error)}
        }
        val info=context.applicationInfo
        val file=File(info.nativeLibraryDir,NAME)
        try {
            val fingerprint:String
            val source:String
            if(file.isFile && file.canRead()) {
                fingerprint=FileInputStream(file).use { digest(it) }
                source="APK private extracted library"
            }else {
                ZipFile(info.sourceDir).use { zip ->
                    val entry=zip.getEntry(ZIP_NAME)
                    if(entry==null) {
                        out.append("PanVK: not present in inspected base APK\nStock Android Vulkan: separately managed by OS\n")
                        return out.toString()
                    }
                    check(entry.size<=LIMIT){"Driver archive entry too large"}
                    fingerprint=zip.getInputStream(entry).use { digest(it) }
                }
                source="APK private packaged library"
            }
            out.append("PanVK source: ").append(source).append('\n')
            out.append("PanVK SHA-256: ").append(fingerprint).append('\n')
            out.append("PanVK GTA V qualification: NOT VERIFIED\nStock Vulkan fallback remains available via Android.\n")
            PostlainLogger.info("gpu","DRIVER_INVENTORY","PanVK package fingerprint checked; GTA unqualified")
        }catch(error:Exception) {
            out.append("PanVK inventory: ").append(error.javaClass.simpleName).append(" (no driver activated)\n")
            PostlainLogger.error("gpu","DRIVER_INVENTORY_FAILED",error)
        }
        return out.toString()
    }
}

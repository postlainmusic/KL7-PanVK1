package com.postlain.kl7gpusystem

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.util.Locale

/** Bounded game-data checks, never executing or altering game files. */
internal object GameDataPreflight {
    class Report @JvmOverloads constructor(@JvmField val complete: Boolean, @JvmField val summary: String)

    private fun folder(base: DocumentFile?, name: String): DocumentFile? =
        base?.takeIf { it.isDirectory }?.listFiles()?.firstOrNull { it.isDirectory && name.equals(it.name, true) }

    private fun file(base: DocumentFile?, name: String): DocumentFile? =
        base?.takeIf { it.isDirectory }?.listFiles()?.firstOrNull { it.isFile && name.equals(it.name, true) }

    private fun inspect(context: Context, root: DocumentFile?, label: String, log: StringBuilder): Boolean {
        val entry = file(root, label)
        if (entry == null) { log.append(label).append(": MISSING\n"); return false }
        if (!entry.canRead()) { log.append(label).append(": ACCESS DENIED\n"); return false }
        return try {
            context.contentResolver.openInputStream(entry.uri)?.use { input ->
                val header = ByteArray(4)
                var total = 0
                while (total < header.size) {
                    val n = input.read(header, total, header.size - total)
                    if (n < 0) break
                    if (n == 0) continue
                    total += n
                }
                if (total < 4) {
                    log.append(label).append(": EMPTY OR SHORT FILE\n")
                    return false
                }
                if (label.lowercase(Locale.ROOT).endsWith(".rpf")) {
                    val valid = header[0] == 'R'.code.toByte() && header[1] == 'P'.code.toByte() && header[2] == 'F'.code.toByte()
                    log.append(label).append(if (valid) ": READABLE RPF\n" else ": READABLE, UNKNOWN HEADER\n")
                } else if (label.lowercase(Locale.ROOT).endsWith(".exe")) {
                    val valid = header[0] == 'M'.code.toByte() && header[1] == 'Z'.code.toByte()
                    log.append(label).append(if (valid) ": READABLE PE HEADER\n" else ": UNKNOWN EXECUTABLE HEADER\n")
                } else log.append(label).append(": READABLE\n")
                true
            } ?: run { log.append(label).append(": UNAVAILABLE\n"); false }
        } catch (failure: Exception) {
            log.append(label).append(": READ ERROR (").append(failure.javaClass.simpleName).append(")\n")
            false
        }
    }

    @JvmStatic fun examine(context: Context, uri: Uri?, gameType: String): Report {
        if (uri == null) return Report(false, "Game folder is missing.")
        val log = StringBuilder("POSTLAIN GTA V DATA PREFLIGHT\n")
        log.append("Checks only game data. This is not GTA execution or GPU qualification.\n")
        return try {
            val root = if ("file".equals(uri.scheme, true)) DocumentFile.fromFile(File(uri.path ?: ""))
                else DocumentFile.fromTreeUri(context, uri)
            if (root == null || !root.isDirectory || !root.canRead())
                return Report(false, "Game folder unavailable. Re-grant SAF folder permission.")
            val nested = folder(root, "game") ?: root
            val data = if (file(root, "common.rpf") != null) root else nested
            val ok = when (gameType) {
                "GTA_V_NATIVE_DATA" -> {
                    val common = inspect(context, data, "common.rpf", log)
                    val android = inspect(context, data, "androida.rpf", log)
                    val update = inspect(context, folder(root, "update") ?: folder(nested, "update"), "update.rpf", log)
                    common && android && update
                }
                "GTA_V_WINDOWS_DATA" -> {
                    val exeName = if (file(root, "gta5.exe") != null) "gta5.exe" else "playgtav.exe"
                    val executable = inspect(context, root, exeName, log)
                    var packages = inspect(context, root, "x64a.rpf", log)
                    if (!packages) packages = folder(root, "x64") != null
                    executable && packages
                }
                else -> { log.append("Signature is incomplete or unsupported.\n"); false }
            }
            log.append("Game data: ").append(if (ok) "REQUIRED FILES READABLE" else "INCOMPLETE OR INACCESSIBLE")
            log.append("\nExecutable runtime: NOT VERIFIED")
            log.append("\nKL7 GPU/graphics: NOT TESTED BY THIS CHECK")
            PostlainLogger.info("gtav", "DATA_PREFLIGHT", "$gameType " + if (ok) "FILES_READABLE" else "FAILED")
            Report(ok, log.toString())
        } catch (failure: RuntimeException) {
            PostlainLogger.error("gtav", "DATA_PREFLIGHT_ERROR", failure)
            Report(false, "Game data could not be checked: " + failure.javaClass.simpleName + ". See POSTLAIN Logs.")
        }
    }
}

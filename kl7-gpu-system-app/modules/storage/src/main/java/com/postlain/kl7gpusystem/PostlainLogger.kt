package com.postlain.kl7gpusystem

import android.content.Context
import android.os.Build
import android.os.Environment
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.HashSet
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** POSTLAIN-owned private diagnostic journal; never reads another app's log. */
object PostlainLogger {
    private const val MAX_LOG = 1024L * 1024L
    private const val MAX_QUEUE = 2L * 1024L * 1024L
    private val LOCK = Any()
    private val IO = Executors.newSingleThreadExecutor { task ->
        Thread(task, "POSTLAIN-LogWriter").apply { isDaemon = true }
    }

    @Volatile private var app: Context? = null
    @Volatile private var initialized = false
    @Volatile private var storageFailure = ""

    @JvmStatic fun initialize(context: Context) {
        if (initialized) return
        synchronized(LOCK) {
            if (initialized) return
            app = context.applicationContext
            initialized = true
        }
        info("launcher", "BOOT", "POSTLAIN application initialized")
        syncPublic()
    }

    private fun sanitize(value: String?, max: Int): String {
        if (value == null) return ""
        var text = value.replace('\n', ' ').replace('\r', ' ')
        text = text.replace(Regex("""(?i)Bearer\s+[A-Za-z0-9._-]+"""), "Bearer [REDACTED]")
        text = text.replace(Regex("""(?i)(authorization|password|token|secret|api[_-]?key)\s*[:=]\s*[^\s,]+"""), "$1=[REDACTED]")
        text = text.replace(Regex("""(?i)(/storage/emulated/0|/data/user/0|/data/data)/[^\s,]+"""), "[LOCAL_PATH]")
        text = text.replace(Regex("""[\p{Cntrl}]"""), " ")
        return text.take(max)
    }

    private fun component(name: String?): String {
        val result = (name ?: "launcher").lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9_-]"), "")
        return if (result.isEmpty()) "launcher" else result.take(24)
    }

    private fun stack(failure: Throwable?): String {
        if (failure == null) return "unknown"
        val result = StringBuilder(failure.javaClass.name)
        failure.stackTrace.take(5).forEach { frame ->
            result.append(" | ").append(frame.className).append('.')
                .append(frame.methodName).append(':').append(frame.lineNumber)
        }
        return sanitize(result.toString(), 350)
    }

    private fun make(level: String, part: String, code: String, message: String?): JSONObject {
        val item = JSONObject()
        try {
            item.put("id", UUID.randomUUID().toString())
            item.put("ts", System.currentTimeMillis())
            item.put("level", level)
            item.put("component", component(part))
            item.put("code", sanitize(code, 64))
            item.put("message", sanitize(message, 360))
            item.put("pid", android.os.Process.myPid())
            item.put("sdk", Build.VERSION.SDK_INT)
            item.put("thread", sanitize(Thread.currentThread().name, 60))
        } catch (_: Exception) {}
        return item
    }

    @JvmStatic fun info(part: String, code: String, message: String) =
        record("INFO", part, code, message, false)

    @JvmStatic fun warn(part: String, code: String, message: String) =
        record("WARN", part, code, message, true)

    @JvmStatic fun error(part: String, code: String, message: String) =
        record("ERROR", part, code, message, true)

    @JvmStatic fun error(part: String, code: String, failure: Throwable) =
        record("ERROR", part, code, stack(failure), true)

    @JvmStatic fun fatal(part: String, code: String, failure: Throwable) {
        synchronized(LOCK) { store(make("FATAL", part, code, stack(failure)), true) }
    }

    @JvmStatic fun captureReport(part: String, code: String, report: String?) {
        if (report == null) {
            warn(part, code + "_EMPTY", "Native report not available")
            return
        }
        var count = 0
        for (line in report.split(Regex("\\r?\\n"))) {
            if (line.isBlank()) continue
            if (Regex("""(?i).*\b(FAIL|FAILED|ERROR|VK_ERROR|CRASH)\b.*""").matches(line)) {
                warn(part, code + "_FAIL", line)
            } else if (count < 40) {
                info(part, code, line)
            }
            count++
            if (count >= 120) break
        }
        info(part, code + "_DONE", "Native report lines=" + count)
    }

    private fun record(level: String, part: String, code: String, message: String, pending: Boolean) {
        if (!initialized) return
        val entry = make(level, part, code, message)
        IO.execute { synchronized(LOCK) { store(entry, pending) } }
    }

    private fun privateDir(): File? {
        val context = app ?: return null
        val folder = File(context.filesDir, "postlain-diagnostics")
        return if (folder.isDirectory || folder.mkdirs()) folder else null
    }

    private fun publicDir(): File? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
            !Environment.isExternalStorageManager() ||
            Environment.getExternalStorageState() != Environment.MEDIA_MOUNTED) return null
        val folder = File(File(Environment.getExternalStorageDirectory(), "POSTLAIN_LAUNCHER/launcherdata"), "Logs")
        return if ((folder.isDirectory || folder.mkdirs()) && folder.canWrite()) folder else null
    }

    private fun name(entry: JSONObject): String {
        val date = SimpleDateFormat("yyyyMMdd", Locale.ROOT)
            .format(Date(entry.optLong("ts", System.currentTimeMillis())))
        return component(entry.optString("component")) + "-" + date + ".jsonl"
    }

    private fun rotate(file: File) {
        for (i in 3 downTo 1) {
            val old = File(file.path + "." + i)
            if (i == 3) old.delete()
            else if (old.exists()) old.renameTo(File(file.path + "." + (i + 1)))
        }
        if (file.exists()) file.renameTo(File(file.path + ".1"))
    }

    @Throws(IOException::class)
    private fun append(file: File, value: String, limit: Long) {
        if (file.length() > limit) rotate(file)
        FileOutputStream(file, true).use { output ->
            output.write(value.toByteArray(StandardCharsets.UTF_8))
            output.write('\n'.code)
            output.fd.sync()
        }
    }

    @Throws(IOException::class)
    private fun copy(input: File, output: File) {
        FileInputStream(input).use { source ->
            FileOutputStream(output).use { dest ->
                source.copyTo(dest, 8_192)
            }
        }
    }

    private fun prune(dir: File?) {
        if (dir == null) return
        val files = dir.listFiles() ?: return
        val cutoff = System.currentTimeMillis() - 10L * 86_400_000L
        val pattern = Regex("[a-z0-9_-]+-[0-9]{8}[.]jsonl([.][1-3])?")
        for (file in files) {
            if (file.isFile && file.lastModified() < cutoff && pattern.matches(file.name))
                file.delete()
        }
    }

    private fun store(entry: JSONObject, pending: Boolean) {
        val line = entry.toString()
        val privateFolder = privateDir()
        if (privateFolder != null) try {
            append(File(privateFolder, name(entry)), line, MAX_LOG)
            if (pending) append(File(privateFolder, "pending.jsonl"), line, MAX_QUEUE)
        } catch (failure: IOException) {
            storageFailure = failure.javaClass.simpleName
            Log.e("POSTLAIN_LOGS", "Private journal write failed", failure)
        }

        val shared = publicDir()
        if (shared != null) try {
            val dest = File(shared, name(entry))
            if (!dest.exists() && privateFolder != null) {
                val origin = File(privateFolder, name(entry))
                if (origin.isFile) copy(origin, dest)
            } else append(dest, line, MAX_LOG)
            prune(shared)
        } catch (failure: Exception) {
            storageFailure = failure.javaClass.simpleName
            Log.w("POSTLAIN_LOGS", "Shared Logs mirror unavailable; private journal remains")
        }
    }

    @JvmStatic fun syncPublic() {
        if (!initialized) return
        IO.execute {
            synchronized(LOCK) {
                val source = privateDir() ?: return@synchronized
                val dest = publicDir() ?: return@synchronized
                val pattern = Regex("[a-z0-9_-]+-[0-9]{8}[.]jsonl([.][1-3])?")
                val files = source.listFiles { _, name -> pattern.matches(name) } ?: return@synchronized
                for (file in files) {
                    val target = File(dest, file.name)
                    if (!target.exists()) try {
                        copy(file, target)
                    } catch (failure: IOException) {
                        storageFailure = failure.javaClass.simpleName
                    }
                }
                prune(source)
                prune(dest)
            }
        }
    }

    /** Only Diagnostics with explicit owner consent and pairing can send this queue. */
    @JvmStatic fun pendingBatch(count: Int): JSONArray {
        val result = JSONArray()
        if (!initialized) return result
        try {
            IO.submit(Runnable {}).get(3, TimeUnit.SECONDS)
        } catch (_: Exception) {}
        synchronized(LOCK) {
            val dir = privateDir() ?: return result
            for (n in 3 downTo 0) {
                val file = File(dir, if (n == 0) "pending.jsonl" else "pending.jsonl." + n)
                if (!file.isFile) continue
                try {
                    BufferedReader(InputStreamReader(FileInputStream(file), StandardCharsets.UTF_8)).use { reader ->
                        var chars = 0
                        while (result.length() < minOf(24, count)) {
                            val line = reader.readLine() ?: break
                            if (chars + line.length > 7_400) break
                            result.put(JSONObject(line))
                            chars += line.length
                        }
                    }
                } catch (_: Exception) {}
                if (result.length() > 0) break
            }
            return result
        }
    }

    @JvmStatic fun acknowledge(sent: JSONArray?) {
        if (!initialized || sent == null || sent.length() == 0) return
        val ids = HashSet<String>()
        for (index in 0 until sent.length()) {
            sent.optJSONObject(index)?.let { ids.add(it.optString("id")) }
        }
        IO.execute {
            synchronized(LOCK) {
                val dir = privateDir() ?: return@synchronized
                for (n in 3 downTo 0) {
                    val from = File(dir, if (n == 0) "pending.jsonl" else "pending.jsonl." + n)
                    if (!from.isFile) continue
                    val temp = File(dir, "pending-ack-" + n)
                    try {
                        BufferedReader(InputStreamReader(FileInputStream(from), StandardCharsets.UTF_8)).use { reader ->
                            BufferedWriter(OutputStreamWriter(FileOutputStream(temp), StandardCharsets.UTF_8)).use { writer ->
                                while (true) {
                                    val line = reader.readLine() ?: break
                                    if (JSONObject(line).optString("id") !in ids) {
                                        writer.write(line)
                                        writer.newLine()
                                    }
                                }
                            }
                        }
                    } catch (_: Exception) {
                        temp.delete()
                        continue
                    }
                    if (!temp.renameTo(from)) temp.delete()
                }
            }
        }
    }

    @JvmStatic fun location(): String =
        "POSTLAIN_LAUNCHER/launcherdata/Logs (when storage access is granted); " +
            "private journal enabled" +
            if (storageFailure.isEmpty()) "" else "; last I/O=" + storageFailure
}

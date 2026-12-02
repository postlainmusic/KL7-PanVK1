package com.postlain.kl7gpusystem

import android.os.SystemClock
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.regex.Pattern

/** Resumable authenticated release transfer; transport completion is not verification. */
internal object PostlainDownloadSession {
    interface Listener {
        fun progress(bytes: Long, total: Long, bytesPerSecond: Double)
        fun reconnect(attempt: Int, delayMs: Long)
    }

    private const val MAX_ATTEMPTS = 6
    private const val MAX_APK = 180L * 1024 * 1024
    private const val CLOUDFLARE_HOST = "postlain-continuum.postlain-music.workers.dev"
    private val range = Pattern.compile("bytes (\\d+)-(\\d+)/(\\d+)")
    private val cloudflarePath = Pattern.compile("^/v2/android/developer/[0-9]{1,20}/[0-9]{1,10}/POSTLAIN-Console[.]apk$")
    private val modulePath = Pattern.compile("^/v3/android/developer/modules/[0-9]{1,20}/[0-9]{1,10}/[a-z][a-z0-9-]{2,63}/[0-9A-Za-z.-]{1,64}[.]pkg$")

    private fun trusted(url: URL): Boolean {
        if (!url.protocol.equals("https", true) || url.userInfo != null ||
            (url.port != -1 && url.port != 443)) return false
        val host = url.host.lowercase(Locale.ROOT)
        if (host == CLOUDFLARE_HOST)
            return (cloudflarePath.matcher(url.path).matches() ||
                modulePath.matcher(url.path).matches()) && url.query == null && url.ref == null
        return host == "github.com" || host == "release-assets.githubusercontent.com" ||
            host == "objects.githubusercontent.com" || host == "github-releases.githubusercontent.com"
    }

    private class Response(
        val connection: HttpURLConnection,
        val partial: Boolean,
        val total: Long
    ) : AutoCloseable {
        val stream = connection.inputStream
        override fun close() {
            try { stream.close() } finally { connection.disconnect() }
        }
    }

    private fun open(link: String, offset: Long): Response {
        var url = URL(link)
        repeat(8) {
            if (!trusted(url)) throw SecurityException("Unsafe release host")
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 12000
            connection.readTimeout = 25000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept-Encoding", "identity")
            connection.setRequestProperty("User-Agent", "POSTLAIN-Console/OTA")
            if (offset > 0) connection.setRequestProperty("Range", "bytes=$offset-")
            val code = connection.responseCode
            if (code in 300..399) {
                val next = connection.getHeaderField("Location")
                connection.disconnect()
                if (next == null) throw IOException("Missing redirect")
                url = URL(url, next)
            } else {
                if (code != 200 && code != 206) {
                    connection.disconnect()
                    throw IOException("HTTP $code")
                }
                val partial = code == 206
                val total = if (partial) {
                    val contentRange = connection.getHeaderField("Content-Range") ?: ""
                    val matcher = range.matcher(contentRange)
                    if (!matcher.matches()) {
                        connection.disconnect()
                        throw IOException("Invalid Content-Range")
                    }
                    val from = matcher.group(1)!!.toLong()
                    val to = matcher.group(2)!!.toLong()
                    val length = matcher.group(3)!!.toLong()
                    if (from != offset || to < from || length <= to || length > MAX_APK) {
                        connection.disconnect()
                        throw IOException("Wrong Content-Range")
                    }
                    length
                } else {
                    val length = connection.contentLengthLong
                    if (length > MAX_APK) {
                        connection.disconnect()
                        throw IOException("APK oversized")
                    }
                    length
                }
                return Response(connection, partial, total)
            }
        }
        throw IOException("Too many release redirects")
    }

    private fun checksum(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        BufferedInputStream(FileInputStream(file)).use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { String.format(Locale.ROOT, "%02x", it.toInt() and 255) }
    }

    @JvmStatic fun download(url: String, apk: File, expected: String, listener: Listener): File {
        if (!expected.matches(Regex("[a-f0-9]{64}"))) throw SecurityException("Invalid release digest")
        if (apk.isFile && expected == checksum(apk)) return apk
        if (apk.exists() && !apk.delete()) throw IOException("Cannot clear obsolete APK")
        val part = File(apk.parentFile, apk.name + ".part")
        if (part.isFile && part.length() > 0 && expected == checksum(part)) {
            if (!part.renameTo(apk)) throw IOException("Cannot finalize recovered APK")
            return apk
        }
        if (part.isFile && part.length() > MAX_APK && !part.delete()) throw IOException("Oversized partial APK")
        var checksumRestarts = 0
        var last: Exception? = null
        for (attempt in 1..MAX_ATTEMPTS) {
            var offset = if (part.isFile) part.length() else 0L
            if (offset > 0 && expected == checksum(part)) {
                if (!part.renameTo(apk)) throw IOException("Cannot finalize complete partial APK")
                return apk
            }
            val began = SystemClock.elapsedRealtime()
            var lastUi = 0L
            try {
                open(url, offset).use { response ->
                    if (offset > 0 && !response.partial) {
                        if (!part.delete()) throw IOException("Cannot restart unresumable transfer")
                        offset = 0L
                    }
                    val base = offset
                    val total = response.total
                    var current = offset
                    FileOutputStream(part, offset > 0).use { output ->
                        val buffer = ByteArray(65536)
                        while (true) {
                            val count = response.stream.read(buffer)
                            if (count < 0) break
                            current += count
                            if (current > MAX_APK || (total > 0 && current > total)) throw IOException("Invalid transfer length")
                            output.write(buffer, 0, count)
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastUi >= 220) {
                                listener.progress(current, total, (current - base) * 1000.0 / maxOf(1L, now - began))
                                lastUi = now
                            }
                        }
                        output.fd.sync()
                    }
                    listener.progress(current, total, (current - base) * 1000.0 / maxOf(1L, SystemClock.elapsedRealtime() - began))
                    if (total > 0 && current != total) throw IOException("Truncated transfer")
                    if (expected == checksum(part)) {
                        if (!part.renameTo(apk)) throw IOException("Cannot finalize verified APK")
                        return apk
                    }
                    checksumRestarts++
                    if (!part.delete()) throw IOException("Cannot clear corrupted APK")
                    if (checksumRestarts >= 2) throw SecurityException("APK checksum mismatch")
                    last = IOException("Checksum mismatch; restarting clean download")
                }
            } catch (failure: SecurityException) {
                throw failure
            } catch (failure: Exception) {
                last = failure
            }
            if (attempt < MAX_ATTEMPTS) {
                val delay = minOf(16000L, 1000L shl (attempt - 1))
                listener.reconnect(attempt, delay)
                try {
                    Thread.sleep(delay)
                } catch (failure: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw IOException("Update interrupted", failure)
                }
            }
        }
        throw IOException("Transfer retries exhausted", last)
    }
}

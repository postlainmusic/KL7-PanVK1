package com.postlain.kl7gpusystem.lingua

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.Base64
import java.util.LinkedHashMap
import java.util.concurrent.Executors

/** Signed, non-executable Lingua data packs. Rejects tampering, downgrade and replay. */
class AndroidLinguaPackUpdater(
    context: Context,
    private val owner: AndroidLinguaController,
    private val prefs: SharedPreferences
) {
    companion object {
        private const val TAG = "PostlainLingua"
        private const val ENDPOINT = "https://postlain-lingua.postlain-music.workers.dev"
        private const val PUBLIC_KEY = "MCowBQYDK2VwAyEAR0moRq9GZ/pBk3tLdGBYe+AV09P5AWZ05xHhKZ4dD84="
        private const val MAX_HTTP_BYTES = 512 * 1024
        private fun versionKey(tag: String) = "lingua.pack.version.$tag"
        private fun hashKey(tag: String) = "lingua.pack.hash.$tag"
    }

    private data class PackageData(
        val locale: String,
        val version: Int,
        val sha256: String,
        val envelope: String,
        val messages: Map<String, String>
    )

    private val app = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun loadCached() {
        val directory = File(app.filesDir, "lingua-packs")
        val files = directory.listFiles() ?: return
        for (file in files.take(64)) {
            if (!file.name.matches(Regex("[A-Za-z0-9-]{2,64}\\.pllang")) ||
                file.length() < 32 || file.length() > MAX_HTTP_BYTES) continue
            try {
                val pack = parse(String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8))
                if (file.name != pack.locale + ".pllang" || !isAllowedVersion(pack)) continue
                if (Build.VERSION.SDK_INT >= 33) owner.registerVerified(pack.locale, pack.messages)
            } catch (error: Exception) {
                Log.w(TAG, "Cached catalog rejected: " + error.javaClass.simpleName)
            }
        }
    }

    fun start() {
        worker.execute {
            try {
                val index = JSONObject(get("/v1/catalogs"))
                if (index.getInt("schema") != 1) throw IllegalArgumentException("Unknown registry schema")
                val list = index.getJSONArray("locales")
                for (i in 0 until minOf(32, list.length())) {
                    if (Thread.currentThread().isInterrupted) break
                    try {
                        val advertised = list.getJSONObject(i)
                        val locale = LinguaRuntime.canonical(advertised.getString("locale"))
                        if (!locale.matches(Regex("[A-Za-z0-9-]{2,64}"))) continue
                        val version = advertised.getInt("version")
                        if (version < 1 || version <= prefs.getInt(versionKey(locale), 0)) continue
                        val pack = parse(get("/v1/catalog/$locale"))
                        if (pack.locale != locale || pack.version != version || !isAllowedVersion(pack))
                            throw SecurityException("Catalog replay or mismatch")
                        save(pack)
                        main.post { owner.registerVerified(pack.locale, pack.messages) }
                    } catch (error: Exception) {
                        Log.w(TAG, "Remote catalog skipped: " + error.javaClass.simpleName)
                    }
                }
            } catch (error: Exception) {
                Log.d(TAG, "Signed language update unavailable: " + error.javaClass.simpleName)
            }
        }
    }

    fun shutdown() { worker.shutdownNow() }

    private fun isAllowedVersion(pack: PackageData): Boolean {
        val old = prefs.getInt(versionKey(pack.locale), 0)
        if (pack.version < old) return false
        val previous = prefs.getString(hashKey(pack.locale), "") ?: ""
        return pack.version != old || previous.isEmpty() || previous == pack.sha256
    }

    @Throws(Exception::class)
    private fun get(path: String): String {
        val url = URL(ENDPOINT + path)
        if (!url.protocol.equals("https", true) ||
            !url.host.equals("postlain-lingua.postlain-music.workers.dev", true))
            throw SecurityException("Untrusted pack origin")
        val connection = url.openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 5_000
        connection.readTimeout = 5_000
        connection.setRequestProperty("Accept", "application/json")
        return try {
            if (connection.responseCode != 200) throw IOException("Catalog HTTP status")
            connection.inputStream.use { input ->
                val data = ByteArrayOutputStream()
                val chunk = ByteArray(8_192)
                while (true) {
                    val count = input.read(chunk)
                    if (count < 0) break
                    if (data.size() + count > MAX_HTTP_BYTES) throw IOException("Catalog too large")
                    data.write(chunk, 0, count)
                }
                String(data.toByteArray(), StandardCharsets.UTF_8)
            }
        } finally {
            connection.disconnect()
        }
    }

    @Throws(Exception::class)
    private fun parse(raw: String): PackageData {
        val envelope = JSONObject(raw)
        if (envelope.getInt("schema") != 1) throw SecurityException("Unknown pack schema")
        val locale = LinguaRuntime.canonical(envelope.getString("locale"))
        val version = envelope.getInt("version")
        val payload = Base64.getDecoder().decode(envelope.getString("payload"))
        val digest = envelope.getString("sha256")
        if (!LinguaPackVerifier.verify(
                locale, version, payload, digest, envelope.getString("signature"), PUBLIC_KEY))
            throw SecurityException("Bad catalog signature")
        val decoded = JSONObject(String(payload, StandardCharsets.UTF_8))
        if (decoded.length() !in 1..10_000) throw SecurityException("Bad entry count")
        val entries = LinkedHashMap<String, String>()
        val keys = decoded.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = decoded.get(key)
            if (value !is String) throw SecurityException("Invalid value type")
            entries[key] = value
        }
        LinguaRuntime().register(locale, entries)
        return PackageData(locale, version, digest, raw, entries)
    }

    @Throws(Exception::class)
    private fun save(pack: PackageData) {
        val folder = File(app.filesDir, "lingua-packs")
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Pack folder unavailable")
        val target = File(folder, pack.locale + ".pllang")
        val pending = File(folder, pack.locale + ".pending")
        val backup = File(folder, pack.locale + ".backup")
        val content = pack.envelope.toByteArray(StandardCharsets.UTF_8)
        if (content.size > MAX_HTTP_BYTES) throw SecurityException("Pack too large")
        FileOutputStream(pending).use { output ->
            output.write(content)
            output.flush()
            output.fd.sync()
        }
        if (backup.exists() && !backup.delete()) throw IOException("Stale backup")
        if (target.exists() && !target.renameTo(backup)) throw IOException("Backup failure")
        if (!pending.renameTo(target)) {
            if (backup.exists()) backup.renameTo(target)
            throw IOException("Atomic replacement failed")
        }
        if (!prefs.edit().putInt(versionKey(pack.locale), pack.version)
                .putString(hashKey(pack.locale), pack.sha256).commit()) {
            target.delete()
            if (backup.exists()) backup.renameTo(target)
            throw IOException("Version marker failed")
        }
        if (backup.exists()) backup.delete()
    }
}

package com.postlain.kl7gpusystem

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.Executors

/**
 * Signed declarative firmware only: never downloads executable Java, DEX, scripts or native code.
 * Maintains two app-private slots and boot rollback on an unhealthy trial.
 */
class PostlainFirmware(private val host: ConsoleHost) {
    companion object {
        private const val ENDPOINT =
            "https://postlain-continuum.postlain-music.workers.dev/v1/firmware"
        private const val PUBLIC_KEY =
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEaSjMIgL4uuSOHreUfmHnNlwm1iz+A0V/upqTc8D3zPEpmldixRa8atSRsJ02jGtlbylARBuxLBybb2wMWuEMdw=="
        private const val PREF = "postlain_firmware"
        private const val CHECK_INTERVAL_MS = 5L * 60L * 1000L
        private const val MAX_ENVELOPE = 16_384
        private const val MAX_PAYLOAD = 4_096
        private fun other(current: String): String = if (current == "A") "B" else "A"
    }

    private data class Verified(
        val generation: Int,
        val animations: Boolean,
        val envelope: String
    )

    private val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    @Volatile private var foreground = false
    @Volatile private var busy = false
    @Volatile private var stopped = false
    private var generation = 0
    private var animationsEnabled = true

    private val loop = object : Runnable {
        override fun run() {
            if (!foreground || stopped) return
            check()
            ui.postDelayed(this, CHECK_INTERVAL_MS)
        }
    }

    private fun prefs(): SharedPreferences = host.getSharedPreferences(PREF, 0)

    fun animationsEnabled(): Boolean = animationsEnabled
    fun generation(): Int = generation
    fun state(): String = prefs().getString("last_status", "DEFAULT") ?: "DEFAULT"

    private fun file(slot: String): File =
        File(File(host.filesDir, "postlain-firmware"), "slot-" + slot + ".json")

    private fun verify(raw: String?): Verified {
        if (raw == null || raw.length > MAX_ENVELOPE)
            throw SecurityException("firmware_size")
        val envelope = JSONObject(raw)
        if (envelope.getInt("schema") != 1 || envelope.getString("algorithm") != "ES256")
            throw SecurityException("firmware_protocol")
        val payload = Base64.decode(envelope.getString("payload"), Base64.DEFAULT)
        val signature = Base64.decode(envelope.getString("signature"), Base64.DEFAULT)
        if (payload.size > MAX_PAYLOAD || signature.size > 80)
            throw SecurityException("firmware_payload_size")

        val publicKey = KeyFactory.getInstance("EC").generatePublic(
            X509EncodedKeySpec(Base64.decode(PUBLIC_KEY, Base64.DEFAULT))
        )
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(publicKey)
        verifier.update(payload)
        if (!verifier.verify(signature)) throw SecurityException("firmware_signature")

        val config = JSONObject(String(payload, StandardCharsets.UTF_8))
        if (config.getInt("schema") != 1 ||
            config.getString("channel") != "developer" ||
            config.getString("apply") != "on_idle")
            throw SecurityException("firmware_schema")

        val next = config.getInt("generation")
        if (next <= 0) throw SecurityException("firmware_generation")
        if (config.opt("animation_enabled") !is Boolean)
            throw SecurityException("firmware_flag_type")
        return Verified(next, config.getBoolean("animation_enabled"), raw)
    }

    private fun load(slot: String): Verified? {
        return try {
            val storage = AtomicFile(file(slot))
            storage.openRead().use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(2_048)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > MAX_ENVELOPE)
                        throw IOException("firmware_oversize")
                    output.write(buffer, 0, count)
                }
                verify(output.toString(StandardCharsets.UTF_8.name()))
            }
        } catch (_: Exception) {
            null
        }
    }

    fun boot() {
        val pref = prefs()
        var current = pref.getString("active", "A") ?: "A"
        if (current != "A" && current != "B") current = "A"
        if (pref.getBoolean("trial", false)) {
            val failures = pref.getInt("trial_boots", 0) + 1
            if (failures >= 2) {
                val fallback = other(current)
                if (load(fallback) != null) {
                    current = fallback
                    pref.edit().putString("active", fallback).putBoolean("trial", false)
                        .putInt("trial_boots", 0).putString("last_status", "ROLLBACK").commit()
                } else {
                    pref.edit().putBoolean("trial", false).putInt("trial_boots", 0)
                        .putString("last_status", "SAFE_DEFAULT").commit()
                }
            } else {
                pref.edit().putInt("trial_boots", failures).commit()
            }
        }
        var selected = load(current)
        if (selected == null) {
            val fallback = other(current)
            selected = load(fallback)
            if (selected != null) {
                pref.edit().putString("active", fallback).putBoolean("trial", false).commit()
            }
        }
        generation = selected?.generation ?: 0
        animationsEnabled = selected?.animations ?: true
    }

    fun start() {
        if (stopped) return
        foreground = true
        ui.removeCallbacks(loop)
        ui.postDelayed(loop, 15_000L)
        activateIfIdle()
        health()
    }

    fun pause() {
        foreground = false
        ui.removeCallbacks(loop)
    }

    fun shutdown() {
        stopped = true
        pause()
        io.shutdownNow()
    }

    fun health() {
        if (!prefs().getBoolean("trial", false)) return
        ui.postDelayed({
            if (stopped || !foreground) return@postDelayed
            prefs().edit().putBoolean("trial", false).putInt("trial_boots", 0)
                .putString("last_status", "HEALTHY").apply()
        }, 12_000L)
    }

    fun activateIfIdle() {
        // Cinema has been removed; the foreground lifecycle is the only idle guard.
        if (stopped || !foreground || host.isFinishing || host.isDestroyed) return
        val slot = prefs().getString("staged", "") ?: ""
        if (slot != "A" && slot != "B") return
        val item = load(slot)
        if (item == null || item.generation <= generation) {
            prefs().edit().remove("staged").apply()
            return
        }
        prefs().edit().putString("active", slot).remove("staged")
            .putBoolean("trial", true).putInt("trial_boots", 0)
            .putString("last_status", "TRIAL").commit()
        generation = item.generation
        animationsEnabled = item.animations
        health()
    }

    private fun check() {
        if (stopped || busy) return
        busy = true
        io.execute {
            try {
                val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
                connection.connectTimeout = 7_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("Accept", "application/json")
                val text: String
                try {
                    val response = connection.responseCode
                    if (response != 200) throw IOException("HTTP_" + response)
                    connection.inputStream.use { input ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(2_048)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            if (output.size() + count > MAX_ENVELOPE)
                                throw IOException("firmware_response_oversize")
                            output.write(buffer, 0, count)
                        }
                        text = output.toString(StandardCharsets.UTF_8.name())
                    }
                } finally {
                    connection.disconnect()
                }
                val incoming = verify(text)
                if (incoming.generation <= generation ||
                    incoming.generation <= prefs().getInt("highest_seen", 0)) return@execute

                val active = prefs().getString("active", "A") ?: "A"
                val target = other(active)
                val targetFile = file(target)
                val directory = targetFile.parentFile
                if (directory == null || (!directory.isDirectory && !directory.mkdirs()))
                    throw IOException("firmware_storage_unavailable")
                val atomic = AtomicFile(targetFile)
                var stream: FileOutputStream? = null
                try {
                    stream = atomic.startWrite()
                    stream.write(incoming.envelope.toByteArray(StandardCharsets.UTF_8))
                    atomic.finishWrite(stream)
                    stream = null
                } catch (failure: Exception) {
                    stream?.let { atomic.failWrite(it) }
                    throw failure
                }
                prefs().edit().putString("staged", target)
                    .putInt("highest_seen", incoming.generation)
                    .putString("last_status", "STAGED").commit()
                ui.post { activateIfIdle() }
            } catch (failure: Exception) {
                Log.w("POSTLAIN_FIRMWARE", "Firmware check failed: " + failure.javaClass.simpleName)
            } finally {
                busy = false
            }
        }
    }
}

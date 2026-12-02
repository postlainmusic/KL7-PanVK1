package com.postlain.kl7gpusystem

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Original POSTLAIN UI sound synthesis. No console samples or copyrighted audio.
 * All PCM generation happens off the main thread.
 */
class HomeAudio(context: Context) {
    companion object {
        private const val RATE = 32_000
        private const val TAG = "PostlainAudio"
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val ids = IntArray(3)
    private val ready = BooleanArray(3)
    private val pool = SoundPool.Builder()
        .setMaxStreams(3)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    @Volatile private var wanted = false
    @Volatile private var closed = false
    private var ambient: AudioTrack? = null
    private var lastTick = 0L
    private var ambientVolume = 14

    init {
        pool.setOnLoadCompleteListener { _, sample, status ->
            for (index in ids.indices) {
                if (ids[index] == sample) ready[index] = status == 0
            }
        }
        worker.execute {
            try {
                for (index in 0 until 3) {
                    val length = when (index) {
                        0 -> 2_400
                        1 -> 7_400
                        else -> 5_200
                    }
                    val pcm = ShortArray(length)
                    for (j in 0 until length) {
                        val t = j.toDouble() / RATE
                        val attack = min(1.0, t * 900.0)
                        val decay = exp(-t * when (index) {
                            0 -> 95.0
                            1 -> 24.0
                            else -> 37.0
                        })
                        val envelope = attack * decay
                        val low = when (index) {
                            0 -> 510.0
                            1 -> 310.0
                            else -> 360.0
                        }
                        val high = when (index) {
                            0 -> 1_250.0
                            1 -> 620.0
                            else -> 480.0
                        }
                        val phase = 2.0 * Math.PI * (low * t +
                            if (index == 2) -220.0 * t * t else 35.0 * t * t)
                        val wave = .70 * sin(phase) +
                            .22 * sin(2.0 * Math.PI * high * t) +
                            .08 * sin(2.0 * Math.PI * (high * 1.45) * t)
                        pcm[j] = (wave * envelope * 7_700.0)
                            .roundToInt().coerceIn(-32_767, 32_767).toShort()
                    }
                    val wav = ByteBuffer.allocate(44 + length * 2)
                        .order(ByteOrder.LITTLE_ENDIAN)
                    fun header(value: String) {
                        wav.put(value.toByteArray(Charsets.US_ASCII))
                    }
                    header("RIFF")
                    wav.putInt(36 + length * 2)
                    header("WAVEfmt ")
                    wav.putInt(16)
                    wav.putShort(1.toShort())
                    wav.putShort(1.toShort())
                    wav.putInt(RATE)
                    wav.putInt(RATE * 2)
                    wav.putShort(2.toShort())
                    wav.putShort(16.toShort())
                    header("data")
                    wav.putInt(length * 2)
                    for (sample in pcm) wav.putShort(sample)

                    val file = File(context.cacheDir, "postlain-ui-$index.wav")
                    FileOutputStream(file).use { it.write(wav.array()) }
                    main.post {
                        if (!closed) ids[index] = pool.load(file.absolutePath, 1)
                    }
                }

                val frames = RATE * 12
                val stereo = ShortArray(frames * 2)
                for (j in 0 until frames) {
                    val t = j.toDouble() / RATE
                    val cycle = 2.0 * Math.PI * t / 12.0
                    val motion = .67 + .33 * sin(cycle - .6)
                    val base = sin(2.0 * Math.PI * 110.0 * t) * .30 +
                        sin(2.0 * Math.PI * 164.813 * t) * .18 +
                        sin(2.0 * Math.PI * 220.0 * t) * .12
                    val breath = .55 + .45 * sin(cycle)
                    stereo[j * 2] = (base * motion * breath * 1_450.0).toInt().toShort()
                    stereo[j * 2 + 1] = (base * (.77 + .23 * cos(cycle)) * 1_450.0)
                        .toInt().toShort()
                }
                main.post {
                    if (closed) return@post
                    try {
                        val track = AudioTrack.Builder()
                            .setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_GAME)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                    .build()
                            )
                            .setAudioFormat(
                                AudioFormat.Builder()
                                    .setSampleRate(RATE)
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                                    .build()
                            )
                            .setTransferMode(AudioTrack.MODE_STATIC)
                            .setBufferSizeInBytes(stereo.size * 2)
                            .build()
                        track.write(stereo, 0, stereo.size)
                        track.setLoopPoints(0, frames, -1)
                        track.setVolume(ambientVolume / 100f)
                        ambient = track
                        if (wanted) track.play()
                    } catch (error: RuntimeException) {
                        Log.w(TAG, "Ambient unavailable", error)
                    }
                }
            } catch (error: Exception) {
                Log.w(TAG, "UI sound generation unavailable", error)
            }
        }
    }

    fun setVolume(volume: Int) {
        ambientVolume = volume.coerceIn(0, 100)
        ambient?.setVolume(ambientVolume / 100f)
    }

    fun cue(index: Int): Boolean {
        if (closed || index !in ids.indices) return false
        val now = SystemClock.uptimeMillis()
        if (index == 0 && now - lastTick < 105L) return true
        if (index == 0) lastTick = now
        if (!ready[index]) return false
        val volume = if (index == 0) .28f else .43f
        return pool.play(ids[index], volume, volume, 1, 0, 1f) != 0
    }

    fun setAmbient(enabled: Boolean) {
        wanted = enabled
        val track = ambient ?: return
        if (closed) return
        try {
            val playing = track.playState == AudioTrack.PLAYSTATE_PLAYING
            if (enabled && !playing) track.play()
            if (!enabled && playing) track.pause()
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Playback state", error)
        }
    }

    fun close() {
        if (closed) return
        closed = true
        worker.shutdownNow()
        main.removeCallbacksAndMessages(null)
        ambient?.release()
        ambient = null
        pool.release()
    }
}

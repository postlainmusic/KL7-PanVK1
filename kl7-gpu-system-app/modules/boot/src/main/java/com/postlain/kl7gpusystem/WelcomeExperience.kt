package com.postlain.kl7gpusystem

import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.lang.ref.WeakReference
import java.util.function.Function
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/** Single-owner POSTLAIN boot: staged splash, glass silk, original metallic P and synthesized audio. */
object WelcomeExperience {
    private enum class Phase { LOGO, WARNING, WELCOME, LEAVING }
    private var current = WeakReference<Boot>(null)

    @JvmStatic fun show(
        activity: Activity, handler: Handler, sound: Boolean,
        bootChime: Runnable, enterHome: Runnable, resolver: Function<String, String>
    ) {
        cancel()
        val boot = Boot(activity, handler, sound, bootChime, enterHome, resolver)
        current = WeakReference(boot)
        boot.start()
    }

    @JvmStatic fun handleKey(event: KeyEvent): Boolean {
        val boot = current.get() ?: return false
        if (boot.finished) return false
        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_POWER -> return false
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) boot.enter()
        return true
    }

    @JvmStatic fun active(): Boolean = current.get()?.finished == false

    @JvmStatic fun cancel() {
        current.get()?.cleanup()
        current.clear()
    }

    private class Boot(
        val activity: Activity,
        private val handler: Handler,
        private val sound: Boolean,
        private val bootChime: Runnable,
        private val enterHome: Runnable,
        resolver: Function<String, String>
    ) {
        val scene = FrameLayout(activity)
        val sky = SilkGlass(activity)
        val mark = MetallicMark(activity)
        val audio = WelcomeSoundscape(activity)
        val ease = PathInterpolator(.22f, 1f, .36f, 1f)
        val brand: TextView
        val console: TextView
        val greeting: TextView
        val prompt: TextView
        val warning: TextView
        private var phase = Phase.LOGO
        var finished = false

        init {
            scene.setBackgroundColor(0xff02050c.toInt())
            scene.addView(sky, FrameLayout.LayoutParams(-1, -1))
            val display = activity.resources.displayMetrics
            val unit = min(display.widthPixels / 1536f, display.heightPixels / 864f)
            val markParams = FrameLayout.LayoutParams(
                (510 * unit).roundToInt(), (310 * unit).roundToInt(),
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply { topMargin = (150 * unit).roundToInt() }
            scene.addView(mark, markParams)
            mark.alpha = 0f
            brand = label("POSTLAIN", 40 * unit, .65f)
            placeTop(brand, 448 * unit, 76 * unit)
            console = label(resolver.apply("boot.console"), 19 * unit, .25f)
            placeTop(console, 517 * unit, 48 * unit)
            greeting = label(resolver.apply("boot.welcome"), 23 * unit, .12f)
            placeTop(greeting, 605 * unit, 45 * unit)
            prompt = label(resolver.apply("boot.continue"), 20 * unit, .06f)
            scene.addView(prompt, FrameLayout.LayoutParams(
                -1, (55 * unit).roundToInt(), Gravity.BOTTOM
            ).apply { bottomMargin = (57 * unit).roundToInt() })
            warning = label(resolver.apply("boot.warning").replace("\\n", "\n"), 28 * unit, .02f)
            warning.setPadding((105 * unit).roundToInt(), 0, (105 * unit).roundToInt(), 0)
            scene.addView(warning, FrameLayout.LayoutParams(-1, -1))
            arrayOf(brand, console, greeting, prompt, warning).forEach { it.alpha = 0f }
            prompt.setTextColor(0xffa9bad6.toInt())
            greeting.setTextColor(0xffc4d7ee.toInt())
            scene.isFocusable = true
            scene.isFocusableInTouchMode = true
            scene.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) enter()
                true
            }
            scene.setOnKeyListener { _, _, event ->
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) enter()
                true
            }
        }

        private fun label(value: String, size: Float, spacing: Float) =
            TextView(activity).apply {
                text = value
                setTextColor(0xffe8f0ff.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_PX, max(1f, size))
                gravity = Gravity.CENTER
                includeFontPadding = false
                typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL)
                letterSpacing = spacing
                setSingleLine(false)
            }

        private fun placeTop(view: View, top: Float, height: Float) {
            scene.addView(view, FrameLayout.LayoutParams(-1, height.roundToInt(), Gravity.TOP)
                .apply { topMargin = top.roundToInt() })
        }

        private fun alive() = !finished && !activity.isFinishing && !activity.isDestroyed

        fun start() {
            activity.setContentView(scene)
            scene.requestFocus()
            activity.volumeControlStream = AudioManager.STREAM_MUSIC
            phase = Phase.LOGO
            sky.alpha = 0f
            // Match the system splash background; never show a separate white boot card.
            val splash = FrameLayout(activity).apply { setBackgroundColor(0xff02050c.toInt()) }
            val icon = ImageView(activity).apply {
                setImageResource(activity.resources.getIdentifier("postlain_master", "drawable", activity.packageName))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            val size = (160 * activity.resources.displayMetrics.density).roundToInt()
            splash.addView(icon, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
            scene.addView(splash, FrameLayout.LayoutParams(-1, -1))
            val started = SystemClock.uptimeMillis()
            var advanced = false
            val advance = Runnable {
                if (!alive() || advanced) return@Runnable
                advanced = true
                handler.postDelayed({
                    if (!alive()) return@postDelayed
                    phase = Phase.WARNING
                    sky.alpha = .22f
                    splash.animate().alpha(0f).setDuration(550)
                        .withEndAction { scene.removeView(splash) }.start()
                    warning.animate().alpha(1f).setStartDelay(350).setDuration(500).start()
                    handler.postDelayed({
                        if (alive()) {
                            warning.animate().alpha(0f).setDuration(450).start()
                            sky.animate().alpha(1f).setDuration(1100).setInterpolator(ease).start()
                        }
                    }, 2800)
                    handler.postDelayed({
                        if (!alive()) return@postDelayed
                        phase = Phase.WELCOME
                        arrayOf(mark, brand, console, greeting, prompt).forEach { view ->
                            view.animate().alpha(1f).setDuration(950).setInterpolator(ease).start()
                        }
                    }, 3300)
                }, max(650L, 2000L - (SystemClock.uptimeMillis() - started)))
            }
            if (sound) {
                audio.onAmbientStarted = advance
                audio.start()
                audio.chime()
            } else advance.run()
            handler.postDelayed(advance, 4500)
        }

        fun enter() {
            if (!alive() || phase != Phase.WELCOME) return
            phase = Phase.LEAVING
            if (sound) {
                audio.confirm()
                audio.fadeOut(handler)
            }
            scene.setBackgroundColor(Color.BLACK)
            val height = scene.height.toFloat()
            val items = arrayOf<View>(prompt, greeting, console, brand, mark)
            items.forEachIndexed { index, view ->
                view.animate().cancel()
                view.animate()
                    .translationY(if (index < 2) height * .20f else -height * .24f)
                    .alpha(0f).setStartDelay(index * 65L).setDuration(1050)
                    .setInterpolator(ease).start()
            }
            mark.animate().scaleX(.90f).scaleY(.90f)
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1350
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener { animator ->
                    sky.departure = animator.animatedValue as Float
                    sky.invalidate()
                }
                start()
            }
            handler.postDelayed({
                if (!alive()) return@postDelayed
                finished = true
                sky.stop()
                mark.stop()
                enterHome.run()
                val host = activity.findViewById<ViewGroup>(android.R.id.content)
                if (host != null) {
                    val curtain = View(activity).apply { setBackgroundColor(Color.BLACK) }
                    host.addView(curtain, ViewGroup.LayoutParams(-1, -1))
                    curtain.animate().alpha(0f).setDuration(450).setInterpolator(ease)
                        .withEndAction { host.removeView(curtain) }.start()
                }
                cleanup()
                current.clear()
            }, 1400)
        }

        fun cleanup() {
            finished = true
            sky.stop()
            mark.stop()
            audio.stopNow()
        }
    }

    private class SilkGlass(activity: Activity) : View(activity) {
        private val paint = Paint(3)
        private val began = SystemClock.uptimeMillis()
        private var running = true
        var departure = 0f
        private val shader: RuntimeShader? =
            if (Build.VERSION.SDK_INT >= 33) try {
                RuntimeShader(SHADER_SOURCE)
            } catch (failure: RuntimeException) {
                Log.w("PostlainWelcome", "Glass shader unavailable", failure)
                null
            } else null

        fun stop() { running = false }
        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w == 0f || h == 0f) return
            val live = shader
            if (live != null && canvas.isHardwareAccelerated) {
                live.setFloatUniform("departure", departure)
                live.setFloatUniform("resolution", w, h)
                live.setFloatUniform("time", (SystemClock.uptimeMillis() - began) / 1000f)
                paint.shader = live
            } else {
                paint.shader = LinearGradient(0f, 0f, w, h,
                    0xff091326.toInt(), 0xff253b69.toInt(), Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
            if (running && isAttachedToWindow) postInvalidateDelayed(33)
        }
        companion object { private const val SHADER_SOURCE = "uniform float2 resolution; uniform float time; uniform float departure;float bell(float x,float w){return exp(-x*x/(w*w));}float3 sheet(float2 p,float y,float width,float phase,float3 tint){float d=p.y-y; float q=d/width;float light=0.18+0.82*bell(p.x-(0.5+0.28*sin(time*0.19+phase)),0.18);float body=smoothstep(0.0,0.035,q)*(1.0-smoothstep(0.65,1.0,q));float fold=bell(q-0.15,0.23);return tint*(body*(0.10+0.28*fold)*light+bell(d,0.055)*0.23*light+bell(d,0.009)*0.55*light)+float3(0.72,0.82,1.0)*bell(d,0.0025)*light*0.85; }half4 main(float2 xy){float2 p=xy/resolution; float x=p.x; float t=time*0.15;float3 c=float3(0.025,0.045,0.085)+float3(0.025,0.045,0.09)*bell(p.y-0.55,0.46);float y0=0.26-0.72*x+0.12*sin(x*8.0+t)*sin(x*3.14159);float y1=0.69+0.13*sin(x*4.5+t*0.7)-0.18*x*x;float y2=0.66+0.23*sin(x*3.2+0.2+t*0.5)-0.25*x*x;float y3=1.13-0.36*x+0.06*sin(x*5.0-t);y0-=departure*1.3; y1+=departure*1.2; y2+=departure*1.4; y3+=departure*1.5; c+=sheet(p,y0,0.20,0.0,float3(0.38,0.48,0.98));c+=sheet(p,y1,0.19,1.2,float3(0.44,0.40,1.0));c+=sheet(p,y2,0.14,2.2,float3(0.32,0.55,1.0));c+=sheet(p,y3,0.18,3.0,float3(0.48,0.39,0.95));float cross=bell(y1-y2,0.026)*bell(p.y-y1,0.07);c+=float3(0.32,0.37,0.7)*cross;return half4(half3(clamp(c*(1.0-departure),0.0,1.0)),1.0);}" }
    }

    private class MetallicMark(activity: Activity) : View(activity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val master: Drawable? = activity.getDrawable(
            activity.resources.getIdentifier("postlain_master", "drawable", activity.packageName))
        private val began = SystemClock.uptimeMillis()
        private var running = true

        fun stop() { running = false }
        override fun onDraw(canvas: Canvas) {
            val drawable = master ?: return
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val t = (SystemClock.uptimeMillis() - began) / 1000f
            val breath = sin(2.0 * Math.PI * t / 4.8).toFloat()
            canvas.save()
            canvas.translate(0f, -h * .012f * breath)
            canvas.scale(1f + breath * .028f, 1f + breath * .028f, w * .5f, h * .5f)
            val iw = w * .90f
            val ih = h * .88f
            val l = ((w - iw) * .5f).roundToInt()
            val top = ((h - ih) * .5f).roundToInt()
            val layer = canvas.saveLayer(0f, 0f, w, h, null)
            drawable.setBounds(l, top, (l + iw).roundToInt(), (top + ih).roundToInt())
            drawable.draw(canvas)
            val shine = w * (.5f + .48f * sin(t * 2.0 * Math.PI / 4.8).toFloat())
            paint.shader = LinearGradient(shine - w * .18f, 0f, shine + w * .18f, h * .22f,
                intArrayOf(0x00ffffff, 0x24bddcff, 0xb5ffffff.toInt(), 0x34b6ceff, 0x00ffffff),
                null, Shader.TileMode.CLAMP)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.xfermode = null
            paint.shader = null
            canvas.restoreToCount(layer)
            canvas.restore()
            if (running && isAttachedToWindow) postInvalidateDelayed(33)
        }
    }

    /** Original stereo ambience and in-house procedural entry/confirm WAV. */
    private class WelcomeSoundscape(private val activity: Activity) {
        @Volatile private var ambient: AudioTrack? = null
        @Volatile private var stopping = false
        var onAmbientStarted: Runnable? = null
        private val cues = ArrayList<MediaPlayer>()

        @Throws(IOException::class)
        private fun render(kind: Int): File {
            val loop = kind == 0
            val rate = 44100
            val seconds = if (loop) 16 else if (kind == 1) 4 else 1
            val frames = rate * seconds
            val file = File(activity.cacheDir, "welcome-v6-$kind.wav")
            if (file.isFile && file.length() == 44L + frames * 4L) return file
            val notes = doubleArrayOf(110.0, 164.8125, 220.0, 277.1875, 329.625, 415.3125)
            DataOutputStream(BufferedOutputStream(FileOutputStream(file))).use { out ->
                out.writeBytes("RIFF"); le32(out, 36 + frames * 4)
                out.writeBytes("WAVEfmt "); le32(out, 16)
                le16(out, 1); le16(out, 2); le32(out, rate); le32(out, rate * 4)
                le16(out, 4); le16(out, 16)
                out.writeBytes("data"); le32(out, frames * 4)
                for (i in 0 until frames) {
                    if (stopping) break
                    val t = i.toDouble() / rate
                    for (channel in 0..1) {
                        var wave = 0.0
                        if (loop) {
                            for (j in notes.indices) {
                                val frequency = notes[j]
                                val phase = 2 * Math.PI * frequency * t
                                val swell = .55 + .45 * sin(2 * Math.PI * t / 16 * (1 + j % 2) +
                                    j * 1.7 + channel * .35)
                                wave += swell * (sin(phase + .25 * sin(2 * Math.PI * t / 16 + j)) +
                                    .16 * sin(phase * 2 + channel * .6)) *
                                    if (j < 2) .095 else .047
                            }
                        } else {
                            for (j in 0 until if (kind == 1) 4 else 2) {
                                val frequency = notes[j + 2] * if (kind == 2) 2 else 1
                                for (echo in 0 until 4) {
                                    val u = t - j * (if (kind == 1) .16 else .055) -
                                        echo * (.12 + channel * .017)
                                    if (u < 0) continue
                                    val envelope = (1 - exp(-u * 35)) *
                                        exp(-u * (if (kind == 1) 1.8 else 7.0)) *
                                        Math.pow(.36, echo.toDouble())
                                    val phase = 2 * Math.PI * frequency * u
                                    wave += .11 * envelope *
                                        (sin(phase + .65 * exp(-u * 3) * sin(phase * 2)) +
                                            .10 * sin(phase * 3))
                                }
                            }
                            wave *= min(1.0, (seconds - t) * 5)
                        }
                        le16(out, (tanh(wave) * 28_000).toInt())
                    }
                }
            }
            return file
        }

        private fun le16(out: DataOutputStream, value: Int) {
            out.writeByte(value)
            out.writeByte(value ushr 8)
        }
        private fun le32(out: DataOutputStream, value: Int) {
            le16(out, value)
            le16(out, value ushr 16)
        }

        private fun play(kind: Int) {
            Thread({
                try {
                    val file = render(kind)
                    activity.runOnUiThread {
                        if (stopping) return@runOnUiThread
                        val player = MediaPlayer()
                        try {
                            player.setAudioAttributes(AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                            player.setDataSource(file.absolutePath)
                            player.isLooping = kind == 0
                            val gain = if (kind == 0) .65f else 1f
                            player.setVolume(gain, gain)
                            player.setOnErrorListener { _, what, extra ->
                                Log.e("PostlainWelcome", "MediaPlayer error $what/$extra")
                                false
                            }
                            player.setOnCompletionListener { mp ->
                                if (kind != 0) {
                                    cues.remove(mp)
                                    mp.release()
                                }
                            }
                            cues.add(player)
                            player.setOnPreparedListener { mp ->
                                if (!stopping) {
                                    mp.start()
                                    if (kind == 0) onAmbientStarted?.run()
                                }
                            }
                            player.prepareAsync()
                        } catch (error: Exception) {
                            Log.e("PostlainWelcome", "Audio prepare failed", error)
                            cues.remove(player)
                            player.release()
                        }
                    }
                } catch (error: Exception) {
                    Log.e("PostlainWelcome", "WAV generation failed", error)
                }
            }, "POSTLAIN-WAV").start()
        }

        fun chime() = play(1)
        fun confirm() = play(2)

        fun start() {
            Thread({
                var track: AudioTrack? = null
                try {
                    val rate = 32000
                    val frames = rate * 24
                    val pcm = ShortArray(frames * 2)
                    val hz = doubleArrayOf(110.0, 164.833333333, 220.0, 261.625, 329.625, 440.0)
                    val times = intArrayOf(1, 4, 7, 11, 15, 19, 22)
                    val bells = doubleArrayOf(659.25, 880.0, 523.25, 783.99, 587.33, 987.77, 659.25)
                    for (i in 0 until frames) {
                        if (stopping) return@Thread
                        val t = i.toDouble() / rate
                        for (channel in 0..1) {
                            var value = 0.0
                            for (j in hz.indices) {
                                val frequency = (hz[j] * 24).roundToInt() / 24.0
                                val envelope = .5 + .5 * cos(2 * Math.PI * t / 24 * (1 + j % 3) + j * 1.7)
                                val phase = 2 * Math.PI * frequency * t
                                value += (.025 + .035 * envelope) *
                                    (sin(phase + .18 * sin(2 * Math.PI * t / 24 + j)) +
                                        .12 * sin(2 * phase + channel * .4))
                            }
                            for (j in times.indices) {
                                val u = (t - times[j] + 24) % 24
                                if (u > 3.8) continue
                                val envelope = (1 - exp(-u * 42)) * exp(-u * 2.3) *
                                    min(1.0, (3.8 - u) * 5)
                                val phase = 2 * Math.PI * bells[j] * u
                                value += .085 * envelope *
                                    (sin(phase + .7 * exp(-u * 4) * sin(phase * 2.01)) +
                                        .18 * sin(phase * 2.76 + channel * .5))
                            }
                            pcm[i * 2 + channel] = (tanh(value) * 26_000).toInt().toShort()
                        }
                    }
                    track = AudioTrack.Builder()
                        .setAudioAttributes(AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setAudioFormat(AudioFormat.Builder()
                            .setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(pcm.size * 2)
                        .build()
                    if (track.write(pcm, 0, pcm.size) != pcm.size ||
                        track.setLoopPoints(0, frames, -1) != AudioTrack.SUCCESS)
                        throw IllegalStateException("Ambient buffer")
                    val ready = track
                    activity.runOnUiThread {
                        if (stopping) {
                            ready.release()
                            return@runOnUiThread
                        }
                        ambient = ready
                        ready.setVolume(.65f)
                        ready.play()
                        onAmbientStarted?.run()
                    }
                } catch (error: Exception) {
                    track?.release()
                    Log.e("PostlainWelcome", "Ambient audio", error)
                }
            }, "POSTLAIN-AMBIENT").start()
        }

        fun fadeOut(handler: Handler) {
            for (i in 1..18) {
                val gain = .65f * (1f - i / 18f)
                handler.postDelayed({ try { ambient?.setVolume(gain) } catch (_: Exception) {} }, i * 70L)
            }
            handler.postDelayed({ stopNow() }, 1350)
        }

        fun stopNow() {
            stopping = true
            val track = ambient
            ambient = null
            try { track?.release() } catch (_: Exception) {}
            for (player in cues) {
                try { player.release() } catch (_: Exception) {}
            }
            cues.clear()
        }
    }
}

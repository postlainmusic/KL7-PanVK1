package com.postlain.kl7gpusystem

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import java.util.Locale
import java.util.function.Consumer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Edge-to-edge console OTA dialog with focused controls and observable verification state. */
class PostlainUpdateDialog private constructor(
    private val activity: Activity,
    current: Int,
    latest: Int,
    versionName: String,
    changelog: String,
    mandatory: Boolean
) {
    private val dialog = Dialog(activity)
    private val scale = min(
        activity.resources.displayMetrics.widthPixels / 1920f,
        activity.resources.displayMetrics.heightPixels / 900f
    ).coerceAtLeast(.35f)
    private val title: TextView
    private val detail: TextView
    private val status: TextView
    private val primary: TextView
    private val secondary: TextView
    private val metric: TextView
    private val steps: TextView
    private val bar: ProgressBar
    private val halo: Halo
    private var locked = false

    private fun px(n: Int): Int = max(1, (n * scale).roundToInt())
    private fun px(n: Float): Int = max(1, (n * scale).roundToInt())
    private fun gradient(colors: IntArray, radius: Int, stroke: Int = 0) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            cornerRadius = radius.toFloat()
            if (stroke != 0) setStroke(1, stroke)
        }

    private fun label(value: String, size: Int, color: Int, bold: Boolean) =
        TextView(activity).apply {
            text = value
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size).toFloat())
            typeface = Typeface.create(
                if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            includeFontPadding = false
            gravity = Gravity.CENTER_VERTICAL
        }

    private fun place(
        parent: FrameLayout, view: View, width: Int, height: Int,
        gravity: Int, left: Int, top: Int, right: Int, bottom: Int
    ) {
        parent.addView(view, FrameLayout.LayoutParams(width, height, gravity).apply {
            setMargins(px(left), px(top), px(right), px(bottom))
        })
    }

    private fun action(caption: String, filled: Boolean) =
        label(caption, 23, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            background = gradient(
                if (filled) intArrayOf(0xff4c76b1.toInt(), 0xff294b86.toInt())
                else intArrayOf(0x8051688e.toInt(), 0x80354462.toInt()),
                px(48), if (filled) 0xffb0d4ff.toInt() else 0x8898b1d9.toInt())
            setOnFocusChangeListener { view, focused ->
                view.animate().scaleX(if (focused) 1.04f else 1f)
                    .scaleY(if (focused) 1.04f else 1f).setDuration(180).start()
            }
        }

    init {
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val width = activity.resources.displayMetrics.widthPixels
        val height = activity.resources.displayMetrics.heightPixels
        val cw = (width * .91f).roundToInt()
        val ch = (height * .81f).roundToInt()
        val root = FrameLayout(activity).apply {
            setBackgroundColor(0xff030711.toInt())
        }
        val atmosphere = View(activity).apply {
            background = gradient(
                intArrayOf(0xff070d22.toInt(), 0xff192c51.toInt(),
                    0xff040812.toInt()), 0)
        }
        root.addView(atmosphere, FrameLayout.LayoutParams(-1, -1))
        val glass = FrameLayout(activity).apply {
            background = gradient(
                intArrayOf(0xab192c48.toInt(), 0xd2111b32.toInt(), 0xdb0a1222.toInt()),
                px(28), 0x887d9bcb.toInt())
            clipToOutline = true
        }
        root.addView(glass, FrameLayout.LayoutParams(cw, ch, Gravity.CENTER))
        val accent = View(activity).apply {
            background = gradient(intArrayOf(0xffa5caff.toInt(),
                0xff567aa9.toInt(), 0x005878ba), px(4))
        }
        place(glass, accent, px(3), ch - px(120), Gravity.TOP or Gravity.LEFT,
            0, 60, 0, 0)
        place(glass, label("POSTLAIN / UPDATE", 20, 0xffb0caf4.toInt(), true),
            cw - px(320), px(40), Gravity.TOP or Gravity.LEFT, 54, 35, 0, 0)
        val version = label("BUILD  $latest", 20, 0xffc5d5f0.toInt(), false).apply {
            gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
        }
        place(glass, version, px(250), px(40), Gravity.TOP or Gravity.RIGHT,
            0, 35, 54, 0)
        title = label("System update", 72, 0xfff5f8ff.toInt(), true)
        title.letterSpacing = -.025f
        place(glass, title, (cw * .60f).roundToInt(), px(104),
            Gravity.TOP or Gravity.LEFT, 54, 129, 0, 0)
        detail = label("Version $versionName", 25, 0xffb3c6e3.toInt(), false)
        place(glass, detail, (cw * .62f).roundToInt(), px(50),
            Gravity.TOP or Gravity.LEFT, 56, 232, 0, 0)
        status = label("Ready to update", 24, 0xffd0ddf4.toInt(), false).apply {
            maxLines = 2
        }
        place(glass, status, (cw * .59f).roundToInt(), px(72),
            Gravity.TOP or Gravity.LEFT, 56, 304, 0, 0)
        halo = Halo(activity)
        place(glass, halo, px(298), px(298), Gravity.RIGHT or Gravity.CENTER_VERTICAL,
            0, 10, 115, 0)
        metric = label("Connecting…", 21, 0xffa5c2e9.toInt(), false)
        place(glass, metric, cw - px(110), px(40), Gravity.BOTTOM or Gravity.LEFT,
            55, 0, 0, 150)
        bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = 0
            progressTintList = ColorStateList.valueOf(0xffa3cbff.toInt())
            progressBackgroundTintList = ColorStateList.valueOf(0x7760779e)
        }
        place(glass, bar, cw - px(110), px(9), Gravity.BOTTOM or Gravity.LEFT,
            55, 0, 0, 130)
        steps = label("", 19, 0xff93a9c9.toInt(), false).apply {
            letterSpacing = .08f
        }
        place(glass, steps, cw - px(110), px(42), Gravity.BOTTOM or Gravity.LEFT,
            56, 0, 0, 45)
        val actions = LinearLayout(activity).apply {
            gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
        }
        secondary = action("LATER", false)
        primary = action("UPDATE NOW", true)
        actions.addView(secondary, LinearLayout.LayoutParams(px(180), px(56)))
        actions.addView(primary, LinearLayout.LayoutParams(px(280), px(56))
            .apply { leftMargin = px(14) })
        place(glass, actions, px(492), px(60), Gravity.BOTTOM or Gravity.RIGHT,
            0, 0, 54, 32)
        secondary.setOnClickListener { dialog.dismiss() }
        dialog.setContentView(root, ViewGroup.LayoutParams(-1, -1))
        dialog.setCancelable(false)
        dialog.window?.let { window ->
            window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            if (Build.VERSION.SDK_INT >= 28) {
                val attributes = window.attributes
                attributes.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                window.attributes = attributes
            }
        }
    }

    private fun fullScreen() {
        dialog.show()
        dialog.window?.let { window ->
            window.setLayout(-1, -1)
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        }
    }

    fun isShowing(): Boolean = dialog.isShowing
    fun dismiss() { if (dialog.isShowing) dialog.dismiss() }

    fun setState(heading: String, body: String, showProgress: Boolean) {
        if (activity.isDestroyed) return
        title.text = heading
        status.text = body
        bar.visibility = if (showProgress) View.VISIBLE else View.INVISIBLE
    }

    fun progress(bytes: Long, total: Long, speed: Double) {
        if (activity.isDestroyed || !dialog.isShowing) return
        val amount = String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
        val full = if (total > 0) String.format(Locale.US, " / %.1f MB", total / 1048576.0) else ""
        val rate = String.format(Locale.US, "%.1f MB/s", speed / 1048576.0)
        metric.text = "$amount$full    ·    $rate"
        bar.isIndeterminate = total <= 0
        if (total > 0) {
            val ratio = min(.98f, bytes.toFloat() / total)
            bar.progress = (ratio * 1000).roundToInt()
            halo.value(ratio, "DOWNLOADING")
        }
        title.text = "Updating POSTLAIN"
        status.text = "Downloading update…"
    }

    fun reconnecting(attempt: Int, delay: Long) {
        if (activity.isDestroyed || !dialog.isShowing) return
        title.text = "Reconnecting"
        status.text = "Connection interrupted. Saved progress is safe."
        metric.text = "AUTOMATIC RESUME    ·    " + delay / 1000 + "s" +
            if (attempt > 0) "    ·    TRY $attempt" else ""
        halo.setLabel("RECONNECTING")
        bar.visibility = View.VISIBLE
    }

    fun verified() {
        setState("Download verified", "SHA-256 and Android signature checks passed.", true)
        metric.text = "SECURE DOWNLOAD COMPLETE"
        bar.isIndeterminate = false
        bar.progress = 1000
        halo.value(1f, "VERIFIED")
    }

    fun installing() {
        setState("Installing update", "Applying the verified package through Android.", false)
        steps.text = ""
        halo.value(1f, "INSTALLING")
    }

    fun error(message: String, retry: Runnable) {
        setState("Update interrupted", message, false)
        halo.setLabel("FAILED")
        if (locked) {
            locked = false
            dialog.setCancelable(true)
        }
        primary.visibility = View.VISIBLE
        secondary.visibility = View.VISIBLE
        secondary.text = "CLOSE"
        secondary.setOnClickListener { dialog.dismiss() }
        primary.text = "RETRY NOW"
        primary.setOnClickListener {
            primary.visibility = View.GONE
            secondary.visibility = View.GONE
            setState("Reconnecting", "Resuming secure transfer…", true)
            retry.run()
        }
    }

    private class Halo(activity: Activity) : View(activity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var progress = 0f
        private var label = "STARTING"
        init { setLayerType(View.LAYER_TYPE_SOFTWARE, null) }
        fun value(next: Float, text: String) {
            progress = next.coerceIn(0f, 1f)
            label = text
            invalidate()
        }
        fun setLabel(text: String) { label = text; invalidate() }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = min(width, height) * .37f
            paint.style = Paint.Style.FILL
            paint.color = 0x443e7db8
            canvas.drawCircle(cx, cy, radius * 1.35f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = max(3f, radius * .065f)
            paint.color = 0x557f9bc8
            canvas.drawCircle(cx, cy, radius, paint)
            paint.strokeCap = Paint.Cap.ROUND
            paint.shader = SweepGradient(cx, cy, intArrayOf(
                0xffb9e7ff.toInt(), 0xff538ee0.toInt(), 0xffdaeaff.toInt(), 0xffb9e7ff.toInt()
            ), null)
            canvas.drawArc(RectF(cx - radius, cy - radius, cx + radius, cy + radius),
                -90f, max(3f, progress * 360f), false, paint)
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.color = 0xfff4f9ff.toInt()
            paint.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            paint.textSize = radius * .42f
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText((progress * 100).roundToInt().toString() + "%",
                cx, cy + radius * .10f, paint)
            paint.color = 0xffa4c3ea.toInt()
            paint.textSize = radius * .12f
            paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            canvas.drawText(label, cx, cy + radius * .37f, paint)
        }
    }

    companion object {
        @JvmStatic fun showAuto(
            activity: Activity, current: Int, latest: Int,
            versionName: String, changelog: String, mandatory: Boolean
        ): PostlainUpdateDialog? {
            if (activity.isFinishing || activity.isDestroyed) return null
            val ui = PostlainUpdateDialog(activity, current, latest,
                versionName, changelog, mandatory)
            ui.locked = true
            ui.primary.visibility = View.GONE
            ui.secondary.visibility = View.GONE
            ui.setState("Updating POSTLAIN", "Preparing download…", true)
            ui.fullScreen()
            return ui
        }

        @JvmStatic fun show(
            activity: Activity, current: Int, latest: Int, versionName: String,
            changelog: String, mandatory: Boolean,
            onDownload: Consumer<PostlainUpdateDialog>
        ): PostlainUpdateDialog? {
            if (activity.isFinishing || activity.isDestroyed) return null
            val ui = PostlainUpdateDialog(activity, current, latest,
                versionName, changelog, mandatory)
            ui.primary.setOnClickListener {
                ui.primary.visibility = View.GONE
                ui.secondary.visibility = View.GONE
                ui.setState("Downloading", "Secure transfer in progress…", true)
                onDownload.accept(ui)
            }
            ui.fullScreen()
            ui.primary.requestFocus()
            return ui
        }
    }
}

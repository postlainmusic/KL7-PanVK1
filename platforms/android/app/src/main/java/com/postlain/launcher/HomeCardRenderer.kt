package com.postlain.launcher

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import kotlin.math.max
import kotlin.math.min

/** Artwork-first focused cards, with a single rounded glass surface. */
internal object HomeCardRenderer {
    class Tile(
        @JvmField val card: FrameLayout,
        @JvmField val slot: FrameLayout,
        @JvmField val ring: View,
        @JvmField val glow: View,
        @JvmField val reflection: View
    ) {
        private var selected: Boolean? = null
        fun setSelected(host: LegacyConsoleOverlay, focused: Boolean, motion: Boolean) {
            if(selected==focused)return
            selected=focused
            val duration = if (motion) 380L else 0L
            ring.visibility = if (focused) View.VISIBLE else View.INVISIBLE
            ring.animate().cancel()
            ring.animate().scaleX(if (focused) 1.12f else 1f).scaleY(if (focused) 1.12f else 1f)
                .translationY(if (focused) -host.uy(5f).toFloat() else 0f).alpha(if (focused) 1f else 0f)
                .setDuration(duration).start()
            glow.animate().cancel()
            glow.animate().alpha(if (focused) 1f else 0f).setDuration(duration).start()
            reflection.animate().cancel()
            reflection.animate().alpha(if (focused) .52f else 0f).setDuration(duration).start()
            slot.translationZ = if (focused) host.ux(32f).toFloat() else 0f
            card.animate().cancel()
            card.animate().scaleX(if (focused) 1.12f else 1f).scaleY(if (focused) 1.12f else 1f)
                .translationY(if (focused) -host.uy(5f).toFloat() else 0f).alpha(if (focused) 1f else .94f)
                .setDuration(duration).setInterpolator(DecelerateInterpolator(1.7f)).start()
        }
    }

    private class GlassSurface(host: LegacyConsoleOverlay, private val edge: Int, private val accent: Int) : View(host.context) {
        private val paint = Paint(3)
        init { setLayerType(View.LAYER_TYPE_HARDWARE, null) }
        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            if (w < 1f || h < 1f) return
            val r = min(w, h) * .13f
            val rounded = Path().apply { addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW) }
            canvas.save(); canvas.clipPath(rounded)
            val end = if (HomeColorEngine.light(edge)) HomeColorEngine.blend(edge, 0xfff8fafc.toInt(), .08f)
                else HomeColorEngine.blend(edge, 0xff12192c.toInt(), .22f)
            paint.shader = LinearGradient(0f, 0f, w, h * .5f,
                intArrayOf(edge, HomeColorEngine.blend(edge, end, .08f), end),
                floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, paint); paint.shader = null
            val bloom = Color.argb(22, Color.red(accent), Color.green(accent), Color.blue(accent))
            paint.shader = RadialGradient(w * .72f, h * 1.04f, w * .78f,
                intArrayOf(bloom, 0x08000000, 0x00000000), null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, paint); paint.shader = null
            paint.shader = LinearGradient(0f, 0f, 0f, h,
                intArrayOf(0x2affffff, 0x05ffffff, 0x00ffffff, 0x0cffffff),
                floatArrayOf(0f, .24f, .72f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, paint); paint.shader = null
            paint.color = 0x26ffffff; paint.strokeWidth = max(1f, w * .004f); paint.style = Paint.Style.STROKE
            canvas.drawRoundRect(RectF(1f, 1f, w - 1, h - 1), r, r, paint)
            paint.style = Paint.Style.FILL
            canvas.restore()
        }
    }

    @JvmStatic fun build(
        host: LegacyConsoleOverlay, game: LauncherItem, icon: Drawable, banner: Drawable?,
        art: String?, width: Int, height: Int
    ): Tile {
        val edge = HomeColorEngine.edge(icon)
        val accent = HomeColorEngine.accent(edge)
        val hasArt = !art.isNullOrEmpty() || banner != null
        val slot = FrameLayout(host.context).apply { clipChildren = false; clipToPadding = false }
        val reflection = object : View(host.context) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas: Canvas) {
                val w = this.width.toFloat(); val h = this.height.toFloat()
                if (w < 2f || h < 2f) return
                paint.shader = RadialGradient(w * .5f, h * .5f, w * .48f,
                    intArrayOf(Color.argb(72, Color.red(accent), Color.green(accent), Color.blue(accent)), 0), null, Shader.TileMode.CLAMP)
                canvas.drawOval(RectF(w * .12f, h * .32f, w * .88f, h * .69f), paint)
                paint.shader = null
            }
        }
        val refl = FrameLayout.LayoutParams(width, host.uy(98f), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        refl.bottomMargin = -host.uy(27f)
        slot.addView(reflection, refl); reflection.alpha = 0f
        val glow = object : View(host.context) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas: Canvas) {
                val w = this.width.toFloat(); val h = this.height.toFloat()
                if (w < 2f || h < 2f) return
                paint.style = Paint.Style.STROKE
                val bounds = RectF(host.ux(11f).toFloat(), host.uy(11f).toFloat(),
                    w - host.ux(11f), h - host.uy(11f))
                val radius = host.ux(26f).toFloat()
                for (i in 3 downTo 1) {
                    paint.color = Color.argb(13 + i * 5, Color.red(accent), Color.green(accent), Color.blue(accent))
                    paint.strokeWidth = host.ux((2 + i * 4).toFloat()).toFloat()
                    canvas.drawRoundRect(bounds, radius, radius, paint)
                }
                paint.shader = null; paint.style = Paint.Style.FILL
            }
        }
        slot.addView(glow, FrameLayout.LayoutParams(width + host.ux(18f), height + host.uy(18f), Gravity.CENTER))
        glow.alpha = 0f
        val card = FrameLayout(host.context).apply {
            clipToOutline = true; clipChildren = true
            isFocusable = true; isFocusableInTouchMode = true; isClickable = true
            contentDescription = game.label
            background = GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = host.ux(24f).toFloat() }
        }
        card.addView(GlassSurface(host, edge, accent), FrameLayout.LayoutParams(-1, -1))
        if (hasArt) {
            val cover = ImageView(host.context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            if (!art.isNullOrEmpty()) host.loadCover(cover, art, width * 2, false) else cover.setImageDrawable(banner)
            card.addView(cover, FrameLayout.LayoutParams(-1, -1))
            val veil = View(host.context).apply {
                background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(0x06ffffff, 0x00000000, 0x3a08142b))
            }
            card.addView(veil, FrameLayout.LayoutParams(-1, -1))
        } else {
            val iconView = ImageView(host.context).apply {
                setImageDrawable(icon); scaleType = ImageView.ScaleType.FIT_CENTER
                background = GradientDrawable().apply { setColor(0x08000000); cornerRadius = host.ux(34f).toFloat() }
                clipToOutline = true
            }
            card.addView(iconView, FrameLayout.LayoutParams(width / 3, height * 3 / 5, Gravity.CENTER))
        }
        slot.addView(card, FrameLayout.LayoutParams(width, height, Gravity.CENTER))
        val ring = object : View(host.context) {
            private val paint = Paint(3)
            override fun onDraw(canvas: Canvas) {
                val w = this.width.toFloat(); val h = this.height.toFloat(); val radius = host.ux(34f).toFloat()
                paint.style = Paint.Style.STROKE; paint.color = 0xffdcecff.toInt()
                paint.strokeWidth = max(1, host.ux(2f)).toFloat()
                canvas.drawRoundRect(RectF(host.ux(10f).toFloat(), host.uy(10f).toFloat(),
                    w - host.ux(10f), h - host.uy(10f)), radius, radius, paint)
                paint.style = Paint.Style.FILL
            }
        }
        ring.visibility = View.INVISIBLE
        slot.addView(ring, FrameLayout.LayoutParams(width + host.ux(18f), height + host.uy(18f), Gravity.CENTER))
        return Tile(card, slot, ring, glow, reflection)
    }
}

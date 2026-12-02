package com.postlain.kl7gpusystem

import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** Controller-first, full-width game hub, hosted over the persistent shell background. */
object GameHub {
    private const val HUB = "postlain-gamehub"
    private const val DRAWER = "postlain-options-drawer"
    private val EASE = PathInterpolator(.22f, 1f, .36f, 1f)
    private var glassSnapshot: Bitmap? = null

    @JvmStatic fun isOpen(host: FeatureHost): Boolean =
        host.featureOverlayHost().findViewWithTag<View>(HUB) != null

    @JvmStatic fun hasDrawer(host: FeatureHost): Boolean =
        host.featureOverlayHost().findViewWithTag<View>(DRAWER) != null

    @JvmStatic fun dismissDrawer(host: FeatureHost): Boolean {
        if (!hasDrawer(host)) return false
        val wrapper = host.featureOverlayHost().findViewWithTag<View>(DRAWER) ?: return false
        (wrapper.parent as? ViewGroup)?.removeView(wrapper)
        if (!isOpen(host)) host.closeHomeOverlay()
        else host.featureOverlayHost().findViewWithTag<View>("postlain-hub-play")?.requestFocus()
        host.cue(2)
        return true
    }

    @JvmStatic fun showHub(host: FeatureHost, app: ResolveInfo?) {
        if (app == null) return
        if (host.featureQuickOpen()) host.closeHomeOverlay()
        host.featureSetSelected(app)
        host.openHomeOverlay()
        val overlay = host.featureOverlayHost()
        overlay.removeAllViews()
        overlay.clipChildren = false
        overlay.clipToPadding = false
        glassSnapshot = FrostedGlass.capture(host.featureBackgroundView())
        val accent = host.iconEdgeColor(app.loadIcon(host.packageManager))
        val motion = host.v3MotionEnabled()

        if (host.featureTab() == "HOME") {
            val hero = host.featureStage().findViewWithTag<View>("postlain-home-hero")
            val rail = host.featureStage().findViewWithTag<View>("postlain-home-rail")
            hero?.animate()?.cancel()
            rail?.animate()?.cancel()
            hero?.animate()?.alpha(.55f)?.translationY(-host.uy(64f).toFloat())
                ?.setDuration(if (motion) 370L else 0L)?.setInterpolator(EASE)?.start()
            rail?.animate()?.alpha(.92f)?.translationY(-host.uy(85f).toFloat())
                ?.setDuration(if (motion) 460L else 0L)?.setInterpolator(EASE)?.start()
        }

        val hub = FrameLayout(host).apply {
            tag = HUB
            clipChildren = false
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x08060c18, 0xe5091425.toInt(), 0xfc070e1d.toInt()))
        }
        overlay.addView(hub, FrameLayout.LayoutParams(
            -1, host.uy(690f), Gravity.BOTTOM))
        hub.clipToOutline = false

        val section = txt(host, "GAME HUB  /  " +
            if (host.isGame(app)) "GAME" else "APPLICATION", 21f, true, 0xffc0dcfb.toInt())
        section.letterSpacing = .21f
        place(hub, section, host.ux(50f), host.uy(46f), host.ux(1100f), host.uy(38f))

        val icon = ImageView(host).apply {
            setImageDrawable(app.loadIcon(host.packageManager))
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = GlassSurface(accent, false, false)
            setPadding(host.ux(12f), host.uy(12f), host.ux(12f), host.uy(12f))
        }
        place(hub, icon, host.ux(50f), host.uy(106f), host.ux(98f), host.uy(98f))
        val title = txt(host, app.loadLabel(host.packageManager).toString(),
            50f, true, Color.WHITE)
        place(hub, title, host.ux(176f), host.uy(103f), host.ux(1010f), host.uy(72f))

        val last = host.getPreferences(android.content.Context.MODE_PRIVATE)
            .getLong("played_" + app.activityInfo.packageName, 0L)
        val recent = if (last == 0L) "NOT YET OPENED THROUGH POSTLAIN"
            else "LAST OPENED  " + SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                .format(Date(last))
        val details = txt(host, (if (host.isGame(app)) "ANDROID GAME" else "ANDROID APPLICATION") +
            "     ·     " + recent, 23f, false, 0xffc2d4e9.toInt())
        place(hub, details, host.ux(178f), host.uy(171f),
            host.ux(1090f), host.uy(42f))

        val launch = headerButton(host, "▶  PLAY", true, accent).apply {
            tag = "postlain-hub-header"
            setOnClickListener { host.closeHomeOverlay(); host.launch(app) }
        }
        place(hub, launch, host.ux(1500f), host.uy(121f),
            host.ux(200f), host.uy(74f))
        val options = headerButton(host, "•••", false, accent).apply {
            tag = "postlain-hub-header"
            setOnClickListener { showOptions(host, app) }
        }
        place(hub, options, host.ux(1720f), host.uy(121f),
            host.ux(94f), host.uy(74f))
        launch.nextFocusRightId = options.id
        options.nextFocusLeftId = launch.id

        val separator = View(host).apply { setBackgroundColor(0x3daac9ee) }
        place(hub, separator, host.ux(50f), host.uy(230f),
            host.ux(1820f), max(1, host.uy(1f)))
        val strip = LinearLayout(host).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        place(hub, strip, host.ux(50f), host.uy(263f),
            host.ux(1820f), host.uy(231f))
        val cards = arrayOf(
            card(host, strip, 1.55f, "PLAY", "Launch application", 0, accent, true) {
                host.closeHomeOverlay(); host.launch(app)
            },
            card(host, strip, 1.13f, "CUSTOMIZE ARTWORK", "Set cinematic background",
                1, accent, false) {
                host.closeHomeOverlay(); host.chooseHeroArtwork()
            },
            card(host, strip, 1.22f, "GRAPHICS & PERFORMANCE", "Diagnostics and settings",
                2, accent, false) {
                host.closeHomeOverlay(); host.openSystemSection("GAME BOOSTER")
            },
            card(host, strip, 1.06f, "REMOVE FROM LIBRARY", "Keep installed app",
                3, accent, false) { confirmRemoval(host, app, accent) }
        )
        cards.forEachIndexed { index, item ->
            item.nextFocusLeftId = cards[max(0, index - 1)].id
            item.nextFocusRightId = cards[min(cards.lastIndex, index + 1)].id
            item.nextFocusUpId = if (index == 3) options.id else launch.id
        }
        launch.nextFocusDownId = cards[0].id
        options.nextFocusDownId = cards[3].id
        (host.featureHomeFooter() as? TextView)?.text =
            "◀ ▶  Navigate       ✕  Select / Enter       ↑  Quick actions       ◯  Back       □  Options"
        hub.translationY = host.uy(190f).toFloat()
        hub.alpha = 0f
        hub.animate().alpha(1f).translationY(0f)
            .setDuration(if (motion) 470 else 0).setInterpolator(EASE).start()
        host.featureHomeFooter().animate().cancel()
        host.featureHomeFooter().alpha = 1f
        host.featureHomeFooter().bringToFront()
        cards[0].requestFocus()
    }

    @JvmStatic fun showOptions(host: FeatureHost, app: ResolveInfo?) {
        if (app == null) return
        if (!host.featureQuickOpen()) {
            host.featureSetSelected(app)
            host.openHomeOverlay()
        }
        if (hasDrawer(host)) return
        if (glassSnapshot == null)
            glassSnapshot = FrostedGlass.capture(host.featureBackgroundView())
        val accent = host.iconEdgeColor(app.loadIcon(host.packageManager))
        val cover = FrameLayout(host).apply {
            tag = DRAWER
            setBackgroundColor(0x58050a14)
            setOnClickListener { dismissDrawer(host) }
        }
        host.featureOverlayHost().addView(cover, FrameLayout.LayoutParams(-1, -1))
        val drawer = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(host.ux(37f), host.uy(48f),
                host.ux(37f), host.uy(32f))
        }
        val panel = FrameLayout(host).apply {
            background = GlassSurface(accent, false, false)
        }
        cover.addView(panel, FrameLayout.LayoutParams(
            host.ux(620f), -1, Gravity.RIGHT).apply {
            topMargin = host.uy(100f)
            bottomMargin = host.uy(45f)
            rightMargin = host.ux(40f)
        })
        FrostedGlass.attach(panel, glassSnapshot)
        drawer.setBackgroundColor(0x18132233)
        panel.addView(drawer, FrameLayout.LayoutParams(-1, -1))
        drawer.setOnClickListener { }
        val caption = txt(host, "OPTIONS  /  " + app.loadLabel(host.packageManager),
            27f, true, Color.WHITE)
        caption.letterSpacing = .05f
        drawer.addView(caption, LinearLayout.LayoutParams(-1, host.uy(95f)))
        val entries = arrayOf(
            drawerItem(host, drawer, "PLAY", "Launch this title", 0, accent) {
                host.closeHomeOverlay(); host.launch(app)
            },
            drawerItem(host, drawer, "CUSTOMIZE ARTWORK", "Import a local image", 1, accent) {
                host.closeHomeOverlay(); host.chooseHeroArtwork()
            },
            drawerItem(host, drawer, "GRAPHICS & PERFORMANCE",
                "Open real device diagnostics", 2, accent) {
                host.closeHomeOverlay(); host.openSystemSection("GAME BOOSTER")
            },
            drawerItem(host, drawer, "REMOVE FROM LIBRARY",
                "Confirmation required", 3, accent) {
                confirmRemoval(host, app, accent)
            }
        )
        entries.forEachIndexed { index, item ->
            item.nextFocusUpId = entries[max(0, index - 1)].id
            item.nextFocusDownId = entries[min(entries.lastIndex, index + 1)].id
        }
        drawer.addView(txt(host, "◯  Back     ✕  Select", 21f, false,
            0xffc0d7f0.toInt()), LinearLayout.LayoutParams(-1, host.uy(70f)))
        drawer.translationX = host.ux(140f).toFloat()
        drawer.alpha = 0f
        drawer.animate().translationX(0f).alpha(1f)
            .setDuration(if (host.v3MotionEnabled()) 330 else 0)
            .setInterpolator(EASE).start()
        entries[0].requestFocus()
    }

    private fun confirmRemoval(host: FeatureHost, app: ResolveInfo, accent: Int) {
        if (hasDrawer(host)) dismissDrawer(host)
        if (!host.featureQuickOpen()) host.openHomeOverlay()
        val cover = FrameLayout(host).apply {
            tag = DRAWER
            setBackgroundColor(0x66030914)
            setOnClickListener { dismissDrawer(host) }
        }
        host.featureOverlayHost().addView(cover, FrameLayout.LayoutParams(-1, -1))
        val panel = FrameLayout(host).apply {
            background = GlassSurface(accent, false, true)
        }
        cover.addView(panel, FrameLayout.LayoutParams(
            host.ux(640f), -1, Gravity.RIGHT).apply {
            topMargin = host.uy(100f)
            bottomMargin = host.uy(45f)
            rightMargin = host.ux(40f)
        })
        FrostedGlass.attach(panel, glassSnapshot)
        val drawer = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(host.ux(40f), host.uy(58f), host.ux(40f), host.uy(34f))
            setBackgroundColor(0x18132233)
        }
        panel.addView(drawer, FrameLayout.LayoutParams(-1, -1))
        drawer.setOnClickListener { }
        drawer.addView(txt(host, "REMOVE FROM LIBRARY?", 36f, true, Color.WHITE),
            LinearLayout.LayoutParams(-1, host.uy(105f)))
        val explanation = txt(host,
            app.loadLabel(host.packageManager).toString() +
                " will disappear from POSTLAIN. The application stays installed on Android.",
            25f, false, 0xffdce7f5.toInt()).apply {
            setSingleLine(false); maxLines = 5
        }
        drawer.addView(explanation, LinearLayout.LayoutParams(-1, host.uy(205f)))
        val cancel = drawerItem(host, drawer, "KEEP IN LIBRARY",
            "Return without changes", 4, accent) { dismissDrawer(host) }
        val remove = drawerItem(host, drawer, "CONFIRM REMOVE",
            "Remove from POSTLAIN only", 3, accent) {
            val pkg = app.activityInfo.packageName
            host.featureSelectedPackages().let { selected ->
                if (selected is MutableSet<String>) selected.remove(pkg)
            }
            host.persistSelectedApps()
            val prefs = host.getSharedPreferences(host.featurePrefs(), android.content.Context.MODE_PRIVATE)
            if (prefs.getString("focused_game", "") == pkg)
                prefs.edit().remove("focused_game").apply()
            host.featureSetSelected(null)
            host.closeHomeOverlay()
            host.showTab(host.featureTab())
        }
        cancel.nextFocusDownId = remove.id
        remove.nextFocusUpId = cancel.id
        cancel.requestFocus()
    }

    private fun drawerItem(
        host: FeatureHost, parent: LinearLayout, name: String, detail: String,
        glyph: Int, accent: Int, action: () -> Unit
    ): View {
        val tile = cardContent(host, name, detail, glyph,
            accent, false, true, action)
        parent.addView(tile, LinearLayout.LayoutParams(-1, host.uy(112f)).apply {
            bottomMargin = host.uy(13f)
        })
        return tile
    }

    private fun card(
        host: FeatureHost, rail: LinearLayout, weight: Float,
        title: String, subtitle: String, symbol: Int, accent: Int,
        primary: Boolean, action: () -> Unit
    ): View {
        val tile = cardContent(host, title, subtitle, symbol,
            accent, primary, false, action)
        rail.addView(tile, LinearLayout.LayoutParams(0, -1, weight).apply {
            leftMargin = host.ux(12f)
            rightMargin = host.ux(12f)
        })
        return tile
    }

    private fun cardContent(
        host: FeatureHost, title: String, subtitle: String,
        symbol: Int, accent: Int, primary: Boolean, compact: Boolean,
        action: () -> Unit
    ): FrameLayout {
        val tile = FrameLayout(host).apply {
            id = View.generateViewId()
            isFocusable = true
            isClickable = true
            background = GlassSurface(accent, primary, false)
            elevation = host.ux(7f).toFloat()
        }
        FrostedGlass.attach(tile, glassSnapshot)
        val icon = Glyph(host, symbol, if (primary) 0xfff3f9ff.toInt() else 0xffcfdef3.toInt())
        val heading = txt(host, title, if (primary) 36f else 28f, true, Color.WHITE)
        val detail = txt(host, subtitle, 21f, false, 0xffdbe6f4.toInt())
        tile.addView(icon, FrameLayout.LayoutParams(host.ux(if (compact) 56f else 58f),
            host.uy(if (compact) 56f else 58f),
            if (compact) Gravity.LEFT or Gravity.CENTER_VERTICAL
            else Gravity.TOP or Gravity.LEFT).apply {
            leftMargin = host.ux(if (compact) 24f else 23f)
            if (!compact) topMargin = host.uy(24f)
        })
        tile.addView(heading, FrameLayout.LayoutParams(-1,
            host.uy(if (compact) 43f else 51f)).apply {
            leftMargin = host.ux(if (compact) 105f else 25f)
            rightMargin = host.ux(15f)
            topMargin = host.uy(if (compact) 16f else 108f)
        })
        tile.addView(detail, FrameLayout.LayoutParams(-1,
            host.uy(if (compact) 34f else 42f)).apply {
            leftMargin = host.ux(if (compact) 105f else 25f)
            rightMargin = host.ux(15f)
            topMargin = host.uy(if (compact) 61f else 160f)
        })
        tile.setOnClickListener { host.cue(1); action() }
        tile.setOnFocusChangeListener { _, focused ->
            if (focused) host.cue(0)
            tile.background = GlassSurface(accent, focused || primary, false)
            tile.animate().cancel()
            tile.cameraDistance = host.ux(7500f).toFloat()
            tile.animate().rotationY(if (focused) -2.4f else 0f)
                .rotationX(if (focused) 1.4f else 0f)
                .scaleX(if (focused) 1.045f else 1f)
                .scaleY(if (focused) 1.045f else 1f)
                .translationY(if (focused) -host.uy(6f).toFloat() else 0f)
                .setDuration(if (host.v3MotionEnabled()) 250 else 0)
                .setInterpolator(EASE).start()
            tile.elevation = host.ux(if (focused) 22f else 7f).toFloat()
        }
        return tile
    }

    private fun headerButton(
        host: FeatureHost, label: String, primary: Boolean, accent: Int
    ): TextView = txt(host, label, 27f, true, Color.WHITE).apply {
        id = View.generateViewId()
        gravity = Gravity.CENTER
        isFocusable = true
        isClickable = true
        background = GlassSurface(accent, primary, false)
        setOnFocusChangeListener { view, focused ->
            if (focused) host.cue(0)
            background = GlassSurface(accent, focused || primary, false)
            view.animate().scaleX(if (focused) 1.05f else 1f)
                .scaleY(if (focused) 1.05f else 1f)
                .setDuration(if (host.v3MotionEnabled()) 240 else 0)
                .setInterpolator(EASE).start()
        }
    }

    private fun txt(
        host: FeatureHost, value: String, size: Float, bold: Boolean, color: Int
    ): TextView = host.cinematicText(value, size, bold).apply {
        setTextColor(color)
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun place(parent: FrameLayout, view: View, x: Int, y: Int, w: Int, height: Int) {
        parent.addView(view, FrameLayout.LayoutParams(w, height,
            Gravity.TOP or Gravity.LEFT).apply { leftMargin = x; topMargin = y })
    }

    private class GlassSurface(
        private val accent: Int, private val highlight: Boolean, private val danger: Boolean
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            val rect = RectF(1f, 1f, w - 1f, h - 1f)
            val radius = max(9f, min(w, h) * .075f)
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(0f, 0f, w, h,
                intArrayOf(if (highlight) 0xda294965.toInt() else 0xcc14283e.toInt(),
                    if (highlight) 0xcf172943.toInt() else 0xd8081529.toInt()),
                null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = if (highlight) 2.2f else 1.25f
            val alpha = if (danger) 0xffffa9ad.toInt() else
                if (highlight) 0xfff5fbff.toInt() else 0x889ab8d7.toInt()
            val line = if (highlight) Color.rgb(
                max(128, Color.red(accent)), max(163, Color.green(accent)),
                max(204, Color.blue(accent))) else 0x665b86b9
            paint.shader = LinearGradient(0f, 0f, w, h,
                intArrayOf(alpha, line, if (highlight) 0xffab8cff.toInt() else 0x667b72bd),
                null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.shader = null
            paint.style = Paint.Style.FILL
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(filter: ColorFilter?) {}
        @Deprecated("Deprecated by Android")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class Glyph(host: FeatureHost, private val kind: Int, private val color: Int) : View(host) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val size = min(width, height).toFloat()
            val x = (width - size) / 2f
            val y = (height - size) / 2f
            canvas.save()
            canvas.translate(x, y)
            canvas.scale(size / 64f, size / 64f)
            paint.color = color
            paint.strokeWidth = 3f
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            paint.style = Paint.Style.STROKE
            val path = Path()
            when (kind) {
                0 -> {
                    path.moveTo(20f, 12f)
                    path.lineTo(49f, 32f)
                    path.lineTo(20f, 52f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                1 -> {
                    canvas.drawRoundRect(10f, 14f, 54f, 50f, 5f, 5f, paint)
                    path.moveTo(16f, 43f)
                    path.lineTo(28f, 29f)
                    path.lineTo(36f, 36f)
                    path.lineTo(42f, 29f)
                    path.lineTo(49f, 42f)
                    canvas.drawPath(path, paint)
                    canvas.drawCircle(43f, 23f, 3f, paint)
                }
                2 -> {
                    canvas.drawRoundRect(9f, 13f, 55f, 51f, 5f, 5f, paint)
                    path.moveTo(15f, 43f)
                    path.lineTo(25f, 35f)
                    path.lineTo(32f, 39f)
                    path.lineTo(39f, 25f)
                    path.lineTo(49f, 20f)
                    canvas.drawPath(path, paint)
                }
                3 -> {
                    canvas.drawCircle(32f, 32f, 22f, paint)
                    canvas.drawLine(21f, 32f, 43f, 32f, paint)
                }
                else -> {
                    canvas.drawCircle(32f, 32f, 22f, paint)
                    path.moveTo(21f, 32f)
                    path.lineTo(29f, 40f)
                    path.lineTo(44f, 23f)
                    canvas.drawPath(path, paint)
                }
            }
            canvas.restore()
        }
    }
}

package com.postlain.kl7gpusystem

import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.postlain.experience.ExperienceTokens
import com.postlain.foundation.PortableConsoleHome
import com.postlain.foundation.PortableHomeRail
import java.util.Locale
import kotlin.math.max

/** Presentation of HOME. Lifecycle, tab navigation and input ownership stay in FeatureHost. */
object HomeScreen {
    @JvmStatic fun render(host: FeatureHost) {
        val scene = FrameLayout(host).apply {
            clipChildren = false
            clipToPadding = false
        }
        host.featureStage().addView(scene, FrameLayout.LayoutParams(-1, -1))
        val background = host.featureBackgroundView() as MainBackground
        val backdrop = background.backdrop
        val previous = background.previous
        val ambient = background.generatedArtwork
        val config = host.featureExperienceConfig()

        val hero = LinearLayout(host).apply {
            tag = "postlain-home-hero"
            orientation = LinearLayout.VERTICAL
        }
        scene.addView(hero, FrameLayout.LayoutParams(
            host.ux(1100f), host.uy(420f), Gravity.TOP or Gravity.LEFT
        ).apply {
            leftMargin = host.ux(config.homeHeroLeft.toFloat())
            topMargin = host.uy(config.homeHeroTop.toFloat())
        })
        val eyebrow = host.cinematicText(host.L("home.selected"), 22f, false).apply {
            setTextColor(0xffaabfdf.toInt())
            letterSpacing = .24f
        }
        hero.addView(eyebrow, LinearLayout.LayoutParams(-1, host.uy(52f)))
        val title = host.cinematicText(host.L("home.collection"),
            config.homeHeroTitleSize.toFloat(), false).apply {
            tag = "postlain-home-title"
            letterSpacing = .13f
            setShadowLayer(host.ux(22f).toFloat(), 0f,
                host.uy(3f).toFloat(), 0x8b050915.toInt())
        }
        hero.addView(title, LinearLayout.LayoutParams(-1, host.uy(112f)))
        val meta = host.cinematicText(host.L("home.platform"), 27f, false).apply {
            setTextColor(0xffb8c9df.toInt())
        }
        hero.addView(meta, LinearLayout.LayoutParams(-1, host.uy(50f)))
        val actions = LinearLayout(host).apply { gravity = Gravity.CENTER_VERTICAL }
        hero.addView(actions, LinearLayout.LayoutParams(-1, host.uy(103f)).apply {
            topMargin = host.uy(16f)
        })
        val play = host.v3Action("▶  " + host.L("home.play"), true).apply {
            id = View.generateViewId()
        }
        actions.addView(play, LinearLayout.LayoutParams(host.ux(245f), host.uy(80f)))
        val more = host.v3Action("···", false)
        actions.addView(more, LinearLayout.LayoutParams(host.ux(94f), host.uy(80f)).apply {
            leftMargin = host.ux(20f)
        })

        val games = host.selectedApps()
        if (games.isEmpty()) {
            play.text = host.L("home.add")
            play.setOnClickListener { host.showAndroidAppPicker() }
            more.visibility = View.GONE
            HomeMotionEngine.clear(host)
            background.setFallback(null, 0xff26324e.toInt(), false)
            val empty = host.cinematicText(host.L("home.empty"), 32f, false).apply {
                setTextColor(0xffa4b7d4.toInt())
            }
            scene.addView(empty, FrameLayout.LayoutParams(
                host.ux(1100f), host.uy(86f), Gravity.BOTTOM or Gravity.LEFT
            ).apply {
                leftMargin = host.ux(125f)
                bottomMargin = host.uy(200f)
            })
            return
        }

        val scroll = HorizontalScrollView(host).apply {
            tag = "postlain-home-rail"
            clipChildren = true
            clipToPadding = true
            isHorizontalScrollBarEnabled = false
            isFillViewport = false
            isSmoothScrollingEnabled = true
        }
        scene.addView(scroll, FrameLayout.LayoutParams(
            -1, host.uy(config.homeRailHeight.toFloat()), Gravity.BOTTOM
        ).apply {
            bottomMargin = host.uy(config.homeRailBottom.toFloat())
        })
        val rail = LinearLayout(host).apply {
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val railStart = host.ux(config.homeRailStart.toFloat())
        val step = host.ux(config.homeRailStep.toFloat())
        val railTail = host.ux(config.homeRailTail.toFloat())
        rail.setPadding(railStart, host.uy(config.homeRailTopPadding.toFloat()),
            railTail, host.uy(config.homeRailBottomPadding.toFloat()))
        scroll.addView(rail, android.widget.FrameLayout.LayoutParams(-2, -1))

        val prefs = host.getSharedPreferences(host.featurePrefs(), 0)
        val focusedGame = prefs.getString("focused_game", "") ?: ""
        val packages = games.map { it.activityInfo.packageName }
        val initial = PortableConsoleHome.initialIndex(packages, focusedGame)
            .coerceIn(0, games.lastIndex)
        val tiles = arrayOfNulls<HomeCardRenderer.Tile>(games.size)
        var activeIndex = initial
        var scrollOffset = 0
        var railReady = false
        var updateOffset: () -> Unit = {}

        games.forEachIndexed { index, game ->
            val pkg = game.activityInfo.packageName
            val icon = game.loadIcon(host.packageManager)
            val banner = game.activityInfo.loadBanner(host.packageManager)
                ?: game.activityInfo.applicationInfo.loadBanner(host.packageManager)
            val artwork = prefs.getString("hero_art_" + pkg, "") ?: ""
            val tint = HomeColorEngine.edge(icon)
            val tile = HomeCardRenderer.build(
                host, game, icon, banner, artwork,
                host.ux(ExperienceTokens.HOME_CARD_WIDTH.toFloat()),
                host.uy(ExperienceTokens.HOME_CARD_HEIGHT.toFloat())
            )
            tiles[index] = tile
            rail.addView(tile.slot, LinearLayout.LayoutParams(
                host.ux(ExperienceTokens.HOME_SLOT_WIDTH.toFloat()),
                host.uy(ExperienceTokens.HOME_SLOT_HEIGHT.toFloat())
            ))
            val card = tile.card
            card.id = View.generateViewId()
            card.nextFocusUpId = play.id
            host.featureHomeCards().add(card)

            card.setOnFocusChangeListener { _, focused ->
                if (!focused) return@setOnFocusChangeListener
                activeIndex = index
                if (railReady) updateOffset()
                host.cue(0)
                host.featureSetSelected(game)
                play.nextFocusDownId = card.id
                ambient.setGame(icon, tint, false)
                val hue = HomeColorEngine.accent(tint)
                background.base.setAccent(hue)
                background.atmosphere.setAccent(hue)
                val hasArtwork = artwork.isNotEmpty() || banner != null
                background.atmosphere.setArtworkPresent(hasArtwork)
                background.setFallback(icon, tint, !hasArtwork)
                title.text = game.loadLabel(host.packageManager).toString().uppercase(Locale.ROOT)
                meta.text = host.L("home.platform") + "  ·  " +
                    (if (host.isGame(game)) host.L("library.game") else host.L("library.app"))
                play.setOnClickListener { host.launch(game) }
                more.setOnClickListener { host.showHomeOptions(game) }
                HomeMotionEngine.transition(host, hero,
                    tiles.filterNotNull().toTypedArray(), index)
                prefs.edit().putString("focused_game", pkg).apply()
                when {
                    artwork.isNotEmpty() -> host.loadHomeArtwork(backdrop, previous, artwork)
                    banner != null -> HomeMotionEngine.banner(host, banner)
                    else -> HomeMotionEngine.clear(host)
                }
            }
            card.setOnClickListener {
                if (host.featureSelected() == game) host.launch(game)
                else card.requestFocus()
            }
            card.setOnLongClickListener {
                host.featureSetSelected(game)
                host.showGameDetails(game)
                true
            }
            card.setOnKeyListener { _, key, event ->
                if (event.action == KeyEvent.ACTION_DOWN &&
                    key == KeyEvent.KEYCODE_DPAD_DOWN) {
                    host.featureSetSelected(game)
                    host.showGameDetails(game)
                    true
                } else false
            }
        }

        val realized = tiles.filterNotNull()
        realized.forEachIndexed { index, tile ->
            tile.card.nextFocusLeftId =
                realized[PortableHomeRail.previousFocusIndex(realized.size, index)].card.id
            tile.card.nextFocusRightId =
                realized[PortableHomeRail.nextFocusIndex(realized.size, index)].card.id
        }
        updateOffset = {
            val viewport = max(1, scroll.width - railStart - railTail)
            val visibleCount = PortableHomeRail.visibleCount(viewport, step)
            val first = PortableHomeRail.edgeFirst(
                realized.size, visibleCount, scrollOffset, activeIndex
            )
            if (first != scrollOffset) {
                scrollOffset = first
                val target = first * step
                if (host.v3MotionEnabled()) scroll.smoothScrollTo(target, 0)
                else scroll.scrollTo(target, 0)
            }
        }
        play.nextFocusDownId = realized[initial].card.id
        scroll.setOnFocusChangeListener { _, _ -> }
        scroll.post {
            railReady = true
            realized[initial].card.requestFocus()
            updateOffset()
        }
    }

    @JvmStatic fun loadHomeArtwork(
        host: FeatureHost, target: ImageView, previous: ImageView, source: String
    ) {
        val token = Any()
        target.tag = token
        host.featureArtworkWorker().execute {
            val bitmap: Bitmap? = HomeArtworkCache.decode(
                host, source, max(1920, host.resources.displayMetrics.widthPixels))
            if (bitmap == null) {
                host.runOnUiThread {
                    if (!host.isDestroyed && target.tag === token) {
                        HomeMotionEngine.clear(host)
                        val background = host.featureBackgroundView() as MainBackground
                        background.atmosphere.setArtworkPresent(false)
                        background.setFallback(null, 0xff334569.toInt(), true)
                    }
                }
                return@execute
            }
            host.runOnUiThread {
                if (host.isDestroyed || target.tag !== token || !target.isAttachedToWindow)
                    return@runOnUiThread
                target.animate().cancel()
                previous.animate().cancel()
                previous.setImageDrawable(target.drawable)
                previous.alpha = target.alpha
                target.scaleType = ImageView.ScaleType.CENTER_CROP
                target.setImageBitmap(bitmap)
                target.alpha = 0f
                val duration = if (host.v3MotionEnabled()) 630L else 0L
                target.animate().alpha(1f).setDuration(duration).start()
                previous.animate().alpha(0f).setDuration(duration).start()
            }
        }
    }

    @JvmStatic fun loadCover(
        host: FeatureHost, target: ImageView, source: String, width: Int, fade: Boolean
    ) {
        HomeArtworkCache.load(host, target, source, width, fade)
    }

    @JvmStatic fun showHomeOptions(host: FeatureHost, game: ResolveInfo) {
        GameHub.showOptions(host, game)
    }

    @JvmStatic fun openHomeOverlay(host: FeatureHost) {
        if (host.featureQuickOpen()) host.closeHomeOverlay()
        host.featureSetQuickReturn(host.currentFocus)
        host.featureSetQuickOpen(true)
        host.featureStage().descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        host.featureNav().descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        host.featureOverlayHost().removeAllViews()
        host.featureOverlayHost().visibility = View.VISIBLE
        val dim = View(host).apply {
            setBackgroundColor(0xba050a16.toInt())
            setOnClickListener { host.closeHomeOverlay() }
        }
        host.featureOverlayHost().addView(dim, FrameLayout.LayoutParams(-1, -1))
    }

    @JvmStatic fun closeHomeOverlay(host: FeatureHost) {
        if (!host.featureQuickOpen()) return
        val hero = host.featureStage().findViewWithTag<View>("postlain-home-hero")
        val rail = host.featureStage().findViewWithTag<View>("postlain-home-rail")
        hero?.animate()?.cancel()
        hero?.alpha = 1f
        hero?.translationY = 0f
        rail?.animate()?.cancel()
        rail?.alpha = 1f
        rail?.translationY = 0f
        val overlay = host.featureOverlayHost()
        overlay.animate().cancel()
        overlay.removeAllViews()
        overlay.alpha = 1f
        overlay.visibility = View.GONE
        host.featureSetQuickOpen(false)
        val footer = host.featureHomeFooter()
        footer.animate().cancel()
        footer.alpha = 1f
        footer.translationY = 0f
        (footer as? TextView)?.text =
            "✥  Navigate       ⓧ  Select       ◯  Back       □  Options       △  Details       L1 / R1  Tabs"
        host.featureStage().descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        host.featureNav().descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        val returnFocus = host.featureQuickReturn()
        if (returnFocus?.isAttachedToWindow == true) returnFocus.requestFocus()
        host.featureSetQuickReturn(null)
    }

    @JvmStatic fun homeSheet(host: FeatureHost, title: String, width: Int): LinearLayout {
        val sheet = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(host.ux(40f), host.uy(20f), host.ux(40f), host.uy(24f))
            background = host.v3Glass(0xec3c5371.toInt(), 0xf80c1729.toInt(),
                0x8898bce5.toInt(), 24)
        }
        host.featureOverlayHost().addView(sheet, FrameLayout.LayoutParams(
            host.ux(width.toFloat()), -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply { bottomMargin = host.uy(80f) })
        val heading = host.cinematicText(title, 32f, true)
        sheet.addView(heading, LinearLayout.LayoutParams(-1, host.uy(73f)))
        sheet.translationY = host.uy(400f).toFloat()
        sheet.animate().translationY(0f)
            .setDuration(if (host.v3MotionEnabled()) 380 else 0).start()
        return sheet
    }

    @JvmStatic fun homeAction(
        host: FeatureHost, parent: LinearLayout, title: String, subtitle: String,
        action: Runnable
    ) {
        val row = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(host.ux(17f), 0, host.ux(12f), 0)
            background = host.v3Glass(0x19384b69, 0x17121c30, 0, 11)
        }
        row.addView(host.cinematicText(title, 26f, true),
            LinearLayout.LayoutParams(-1, host.uy(38f)))
        val detail = host.cinematicText(subtitle, 19f, false).apply {
            setTextColor(0xffb0c3da.toInt())
        }
        row.addView(detail, LinearLayout.LayoutParams(-1, host.uy(30f)))
        parent.addView(row, LinearLayout.LayoutParams(-1, host.uy(80f)).apply {
            bottomMargin = host.uy(6f)
        })
        row.isFocusable = true
        row.isClickable = true
        row.setOnClickListener { host.cue(1); action.run() }
        row.setOnFocusChangeListener { _, focused ->
            if (focused) host.cue(0)
            row.background = host.v3Glass(
                if (focused) 0x9c607ba3.toInt() else 0x19384b69,
                0x17121c30, if (focused) 0xffd5eaff.toInt() else 0, 11)
        }
    }

    @JvmStatic fun showGameDetails(host: FeatureHost, game: ResolveInfo) {
        GameHub.showHub(host, game)
    }
}

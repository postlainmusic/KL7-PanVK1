package com.postlain.kl7gpusystem

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.*
import android.media.AudioTrack
import android.media.AudioFormat
import android.media.AudioAttributes
import java.util.*
import java.io.*

/** Separate HOME presentation. Navigation and lifecycle remain owned by FeatureHost. */
class HomeScreen {
private constructor() {}
companion object {
@JvmStatic fun render(host: FeatureHost): Unit {
        var scene: FrameLayout = FrameLayout(host)

        scene.setClipChildren(false)
scene.setClipToPadding(false)

        host.featureStage().addView(scene,FrameLayout.LayoutParams(-1,-1))

        var backdrop: ImageView = ((host.featureBackgroundView() as MainBackground)).backdrop,previous=((host.featureBackgroundView() as MainBackground)).previous

        var ambient: HomeArtworkView = ((host.featureBackgroundView() as MainBackground)).generatedArtwork

        var hero: LinearLayout = LinearLayout(host)

        hero.setTag("postlain-home-hero")
hero.setOrientation(LinearLayout.VERTICAL)

        FrameLayout.LayoutParams heroParams=FrameLayout.LayoutParams(host.ux(1100),host.uy(420),Gravity.TOP|Gravity.LEFT)

        heroParams.leftMargin=host.ux(host.featureExperienceConfig().homeHeroLeft)
heroParams.topMargin=host.uy(host.featureExperienceConfig().homeHeroTop)
scene.addView(hero,heroParams)

        var eyebrow: TextView = host.cinematicText(host.L("home.selected"),22,false)

        eyebrow.setTextColor(0xffaabfdf.toInt())
eyebrow.setLetterSpacing(.24f)

        hero.addView(eyebrow,LinearLayout.LayoutParams(-1,host.uy(52)))

        var title: TextView = host.cinematicText(host.L("home.collection"),host.featureExperienceConfig().homeHeroTitleSize,false)

        title.setTag("postlain-home-title")

        title.setLetterSpacing(.13f)
title.setShadowLayer(host.ux(22),0,host.uy(3),0x8b050915.toInt())

        hero.addView(title,LinearLayout.LayoutParams(-1,host.uy(112)))

        var meta: TextView = host.cinematicText(host.L("home.platform"),27,false)

        meta.setTextColor(0xffb8c9df.toInt())
hero.addView(meta,LinearLayout.LayoutParams(-1,host.uy(50)))

        var actions: LinearLayout = LinearLayout(host)
actions.setGravity(Gravity.CENTER_VERTICAL)

        LinearLayout.LayoutParams ap=LinearLayout.LayoutParams(-1,host.uy(103))

        ap.topMargin=host.uy(16)
hero.addView(actions,ap)

        var play: TextView = host.v3Action("▶  "+host.L("home.play"),true)
play.setId(View.generateViewId())

        actions.addView(play,LinearLayout.LayoutParams(host.ux(245),host.uy(80)))

        var more: TextView = host.v3Action("···",false)

        LinearLayout.LayoutParams mp=LinearLayout.LayoutParams(host.ux(94),host.uy(80))

        mp.leftMargin=host.ux(20)
actions.addView(more,mp)

        var games: MutableList<ResolveInfo> = host.selectedApps()

        if(games.isEmpty()){
            play.setText(host.L("home.add"))
play.setOnClickListener({ v -> host.showAndroidAppPicker()) }
            more.setVisibility(View.GONE)
HomeMotionEngine.clear(host)

            ((host.featureBackgroundView() as MainBackground)).setFallback(null,0xff26324e.toInt(),false)

            var empty: TextView = host.cinematicText(host.L("home.empty"),32,false)

            empty.setTextColor(0xffa4b7d4.toInt())

            FrameLayout.LayoutParams ep=FrameLayout.LayoutParams(host.ux(1100),host.uy(86),Gravity.BOTTOM|Gravity.LEFT)

            ep.leftMargin=host.ux(125)
ep.bottomMargin=host.uy(200)
scene.addView(empty,ep)

            return

        }
        var scroll: HorizontalScrollView = HorizontalScrollView(host)

        scroll.setTag("postlain-home-rail")

        // Clip the horizontally scrolled contents at the display edge. Focus strokes stay
        // inside each tile's own safe padding; no offscreen icons may bleed into the hero.
        scroll.setClipChildren(true)
scroll.setClipToPadding(true)

        scroll.setHorizontalScrollBarEnabled(false)

        scroll.setFillViewport(false)

        // D-pad / analog owns edge-push scrolling, not ScrollView focus-follow or touch flings.
        scroll.setSmoothScrollingEnabled(true)

        FrameLayout.LayoutParams sp=FrameLayout.LayoutParams(-1,host.uy(host.featureExperienceConfig().homeRailHeight),Gravity.BOTTOM)

        sp.bottomMargin=host.uy(host.featureExperienceConfig().homeRailBottom)
scene.addView(scroll,sp)

        var rail: LinearLayout = LinearLayout(host)
rail.setGravity(Gravity.CENTER_VERTICAL)

        rail.setClipChildren(false)
rail.setClipToPadding(false)

        val var railStart: Int =host.ux(host.featureExperienceConfig().homeRailStart)

        val var step: Int =host.ux(host.featureExperienceConfig().homeRailStep)

        val var railTail: Int =host.ux(host.featureExperienceConfig().homeRailTail)

        rail.setPadding(railStart,host.uy(host.featureExperienceConfig().homeRailTopPadding),railTail,host.uy(host.featureExperienceConfig().homeRailBottomPadding))

        // 75% of the last tile may be occupied by a peek; reserve 25% as an affordance.
        val var activeIndex: IntArray ={0},scrollOffset={0}

        val var visibleCount: IntArray ={1}

        val var railReady: BooleanArray ={false}

        final Runnable[] updateOffset={null}

        scroll.addView(rail,HorizontalScrollView.LayoutParams(-2,-1))

        HomeCardRenderer.Tile[] tiles=arrayOfNulls<HomeCardRenderer.Tile>(games.size())

        var preferred: String = host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).getString("focused_game","")

        var packageIds: MutableList<String> = ArrayList<>(games.size())

        for (game in games)packageIds.add(game.activityInfo.packageName)

        var initial: Int =com.postlain.foundation.PortableConsoleHome.initialIndex(packageIds,preferred)

        for (i in 0 until (games.size())){
            val var index: Int =i
var game: ResolveInfo = games.get(i)

            var pkg: String = game.activityInfo.packageName

            var icon: Drawable = game.loadIcon(host.getPackageManager())

            var banner: Drawable = game.activityInfo.loadBanner(host.getPackageManager())

            if(banner==null)banner=game.activityInfo.applicationInfo.loadBanner(host.getPackageManager())

            val var gameBanner: Drawable = banner

            var artwork: String = host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).getString("hero_art_"+pkg,"")

            val var tint: Int =HomeColorEngine.edge(icon)

            HomeCardRenderer.Tile tile=HomeCardRenderer.build(host,game,icon,banner,artwork,host.ux(com.postlain.experience.ExperienceTokens.HOME_CARD_WIDTH),host.uy(com.postlain.experience.ExperienceTokens.HOME_CARD_HEIGHT))

            tiles[i]=tile
rail.addView(tile.slot,LinearLayout.LayoutParams(host.ux(com.postlain.experience.ExperienceTokens.HOME_SLOT_WIDTH),host.uy(com.postlain.experience.ExperienceTokens.HOME_SLOT_HEIGHT)))

            var card: FrameLayout = tile.card
card.setId(View.generateViewId())
card.setNextFocusUpId(play.getId())

            host.featureHomeCards().add(card)

            card.setOnFocusChangeListener({ view,focused ->
                if(!focused)return

                activeIndex[0]=index

                if(railReady[0]&&updateOffset[0]!=null)updateOffset[0].run()

                host.cue(0)
host.featureSetSelected(game)
play.setNextFocusDownId(card.getId())

                ambient.setGame(icon,tint,false)

                var hue: Int =HomeColorEngine.accent(tint)

                ((host.featureBackgroundView() as MainBackground)).base.setAccent(hue)

                ((host.featureBackgroundView() as MainBackground)).atmosphere.setAccent(hue)

                boolean hasArtwork=!artwork.isEmpty()||gameBanner!=null

                ((host.featureBackgroundView() as MainBackground)).atmosphere.setArtworkPresent(hasArtwork)

                ((host.featureBackgroundView() as MainBackground)).setFallback(icon,tint,!hasArtwork)

                title.setText(game.loadLabel(host.getPackageManager()).toString().toUpperCase(Locale.ROOT))

                meta.setText(host.L("home.platform")+"  ·  "+(host.isGame(game)?host.L("library.game"):host.L("library.app")))

                play.setOnClickListener({ v -> host.launch(game)) }
                more.setOnClickListener({ v -> host.showHomeOptions(game)) }
                HomeMotionEngine.transition(host,hero,tiles,index)

                host.getSharedPreferences(host.featurePrefs(),host.MODE_PRIVATE).edit().putString("focused_game",pkg).apply()

                if(!artwork.isEmpty())host.loadHomeArtwork(backdrop,previous,artwork)

                else if(gameBanner!=null)HomeMotionEngine.banner(host,gameBanner)

                else HomeMotionEngine.clear(host)

                // Deliberately no center-locked smoothScrollTo here.
            })

            card.setOnClickListener({ v ->if(host.featureSelected()==game)host.launch(game)
else card.requestFocus()
})

            card.setOnLongClickListener({ v ->host.featureSetSelected(game)
host.showGameDetails(game)
return true
})

            card.setOnKeyListener({ v,key,event ->
                if(event.getAction()==KeyEvent.ACTION_DOWN&&key==KeyEvent.KEYCODE_DPAD_DOWN){
                    host.featureSetSelected(game)
host.showGameDetails(game)
return true

                }return false

            })

        }
        for (i in 0 until (tiles.length)){
            tiles[i].card.setNextFocusLeftId(tiles[com.postlain.foundation.PortableHomeRail.previousFocusIndex(tiles.length,i)].card.getId())

            tiles[i].card.setNextFocusRightId(tiles[com.postlain.foundation.PortableHomeRail.nextFocusIndex(tiles.length,i)].card.getId())

        }
        val var selectedIndex: Int =initial

        activeIndex[0]=selectedIndex

        updateOffset[0]={
            // Full tiles are safe. A partial peek is never counted as visible.
            var viewport: Int =Math.max(1,scroll.getWidth()-railStart-railTail)

            visibleCount[0]=com.postlain.foundation.PortableHomeRail.visibleCount(viewport,step)

            var first: Int =com.postlain.foundation.PortableHomeRail.edgeFirst(tiles.length,visibleCount[0],scrollOffset[0],activeIndex[0])

            if(first!=scrollOffset[0]){
                scrollOffset[0]=first

                val var target: Int =first*step

                if(host.v3MotionEnabled())scroll.smoothScrollTo(target,0)

                else scroll.scrollTo(target,0)

            }
        }

        // Avoid Android's focus-follow center-scroll. The rail only shifts past its safe edge.
        scroll.setOnFocusChangeListener({ v,focused ->})

        play.setNextFocusDownId(tiles[selectedIndex].card.getId())

        scroll.post({
            railReady[0]=true

            tiles[selectedIndex].card.requestFocus()

            updateOffset[0].run()

        })

    }
@JvmStatic fun loadHomeArtwork(host: FeatureHost, target: ImageView, previous: ImageView, source: String): Unit {
        val var token: Any = Object()
target.setTag(token)

        host.featureArtworkWorker().execute({
            var bitmap: Bitmap = HomeArtworkCache.decode(host,source,Math.max(1920,host.getResources().getDisplayMetrics().widthPixels))

            if(bitmap==null){host.runOnUiThread({
                if(!host.isDestroyed()&&target.getTag()==token){
                    HomeMotionEngine.clear(host)

                    ((host.featureBackgroundView() as MainBackground)).atmosphere.setArtworkPresent(false)

                    ((host.featureBackgroundView() as MainBackground)).setFallback(null,0xff334569.toInt(),true)

                }
            })
return
}
            host.runOnUiThread({
                if(host.isDestroyed()||target.getTag()!=token||!target.isAttachedToWindow())return

                target.animate().cancel()
previous.animate().cancel()

                previous.setImageDrawable(target.getDrawable())
previous.setAlpha(target.getAlpha())

                target.setScaleType(ImageView.ScaleType.CENTER_CROP)
target.setImageBitmap(bitmap)
target.setAlpha(0f)

                target.animate().alpha(1f).setDuration(host.v3MotionEnabled()?630:0).start()

                previous.animate().alpha(0f).setDuration(host.v3MotionEnabled()?630:0).start()

            })

        })

    }
@JvmStatic fun loadCover(host: FeatureHost, target: ImageView, source: String, width: Int, fade: Boolean): Unit {
        HomeArtworkCache.load(host,target,source,width,fade)

    }
@JvmStatic fun showHomeOptions(host: FeatureHost, game: ResolveInfo): Unit {
        GameHub.showOptions(host,game)

    }
@JvmStatic fun openHomeOverlay(host: FeatureHost): Unit {
        if(host.featureQuickOpen())host.closeHomeOverlay()

        host.featureSetQuickReturn(host.getCurrentFocus())
host.featureSetQuickOpen(true)

        host.featureStage().setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS)

        host.featureNav().setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS)

        host.featureOverlayHost().removeAllViews()
host.featureOverlayHost().setVisibility(View.VISIBLE)

        var dim: View = View(host)
dim.setBackgroundColor(0xba050a16.toInt())

        host.featureOverlayHost().addView(dim,FrameLayout.LayoutParams(-1,-1))

        dim.setOnClickListener({ v -> host.closeHomeOverlay()) }
    
    }
@JvmStatic fun closeHomeOverlay(host: FeatureHost): Unit {
        if(!host.featureQuickOpen())return

        var homeHero: View = (if (host.featureStage()==null) null else host.featureStage().findViewWithTag("postlain-home-hero"))

        var homeRail: View = (if (host.featureStage()==null) null else host.featureStage().findViewWithTag("postlain-home-rail"))

        if(homeHero!=null){homeHero.animate().cancel()
homeHero.setAlpha(1f)
homeHero.setTranslationY(0f)
}
        if(homeRail!=null){homeRail.animate().cancel()
homeRail.setAlpha(1f)
homeRail.setTranslationY(0f)
}
        host.featureOverlayHost().animate().cancel()

        host.featureOverlayHost().removeAllViews()
host.featureOverlayHost().setAlpha(1f)

        host.featureOverlayHost().setVisibility(View.GONE)
host.featureSetQuickOpen(false)

        if(host.featureHomeFooter()!=null){
            host.featureHomeFooter().animate().cancel()
host.featureHomeFooter().setAlpha(1f)
host.featureHomeFooter().setTranslationY(0f)

            if(host.featureHomeFooter() is TextView)((host.featureHomeFooter() as TextView)).setText("✥  Navigate       ⓧ  Select       ◯  Back       □  Options       △  Details       L1 / R1  Tabs")

        }
        host.featureStage().setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS)

        host.featureNav().setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS)

        if(host.featureQuickReturn()!=null&&host.featureQuickReturn().isAttachedToWindow())host.featureQuickReturn().requestFocus()

        host.featureSetQuickReturn(null)

    
    }
@JvmStatic fun homeSheet(host: FeatureHost, title: String, w: Int): LinearLayout {
        var sheet: LinearLayout = LinearLayout(host)
sheet.setOrientation(LinearLayout.VERTICAL)

        sheet.setPadding(host.ux(40),host.uy(20),host.ux(40),host.uy(24))

        sheet.setBackground(host.v3Glass(0xec3c5371.toInt(),0xf80c1729.toInt(),0x8898bce5.toInt(),24))

        FrameLayout.LayoutParams lp=FrameLayout.LayoutParams(host.ux(w),-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL)

        lp.bottomMargin=host.uy(80)
host.featureOverlayHost().addView(sheet,lp)

        var heading: TextView = host.cinematicText(title,32,true)

        sheet.addView(heading,LinearLayout.LayoutParams(-1,host.uy(73)))

        sheet.setTranslationY(host.uy(400))
sheet.animate().translationY(0).setDuration(host.v3MotionEnabled()?380:0).start()

        return sheet

    
    }
@JvmStatic fun homeAction(host: FeatureHost, parent: LinearLayout, title: String, subtitle: String, action: Runnable): Unit {
        var row: LinearLayout = LinearLayout(host)
row.setOrientation(LinearLayout.VERTICAL)

        row.setGravity(Gravity.CENTER_VERTICAL)
row.setPadding(host.ux(17),0,host.ux(12),0)

        row.setBackground(host.v3Glass(0x19384b69,0x17121c30,0,11))

        var label: TextView = host.cinematicText(title,26,true)
row.addView(label,LinearLayout.LayoutParams(-1,host.uy(38)))

        var detail: TextView = host.cinematicText(subtitle,19,false)
detail.setTextColor(0xffb0c3da.toInt())

        row.addView(detail,LinearLayout.LayoutParams(-1,host.uy(30)))

        LinearLayout.LayoutParams lp=LinearLayout.LayoutParams(-1,host.uy(80))
lp.bottomMargin=host.uy(6)
parent.addView(row,lp)

        row.setFocusable(true)
row.setClickable(true)

        row.setOnClickListener({ v ->host.cue(1)
action.run()
})

        row.setOnFocusChangeListener({ v,f ->if(f)host.cue(0)
row.setBackground(host.v3Glass(f?0x9c607ba3.toInt():0x19384b69,0x17121c30,f?0xffd5eaff.toInt():0,11))
})

    
    }
@JvmStatic fun showGameDetails(host: FeatureHost, game: ResolveInfo): Unit {
        GameHub.showHub(host,game)

    }
}

}


package com.postlain.kl7gpusystem

import android.graphics.drawable.Drawable
import android.view.View
import android.widget.ImageView

/** Home-only selection and hero motion. */
object HomeMotionEngine {
    @JvmStatic fun transition(host: FeatureHost, hero: View,
                              tiles: Array<HomeCardRenderer.Tile>, selectedIndex: Int) {
        val animated = host.v3MotionEnabled()
        tiles.forEachIndexed { index, tile -> tile?.setSelected(host,index == selectedIndex,animated) }
        if (!animated) return
        hero.animate().cancel()
        hero.alpha = .84f
        hero.translationY = host.uy(7f).toFloat()
        hero.animate().alpha(1f).translationY(0f).setDuration(450).start()
    }
    @JvmStatic fun banner(host: FeatureHost, banner: Drawable?) {
        val scene = host.featureBackgroundView() as MainBackground
        val target = scene.backdrop
        val previous = scene.previous
        target.tag = Any()
        target.animate().cancel()
        previous.animate().cancel()
        previous.setImageDrawable(target.drawable)
        previous.alpha = target.alpha
        target.scaleType = ImageView.ScaleType.CENTER_CROP
        target.setImageDrawable(banner)
        target.alpha = 0f
        val duration = if (host.v3MotionEnabled()) 630L else 0L
        target.animate().alpha(1f).setDuration(duration).start()
        previous.animate().alpha(0f).setDuration(duration).start()
    }
    @JvmStatic fun clear(host: FeatureHost) {
        val scene = host.featureBackgroundView() as MainBackground
        val target = scene.backdrop
        val previous = scene.previous
        target.animate().cancel()
        previous.animate().cancel()
        target.setImageDrawable(null)
        target.alpha = 0f
        previous.setImageDrawable(null)
        previous.alpha = 0f
    }
}

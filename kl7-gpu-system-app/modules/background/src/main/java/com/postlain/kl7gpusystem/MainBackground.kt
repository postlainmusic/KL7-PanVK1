package com.postlain.kl7gpusystem

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.widget.FrameLayout
import android.widget.ImageView
import android.view.View
import com.postlain.experience.ExperienceScene

/** Single layered cinematic background with genuine hero artwork only. */
internal class MainBackground(host:Context,motion:Boolean):FrameLayout(host) {
    @JvmField val generatedArtwork=HomeArtworkView(host,motion)
    @JvmField val base=HomeGlass(host,motion,false)
    @JvmField val atmosphere=HomeGlass(host,motion,true)
    @JvmField val previous=ImageView(host)
    @JvmField val backdrop=ImageView(host)
    @JvmField val ambientFallback=ImageView(host)
    init {
        addView(base,LayoutParams(-1,-1))
        addView(generatedArtwork,LayoutParams(-1,-1))
        ambientFallback.scaleType=ImageView.ScaleType.CENTER_CROP
        ambientFallback.alpha=0f
        addView(ambientFallback,LayoutParams(-1,-1))
        previous.scaleType=ImageView.ScaleType.CENTER_CROP
        addView(previous,LayoutParams(-1,-1))
        backdrop.scaleType=ImageView.ScaleType.CENTER_CROP
        addView(backdrop,LayoutParams(-1,-1))
        val shade=View(host)
        shade.background=GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,ExperienceScene.horizontalShade())
        addView(shade,LayoutParams(-1,-1))
        val bottom=View(host)
        bottom.background=GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,ExperienceScene.bottomShade())
        addView(bottom,LayoutParams(-1,-1))
        addView(atmosphere,LayoutParams(-1,-1))
    }
    fun setSceneAnimated(enabled:Boolean) {
        base.setAnimationActive(enabled)
        atmosphere.setAnimationActive(enabled)
        generatedArtwork.setAnimationActive(enabled)
    }
    fun setEnvironment(palette:Int,phase:Float,energy:Float) {
        base.setEnvironment(palette,phase,energy)
        atmosphere.setEnvironment(palette,phase,energy)
        generatedArtwork.setEnvironment(palette,phase)
    }
    fun setBackdropVisibility(amount:Float) {
        backdrop.alpha=amount
        previous.alpha=amount
        ambientFallback.alpha=amount
    }
    fun setFallback(icon:Drawable?,accent:Int,enabled:Boolean) {
        if(enabled)ambientFallback.setImageBitmap(AdaptiveArtwork.fallback(icon,accent))
        ambientFallback.animate().cancel()
        ambientFallback.animate().alpha(if(enabled).68f else 0f).setDuration(330).start()
    }
}

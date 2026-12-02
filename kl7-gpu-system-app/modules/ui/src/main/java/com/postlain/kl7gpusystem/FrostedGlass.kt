package com.postlain.kl7gpusystem

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView

/** Sampled background blur never changes foreground text/icon sharpness. */
object FrostedGlass {
    @JvmStatic fun capture(background: View?): Bitmap? {
        if (background == null || background.width < 1 || background.height < 1) return null
        val bitmap = Bitmap.createBitmap(384,216,Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(384f / background.width,216f / background.height)
        background.draw(canvas)
        return bitmap
    }
    @JvmStatic fun attach(panel: FrameLayout, snapshot: Bitmap?) {
        if (snapshot == null) return
        val image = ImageView(panel.context)
        image.setImageBitmap(snapshot)
        image.scaleType = ImageView.ScaleType.MATRIX
        image.alpha = .66f
        if (Build.VERSION.SDK_INT >= 31) image.setRenderEffect(
            RenderEffect.createBlurEffect(19f,19f,Shader.TileMode.CLAMP))
        panel.addView(image,0,FrameLayout.LayoutParams(-1,-1))
        panel.outlineProvider = object: ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0,0,view.width,view.height,
                    minOf(view.width,view.height)*.08f)
            }
        }
        panel.clipToOutline = true
        image.addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ ->
            val position = IntArray(2)
            panel.getLocationOnScreen(position)
            val metrics = panel.resources.displayMetrics
            val matrix = Matrix()
            matrix.setScale(metrics.widthPixels / snapshot.width.toFloat(),
                metrics.heightPixels / snapshot.height.toFloat())
            matrix.postTranslate(-position[0].toFloat(),-position[1].toFloat())
            image.imageMatrix = matrix
        }
    }
}

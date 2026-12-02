package com.postlain.kl7gpusystem
import android.graphics.*
import android.graphics.drawable.Drawable

/** Icon-color-matched fallback with native Android rendering. */
object AdaptiveArtwork {
    @JvmStatic fun fallback(icon: Drawable?, edge: Int): Bitmap {
        val w=480; val h=270
        val result=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(result)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val r=Color.red(edge); val g=Color.green(edge); val b=Color.blue(edge)
        val deep=Color.rgb(maxOf(5,r/16),maxOf(8,g/16),maxOf(19,b/13))
        val mid=Color.rgb(maxOf(10,r/6),maxOf(13,g/6),maxOf(28,b/5))
        paint.shader=LinearGradient(0f,0f,w.toFloat(),h.toFloat(),
            intArrayOf(0xff070d1c.toInt(),mid,deep),null,Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,w.toFloat(),h.toFloat(),paint);paint.shader=null
        val glow=Color.argb(106,maxOf(50,r),maxOf(70,g),maxOf(100,b))
        paint.shader=RadialGradient(w*.77f,h*.36f,w*.70f,
            intArrayOf(glow,0x203a4e89,0x00000000),null,Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,w.toFloat(),h.toFloat(),paint);paint.shader=null
        paint.color=0x1fbbd0ff
        paint.strokeWidth=1.1f;paint.style=Paint.Style.STROKE
        canvas.drawArc(RectF(w*.34f,-h*.60f,w*1.20f,h*1.28f),198f,110f,false,paint)
        paint.style=Paint.Style.FILL
        return result
    }
}

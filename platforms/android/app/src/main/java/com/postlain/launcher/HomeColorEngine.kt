package com.postlain.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import kotlin.math.pow

/** Dominant edge sample; all pure RGB math is in commonMain. */
object HomeColorEngine {
    @JvmStatic fun edge(drawable: Drawable?): Int {
        if (drawable == null) return 0xff283b59.toInt()
        if (drawable is AdaptiveIconDrawable) {
            val bg = drawable.background
            if (bg is ColorDrawable && Color.alpha(bg.color) > 230) return bg.color
        }
        val bitmap = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888)
        val old = Rect(drawable.bounds)
        drawable.setBounds(0, 0, 72, 72)
        try { drawable.draw(Canvas(bitmap)) } finally { drawable.bounds = old }
        val sums = LongArray(3)
        var count = 0
        for (y in 0 until 72 step 2) for (x in 0 until 72 step 2) {
            if (x in 12 until 60 && y in 12 until 60) continue
            val pixel = bitmap.getPixel(x,y)
            if (Color.alpha(pixel) < 220) continue
            sums[0] += Color.red(pixel)
            sums[1] += Color.green(pixel)
            sums[2] += Color.blue(pixel)
            count++
        }
        bitmap.recycle()
        return if (count == 0) 0xff283b59.toInt() else Color.rgb(
            (sums[0] / count).toInt(),(sums[1] / count).toInt(),(sums[2] / count).toInt())
    }
    @JvmStatic fun blend(a: Int, b: Int, fraction: Float): Int {
        val t=fraction.coerceIn(0f,1f)
        fun ch(x:Int,y:Int)=kotlin.math.floor(x+(y-x)*t+.5f).toInt().coerceIn(0,255)
        return Color.rgb(ch(Color.red(a),Color.red(b)),ch(Color.green(a),Color.green(b)),ch(Color.blue(a),Color.blue(b)))
    }
    @JvmStatic fun shade(color:Int, fraction:Float):Int=blend(Color.BLACK,color,fraction)
    private fun luminance(color:Int):Double {
        fun linear(value:Int):Double {
            val v=value/255.0
            return if(v<=.04045)v/12.92 else ((v+.055)/1.055).pow(2.4)
        }
        return .2126*linear(Color.red(color))+.7152*linear(Color.green(color))+.0722*linear(Color.blue(color))
    }
    @JvmStatic fun light(color:Int)=luminance(color)>.44
    @JvmStatic fun accent(color:Int):Int=if(luminance(color)>.72)0xff91bfff.toInt() else blend(color,0xff9e8aff.toInt(),.35f)
}

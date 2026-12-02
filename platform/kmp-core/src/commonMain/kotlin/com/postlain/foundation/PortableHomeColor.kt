package com.postlain.foundation

import kotlin.math.pow

/**
 * Pure color math. Android Drawable sampling and canvas work remain host effects.
 */
object PortableHomeColor {
    private fun channel(a: Int, b: Int, fraction: Float): Int =
        kotlin.math.floor((a + (b-a)*fraction).toDouble() + .5).toInt().coerceIn(0,255)

    @JvmStatic fun blend(left: Int, right: Int, fraction: Float): Int {
        val r = channel((left ushr 16) and 255,(right ushr 16) and 255,fraction)
        val g = channel((left ushr 8) and 255,(right ushr 8) and 255,fraction)
        val b = channel(left and 255,right and 255,fraction)
        return (255 shl 24) or (r shl 16) or (g shl 8) or b
    }
    @JvmStatic fun shade(color: Int, fraction: Float): Int = blend(0xff000000.toInt(),color,fraction)
    @JvmStatic fun light(color: Int): Boolean = luminance(color) > .44
    @JvmStatic fun accent(color: Int): Int =
        if (luminance(color) > .72) 0xff91bfff.toInt() else blend(color,0xff9e8aff.toInt(),.35f)
    private fun luminance(color: Int): Double {
        fun linear(channel: Int): Double {
            val v=channel/255.0
            return if(v <= .04045) v/12.92 else ((v + .055) / 1.055).pow(2.4)
        }
        return .2126*linear((color ushr 16) and 255) +
            .7152*linear((color ushr 8) and 255) + .0722*linear(color and 255)
    }
}

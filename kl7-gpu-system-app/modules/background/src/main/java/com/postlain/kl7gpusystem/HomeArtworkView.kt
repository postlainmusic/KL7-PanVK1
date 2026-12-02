package com.postlain.kl7gpusystem

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/** Procedural title-specific ambient art, never an enlarged app icon. */
internal class HomeArtworkView(context:Context,private val animated:Boolean):View(context) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private var tint=0xff5974b1.toInt()
    private var environment=0xff345a9a.toInt()
    private var environmentPhase=0f
    private var animationActive=true
    private val started=SystemClock.uptimeMillis()
    private var phase=0f
    init { setLayerType(LAYER_TYPE_HARDWARE,null) }
    fun setAnimationActive(enabled:Boolean) {
        if(animationActive==enabled)return
        animationActive=enabled
        if(enabled)invalidate()
    }
    fun setEnvironment(color:Int,phase:Float) {
        environment=color;environmentPhase=phase;invalidate()
    }
    fun setGame(icon:Drawable?,edgeColor:Int,ignored:Boolean) {
        tint=edgeColor;phase=Color.red(tint)*.008f+Color.blue(tint)*.013f
        invalidate()
    }
    override fun onDraw(canvas:Canvas) {
        val w=width.toFloat();val h=height.toFloat()
        if(w<=0f || h<=0f)return
        val time=if(animated && animationActive)(SystemClock.uptimeMillis()-started)/1000f else 0f
        val r=(Color.red(tint)*.38f+Color.red(environment)*.62f).toInt()
        val g=(Color.green(tint)*.38f+Color.green(environment)*.62f).toInt()
        val b=(Color.blue(tint)*.38f+Color.blue(environment)*.62f).toInt()
        val dark=Color.rgb(maxOf(4,r/15),maxOf(8,g/13),maxOf(19,b/10))
        val middle=Color.rgb(maxOf(10,r/5),maxOf(14,g/5),maxOf(30,b/4))
        paint.shader=LinearGradient(0f,0f,w,h,
            intArrayOf(0xff071020.toInt(),dark,middle,0xff060b17.toInt()),
            floatArrayOf(0f,.30f,.73f,1f),Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,w,h,paint);paint.shader=null
        val x=w*(.72f+.027f*sin(time*.12f+phase+environmentPhase))
        val y=h*(.35f+.025f*cos(time*.10f+phase+environmentPhase))
        val glow=Color.argb(100,maxOf(38,r),maxOf(55,g),maxOf(100,b))
        paint.shader=RadialGradient(x,y,w*.57f,
            intArrayOf(glow,0x332d406d,0x00070e20),
            floatArrayOf(0f,.43f,1f),Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,w,h,paint);paint.shader=null
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=maxOf(1f,w*.0012f)
        paint.shader=LinearGradient(0f,0f,w,h,
            intArrayOf(0x008caaf0,0x2d92b4ee,0x088caaf0),null,Shader.TileMode.CLAMP)
        canvas.drawArc(RectF(w*.37f,-h*.32f,w*1.18f,h*.98f),196f,123f,false,paint)
        paint.shader=null;paint.style=Paint.Style.FILL
        if(animated&&animationActive&&isShown&&hasWindowFocus())postInvalidateDelayed(66)
    }
    override fun onWindowFocusChanged(hasFocus:Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if(hasFocus&&animationActive)invalidate()
    }
}

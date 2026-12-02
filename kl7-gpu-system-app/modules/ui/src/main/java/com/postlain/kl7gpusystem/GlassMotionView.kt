package com.postlain.kl7gpusystem

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import kotlin.math.sin

/** Render cached low-resolution layered glass without obscuring sharp content. */
class GlassMotionView(context:Context):View(context) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val surface=Path()
    private var texture:Bitmap?=null
    private var motion=true
    private var running=true
    private var welcome=false
    private var dirty=true
    private var base=0xff080d18.toInt()
    private var origin=SystemClock.uptimeMillis()
    private var last=0L

    fun setWelcome(value:Boolean){welcome=value;dirty=true;invalidate()}
    fun setMotion(value:Boolean){motion=value;dirty=true;invalidate()}
    fun setBaseColor(value:Int){base=value;dirty=true;invalidate()}
    fun stop(){running=false}
    override fun onAttachedToWindow(){super.onAttachedToWindow();running=true;dirty=true}
    override fun onDetachedFromWindow(){
        running=false;texture?.recycle();texture=null;super.onDetachedFromWindow()
    }
    private fun light(canvas:Canvas,x:Float,y:Float,radius:Float,color:Int) {
        paint.shader=RadialGradient(x,y,radius,intArrayOf(color,Color.TRANSPARENT),null,Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,canvas.width.toFloat(),canvas.height.toFloat(),paint)
    }
    private fun render(canvas:Canvas,w:Float,h:Float,t:Float) {
        canvas.drawColor(base)
        light(canvas,w*.78f,h*.35f,w*.68f,0x99426791.toInt())
        light(canvas,w*.20f,h*.92f,w*.60f,0x803a315f.toInt())
        light(canvas,w*.96f,h*.88f,w*.48f,0x885f91b4.toInt())
        for(i in 0..3) {
            val y=h*(if(welcome).48f else .72f)+i*h*.105f+sin(t*.16f+i*.9f)*h*.035f
            val thickness=h*(.18f+i*.022f)
            surface.reset()
            surface.moveTo(-w*.15f,y+h*.22f)
            surface.cubicTo(w*.17f,y-h*.36f,w*.57f,y+h*.28f,w*1.15f,y-h*.37f)
            surface.lineTo(w*1.15f,y-h*.37f+thickness)
            surface.cubicTo(w*.57f,y+h*.28f+thickness,w*.17f,y-h*.36f+thickness,
                -w*.15f,y+h*.22f+thickness)
            surface.close()
            paint.style=Paint.Style.FILL
            paint.shader=LinearGradient(0f,y-thickness,w*.65f,y+thickness,
                intArrayOf(0x006d9bc4,0x705b7ca5,0x14334769,0x9ba6c9e4.toInt(),0x15465b89),
                floatArrayOf(0f,.22f,.48f,.79f,1f),Shader.TileMode.CLAMP)
            canvas.drawPath(surface,paint)
            paint.shader=LinearGradient(0f,y,w,y-h*.1f,
                intArrayOf(0x005c7c9c,0x65d9ecff,0x126e8ba8,0x99d7edff.toInt()),
                null,Shader.TileMode.CLAMP)
            paint.style=Paint.Style.STROKE
            paint.strokeWidth=1.1f
            canvas.drawPath(surface,paint)
            paint.style=Paint.Style.FILL
        }
        paint.shader=LinearGradient(0f,0f,0f,h,
            intArrayOf(0x66050a14,0x00050a14,0x33050a14),null,Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,w,h,paint)
        paint.shader=null
    }
    override fun onDraw(canvas:Canvas) {
        super.onDraw(canvas)
        val w=width;val h=height
        if(w<1 || h<1)return
        val tw=minOf(960,w);val th=maxOf(1,(h*tw.toFloat()/w).toInt())
        val existing=texture
        if(existing==null || existing.width!=tw || existing.height!=th) {
            existing?.recycle()
            texture=Bitmap.createBitmap(tw,th,Bitmap.Config.ARGB_8888)
            dirty=true
        }
        val now=SystemClock.uptimeMillis()
        if(dirty || motion && now-last>=50) {
            render(Canvas(requireNotNull(texture)),tw.toFloat(),th.toFloat(),
                if(motion)(now-origin)/1000f else 0f)
            last=now;dirty=false
        }
        canvas.drawBitmap(requireNotNull(texture),null,Rect(0,0,w,h),paint)
        if(running&&motion&&visibility==VISIBLE)postInvalidateDelayed(50)
    }
}

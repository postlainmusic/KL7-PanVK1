package com.postlain.kl7gpusystem

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.view.InputDevice
import android.view.View

/** UI status indicators only show values observed from Android. */
internal class ConsoleStatusIcons(context:Context):View(context) {
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG)
    init { isFocusable=false }
    private fun stroke(color:Int,width:Float) {
        pen.color=color;pen.strokeWidth=width
        pen.strokeCap=Paint.Cap.ROUND
        pen.strokeJoin=Paint.Join.ROUND
        pen.style=Paint.Style.STROKE
    }
    private fun wifi():Boolean = try {
        val manager=context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val capabilities=manager?.getNetworkCapabilities(manager.activeNetwork)
        capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)==true
    }catch (_:Exception){false}
    private fun gamepad():Boolean {
        for(id in InputDevice.getDeviceIds()) {
            val d=InputDevice.getDevice(id)
            if(d!=null && (d.supportsSource(InputDevice.SOURCE_GAMEPAD) || d.supportsSource(InputDevice.SOURCE_JOYSTICK)))return true
        }
        return false
    }
    private fun battery():Int {
        val intent=context.registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return -1
        val level=intent.getIntExtra(BatteryManager.EXTRA_LEVEL,-1)
        val scale=intent.getIntExtra(BatteryManager.EXTRA_SCALE,100)
        return if(level<0)-1 else (level*100/maxOf(1,scale)).coerceIn(0,100)
    }
    override fun onDraw(canvas:Canvas) {
        super.onDraw(canvas)
        if(width==0 || height==0)return
        canvas.save()
        canvas.scale(width/240f,height/70f)
        val active=0xffd9e8ff.toInt();val inactive=0xff78849c.toInt()
        stroke(if(wifi())active else inactive,3.5f)
        for(i in 0..2) {
            val radius=13f+i*9f
            canvas.drawArc(RectF(37f-radius,42f-radius,37f+radius,42f+radius),224f,92f,false,pen)
        }
        pen.style=Paint.Style.FILL
        canvas.drawCircle(37f,45f,4f,pen)
        stroke(if(gamepad())active else inactive,3f)
        canvas.drawRoundRect(RectF(94f,20f,159f,54f),13f,13f,pen)
        canvas.drawLine(108f,38f,125f,38f,pen)
        canvas.drawLine(116.5f,29.5f,116.5f,46.5f,pen)
        pen.style=Paint.Style.FILL
        canvas.drawCircle(144f,33f,3f,pen)
        canvas.drawCircle(151f,41f,3f,pen)
        val percentage=battery()
        stroke(if(percentage<0)inactive else active,2.7f)
        canvas.drawRoundRect(RectF(188f,24f,224f,48f),4f,4f,pen)
        pen.style=Paint.Style.FILL
        canvas.drawRoundRect(RectF(225f,31f,229f,41f),1f,1f,pen)
        if(percentage>=0) {
            pen.color=if(percentage<=15)0xfff29a9a.toInt() else 0xffa8d5ad.toInt()
            canvas.drawRoundRect(RectF(192f,28f,192f+28*percentage/100f,44f),2f,2f,pen)
        }
        canvas.restore()
        if(isShown && hasWindowFocus())postInvalidateDelayed(30_000)
    }
    override fun onWindowFocusChanged(hasFocus:Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if(hasFocus)invalidate()
    }
}

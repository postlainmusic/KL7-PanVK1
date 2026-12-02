package com.postlain.kl7gpusystem

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Filmic game-inspired atmosphere; artwork remains visible when present. */
internal class HomeGlass(context: Context, private val motion: Boolean, private val front: Boolean) : View(context) {
    private val paint = Paint(3)
    private var active = true
    private val created = SystemClock.uptimeMillis()
    private var shader: RuntimeShader? = if (Build.VERSION.SDK_INT >= 33) try {
        RuntimeShader(SHADER)
    } catch (error: RuntimeException) {
        Log.w("PostlainGlass", "Shader fallback", error)
        null
    } else null
    private var accent = 0xff5476b8.toInt()
    private var environment = 0xff345a9a.toInt()
    private var flow = 0f
    private var energy = 1f
    private var artworkPresent = false

    fun setAnimationActive(enabled: Boolean) {
        if (active == enabled) return
        active = enabled
        if (enabled) invalidate()
    }
    fun setAccent(color: Int) { accent = color; invalidate() }
    fun setEnvironment(color: Int, phase: Float, brightness: Float) {
        environment = color; flow = phase; energy = brightness; invalidate()
    }
    fun setArtworkPresent(present: Boolean) { artworkPresent = present; invalidate() }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return
        val liveShader = shader
        if (liveShader != null && canvas.isHardwareAccelerated) {
            liveShader.setFloatUniform("res", w, h)
            liveShader.setFloatUniform("time", if (motion && active) (SystemClock.uptimeMillis() - created) / 1000f else 0f)
            liveShader.setFloatUniform("accent", Color.red(accent) / 255f, Color.green(accent) / 255f, Color.blue(accent) / 255f)
            liveShader.setFloatUniform("environment", Color.red(environment) / 255f, Color.green(environment) / 255f, Color.blue(environment) / 255f)
            liveShader.setFloatUniform("flow", flow)
            liveShader.setFloatUniform("energy", energy)
            liveShader.setFloatUniform("front", if (front) 1f else 0f)
            liveShader.setFloatUniform("art", if (artworkPresent) 1f else 0f)
            paint.shader = liveShader
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        } else {
            val red = (Color.red(accent) + Color.red(environment)) / 2
            val green = (Color.green(accent) + Color.green(environment)) / 2
            val blue = (Color.blue(accent) + Color.blue(environment)) / 2
            val bloom = Color.argb(if (front) (if (artworkPresent) 20 else 42) else 85, max(45, red), max(55, green), max(90, blue))
            if (!front) {
                paint.shader = LinearGradient(0f, 0f, w, h, intArrayOf(0xff060c1b.toInt(), Color.rgb(max(8, red / 6), max(9, green / 6), max(24, blue / 5)), 0xff050a16.toInt()), null, Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
            }
            paint.shader = RadialGradient(w * (.73f + .035f * sin(flow)), h * .46f, w * .68f, intArrayOf(bloom, 0x00000000), null, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
            if (front) {
                paint.color = Color.argb(min(255, ((if (artworkPresent) 125 else 185) * energy).roundToInt()), red, green, blue)
                paint.strokeWidth = max(1f, w * .0015f)
                paint.style = Paint.Style.STROKE
                val curve = Path().apply { moveTo(0f, h * .72f); cubicTo(w * .25f, h * .56f, w * .64f, h * .82f, w, h * .69f) }
                canvas.drawPath(curve, paint)
                paint.style = Paint.Style.FILL
            }
        }
        if (motion && active && isShown && hasWindowFocus()) postInvalidateDelayed(50)
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && active) invalidate()
    }

    private companion object {
        private const val SHADER = "uniform float2 res;uniform float time;uniform float3 accent;uniform float3 environment;uniform float front;uniform float art;uniform float flow;uniform float energy;half4 main(float2 xy){float2 p=xy/res;float x=p.x;float y=p.y;float t=time;float3 ink=mix(float3(.008,.015,.034),environment*.10,0.7);float3 tint=clamp(accent*1.12+environment*.48,0.0,1.0);float curve=.71-.12*sin((x-.13)*2.8+flow*.42)+.024*sin(x*9.0+t*.16+flow);float d=abs(y-curve);float thin=exp(-d*280.0);float halo=exp(-d*40.0);float wave2=.91-.085*sin((x+.20)*3.15+t*.095+flow*.67);float thin2=exp(-abs(y-wave2)*220.0);float reflection=smoothstep(.65,.93,y)*exp(-abs(y-(1.35-curve))*15.0);float floorGlow=exp(-pow((y-.83)*7.0,2.0))*(.42+.58*x);float3 ribbon=mix(tint,environment,.48)*(thin*.68+halo*.20+thin2*.22+floorGlow*.12+reflection*.13)*energy;if(front>.5){float fade=art>.5?.72:1.0;return half4(half3(clamp(ribbon,0.0,1.0)),half(clamp((thin*.65+halo*.17+thin2*.25+floorGlow*.08)*fade*energy,0.0,.72)));}float3 col=ink+mix(tint,environment,.28)*(.15*exp(-pow((x-.78)*2.1,2.0))+.11*floorGlow)+ribbon;col+=float3(.012,.015,.026)*(1.0-y);return half4(half3(clamp(col,0.0,1.0)),half(1.0));}"
    }
}

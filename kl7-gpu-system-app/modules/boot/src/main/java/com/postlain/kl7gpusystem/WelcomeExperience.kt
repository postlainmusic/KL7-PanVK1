package com.postlain.kl7gpusystem

import android.app.Activity
import android.graphics.*
import android.graphics.drawable.Drawable
import android.media.*
import android.os.Handler
import android.os.SystemClock
import android.view.*
import android.view.animation.PathInterpolator
import android.widget.*
import java.lang.ref.WeakReference

/**
 * Single-owner console boot. No account picker, authentication, or particles.
 * Procedural glass is drawn independently from the fixed master-P silhouette.
 */
class WelcomeExperience {
private constructor() {}
private enum class Phase {
LOGO, WARNING, WELCOME, LEAVING
}
private class Boot {
lateinit var activity: Activity
lateinit var handler: Handler
var sound: Boolean = false
lateinit var bootChime: Runnable
lateinit var enterHome: Runnable
lateinit var scene: FrameLayout
lateinit var sky: SilkGlass
lateinit var mark: MetallicMark
lateinit var brand: TextView
lateinit var console: TextView
lateinit var greeting: TextView
lateinit var prompt: TextView
lateinit var warning: TextView
lateinit var audio: WelcomeSoundscape
val ease: PathInterpolator = PathInterpolator(.22f,1f,.36f,1f)
var phase: Phase = Phase.LOGO
var finished: Boolean = false
constructor(a: Activity, h: Handler, s: Boolean, chime: Runnable, done: Runnable, resolver: java.util.function.Function<String,String>) {
            activity=a
handler=h
sound=s
bootChime=chime
enterHome=done
audio=WelcomeSoundscape(a)

            scene=FrameLayout(a)

            scene.setBackgroundColor(0xff02050c.toInt())

            sky=SilkGlass(a)

            sky.setAlpha(1f)

            scene.addView(sky,FrameLayout.LayoutParams(-1,-1))

            var w: Int =a.getResources().getDisplayMetrics().widthPixels

            var ht: Int =a.getResources().getDisplayMetrics().heightPixels

            var unit: Float =Math.min(w/1536f,ht/864f)


            mark=MetallicMark(a)

            FrameLayout.LayoutParams mp=FrameLayout.LayoutParams(Math.round(510*unit),Math.round(310*unit),Gravity.TOP|Gravity.CENTER_HORIZONTAL)

            mp.topMargin=Math.round(150*unit)
scene.addView(mark,mp)
mark.setAlpha(0f)


            brand=label(a,"POSTLAIN",40*unit,0.65f)

            addTop(brand,scene,448*unit,76*unit)

            console=label(a,resolver.apply("boot.console"),19*unit,0.25f)

            addTop(console,scene,517*unit,48*unit)

            greeting=label(a,resolver.apply("boot.welcome"),23*unit,0.12f)

            addTop(greeting,scene,605*unit,45*unit)

            prompt=label(a,resolver.apply("boot.continue"),20*unit,0.06f)

            FrameLayout.LayoutParams pp=FrameLayout.LayoutParams(-1,Math.round(55*unit),Gravity.BOTTOM)

            pp.bottomMargin=Math.round(57*unit)

            scene.addView(prompt,pp)

            warning=label(a,resolver.apply("boot.warning").replace("\\n","\n"),28*unit,0.02f)

            warning.setPadding(Math.round(105*unit),0,Math.round(105*unit),0)

            scene.addView(warning,FrameLayout.LayoutParams(-1,-1))

            for (v in View[]{brand,console,greeting,prompt,warning})v.setAlpha(0f)

            prompt.setTextColor(0xffa9bad6.toInt())

            greeting.setTextColor(0xffc4d7ee.toInt())

            scene.setFocusable(true)

            scene.setFocusableInTouchMode(true)

            scene.setOnTouchListener({ v,event ->
                if(event.getActionMasked()==MotionEvent.ACTION_DOWN)enter()

                return true

            })

            scene.setOnKeyListener({ v,key,event ->
                if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0)enter()

                return true

            })

        }
fun alive(): Boolean {return !finished && !activity.isFinishing() && !activity.isDestroyed()
}
fun start(): Unit {
            activity.setContentView(scene)
scene.requestFocus()

            activity.setVolumeControlStream(AudioManager.STREAM_MUSIC)

            phase=Phase.LOGO

            sky.setAlpha(0f)

            var splash: FrameLayout = FrameLayout(activity)

            splash.setBackgroundColor(Color.WHITE)

            var icon: ImageView = ImageView(activity)

            icon.setImageResource(activity.getResources().getIdentifier("postlain_master","drawable",activity.getPackageName()))

            icon.setScaleType(ImageView.ScaleType.FIT_CENTER)

            var size: Int =Math.round(160*activity.getResources().getDisplayMetrics().density)

            splash.addView(icon,FrameLayout.LayoutParams(size,size,Gravity.CENTER))

            scene.addView(splash,FrameLayout.LayoutParams(-1,-1))

            var started: Long =SystemClock.uptimeMillis()

            val var advanced: BooleanArray ={false}

            Runnable advance={
                if(!alive()||advanced[0])return

                advanced[0]=true

                handler.postDelayed({
                    if(!alive())return

                    phase=Phase.WARNING

                    sky.setAlpha(.22f)

                    splash.animate().alpha(0f).setDuration(550).withEndAction({ scene.removeView(splash)).start() }
                    warning.animate().alpha(1f).setStartDelay(350).setDuration(500).start()

                    handler.postDelayed({
                        if(!alive())return

                        warning.animate().alpha(0f).setDuration(450).start()

                        sky.animate().alpha(1f).setDuration(1100).setInterpolator(ease).start()

                    },2800)

                    handler.postDelayed({
                        if(!alive())return

                        phase=Phase.WELCOME

                        for (v in View[]{mark,brand,console,greeting,prompt})
                            v.animate().alpha(1f).setDuration(950).setInterpolator(ease).start()

                    },3300)

                },Math.max(650,2000-(SystemClock.uptimeMillis()-started)))

            }

            if(sound){audio.onAmbientStarted=advance
audio.start()
audio.chime()
}
            else advance.run()

            handler.postDelayed(advance,4500)

        }
fun enter(): Unit {
            if(!alive() || phase!=Phase.WELCOME)return

            phase=Phase.LEAVING

            if(sound){audio.confirm()
audio.fadeOut(handler)
}
            scene.setBackgroundColor(Color.BLACK)

            var h: Float =scene.getHeight()

            View[] items={prompt,greeting,console,brand,mark}

            for (i in 0 until (items.length)){
                var v: View = items[i]
v.animate().cancel()

                (if (v.animate().translationY(i<2) h*.20f else -h*.24f))
                    .alpha(0f).setStartDelay(i*65L).setDuration(1050)
                    .setInterpolator(ease).start()

            }
            mark.animate().scaleX(.90f).scaleY(.90f)

            android.animation.ValueAnimator exit=android.animation.ValueAnimator.ofFloat(0f,1f)

            exit.setDuration(1350)
exit.setInterpolator(android.view.animation.AccelerateDecelerateInterpolator())

            exit.addUpdateListener({ v ->sky.departure=(v.getAnimatedValue() as Float)
sky.invalidate()
})

            exit.start()

            handler.postDelayed({
                if(!alive())return

                finished=true
sky.stop()
mark.stop()

                enterHome.run()

                var host: ViewGroup = activity.findViewById(android.R.id.content)

                if(host!=null){
                    var curtain: View = View(activity)
curtain.setBackgroundColor(Color.BLACK)

                    host.addView(curtain,ViewGroup.LayoutParams(-1,-1))

                    curtain.animate().alpha(0f).setDuration(450).setInterpolator(ease)
                        .withEndAction({ host.removeView(curtain)).start() }
                }
                cleanup()
current.clear()

            },1400)

        }
fun cleanup(): Unit {sky.stop()
mark.stop()
audio.stopNow()
}
companion object {
@JvmStatic private fun label(activity: Activity, s: String, px: Float, spacing: Float): TextView {
            var v: TextView = TextView(activity)

            v.setText(s)
v.setTextColor(0xffe8f0ff.toInt())

            v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Math.max(1,px))

            v.setGravity(Gravity.CENTER)
v.setIncludeFontPadding(false)

            v.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL))

            v.setLetterSpacing(spacing)
v.setSingleLine(false)
return v

        }
@JvmStatic private fun addTop(view: View, parent: FrameLayout, y: Float, height: Float): Unit {
            FrameLayout.LayoutParams lp=FrameLayout.LayoutParams(-1,Math.round(height),Gravity.TOP)

            lp.topMargin=Math.round(y)
parent.addView(view,lp)

        }
}

}


    /**
     * Animated layered glass silk: translucent body, secondary crease, Fresnel-like
     * rim highlights and a slow moving specular reflection. No random particle field.
     */private class SilkGlass : View() {
val p: Paint = Paint(3)
val begin: Long = SystemClock.uptimeMillis()
var running: Boolean = true
var departure: Float = 0f
lateinit var shader: android.graphics.RuntimeShader
constructor(a: Activity) {
            super(a)

            if(android.os.Build.VERSION.SDK_INT>=33)try{
                shader=android.graphics.RuntimeShader(
                    "uniform float2 resolution; uniform float time; uniform float departure;"+
                    "float bell(float x,float w){return exp(-x*x/(w*w));}"+
                    "float3 sheet(float2 p,float y,float width,float phase,float3 tint){"+
                    "var d: Float =p.y-y; var q: Float =d/width;"+
                    "var light: Float =0.18+0.82*bell(p.x-(0.5+0.28*sin(time*0.19+phase)),0.18);"+
                    "var body: Float =smoothstep(0.0,0.035,q)*(1.0-smoothstep(0.65,1.0,q));"+
                    "var fold: Float =bell(q-0.15,0.23);"+
                    "return tint*(body*(0.10+0.28*fold)*light+bell(d,0.055)*0.23*light+bell(d,0.009)*0.55*light)+float3(0.72,0.82,1.0)*bell(d,0.0025)*light*0.85; }"+
                    "half4 main(float2 xy){float2 p=xy/resolution; var x: Float =p.x; var t: Float =time*0.15;"+
                    "float3 c=float3(0.025,0.045,0.085)+float3(0.025,0.045,0.09)*bell(p.y-0.55,0.46);"+
                    "var y0: Float =0.26-0.72*x+0.12*sin(x*8.0+t)*sin(x*3.14159);"+
                    "var y1: Float =0.69+0.13*sin(x*4.5+t*0.7)-0.18*x*x;"+
                    "var y2: Float =0.66+0.23*sin(x*3.2+0.2+t*0.5)-0.25*x*x;"+
                    "var y3: Float =1.13-0.36*x+0.06*sin(x*5.0-t);"+
                    "y0-=departure*1.3; y1+=departure*1.2; y2+=departure*1.4; y3+=departure*1.5; c+=sheet(p,y0,0.20,0.0,float3(0.38,0.48,0.98));"+
                    "c+=sheet(p,y1,0.19,1.2,float3(0.44,0.40,1.0));"+
                    "c+=sheet(p,y2,0.14,2.2,float3(0.32,0.55,1.0));"+
                    "c+=sheet(p,y3,0.18,3.0,float3(0.48,0.39,0.95));"+
                    "var cross: Float =bell(y1-y2,0.026)*bell(p.y-y1,0.07);"+
                    "c+=float3(0.32,0.37,0.7)*cross;"+
                    "return half4(half3(clamp(c*(1.0-departure),0.0,1.0)),1.0);}")

            }catch (e: RuntimeException){android.util.Log.e("PostlainWelcome","Glass shader",e)
}
        }
fun stop(): Unit {running=false
}
protected override fun onDraw(c: Canvas): Unit {
            if(getWidth()==0||getHeight()==0)return

            if(shader!=null){
                shader.setFloatUniform("departure",departure)

                shader.setFloatUniform("resolution",getWidth(),getHeight())

                shader.setFloatUniform("time",(SystemClock.uptimeMillis()-begin)/1000f)

                p.setShader(shader)

            }else p.setShader(LinearGradient(0,0,getWidth(),getHeight(),0xff091326.toInt(),0xff253b69.toInt(),Shader.TileMode.CLAMP))

            c.drawRect(0,0,getWidth(),getHeight(),p)

            if(running&&isAttachedToWindow())postInvalidateDelayed(33)

        }
}


    /** Alpha-locked specular sweep preserves the exact user-approved P silhouette. */private class MetallicMark : View() {
val p: Paint = Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG)
lateinit var master: Drawable
val begin: Long = SystemClock.uptimeMillis()
var running: Boolean = true
constructor(activity: Activity) {super(activity)
master=activity.getDrawable(activity.getResources().getIdentifier("postlain_master","drawable",activity.getPackageName()))
}
fun stop(): Unit {running=false
}
protected override fun onDraw(c: Canvas): Unit {
            if(master==null)return

            var w: Float =getWidth(),h=getHeight()

            if(w<=0||h<=0)return

            var t: Float =(SystemClock.uptimeMillis()-begin)/1000f

            var breath: Float =(Math.sin(2*Math.PI*t/4.8)).toFloat()

            c.save()
c.translate(0,-h*.012f*breath)
c.scale(1f+breath*.028f,1f+breath*.028f,w*.5f,h*.5f)

            // Keep alpha of the approved metallic P; no rectangular halo behind the logo.
            var imageWidth: Float =w*.90f,imageHeight=h*.88f

            var l: Int =Math.round((w-imageWidth)*.5f),top=Math.round((h-imageHeight)*.5f)

            var r: Int =Math.round(l+imageWidth),bottom=Math.round(top+imageHeight)

            var layer: Int =c.saveLayer(0,0,w,h,null)

            master.setBounds(l,top,r,bottom)
master.draw(c)

            var shine: Float =w*(.5f+.48f*(Math.sin(t*2*Math.PI/4.8)).toFloat())

            p.setShader(LinearGradient(shine-w*.18f,0,shine+w*.18f,h*.22f,
                intArrayOf(0x00ffffff,0x24bddcff,0xb5ffffff.toInt(),0x34b6ceff,0x00ffffff),
                null,Shader.TileMode.CLAMP))

            p.setXfermode(PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP))

            c.drawRect(0,0,w,h,p)

            p.setXfermode(null)
p.setShader(null)

            c.restoreToCount(layer)
c.restore()

            if(running && isAttachedToWindow())postInvalidateDelayed(33)

        }
}


    /** Original four-second stereo pad with slow harmonics and independent L/R air. */private class WelcomeSoundscape {
@Volatile lateinit var ambient: AudioTrack
lateinit var onAmbientStarted: Runnable
@Volatile var stopping: Boolean = false
val cues: java.util.ArrayList<MediaPlayer> = java.util.ArrayList<>()
lateinit var activity: Activity
constructor(a: Activity) {activity=a
}
fun render(kind: Int): java.io.File {
            var loop: Boolean = kind==0

            var rate: Int =44100, seconds=loop?16:(if (kind==1) 4 else 1), n=rate*seconds

            java.io.File file=java.io.File(activity.getCacheDir(),"welcome-v6-"+kind+".wav")

            var notes: DoubleArray ={110,164.8125,220,277.1875,329.625,415.3125}

            if(file.isFile() && file.length()==44L+n*4L)return file

            try { val out = java.io.DataOutputStream(java.io.BufferedOutputStream(java.io.FileOutputStream(file)))
 
                out.writeBytes("RIFF")
le32(out,36+n*4)
out.writeBytes("WAVEfmt ")
le32(out,16)

                le16(out,1)
le16(out,2)
le32(out,rate)
le32(out,rate*4)
le16(out,4)
le16(out,16)

                out.writeBytes("data")
le32(out,n*4)

                for (i in 0 until (n)){
                    var t: Double =(i).toDouble()/rate

                    for (ch in 0 until (2)){
                        var wave: Double =0

                        if(loop){
                            for (j in 0 until (notes.length)){
                                var f: Double =notes[j], phase=2*Math.PI*f*t

                                var swell: Double =.55+.45*Math.sin(2*Math.PI*t/16*(1+j%2)+j*1.7+ch*.35)

                                wave+=swell*(Math.sin(phase+.25*Math.sin(2*Math.PI*t/16+j))+ .16*Math.sin(phase*2+ch*.6))*(if ((j<2) .095 else .047))

                            }
                        }else{
                            for (j in 0 until (if (((kind==1) 4 else 2))){)
                                var f: Double =notes[j+2]*(if ((kind==2) 2 else 1))

                                for (echo in 0 until (4)){
                                    var u: Double =t-j*(if ((kind==1) .16 else .055)-echo*(.12+ch*.017))

                                    if(u<0)continue

                                    var env: Double =(1-Math.exp(-u*35))*Math.exp(-u*(if ((kind==1) 1.8 else 7))*Math.pow(.36),echo)

                                    var phase: Double =2*Math.PI*f*u

                                    wave+=.11*env*(Math.sin(phase+.65*Math.exp(-u*3)*Math.sin(phase*2))+.10*Math.sin(phase*3))

                                }
                            }
                            wave*=Math.min(1,(seconds-t)*5)

                        }
                        le16(out,(int)(Math.tanh(wave)*28000))

                    }
                }
            }
            return file

        }
fun play(kind: Int): Unit {
            var loop: Boolean = kind==0

            Thread({
                try{
                    java.io.File file=render(kind)

                    activity.runOnUiThread({
                        if(stopping)return

                        var player: MediaPlayer = MediaPlayer()

                        try{
                            player.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())

                            player.setDataSource(file.getAbsolutePath())

                            player.setLooping(loop)

                            player.setVolume(loop?.65f:1f,loop?.65f:1f)

                            player.setOnErrorListener({ mp,w,e ->android.util.Log.e("PostlainWelcome","MediaPlayer error "+w+"/"+e)
return false
})

                            player.setOnCompletionListener({ mp ->if(!loop){cues.remove(mp)
mp.release()
}})

                            cues.add(player)

                            player.setOnPreparedListener({ mp ->if(!stopping){mp.start()
if(loop&&onAmbientStarted!=null)onAmbientStarted.run()
}})

                            player.prepareAsync()

                        }catch (e: Exception){android.util.Log.e("PostlainWelcome","Audio prepare failed",e)
cues.remove(player)
player.release()
}
                    })

                }catch (e: Exception){android.util.Log.e("PostlainWelcome","WAV generation failed",e)
}
            },"POSTLAIN-WAV").start()

        }
fun start(): Unit {
            Thread({
                var track: AudioTrack = null

                try{
                    val var rate: Int =32000, frames=rate*24

                    var pcm: ShortArray =ShortArray(frames*2)

                    var hz: DoubleArray ={110,164.833333333,220,261.625,329.625,440}

                    var times: IntArray ={1,4,7,11,15,19,22}

                    var bells: DoubleArray ={659.25,880,523.25,783.99,587.33,987.77,659.25}

                    for (i in 0 until (frames)){
                        if(stopping)return

                        var t: Double =i/(rate).toDouble()

                        for (ch in 0 until (2)){
                            var v: Double =0

                            for (j in 0 until (hz.length)){
                                var f: Double =Math.round(hz[j]*24)/24.0

                                var env: Double =.5+.5*Math.cos(2*Math.PI*t/24*(1+j%3)+j*1.7)

                                var ph: Double =2*Math.PI*f*t

                                v+=(.025+.035*env)*(Math.sin(ph+.18*Math.sin(2*Math.PI*t/24+j))+ .12*Math.sin(2*ph+ch*.4))

                            }
                            for (j in 0 until (times.length)){
                                var u: Double =(t-times[j]+24)%24

                                if(u>3.8)continue

                                var env: Double =(1-Math.exp(-u*42))*Math.exp(-u*2.3)*Math.min(1,(3.8-u)*5)

                                var ph: Double =2*Math.PI*bells[j]*u

                                v+=.085*env*(Math.sin(ph+.7*Math.exp(-u*4)*Math.sin(ph*2.01))+.18*Math.sin(ph*2.76+ch*.5))

                            }
                            pcm[i*2+ch]=(short)(Math.tanh(v)*26000)

                        }
                    }
                    track=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                        .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.length*2).build()

                    if(track.write(pcm,0,pcm.length)!=pcm.length || track.setLoopPoints(0,frames,-1)!=AudioTrack.SUCCESS)throw IllegalStateException("Ambient buffer")

                    val var ready: AudioTrack = track

                    activity.runOnUiThread({
                        if(stopping){ready.release()
return
}
                        ambient=ready
ready.setVolume(.65f)
ready.play()

                        if(onAmbientStarted!=null)onAmbientStarted.run()

                    })

                }catch (e: Exception){if(track!=null)track.release()
android.util.Log.e("PostlainWelcome","Ambient audio",e)
}
            },"POSTLAIN-AMBIENT").start()

        }
fun chime(): Unit {play(1)
}
fun confirm(): Unit {play(2)
}
fun fadeOut(h: Handler): Unit {
            for (i in (1)..(18)){val var v: Float =.65f*(1-i/18f)
h.postDelayed({var m: AudioTrack = ambient
if(m!=null)try{m.setVolume(v)
}catch (ignored: Exception){}},i*70)
}
            h.postDelayed(this::stopNow,1350)

        }
fun stopNow(): Unit {stopping=true
var m: AudioTrack = ambient
ambient=null
if(m!=null)m.release()
for (c in cues)c.release()
cues.clear()
}
companion object {
@JvmStatic fun le16(o: java.io.DataOutputStream, v: Int): Unit {o.writeByte(v)
o.writeByte(v>>8)
}
@JvmStatic fun le32(o: java.io.DataOutputStream, v: Int): Unit {le16(o,v)
le16(o,v>>16)
}
}

}
companion object {
private var current: WeakReference<Boot> = WeakReference<>(null)
@JvmStatic public fun show(activity: Activity, handler: Handler, sound: Boolean, bootChime: Runnable, enterHome: Runnable, resolver: java.util.function.Function<String,String>): Unit {
        var boot: Boot = Boot(activity,handler,sound,bootChime,enterHome,resolver)

        current=WeakReference<>(boot)

        boot.start()

    }


    /** Intercept controller/keyboard before the Activity's tab-navigation handlers. */@JvmStatic public fun handleKey(event: KeyEvent): Boolean {
        var boot: Boot = current.get()

        if(boot==null || boot.finished)return false

        var key: Int =event.getKeyCode()

        if(key==KeyEvent.KEYCODE_VOLUME_UP || key==KeyEvent.KEYCODE_VOLUME_DOWN
           || key==KeyEvent.KEYCODE_VOLUME_MUTE || key==KeyEvent.KEYCODE_POWER)return false

        if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0)boot.enter()

        return true

    }
@JvmStatic public fun active(): Boolean {var boot: Boot = current.get()
return boot!=null&&!boot.finished
}
@JvmStatic public fun cancel(): Unit {
        var boot: Boot = current.get()

        if(boot!=null){boot.finished=true
boot.sky.stop()
boot.mark.stop()
boot.audio.stopNow()
}
        current.clear()

    }
}

}


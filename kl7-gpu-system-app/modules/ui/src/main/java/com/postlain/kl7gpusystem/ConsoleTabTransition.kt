package com.postlain.kl7gpusystem

import android.animation.ValueAnimator
import android.graphics.Color
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout

/** Tab environment transitions, no fullscreen tint overlays. */
internal class ConsoleTabTransition(
    private val sink: EnvironmentSink,
    private val verticalShift: Float
) {
    fun interface EnvironmentSink { fun setEnvironment(color:Int,phase:Float,energy:Float) }
    private var environmentAnimator: ValueAnimator?=null
    private var content: FrameLayout?=null
    private var currentTab=""
    private var color=0xff345a9a.toInt()
    private var phase=0f
    private var energy=1f
    private var initialized=false
    private var generation=0L

    fun isCurrent(tab:String?):Boolean = tab!=null && tab==currentTab
    private fun palette(name:String)=when(name) {
        "LIBRARY" -> 0xff32838a.toInt()
        "SYSTEM" -> 0xff718293.toInt()
        else -> 0xff345a9a.toInt()
    }
    private fun phase(name:String)=when(name) {
        "LIBRARY" -> 2.05f
        "SYSTEM" -> 2.90f
        else -> .15f
    }
    private fun energy(name:String)=when(name) {
        "LIBRARY" -> .97f
        "SYSTEM" -> .72f
        else -> 1f
    }
    private fun interpolate(from:Int,to:Int,t:Float):Int =
        Color.argb((Color.alpha(from)+(Color.alpha(to)-Color.alpha(from))*t).toInt(),
            (Color.red(from)+(Color.red(to)-Color.red(from))*t).toInt(),
            (Color.green(from)+(Color.green(to)-Color.green(from))*t).toInt(),
            (Color.blue(from)+(Color.blue(to)-Color.blue(from))*t).toInt())

    private fun stop() {
        generation++
        environmentAnimator?.cancel()
        environmentAnimator=null
        content?.animate()?.cancel()
        content?.translationY=0f
    }
    fun cancel() { stop();content=null }
    fun enter(target:String,stage:FrameLayout,allowMotion:Boolean,changing:Boolean) {
        stop()
        val token=generation
        content=stage
        currentTab=target
        val targetColor=palette(target)
        val targetPhase=phase(target)
        val targetEnergy=energy(target)
        if (!initialized || !allowMotion || !changing) {
            color=targetColor;phase=targetPhase;energy=targetEnergy
            sink.setEnvironment(color,phase,energy)
            initialized=true;stage.alpha=1f;stage.translationY=0f
            return
        }
        val fromColor=color
        val fromPhase=phase
        val fromEnergy=energy
        environmentAnimator=ValueAnimator.ofFloat(0f,1f).apply {
            duration=440L
            interpolator=DecelerateInterpolator()
            addUpdateListener { animation ->
                if(token!=generation)return@addUpdateListener
                val progress=animation.animatedValue as Float
                color=interpolate(fromColor,targetColor,progress)
                phase=fromPhase+(targetPhase-fromPhase)*progress
                energy=fromEnergy+(targetEnergy-fromEnergy)*progress
                sink.setEnvironment(color,phase,energy)
            }
            start()
        }
        stage.alpha=0f
        stage.translationY=verticalShift
        stage.animate().alpha(1f).translationY(0f).setStartDelay(160L)
            .setDuration(350L).setInterpolator(DecelerateInterpolator()).start()
    }
}

package com.postlain.kl7gpusystem

import java.util.Locale

/** Immutable device-aware launch hints, never proof that the game runs. */
internal class GtaRuntimeProfile private constructor(
    @JvmField val mode:Mode,
    @JvmField val width:Int,
    @JvmField val height:Int,
    @JvmField val renderScalePercent:Int,
    @JvmField val targetFps:Int,
    @JvmField val quality:String,
    @JvmField val deviceKey:String
) {
    enum class Mode { ADAPTIVE,PERFORMANCE,QUALITY,CUSTOM }
    init {
        require(width>=320 && height>=240 && renderScalePercent in 50..100 && targetFps in 15..120) {
            "Invalid GTA runtime hints"
        }
    }
    fun summary():String="$deviceKey / $mode / ${width}x$height @ $renderScalePercent% / target $targetFps fps / $quality (runtime must report applied values)"
    companion object {
        const val REVISION=1
        @JvmStatic fun forDeviceIdentifiers(manufacturer:String?,model:String?,device:String?,product:String?,requested:Mode?):GtaRuntimeProfile {
            val maker=manufacturer.orEmpty().trim().uppercase(Locale.ROOT)
            val m=model.orEmpty().trim().uppercase(Locale.ROOT)
            val d=device.orEmpty().trim().uppercase(Locale.ROOT)
            val p=product.orEmpty().trim().uppercase(Locale.ROOT)
            val tecno=maker.contains("TECNO") || m.startsWith("TECNO ") || p.startsWith("TECNO")
            val kl7=m=="KL7" || m=="TECNO KL7" || m.startsWith("KL7 ") || d=="KL7" || p=="KL7" || p.startsWith("KL7_")
            return if(tecno && kl7)forDevice("TECNO","KL7",requested)
                   else forDevice(manufacturer,model,requested)
        }
        @JvmStatic fun forDevice(manufacturer:String?,model:String?,requested:Mode?):GtaRuntimeProfile {
            val mode=requested ?: Mode.ADAPTIVE
            val maker=manufacturer.orEmpty().trim().uppercase(Locale.ROOT)
            val device=model.orEmpty().trim().uppercase(Locale.ROOT)
            val kl7=maker.contains("TECNO") && (device=="KL7" || device.startsWith("KL7 "))
            if(kl7) {
                if(mode==Mode.QUALITY)return GtaRuntimeProfile(mode,1280,720,75,30,"LOW","TECNO_KL7")
                if(mode==Mode.CUSTOM)return GtaRuntimeProfile(mode,960,540,100,30,"USER","TECNO_KL7")
                return GtaRuntimeProfile(Mode.PERFORMANCE,960,540,75,30,"LOW","TECNO_KL7")
            }
            return when(mode) {
                Mode.QUALITY -> GtaRuntimeProfile(mode,1280,720,100,30,"MEDIUM","GENERIC_ARM64")
                Mode.PERFORMANCE -> GtaRuntimeProfile(mode,960,540,75,30,"LOW","GENERIC_ARM64")
                Mode.CUSTOM -> GtaRuntimeProfile(mode,960,540,100,30,"USER","GENERIC_ARM64")
                Mode.ADAPTIVE -> GtaRuntimeProfile(mode,960,540,100,30,"AUTO","GENERIC_ARM64")
            }
        }
        @JvmStatic fun customized(base:GtaRuntimeProfile?,resolutionPreset:Int,renderScale:Int,fps:Int):GtaRuntimeProfile {
            require(base!=null && base.mode==Mode.CUSTOM){"Custom profile required"}
            val widths=intArrayOf(640,854,960,1280)
            val heights=intArrayOf(360,480,540,720)
            require(resolutionPreset in widths.indices){"Unknown resolution preset"}
            return GtaRuntimeProfile(Mode.CUSTOM,widths[resolutionPreset],heights[resolutionPreset],renderScale,fps,"USER",base.deviceKey)
        }
    }
}

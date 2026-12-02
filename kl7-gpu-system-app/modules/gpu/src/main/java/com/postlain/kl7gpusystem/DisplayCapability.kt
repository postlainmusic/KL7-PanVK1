package com.postlain.kl7gpusystem
import android.content.Context
import android.view.WindowManager
import java.util.Locale

/** Physical display modes only; an upscaled surface is not a native 4K panel. */
object DisplayCapability {
    @JvmStatic fun report(context: Context): String {
        val out=StringBuilder()
        try {
            val wm=context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            val display=wm?.defaultDisplay ?: return "Display information unavailable."
            val active=display.mode
            fun hz(value:Float)=String.format(Locale.US,"%.2f Hz",value)
            out.append("ACTIVE PANEL: ").append(active.physicalWidth).append(" × ")
                .append(active.physicalHeight).append(" @ ").append(hz(active.refreshRate)).append("\n")
            val modes=linkedSetOf<String>();var native4k=false
            for(mode in display.supportedModes) {
                val w=mode.physicalWidth;val h=mode.physicalHeight
                modes.add("$w × $h @ ${hz(mode.refreshRate)}")
                if((w>=3840&&h>=2160)||(h>=3840&&w>=2160))native4k=true
            }
            out.append("SUPPORTED DISPLAY MODES:\n")
            for(mode in modes)out.append("• ").append(mode).append("\n")
            out.append("NATIVE 4K MODE: ")
                .append(if(native4k)"AVAILABLE" else "NOT EXPOSED BY THIS DISPLAY")
                .append("\n4K SOURCE ARTWORK: SUPPORTED")
        } catch(failure:Throwable) {
            out.append("Display capability query failed: ").append(failure.javaClass.simpleName)
        }
        return out.toString()
    }
}

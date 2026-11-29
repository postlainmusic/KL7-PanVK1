package com.postlain.kl7gpusystem;
import android.content.Context;import android.view.Display;import android.view.WindowManager;import java.util.*;
/** Reports physical display modes and does not call an upscaled panel native 4K. */
public final class DisplayCapability{
 private DisplayCapability(){}
 public static String report(Context c){StringBuilder o=new StringBuilder();try{
  WindowManager wm=(WindowManager)c.getSystemService(Context.WINDOW_SERVICE);Display d=wm==null?null:wm.getDefaultDisplay();if(d==null)return "Display information unavailable.";
  Display.Mode active=d.getMode();o.append("ACTIVE PANEL: ").append(active.getPhysicalWidth()).append(" × ").append(active.getPhysicalHeight()).append(" @ ").append(String.format(Locale.US,"%.2f Hz",active.getRefreshRate())).append("\n");
  Set<String> modes=new LinkedHashSet<>();boolean fourK=false;for(Display.Mode mode:d.getSupportedModes()){int w=mode.getPhysicalWidth(),h=mode.getPhysicalHeight();modes.add(w+" × "+h+" @ "+String.format(Locale.US,"%.2f Hz",mode.getRefreshRate()));if((w>=3840&&h>=2160)||(h>=3840&&w>=2160))fourK=true;}
  o.append("SUPPORTED DISPLAY MODES:\n");for(String mode:modes)o.append("• ").append(mode).append("\n");o.append("NATIVE 4K MODE: ").append(fourK?"AVAILABLE":"NOT EXPOSED BY THIS DISPLAY").append("\n4K SOURCE ARTWORK: SUPPORTED");
 }catch(Throwable e){o.append("Display capability query failed: ").append(e.getClass().getSimpleName());}return o.toString();}
}

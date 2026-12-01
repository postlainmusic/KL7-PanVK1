package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import android.media.AudioTrack;
import android.media.AudioFormat;
import android.media.AudioAttributes;
import java.util.*;
import java.io.*;

final class MainBackground extends FrameLayout {
    final HomeArtworkView generatedArtwork;
    final HomeGlass base, atmosphere;
    final ImageView previous, backdrop, ambientFallback;
    MainBackground(android.content.Context host, boolean motion) {
        super(host);
        base=new HomeGlass(host,motion,false);
        addView(base,new FrameLayout.LayoutParams(-1,-1));
        generatedArtwork=new HomeArtworkView(host,motion);
        addView(generatedArtwork,new FrameLayout.LayoutParams(-1,-1));
        ambientFallback=new ImageView(host);
        ambientFallback.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ambientFallback.setAlpha(0f);
        // Fallback is generated atmospheric artwork, not a blurred enlarged app icon.
        addView(ambientFallback,new FrameLayout.LayoutParams(-1,-1));
        previous=new ImageView(host);previous.setScaleType(ImageView.ScaleType.CENTER_CROP);addView(previous,new FrameLayout.LayoutParams(-1,-1));
        backdrop=new ImageView(host);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        addView(backdrop,new FrameLayout.LayoutParams(-1,-1));
        View shade=new View(host);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            com.postlain.experience.ExperienceScene.horizontalShade()));
        addView(shade,new FrameLayout.LayoutParams(-1,-1));
        View bottom=new View(host);
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
            com.postlain.experience.ExperienceScene.bottomShade()));
        addView(bottom,new FrameLayout.LayoutParams(-1,-1));
        atmosphere=new HomeGlass(host,motion,true);addView(atmosphere,new FrameLayout.LayoutParams(-1,-1));


    }
    /** HOME only: game artwork animates; other tabs retain a static cinematic scene. */
    void setSceneAnimated(boolean enabled){
        base.setAnimationActive(enabled);
        atmosphere.setAnimationActive(enabled);
        generatedArtwork.setAnimationActive(enabled);
    }
    void setEnvironment(int palette,float phase,float energy){
        base.setEnvironment(palette,phase,energy);
        atmosphere.setEnvironment(palette,phase,energy);
        generatedArtwork.setEnvironment(palette,phase);
    }
    void setBackdropVisibility(float amount){
        // Hide stale HOME game artwork outside HOME instead of tinting over it.
        backdrop.setAlpha(amount);
        previous.setAlpha(amount);
        ambientFallback.setAlpha(amount);
    }
    void setFallback(Drawable icon,int accent,boolean enabled) {
        if(enabled)ambientFallback.setImageBitmap(AdaptiveArtwork.fallback(icon,accent));
        ambientFallback.animate().cancel();
        ambientFallback.animate().alpha(enabled?.68f:0f).setDuration(330).start();
    }
}

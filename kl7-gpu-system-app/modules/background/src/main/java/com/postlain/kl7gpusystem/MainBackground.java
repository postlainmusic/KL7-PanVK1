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
    final View tabTint;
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
            new int[]{0xe3060d1b,0xa50a1630,0x1006101e}));
        addView(shade,new FrameLayout.LayoutParams(-1,-1));
        View bottom=new View(host);
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
            new int[]{0xe6070a19,0x50122036,0x000a1020}));
        addView(bottom,new FrameLayout.LayoutParams(-1,-1));
        atmosphere=new HomeGlass(host,motion,true);addView(atmosphere,new FrameLayout.LayoutParams(-1,-1));
        // Persistent, hardware-composited theme wash. Only the tint is animated.
        tabTint=new View(host);
        tabTint.setBackgroundColor(0xff344c8a);
        tabTint.setAlpha(0f);
        addView(tabTint,new FrameLayout.LayoutParams(-1,-1));


    }
    void setFallback(Drawable icon,int accent,boolean enabled) {
        if(enabled)ambientFallback.setImageBitmap(AdaptiveArtwork.fallback(icon,accent));
        ambientFallback.animate().cancel();
        ambientFallback.animate().alpha(enabled?.68f:0f).setDuration(330).start();
    }
}

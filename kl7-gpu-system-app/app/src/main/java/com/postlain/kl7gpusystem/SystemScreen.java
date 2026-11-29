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

/** Separate SYSTEM presentation. Navigation and lifecycle remain owned by MainActivity. */
final class SystemScreen {
    private SystemScreen() {}
    static void render(MainActivity host) {
        if(!host.systemSection.isEmpty()){host.systemDetail();return;}
        FrameLayout scene=new FrameLayout(host);
        host.stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        host.v3GlassBackdrop(scene,true);
        LinearLayout content=new LinearLayout(host);
        content.setPadding(host.ux(92),host.uy(148),host.ux(110),host.uy(112));
        scene.addView(content,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout left=new LinearLayout(host);left.setOrientation(LinearLayout.VERTICAL);
        content.addView(left,new LinearLayout.LayoutParams(0,-1,1.05f));
        View divider=new View(host);divider.setBackgroundColor(0x66768faa);
        LinearLayout.LayoutParams dpv=new LinearLayout.LayoutParams(Math.max(1,host.ux(2)),-1);
        dpv.leftMargin=host.ux(42);dpv.rightMargin=host.ux(68);content.addView(divider,dpv);
        ScrollView scroll=new ScrollView(host);scroll.setVerticalScrollBarEnabled(false);
        content.addView(scroll,new LinearLayout.LayoutParams(0,-1,1.72f));
        LinearLayout right=new LinearLayout(host);right.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(right);
        String[] groups={"Appearance","Audio","Controllers","Game library","Device","Graphics & performance"};
        String[] icons={"◉","♫","✣","▦","▤","✦"};
        for(int index=0;index<groups.length;index++){
            String group=groups[index];boolean active=group.equals(host.v3SystemCategory);
            LinearLayout entry=new LinearLayout(host);entry.setGravity(Gravity.CENTER_VERTICAL);
            entry.setPadding(host.ux(24),0,host.ux(12),0);entry.setFocusable(true);entry.setClickable(true);
            entry.setBackground(host.v3Glass(active?0x9c7e9bb9:0x080b1727,
                active?0x5c425d80:0x080a1829,active?0x66dcecff:0,27));
            TextView glyph=host.cinematicText(icons[index],38,false);
            glyph.setGravity(Gravity.CENTER_VERTICAL);
            entry.addView(glyph,new LinearLayout.LayoutParams(host.ux(62),-1));
            TextView name=host.cinematicText(group,28,active);
            name.setTextColor(active?Color.WHITE:0xffb9c8dc);
            entry.addView(name,new LinearLayout.LayoutParams(0,-1,1));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,host.uy(100));
            lp.bottomMargin=host.uy(14);left.addView(entry,lp);
            entry.setOnClickListener(v->{
                host.cue(1);host.v3SystemCategory=group;
                for(int j=0;j<left.getChildCount();j++){
                    LinearLayout row=(LinearLayout)left.getChildAt(j);
                    boolean chosen=row==entry;
                    row.setBackground(host.v3Glass(chosen?0x9c7e9bb9:0x080b1727,
                        chosen?0x5c425d80:0x080a1829,chosen?0x66dcecff:0,27));
                    ((TextView)row.getChildAt(1)).setTextColor(chosen?Color.WHITE:0xffb9c8dc);
                }
                host.v3SystemRight(right,group);
            });
            entry.setOnFocusChangeListener((v,focus)->{
                if(focus)host.cue(0);
                entry.animate().scaleX(focus?1.02f:1f).scaleY(focus?1.02f:1f)
                    .setDuration(host.v3MotionEnabled()?160:0).start();
            });
        }
        host.v3SystemRight(right,host.v3SystemCategory);
    
    }
}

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

/** Separate CINEMA presentation. Navigation and lifecycle remain owned by MainActivity. */
final class CinemaScreen {
    private CinemaScreen() {}
    static void render(MainActivity host) {
        FrameLayout scene=new FrameLayout(host);host.stage.addView(scene,new FrameLayout.LayoutParams(-1,-1));
        host.v3GlassBackdrop(scene,true);
        LinearLayout page=new LinearLayout(host);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(host.ux(92),host.uy(118),host.ux(92),host.uy(100));scene.addView(page,new FrameLayout.LayoutParams(-1,-1));
        TextView heading=host.cinematicText("Cinema",52,false);
        page.addView(heading,new LinearLayout.LayoutParams(-1,host.uy(100)));
        LinearLayout commands=new LinearLayout(host);commands.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(commands,new LinearLayout.LayoutParams(-1,host.uy(90)));
        TextView add=host.v3Action("+ Add media folder",true);
        commands.addView(add,new LinearLayout.LayoutParams(host.ux(350),host.uy(72)));
        add.setOnClickListener(v->host.openMediaFolderPicker());
        TextView sources=host.v3Action("Manage folders",false);
        LinearLayout.LayoutParams mlp=new LinearLayout.LayoutParams(host.ux(290),host.uy(72));mlp.leftMargin=host.ux(25);
        commands.addView(sources,mlp);sources.setOnClickListener(v->host.showMediaSources());
        FrameLayout content=new FrameLayout(host);page.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        TextView status=host.cinematicText("Scanning your collection…",30,false);
        status.setGravity(Gravity.CENTER);content.addView(status,new FrameLayout.LayoutParams(-1,-1));
        Set<String> folders=host.getMediaSources();
        host.cinemaWorker.execute(()->{
            ArrayList<android.net.Uri> videos=new ArrayList<>();
            for(String source:folders){try{host.collectVideos(android.net.Uri.parse(source),videos,0);}catch(Exception ignored){}}
            host.runOnUiThread(()->{
                if(!scene.isAttachedToWindow()||host.isFinishing()||host.isDestroyed())return;
                if(videos.isEmpty()){status.setText("Add a folder to watch your movies and series.");return;}
                content.removeAllViews();
                ScrollView scroll=new ScrollView(host);scroll.setVerticalScrollBarEnabled(false);
                content.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
                GridLayout gallery=new GridLayout(host);gallery.setColumnCount(4);scroll.addView(gallery);
                int cell=(host.getResources().getDisplayMetrics().widthPixels-host.ux(184))/4-host.ux(24);
                for(android.net.Uri uri:videos){
                    LinearLayout wrapper=new LinearLayout(host);wrapper.setOrientation(LinearLayout.VERTICAL);
                    GridLayout.LayoutParams gl=new GridLayout.LayoutParams();gl.width=cell;gl.height=host.uy(280);
                    gl.setMargins(host.ux(12),host.uy(10),host.ux(12),host.uy(10));gallery.addView(wrapper,gl);
                    FrameLayout poster=new FrameLayout(host);poster.setBackground(host.v3Glass(0x8e31465f,0x9e142437,0x556c93bc,16));
                    wrapper.addView(poster,new LinearLayout.LayoutParams(-1,0,1));
                    ImageView preview=new ImageView(host);preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    poster.addView(preview,new FrameLayout.LayoutParams(-1,-1));
                    TextView film=host.cinematicText("▶",44,false);film.setGravity(Gravity.CENTER);
                    poster.addView(film,new FrameLayout.LayoutParams(-1,-1));
                    TextView label=host.cinematicText(host.mediaName(uri),25,false);
                    wrapper.addView(label,new LinearLayout.LayoutParams(-1,host.uy(48)));
                    wrapper.setFocusable(true);wrapper.setClickable(true);wrapper.setOnClickListener(v->host.playMedia(uri));
                    wrapper.setOnFocusChangeListener((v,focused)->{if(focused)host.cue(0);poster.setBackground(host.v3Glass(focused?0xff6386a9:0x8e31465f,0x9e142437,focused?0xffc6e7ff:0x556c93bc,16));wrapper.animate().scaleX(focused?1.04f:1).scaleY(focused?1.04f:1).setDuration(200).start();});
                    host.cinemaWorker.execute(()->{
                        if(android.os.Build.VERSION.SDK_INT<29)return;
                        try{
                            Bitmap thumb=host.getContentResolver().loadThumbnail(uri,new android.util.Size(480,270),null);
                            host.runOnUiThread(()->{if(preview.isAttachedToWindow())preview.setImageBitmap(thumb);});
                        }catch(Exception ignored){}
                    });
                }
            });
        });
    
    }
}

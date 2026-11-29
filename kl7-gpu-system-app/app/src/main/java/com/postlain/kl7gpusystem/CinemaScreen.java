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

    static void collectVideos(MainActivity host, android.net.Uri folder,List<android.net.Uri> result,int depth) {
        if(depth>5||result.size()>=400)return;
        androidx.documentfile.provider.DocumentFile parent=androidx.documentfile.provider.DocumentFile.fromTreeUri(host,folder);
        if(parent==null)return;
        host.collectVideosRecursive(parent,result,0);
    
    }

    static void collectVideosRecursive(MainActivity host, androidx.documentfile.provider.DocumentFile parent,List<android.net.Uri> result,int depth) {
        if(depth>5||result.size()>=400)return;
        for(androidx.documentfile.provider.DocumentFile file:parent.listFiles()){
            if(result.size()>=400)break;
            if(file.isDirectory())host.collectVideosRecursive(file,result,depth+1);
            else if(file.isFile()){
                String mime=file.getType();String name=file.getName();
                if((mime!=null&&mime.startsWith("video/"))||(name!=null&&name.toLowerCase(Locale.ROOT).matches(".*[.](mp4|mkv|webm|avi|mov|m4v)")))result.add(file.getUri());
            }
        }
    
    }

    static String mediaName(MainActivity host, android.net.Uri uri) {
        String text=uri.getLastPathSegment();if(text==null)return "Video";
        int slash=text.lastIndexOf('/');return slash>=0?text.substring(slash+1):text;
    
    }

    static void cinemaTogglePlayback(MainActivity host) {
        if(host.cinemaVideo==null)return;
        if(host.cinemaVideo.isPlaying()){host.cinemaVideo.pause();if(host.cinemaPause!=null)host.cinemaPause.setText("▶ Play");}
        else{host.cinemaVideo.start();if(host.cinemaPause!=null)host.cinemaPause.setText("Ⅱ Pause");}
        host.cue(1);
    
    }

    static void cinemaSeek(MainActivity host, int offsetMs) {
        if(host.cinemaVideo==null)return;
        int duration=host.cinemaVideo.getDuration();
        int target=host.cinemaVideo.getCurrentPosition()+offsetMs;
        if(duration>0)target=Math.min(duration,target);
        host.cinemaVideo.seekTo(Math.max(0,target));host.cue(0);
    
    }

    static String videoTime(MainActivity host, int ms) {
        int seconds=Math.max(0,ms/1000);
        return String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
    
    }

    static void playMedia(MainActivity host, android.net.Uri uri) {
        host.cue(1);
        FrameLayout player=new FrameLayout(host);player.setBackgroundColor(0xff02050b);
        VideoView video=new VideoView(host);host.cinemaVideo=video;
        player.addView(video,new FrameLayout.LayoutParams(-1,-1));
        View dim=new View(host);
        dim.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
            new int[]{0xd5020b16,0x00020b16}));
        FrameLayout.LayoutParams dimLp=new FrameLayout.LayoutParams(-1,host.uy(260),Gravity.BOTTOM);
        player.addView(dim,dimLp);
        TextView back=host.v3Action("○ Back",false);
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(host.ux(210),host.uy(69),Gravity.TOP|Gravity.LEFT);
        bp.leftMargin=host.ux(62);bp.topMargin=host.uy(43);player.addView(back,bp);
        back.setOnClickListener(v->host.showTab("CINEMA"));
        LinearLayout controls=new LinearLayout(host);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(host.ux(16),0,host.ux(16),0);
        controls.setBackground(host.v3Glass(0x70556f8b,0x98212e42,0x5596b0cc,18));
        FrameLayout.LayoutParams controlsLp=new FrameLayout.LayoutParams(host.ux(1080),host.uy(110),
            Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        controlsLp.bottomMargin=host.uy(103);player.addView(controls,controlsLp);
        TextView reverse=host.v3Action("−10s",false);
        host.cinemaPause=host.v3Action("Ⅱ Pause",true);
        TextView forward=host.v3Action("+10s",false);
        LinearLayout.LayoutParams keySize=new LinearLayout.LayoutParams(host.ux(175),host.uy(70));
        controls.addView(reverse,keySize);
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(host.ux(185),host.uy(70));
        pp.leftMargin=host.ux(12);controls.addView(host.cinemaPause,pp);
        LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(host.ux(175),host.uy(70));
        fp.leftMargin=host.ux(12);controls.addView(forward,fp);
        reverse.setOnClickListener(v->host.cinemaSeek(-10000));
        forward.setOnClickListener(v->host.cinemaSeek(10000));
        host.cinemaPause.setOnClickListener(v->host.cinemaTogglePlayback());
        TextView time=host.cinematicText("0:00 / 0:00",25,false);
        time.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        controls.addView(time,new LinearLayout.LayoutParams(0,-1,1f));
        for(int i=0;i<host.stage.getChildCount();i++)host.stopGlassRecursive(host.stage.getChildAt(i));
        host.stage.animate().cancel();host.stage.setAlpha(1f);host.stage.removeAllViews();
        host.stage.addView(player,new FrameLayout.LayoutParams(-1,-1));
        if(host.cinemaTicker!=null)host.handler.removeCallbacks(host.cinemaTicker);
        host.cinemaTicker=new Runnable(){
            @Override public void run(){
                if(host.cinemaVideo!=video||host.isFinishing()||host.isDestroyed())return;
                time.setText(host.videoTime(video.getCurrentPosition())+" / "+host.videoTime(video.getDuration()));
                host.handler.postDelayed(host,750);
            }
        };
        host.handler.post(host.cinemaTicker);
        try{
            video.setOnPreparedListener(mp->{mp.setLooping(false);video.start();host.cinemaPause.setText("Ⅱ Pause");});
            video.setOnCompletionListener(mp->host.cinemaPause.setText("▶ Replay"));
            video.setOnErrorListener((mp,what,extra)->{
                host.showInfo("Cinema","The selected video could not be decoded on this device.");
                return true;
            });
            video.setVideoURI(uri);
            host.cinemaPause.requestFocus();
        }catch(Exception unavailable){
            host.showTab("CINEMA");
            host.showInfo("Cinema","Unable to open this video.");
        }
    
    }

    static Set<String> getMediaSources(MainActivity host) {
        return new LinkedHashSet<>(host.getSharedPreferences(host.PREFS,host.MODE_PRIVATE).getStringSet("media_tree_uris",Collections.emptySet()));
    
    }

    static void openMediaFolderPicker(MainActivity host) {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{host.startActivityForResult(intent,host.REQUEST_MEDIA_TREE);}catch(Exception e){android.widget.Toast.makeText(host,"Folder picker unavailable",android.widget.Toast.LENGTH_SHORT).show();}
    
    }

}

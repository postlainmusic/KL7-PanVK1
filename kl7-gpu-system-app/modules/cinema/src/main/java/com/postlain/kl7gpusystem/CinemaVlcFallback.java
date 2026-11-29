package com.postlain.kl7gpusystem;

import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.view.View;
import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.util.VLCVideoLayout;
import java.util.ArrayList;

/** Software codec-capable fallback only when Media3 cannot decode a local title. */
final class CinemaVlcFallback {
 final VLCVideoLayout surface;
 private final LibVLC lib;
 private final MediaPlayer engine;
 private ParcelFileDescriptor descriptor;
 private boolean closed;
 CinemaVlcFallback(ConsoleHost host,Uri uri,Runnable onError){
  ArrayList<String> options=new ArrayList<>();
  options.add("--no-drop-late-frames");
  options.add("--file-caching=600");
  options.add("--network-caching=1200");
  lib=new LibVLC(host,options);
  engine=new MediaPlayer(lib);
  surface=new VLCVideoLayout(host);
  engine.setEventListener(event->{
   if(event.type==MediaPlayer.Event.EncounteredError)
    host.runOnUiThread(()->{if(!closed)onError.run();});
  });
  engine.attachViews(surface,null,false,false);
  // SAF content:// URIs are not native filesystem paths. Keep the descriptor alive.
  Media media;
  try{
   if("content".equals(uri.getScheme()))descriptor=host.getContentResolver().openFileDescriptor(uri,"r");
  }catch(java.io.IOException ignored){}
  media=descriptor!=null?new Media(lib,descriptor.getFileDescriptor()):new Media(lib,uri);
  media.setHWDecoderEnabled(true,false);
  engine.setMedia(media);media.release();
 }
 void play(){if(!closed)engine.play();}
 boolean isPlaying(){return !closed&&engine.isPlaying();}
 void pause(){if(!closed&&engine.isPlaying())engine.pause();}
 void toggle(){if(isPlaying())pause();else play();}
 long position(){return closed?0:Math.max(0,engine.getTime());}
 long duration(){return closed?0:Math.max(0,engine.getLength());}
 void seek(long position){if(!closed)engine.setTime(Math.max(0,position));}
 void rate(float speed){if(!closed)engine.setRate(speed);}
 void close(){
  if(closed)return;closed=true;
  try{engine.stop();}catch(Exception ignored){}
  try{engine.detachViews();}catch(Exception ignored){}
  engine.release();lib.release();
  if(descriptor!=null)try{descriptor.close();}catch(java.io.IOException ignored){}
 }
}

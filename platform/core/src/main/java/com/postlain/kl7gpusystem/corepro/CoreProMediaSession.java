package com.postlain.kl7gpusystem.corepro;
/** In-app media state only. Does not control or suspend other apps' audio. */
public final class CoreProMediaSession {
 public enum Channel { NONE,CINEMA,SONIC,VOICE }
 public enum Playback { IDLE,PLAYING,PAUSED }
 private Channel channel=Channel.NONE;private Playback playback=Playback.IDLE;
 public synchronized void begin(Channel next) {
  if(next==null||next==Channel.NONE)throw new IllegalArgumentException("channel");
  channel=next;playback=Playback.PLAYING;
 }
 public synchronized void pause(){if(playback==Playback.PLAYING)playback=Playback.PAUSED;}
 public synchronized void resume(){if(playback==Playback.PAUSED)playback=Playback.PLAYING;}
 public synchronized void stop(){playback=Playback.IDLE;channel=Channel.NONE;}
 public synchronized Channel channel(){return channel;}
 public synchronized Playback playback(){return playback;}
 public synchronized boolean active(){return playback==Playback.PLAYING;}
}

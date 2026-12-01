package com.postlain.kl7gpusystem.corepro;
/** In-app media only; portable state machine is Kotlin commonMain. */
public final class CoreProMediaSession {
 public enum Channel { NONE,CINEMA,SONIC,VOICE }
 public enum Playback { IDLE,PLAYING,PAUSED }
 private final com.postlain.foundation.PortableMediaState state=new com.postlain.foundation.PortableMediaState();
 public synchronized void begin(Channel next) {
  if(next==null||next==Channel.NONE)throw new IllegalArgumentException("channel");
  state.begin(next.name());
 }
 public synchronized void pause(){state.pause();}
 public synchronized void resume(){state.resume();}
 public synchronized void stop(){state.stop();}
 public synchronized Channel channel(){return Channel.valueOf(state.channel());}
 public synchronized Playback playback(){return Playback.valueOf(state.playback());}
 public synchronized boolean active(){return state.active();}
}

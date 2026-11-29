package com.postlain.kl7gpusystem;
import android.content.Context;
import android.media.*;
import android.os.*;
import java.util.concurrent.*;
final class HomeAudio {
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Handler main=new Handler(Looper.getMainLooper());
 private volatile boolean wanted,closed;
 private AudioTrack ambient;
 private final SoundPool pool;
 private final int[] ids=new int[3];
 private final boolean[] ready=new boolean[3];
 private long last;private int ambientVolume=55;
 HomeAudio(Context c){
  pool=new SoundPool.Builder().setMaxStreams(3).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).build();
  pool.setOnLoadCompleteListener((p,id,status)->{for(int i=0;i<3;i++)if(ids[i]==id)ready[i]=status==0;});
  worker.execute(()->{try{for(int i=0;i<3;i++){java.io.File f=new java.io.File(c.getCacheDir(),"home-tone-"+i+".wav");int n= i==0?4800:9600;java.nio.ByteBuffer b=java.nio.ByteBuffer.allocate(44+n*2).order(java.nio.ByteOrder.LITTLE_ENDIAN);b.put("RIFF".getBytes()).putInt(36+n*2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short)1).putShort((short)1).putInt(32000).putInt(64000).putShort((short)2).putShort((short)16).put("data".getBytes()).putInt(n*2);for(int j=0;j<n;j++){double t=j/32000.0,env=Math.min(1,t*180)*Math.exp(-t*18),freq=i==0?740:i==1?523:392;b.putShort((short)(11000*env*(Math.sin(6.2831853*freq*t)*.7+Math.sin(6.2831853*freq*1.5*t)*.3)));}try(java.io.FileOutputStream out=new java.io.FileOutputStream(f)){out.write(b.array());}final int k=i;main.post(()->{if(!closed)ids[k]=pool.load(f.getAbsolutePath(),1);});}
  int rate=24000,n=rate*16;short[] pcm=new short[n*2];for(int j=0;j<n;j++){double t=j/(double)rate,phase=t/16*6.2831853;double l=0,r=0;for(int k=0;k<4;k++){double hz=new double[]{110,164.8125,220,329.625}[k],v=Math.sin(6.2831853*hz*t)*(.55+.45*Math.cos(phase+k*1.6));l+=v*(k%2==0?1:.65);r+=v*(k%2==0?.65:1);}pcm[j*2]=(short)(l*1300);pcm[j*2+1]=(short)(r*1300);}
  main.post(()->{if(closed)return;try{ambient=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()).setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.length*2).build();ambient.write(pcm,0,pcm.length);ambient.setLoopPoints(0,n,-1);ambient.setVolume(ambientVolume/100f);if(wanted)ambient.play();}catch(RuntimeException e){android.util.Log.w("HomeAudio","Ambient init",e);}});
  }catch(Exception e){android.util.Log.w("HomeAudio","Audio generation",e);}});
 }
 void setVolume(int value){ambientVolume=Math.max(0,Math.min(100,value));if(ambient!=null)ambient.setVolume(ambientVolume/100f);}
 boolean cue(int i){if(closed||i<0||i>2)return false;long now=SystemClock.uptimeMillis();if(i==0&&now-last<75)return true;last=now;if(!ready[i])return false;return pool.play(ids[i],.85f,.85f,1,0,1)!=0;}
 void setAmbient(boolean enabled){wanted=enabled;if(ambient!=null&&!closed){try{if(enabled&&ambient.getPlayState()!=AudioTrack.PLAYSTATE_PLAYING)ambient.play();else if(!enabled&&ambient.getPlayState()==AudioTrack.PLAYSTATE_PLAYING)ambient.pause();}catch(IllegalStateException e){android.util.Log.w("HomeAudio","Playback",e);}}}
 void close(){closed=true;worker.shutdownNow();pool.release();if(ambient!=null)ambient.release();}
}

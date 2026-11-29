package com.postlain.kl7gpusystem;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.SoundPool;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** POSTLAIN original, low-volume, layered UI sounds. No third-party console samples. */
final class HomeAudio {
    private static final int RATE=32000;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile boolean wanted,closed;
    private final SoundPool pool;
    private final int[] ids=new int[3];
    private final boolean[] ready=new boolean[3];
    private AudioTrack ambient;
    private long lastTick;
    private int ambientVolume=14;

    HomeAudio(Context context){
        pool=new SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
            new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        pool.setOnLoadCompleteListener((p,sample,status)->{
            for(int i=0;i<ids.length;i++)if(ids[i]==sample)ready[i]=status==0;
        });
        worker.execute(()->{
            try{
                for(int i=0;i<3;i++){
                    int length=i==0?2400:i==1?7400:5200;
                    short[] pcm=new short[length];
                    for(int j=0;j<length;j++){
                        double t=j/(double)RATE;
                        double attack=Math.min(1.0,t*900);
                        double decay=Math.exp(-t*(i==0?95:i==1?24:37));
                        double envelope=attack*decay;
                        // A subdued glassy tick, a warm layered confirm, and a falling back cue.
                        double low=i==0?510:i==1?310:360;
                        double high=i==0?1250:i==1?620:480;
                        double phase=2*Math.PI*(low*t+(i==2?-220*t*t:35*t*t));
                        double wave=.70*Math.sin(phase)+.22*Math.sin(2*Math.PI*high*t)+
                            .08*Math.sin(2*Math.PI*(high*1.45)*t);
                        pcm[j]=(short)Math.max(-32767,Math.min(32767,Math.round(wave*envelope*7700)));
                    }
                    ByteBuffer bytes=ByteBuffer.allocate(44+length*2).order(ByteOrder.LITTLE_ENDIAN);
                    bytes.put(new byte[]{'R','I','F','F'}).putInt(36+length*2);
                    bytes.put(new byte[]{'W','A','V','E','f','m','t',' '}).putInt(16);
                    bytes.putShort((short)1).putShort((short)1).putInt(RATE);
                    bytes.putInt(RATE*2).putShort((short)2).putShort((short)16);
                    bytes.put(new byte[]{'d','a','t','a'}).putInt(length*2);
                    for(short sample:pcm)bytes.putShort(sample);
                    File f=new File(context.getCacheDir(),"postlain-ui-"+i+".wav");
                    try(FileOutputStream out=new FileOutputStream(f)){out.write(bytes.array());}
                    final int index=i;
                    main.post(()->{if(!closed)ids[index]=pool.load(f.getAbsolutePath(),1);});
                }
                // Quiet, seamless, independent stereo ambience. No prominent melodic loop.
                int frames=RATE*12;
                short[] stereo=new short[frames*2];
                for(int j=0;j<frames;j++){
                    double t=j/(double)RATE;
                    double cycle=2*Math.PI*t/12.0;
                    double motion=.67+.33*Math.sin(cycle-.6);
                    double base=Math.sin(2*Math.PI*110*t)*.30+
                        Math.sin(2*Math.PI*164.813*t)*.18+
                        Math.sin(2*Math.PI*220*t)*.12;
                    double breath=.55+.45*Math.sin(cycle);
                    stereo[j*2]=(short)(base*motion*breath*1450);
                    stereo[j*2+1]=(short)(base*(.77+.23*Math.cos(cycle))*1450);
                }
                main.post(()->{
                    if(closed)return;
                    try{
                        ambient=new AudioTrack.Builder()
                            .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                            .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                            .setTransferMode(AudioTrack.MODE_STATIC)
                            .setBufferSizeInBytes(stereo.length*2).build();
                        ambient.write(stereo,0,stereo.length);
                        ambient.setLoopPoints(0,frames,-1);
                        ambient.setVolume(ambientVolume/100f);
                        if(wanted)ambient.play();
                    }catch(RuntimeException error){
                        android.util.Log.w("PostlainAudio","Ambient unavailable",error);
                    }
                });
            }catch(Exception error){
                android.util.Log.w("PostlainAudio","UI sound generation unavailable",error);
            }
        });
    }
    void setVolume(int volume){
        ambientVolume=Math.max(0,Math.min(100,volume));
        if(ambient!=null)ambient.setVolume(ambientVolume/100f);
    }
    boolean cue(int index){
        if(closed||index<0||index>=ids.length)return false;
        long now=SystemClock.uptimeMillis();
        if(index==0&&now-lastTick<105)return true;
        if(index==0)lastTick=now;
        if(!ready[index])return false;
        float volume=index==0?.28f:.43f;
        return pool.play(ids[index],volume,volume,1,0,1f)!=0;
    }
    void setAmbient(boolean enabled){
        wanted=enabled;
        if(ambient==null||closed)return;
        try{
            if(enabled&&ambient.getPlayState()!=AudioTrack.PLAYSTATE_PLAYING)ambient.play();
            if(!enabled&&ambient.getPlayState()==AudioTrack.PLAYSTATE_PLAYING)ambient.pause();
        }catch(IllegalStateException error){
            android.util.Log.w("PostlainAudio","Playback state",error);
        }
    }
    void close(){
        closed=true;worker.shutdownNow();pool.release();
        if(ambient!=null)ambient.release();
    }
}

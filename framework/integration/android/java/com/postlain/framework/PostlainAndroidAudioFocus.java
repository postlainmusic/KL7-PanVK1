package com.postlain.framework;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioFocusRequest;
import android.os.Build;

/**
 * Public Android AudioManager focus, explicit owner-requested lifecycle.
 * The host forwards actual focus gain/loss to POSTLAIN Sensory Framework.
 */
public final class PostlainAndroidAudioFocus implements AutoCloseable {
    public interface Observer { void onAudioFocus(int state); }
    private final AudioManager audio;
    private final Observer observer;
    private AudioFocusRequest request;
    private final AudioManager.OnAudioFocusChangeListener listener;
    private boolean acquired;

    public PostlainAndroidAudioFocus(Context context, Observer observer) {
        if(context == null || observer == null) throw new IllegalArgumentException();
        audio=(AudioManager)context.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
        this.observer=observer;
        listener=state -> observer.onAudioFocus(state);
    }
    public boolean request() {
        if(audio == null) return false;
        if(acquired) return true;
        int result;
        if(Build.VERSION.SDK_INT >= 26) {
            AudioAttributes attributes=new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
            request=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(listener).build();
            result=audio.requestAudioFocus(request);
        } else {
            result=audio.requestAudioFocus(listener, AudioManager.STREAM_MUSIC,
                                           AudioManager.AUDIOFOCUS_GAIN);
        }
        acquired=result==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        if(acquired)observer.onAudioFocus(AudioManager.AUDIOFOCUS_GAIN);
        return acquired;
    }
    @Override public void close() {
        if(!acquired || audio == null)return;
        if(Build.VERSION.SDK_INT>=26 && request!=null)
            audio.abandonAudioFocusRequest(request);
        else audio.abandonAudioFocus(listener);
        acquired=false;observer.onAudioFocus(AudioManager.AUDIOFOCUS_LOSS);
    }
}

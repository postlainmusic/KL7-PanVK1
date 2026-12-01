package com.postlain.kl7gpusystem;

import android.content.Intent;
import android.os.Handler;
import android.view.KeyEvent;
import android.view.View;
import java.util.function.Function;

/** Android shell's compile-time boundary. Feature implementations belong to the APK. */
public interface CoreFeaturePort {
    interface Audio {
        void setVolume(int value);
        void setAmbient(boolean active);
        boolean cue(int index);
        void close();
    }
    interface Background {
        View view();
        void setSceneAnimated(boolean enabled);
        void setEnvironment(int palette, float phase, float energy);
        void clearArtwork();
    }
    Audio createAudio();
    Background createBackground(boolean motion);
    View createGlass(int color, boolean motion);
    boolean stopGlass(View view);
    void showWelcome(Handler handler, boolean sound, Runnable chime, Runnable home,
                     Function<String,String> localization);
    void cancelWelcome();
    boolean handleWelcomeKey(KeyEvent event);
    boolean updaterSafeForModuleActivation();
    void updaterResult(Intent intent);
    void updaterInit();
    void updaterForeground(boolean foreground);
    void updaterActivityState(boolean playback, boolean outsideLauncher);
    void updaterStop();
    void updaterCheck(boolean manual);
    String updaterVersion();
    int updaterCode();
    String updaterState();
    void observeModuleActivation(Runnable callback);
    String driverDirectory();
    void stopModuleObserving();
    void storageFirstRun();
    void storageResume();
    boolean storageResult(int requestCode, int resultCode, Intent data);
}

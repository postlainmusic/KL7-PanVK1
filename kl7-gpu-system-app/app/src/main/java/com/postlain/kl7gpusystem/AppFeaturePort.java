package com.postlain.kl7gpusystem;

import android.content.Intent;
import android.os.Handler;
import android.view.KeyEvent;
import android.view.View;
import java.util.function.Function;

/** APK-owned wiring of independent feature modules to Core's stable port. */
final class AppFeaturePort implements CoreFeaturePort {
    private final MainActivity host;
    AppFeaturePort(MainActivity host) { this.host = host; }

    @Override public Audio createAudio() {
        HomeAudio audio = new HomeAudio(host);
        return new Audio() {
            @Override public void setVolume(int v) { audio.setVolume(v); }
            @Override public void setAmbient(boolean v) { audio.setAmbient(v); }
            @Override public boolean cue(int index) { return audio.cue(index); }
            @Override public void close() { audio.close(); }
        };
    }
    @Override public Background createBackground(boolean motion) {
        MainBackground background = new MainBackground(host,motion);
        return new Background() {
            @Override public View view() { return background; }
            @Override public void setSceneAnimated(boolean v) { background.setSceneAnimated(v); }
            @Override public void setEnvironment(int p,float phase,float energy) {
                background.setEnvironment(p,phase,energy);
            }
            @Override public void clearArtwork() {
                android.widget.ImageView[] layers = {
                    background.backdrop, background.previous, background.ambientFallback
                };
                for (android.widget.ImageView layer : layers) {
                    layer.animate().cancel();
                    layer.setImageDrawable(null);
                    layer.setAlpha(0f);
                }
            }
        };
    }
    @Override public View createGlass(int color,boolean motion) {
        GlassMotionView glass = new GlassMotionView(host);
        glass.setBaseColor(color);
        glass.setMotion(motion);
        return glass;
    }
    @Override public boolean stopGlass(View view) {
        if (!(view instanceof GlassMotionView)) return false;
        ((GlassMotionView)view).stop();
        return true;
    }
    @Override public void showWelcome(Handler handler,boolean sound,Runnable chime,
                                       Runnable home,Function<String,String> localization) {
        WelcomeExperience.show(host,handler,sound,chime,home,localization);
    }
    @Override public void cancelWelcome() { WelcomeExperience.cancel(); }
    @Override public boolean handleWelcomeKey(KeyEvent event) { return WelcomeExperience.handleKey(event); }
    @Override public boolean updaterSafeForModuleActivation() {
        return PostlainUpdater.isSafeForModuleActivation();
    }
    @Override public void updaterResult(Intent intent) { PostlainUpdater.result(host,intent); }
    @Override public void updaterInit() { PostlainUpdater.init(host); }
    @Override public void updaterForeground(boolean value) { PostlainUpdater.foreground(host,value); }
    @Override public void updaterActivityState(boolean playback,boolean outsideLauncher) {
        PostlainUpdater.activityState(host,playback,outsideLauncher);
    }
    @Override public void updaterStop() { PostlainUpdater.stop(host); }
    @Override public void updaterCheck(boolean manual) { PostlainUpdater.check(host,manual); }
    @Override public String updaterVersion() { return PostlainUpdater.version(host); }
    @Override public int updaterCode() { return PostlainUpdater.code(host); }
    @Override public String updaterState() { return PostlainUpdater.state(host); }
    @Override public void observeModuleActivation(Runnable callback) {
        PostlainModuleManager.observeActivation(host,callback);
    }
    @Override public String driverDirectory() {
        return PostlainModuleManager.driverDirectory(host);
    }
    @Override public void stopModuleObserving() { PostlainModuleManager.stopObserving(host); }
    @Override public void storageFirstRun() { PostlainStorage.firstRun(host); }
    @Override public void storageResume() { PostlainStorage.onResume(host); }
    @Override public boolean storageResult(int request,int result,Intent data) {
        return PostlainStorage.result(host,request,result,data);
    }
}

package com.postlain.kl7gpusystem;

import android.content.pm.ResolveInfo;
import com.postlain.platform.CinemaAvailability;
import android.widget.ImageView;
import android.widget.LinearLayout;
import java.util.List;
import java.util.Set;

public final class MainActivity extends ConsoleHost {
    @Override void showAndroidAppPicker() { LibraryScreen.showAndroidAppPicker(this); }
    @Override void home() { HomeScreen.render(this); }
    @Override void loadHomeArtwork(ImageView target,ImageView previous,String source) { HomeScreen.loadHomeArtwork(this, target, previous, source); }
    @Override void loadCover(ImageView target, String source, int width, boolean fade) { HomeScreen.loadCover(this, target, source, width, fade); }
    @Override void showHomeOptions(ResolveInfo game) { HomeScreen.showHomeOptions(this, game); }
    @Override void openHomeOverlay() { HomeScreen.openHomeOverlay(this); }
    @Override void closeHomeOverlay() { HomeScreen.closeHomeOverlay(this); }
    @Override LinearLayout homeSheet(String title,int w) { return HomeScreen.homeSheet(this, title, w); }
    @Override void homeAction(LinearLayout parent,String title,String subtitle,Runnable action) { HomeScreen.homeAction(this, parent, title, subtitle, action); }
    @Override void showGameDetails(ResolveInfo game) { HomeScreen.showGameDetails(this, game); }
    @Override boolean dismissGameHubDrawer() { return GameHub.dismissDrawer(this); }
    @Override boolean isGameHubShowing() { return GameHub.isOpen(this); }
    @Override void library() { LibraryScreen.render(this); }
    @Override protected void onActivityResult(int requestCode,int resultCode,android.content.Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(RuntimePersonalImporter.onResult(this,requestCode,resultCode,data))return;
        RuntimeGameCatalog.onFolderResult(this,requestCode,resultCode,data);
    }
    @Override void cinema() {
        if(CinemaAvailability.ENABLED){CinemaScreen.render(this);return;}
        android.widget.TextView message=cinematicText(CinemaAvailability.message(linguaLocaleTag()),34,false);
        message.setGravity(android.view.Gravity.CENTER);
        message.setPadding(ux(80),0,ux(80),0);
        stage.addView(message,new android.widget.FrameLayout.LayoutParams(-1,-1));
    }
    @Override void refreshCinemaAppStates() { if(CinemaAvailability.ENABLED)CinemaScreen.refreshAppStates(this); }
    @Override void focusCinemaApp(String packageName) { if(CinemaAvailability.ENABLED)CinemaScreen.focusPackage(this,packageName); }
    @Override boolean cinemaBrowseInput(int key) { return CinemaAvailability.ENABLED&&CinemaWorkspace.input(this,key); }
    @Override boolean cinemaPlayerActive() { return CinemaPlayer.active(this)||CinemaYouTube.playing(this); }
    @Override boolean cinemaPlayerInput(int key) { return CinemaPlayer.handle(this,key)||CinemaYouTube.input(this,key); }
    @Override void cinemaPlayerRelease() { CinemaPlayer.release(this);CinemaYouTube.close(this);CinemaWorkspace.close(this); }
    @Override void cinemaPlayerPause() { CinemaPlayer.pause(this);CinemaYouTube.pause(this); }
    @Override void postlainPlaybackState(boolean active) {
        recordOwnCinemaPlayback(active);
        PostlainUpdater.activityState(this,active,false);
        if(!active)firmware.activateIfIdle();
    }
    @Override public void onPictureInPictureModeChanged(boolean pip,android.content.res.Configuration config){
        super.onPictureInPictureModeChanged(pip,config);
        CinemaPlayer.pipChanged(this,pip);
    }

    @Override void collectVideos(android.net.Uri folder,List<android.net.Uri> result,int depth) { CinemaScreen.collectVideos(this, folder, result, depth); }
    @Override void collectVideosRecursive(androidx.documentfile.provider.DocumentFile parent,List<android.net.Uri> result,int depth) { CinemaScreen.collectVideosRecursive(this, parent, result, depth); }
    @Override String mediaName(android.net.Uri uri) { return CinemaScreen.mediaName(this, uri); }
    @Override void cinemaTogglePlayback() { CinemaScreen.cinemaTogglePlayback(this); }
    @Override void cinemaSeek(int offsetMs) { CinemaScreen.cinemaSeek(this, offsetMs); }
    @Override String videoTime(int ms) { return CinemaScreen.videoTime(this, ms); }
    @Override void playMedia(android.net.Uri uri) { if(CinemaAvailability.ENABLED)CinemaScreen.playMedia(this, uri);else showInfo("CINEMA",CinemaAvailability.message(linguaLocaleTag())); }
    @Override Set<String> getMediaSources() { return CinemaScreen.getMediaSources(this); }
    @Override void openMediaFolderPicker() { CinemaScreen.openMediaFolderPicker(this); }
    @Override void system() { SystemScreen.render(this); }
    @Override void v3SystemRight(LinearLayout right,String category) { SystemScreen.v3SystemRight(this, right, category); }
    @Override void showTimings() { SystemScreen.showTimings(this); }
    @Override void openSystemSection(String section) { SystemScreen.openSystemSection(this, section); }
    @Override void systemDetail() { SystemScreen.systemDetail(this); }
    @Override void showScaleChoices() { SystemScreen.showScaleChoices(this); }
    @Override void settingRow(LinearLayout parent,String heading,String detail,Runnable action) { SystemScreen.settingRow(this, parent, heading, detail, action); }
    @Override void showMediaSources() { SystemScreen.showMediaSources(this); }
    @Override LinearLayout systemPanel() { return SystemScreen.systemPanel(this); }
}

#!/usr/bin/env python3
from pathlib import Path
import re
r=Path("kl7-gpu-system-app")
a=(r/"app/src/main/java/com/postlain/kl7gpusystem/MainActivity.java").read_text()
h=(r/"modules/core/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text()
assert "public final class MainActivity extends ConsoleHost" in a
assert "public abstract class ConsoleHost extends Activity" in h
assert "shell.addView(mainBackground" in h
assert 'new String[]{"HOME","CINEMA","LIBRARY","SYSTEM"}' in h
assert 'String[] tabs={"HOME","CINEMA","LIBRARY","SYSTEM"};' in h
assert "stage.removeAllViews()" in h
m={"boot":["WelcomeExperience"],"background":["MainBackground","HomeArtworkView","HomeGlass"],"home":["HomeScreen"],"cinema":["CinemaScreen"],"library":["LibraryScreen"],"system":["SystemScreen"],"audio":["HomeAudio"],"ui":["GlassMotionView"],"gpu":["DisplayCapability"],"core":["ConsoleHost"]}
m.update({"storage":["PostlainStorage"],"updater":["PostlainUpdater"],
          "artwork":["AdaptiveArtwork"],"ui":["GlassMotionView","FrostedGlass"]})
for module,classes in m.items():
 for klass in classes:
  assert (r/"modules"/module/"src/main/java/com/postlain/kl7gpusystem"/(klass+".java")).is_file(),(module,klass)
for module in ("home","cinema","library","system"):
 klass=module.capitalize()+"Screen"
 s=(r/"modules"/module/"src/main/java/com/postlain/kl7gpusystem"/(klass+".java")).read_text()
 assert "static void render(ConsoleHost host)" in s
 assert klass+".render(this)" in a
 assert klass+".render(this)" not in h
 assert re.search(r"abstract void "+module+r"\(\);",h)
assert all(f'include(":modules:{x}")' in (r/"settings.gradle.kts").read_text() for x in m)
# HOME REBORN components stay in the existing home module.
home_dir=r/"modules/home/src/main/java/com/postlain/kl7gpusystem"
for component in ("HomeColorEngine","HomeCardRenderer","HomeMotionEngine","HomeArtworkCache"):
 assert (home_dir/(component+".java")).is_file(), component
home_screen=(home_dir/"HomeScreen.java").read_text()
assert "HomeCardRenderer.build" in home_screen
assert "HomeMotionEngine.transition" in home_screen
assert "HomeArtworkCache.decode" in home_screen
assert 'new String[]{"HOME","CINEMA","LIBRARY","SYSTEM"}' in h
assert 'String[] tabs={"HOME","CINEMA","LIBRARY","SYSTEM"};' in h
print("POSTLAIN MODULE BOUNDARIES: PASS")

# Native non-modal Home Game Hub and separate options drawer.
hub_path = r / "modules/home/src/main/java/com/postlain/kl7gpusystem/GameHub.java"
hub = hub_path.read_text(encoding="utf-8")
assert 'showHub(ConsoleHost' in hub and 'showOptions(ConsoleHost' in hub
assert 'confirmRemoval(ConsoleHost' in hub and 'dismissDrawer(ConsoleHost' in hub
assert 'postlain-gamehub' in hub and 'postlain-options-drawer' in hub
assert 'GameHub.showHub(host,game)' in (Path("kl7-gpu-system-app/modules/home/src/main/java/com/postlain/kl7gpusystem/HomeScreen.java").read_text(encoding="utf-8"))

# In-app update must stay bound to the single APK build workflow.
workflow=Path(".github/workflows/postlain-build.yml").read_text()
assert "POSTLAIN-Console.apk.sha256" in workflow
assert "tag_name:" in workflow and "console-dev" in workflow
assert "APP_VERSION_NAME" in workflow
updater=(r/"modules/updater/src/main/java/com/postlain/kl7gpusystem/PostlainUpdater.java").read_text()
assert "MessageDigest" in updater and "PackageInstaller" in updater
assert "REQUEST_INSTALL_PACKAGES" in (r/"app/src/main/AndroidManifest.xml").read_text()
hub=(r/"modules/home/src/main/java/com/postlain/kl7gpusystem/GameHub.java").read_text()
assert "boolean compact" in hub and "FrostedGlass.attach" in hub
print("POSTLAIN OTA, storage and frosted glass boundaries: PASS")
# Approved visual contract: do not regress to flat cards or Android AlertDialog OTA.
card=(home_dir/"HomeCardRenderer.java").read_text()
assert "ring.animate().scaleX" in card and "GlassSurface" in card
assert "reflection" in card and "HomeColorEngine.edge(icon)" in card
assert "setArtworkPresent(hasArtwork)" in home_screen
assert (r/"modules/core/src/main/java/com/postlain/kl7gpusystem/ConsoleStatusIcons.java").is_file()
assert "new ConsoleStatusIcons(this)" in h
assert (r/"modules/updater/src/main/java/com/postlain/kl7gpusystem/PostlainUpdateDialog.java").is_file()
assert "PostlainUpdateDialog.show" in updater
assert "new AlertDialog.Builder" not in updater
assert "SHA-256 mismatch" in updater
print("POSTLAIN HOME REBORN design-lock checks: PASS")


# PS5 edge-push: focus moves within visible range without center-locking the rail.
assert "activeIndex[0]=index" in home_screen
assert "scrollOffset[0]" in home_screen
assert "if(index>=first+visibleCount[0])" in home_screen
assert "else if(index<first)" in home_screen
assert "tile.slot.getLeft()+tile.slot.getWidth()/2" not in home_screen
assert "ui->download(a,latest,link,sha,ui)" in updater
assert "ui.progress(downloaded,total,speed)" in updater
assert "if(ui!=null)" in updater
print("POSTLAIN edge-push navigation and verified auto-download: PASS")

# Single builder emits manifest, and Android updater reads its secure release asset.
assert 'latest.json' in workflow
assert 'versionCode' in workflow and 'sha256' in workflow
assert 'console-dev/latest.json' in updater
assert 'CHECK_INTERVAL_MS' in updater
assert 'PostlainUpdateDialog.show' in updater
assert 'PostlainUpdater.check(this,false)' in h
assert 'new AlertDialog.Builder' not in updater
print("POSTLAIN JSON release manifest and OTA cooldown: PASS")

# Home visual-only cards: app labels must not be rendered over thumbnails.
assert "Visual-only content" in card
assert "TextView title=h.cinematicText(game.loadLabel" not in card
assert "HomeArtworkCache.decode" in home_screen
assert "FrameLayout hub=new FrameLayout" in hub
print("POSTLAIN clean-artwork Home and integrated Game Hub: PASS")

# Hub exit invariants: state reset is synchronous and prompts sit above overlays.
assert "homeRail.setAlpha(1f)" in home_screen
assert "host.overlayHost.setAlpha(1f)" in home_screen
assert "homeFooter.bringToFront()" in h
assert "railTail=host.ux(120)" in home_screen
assert "rail.setPadding(railStart,host.uy(62),railTail" in home_screen
print("POSTLAIN Hub exit and rail boundary state: PASS")

# Full-bleed Hub and a single, crisp persistent controller bar.
assert 'new FrameLayout.LayoutParams(-1,h.uy(690),Gravity.BOTTOM)' in hub
assert 'FrostedGlass.attach(hub,glassSnapshot)' not in hub
assert 'TextView help=txt(h,' not in hub
assert 'homeFooter).setText' in hub
assert 'homeFooter).setText' in home_screen
assert 'reflection.setAlpha(0f)' in card
print("POSTLAIN full-width Hub and one-footer contract: PASS")

# Rounded-only focus effects and viewport clipping prohibit rectangular ghost glows.
assert 'c.drawOval(new RectF(' in card
assert 'c.drawRoundRect(bounds,rad,rad,p)' in card
assert 'slot.addView(glow,new FrameLayout.LayoutParams(width+h.ux(18)' in card
assert 'scroll.setClipChildren(true)' in home_screen
assert 'scroll.setClipToPadding(true)' in home_screen
assert 'c.drawRect(0,0,w,hh,p);p.setShader(null)' not in card.split('View glow=new View(h){',1)[1].split('FrameLayout card=new FrameLayout',1)[0]
print("POSTLAIN rounded focus glow and clipped card viewport: PASS")

# CINEMA: native independent catalog, Media3-first player with LibVLC fallback.
cinema_dir=r/"modules/cinema/src/main/java/com/postlain/kl7gpusystem"
for component in ("CinemaScreen","CinemaCatalog","CinemaPlayer","CinemaVlcFallback","CinemaYouTube"):
 assert (cinema_dir/(component+".java")).is_file(), component
cinema=(cinema_dir/"CinemaScreen.java").read_text()
catalog=(cinema_dir/"CinemaCatalog.java").read_text()
player=(cinema_dir/"CinemaPlayer.java").read_text()
fallback=(cinema_dir/"CinemaVlcFallback.java").read_text()
youtube=(cinema_dir/"CinemaYouTube.java").read_text()
cinema_gradle=(r/"modules/cinema/build.gradle.kts").read_text()
assert "VideoView" not in cinema
assert "new ExoPlayer.Builder" in player and "new PlayerView" in player
assert "RESIZE_MODE_FIT" in player and "RenderEffect.createBlurEffect" in player
assert "activateFallback(error.getErrorCodeName())" in player
assert "new LibVLC(host,options)" in fallback
assert "media3-exoplayer-hls" in cinema_gradle and "libvlc-all" in cinema_gradle
assert "MediaMetadataRetriever" in catalog and "getFrameAtTime" in catalog
assert "getCacheDir()" in catalog and "METADATA_KEY_VIDEO_WIDTH" in catalog
assert "CinemaCatalog.resume" in cinema and "CONTINUE WATCHING" in cinema
assert "HorizontalScrollView viewport" in cinema and "if(index>=next+visible)" in cinema
assert "cinemaPlayerRelease()" in h and "cinemaPlayerInput(int key)" in h
assert 'host.cinemaShellContext("PLAYBACK")' in player
assert 'host.cinemaShellContext("CINEMA".equals(host.tab)?"CINEMA":"DEFAULT")' in player
assert 'void cinemaShellContext(String context)' in h
assert 'PROMPT_YOUTUBE' in h and 'PROMPT_PLAYBACK' in h
assert "postDelayed(hide,3500)" in player
assert "https://www.youtube.com/iframe_api" in youtube
assert "new YT.Player" in youtube
assert "new WebView(host)" in youtube
assert "PlayerBridge" in youtube and "addJavascriptInterface" in youtube
assert 'host.cinemaShellContext("YOUTUBE")' in youtube
assert 'host.cinemaShellContext("PLAYBACK")' in youtube
assert "API SETTINGS" not in youtube and "youtube_api_key" not in youtube
assert "postlain_youtube_service_url" in (cinema_dir/"CinemaYouTubeService.java").read_text()
assert "showKeyboard()" in youtube and "Chill / Lo-fi" in youtube and "History" in youtube
assert "m.youtube.com/results?" in youtube
assert "RESIZE_MODE_FIT,AspectRatioFrameLayout.RESIZE_MODE_ZOOM,AspectRatioFrameLayout.RESIZE_MODE_FIT" in player
assert "void toggle()" in youtube and "void seekTo(int seconds)" in youtube
assert '"YouTube"' in cinema and '"Local Cinema"' in cinema
assert '"Netflix","com.netflix.mediaclient"' not in cinema
assert "MediaItem.fromUri" in player
assert "org.videolan.libvlc.Media" in fallback
print("POSTLAIN CINEMA shell, YouTube TV, local portrait and playback boundaries: PASS")

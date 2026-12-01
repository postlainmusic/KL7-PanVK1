#!/usr/bin/env python3
from pathlib import Path
import re
import subprocess
import sys
r=Path("kl7-gpu-system-app")
a=(r/"app/src/main/java/com/postlain/kl7gpusystem/MainActivity.java").read_text()
h=(r/"modules/core/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text()
assert "public final class MainActivity extends ConsoleHost" in a
assert "public abstract class ConsoleHost extends Activity" in h
assert "shell.addView(mainBackground" in h
assert "DesignContract.sections()" in h
android_bridge=(r/"modules/core/src/main/java/com/postlain/kl7gpusystem/corepro/AndroidCoreProBridge.java").read_text()
windows=(Path("platform/windows-poc/src/main/java/com/postlain/windows/WindowsPoc.java")).read_text()
navigator=Path("platform/core/src/main/java/com/postlain/kl7gpusystem/corepro/CoreProExperienceNavigator.java").read_text()
assert "navigateInput(" in h and "CoreProExperienceNavigator.reduce" in android_bridge
assert "CoreProExperienceNavigator.reduce" in windows
assert all(x in navigator for x in ("NEXT_SECTION","PREVIOUS_SECTION","BACK"))
for behavior in ('"control TAB"', '"control shift TAB"', '"ESCAPE"', 'masthead.add(nav, BorderLayout.CENTER)',
                 'ExperienceLayout.navGap', 'requestFocusInWindow()', 'setAccessibleName'):
    assert behavior in windows, ("Windows responsive/focus input", behavior)
assert "KEYCODE_BUTTON_L1" in h and "KEYCODE_BUTTON_R1" in h
assert 'CoreProInputContract.Source.CONTROLLER' in h
assert 'CoreProInputContract.Action.NEXT_SECTION' in h
assert 'CoreProInputContract.Action.PREVIOUS_SECTION' in h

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
assert "DesignContract.sections()" in h

subprocess.run([sys.executable, "ci/verify_ui_sync.py"], check=True)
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
transfer=(r/"modules/updater/src/main/java/com/postlain/kl7gpusystem/PostlainDownloadSession.java").read_text()
assert "Range" in transfer and "Content-Range" in transfer
assert "checksum(part)" in transfer and "MAX_ATTEMPTS" in transfer
assert "scheduleAutoResume" in updater and "RETRY_SCHEDULED" in updater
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
assert "APK checksum mismatch" in transfer
print("POSTLAIN HOME REBORN design-lock checks: PASS")


# PS5 edge-push: focus moves within visible range without center-locking the rail.
assert "activeIndex[0]=index" in home_screen
assert "scrollOffset[0]" in home_screen
assert "ExperienceFocus.edgeFirst" in home_screen and "ExperienceFocus.edgeFirst" in windows
assert "ExperienceFocus.move" in home_screen
assert "tile.slot.getLeft()+tile.slot.getWidth()/2" not in home_screen
assert "download(a,latest,downloadLink,sha,ui)" in updater
assert "ui.progress(bytes,total,speed)" in updater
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

# CINEMA V3: one transparent native workspace over POSTLAIN Background Engine.
cinema_dir=r/"modules/cinema/src/main/java/com/postlain/kl7gpusystem"
for component in ("CinemaScreen","CinemaWorkspace","CinemaCatalog","CinemaPlayer",
                  "CinemaVlcFallback","CinemaYouTube","CinemaYouTubeService"):
 assert (cinema_dir/(component+".java")).is_file(), component
cinema=(cinema_dir/"CinemaScreen.java").read_text()
workspace=(cinema_dir/"CinemaWorkspace.java").read_text()
catalog=(cinema_dir/"CinemaCatalog.java").read_text()
player=(cinema_dir/"CinemaPlayer.java").read_text()
fallback=(cinema_dir/"CinemaVlcFallback.java").read_text()
youtube=(cinema_dir/"CinemaYouTube.java").read_text()
service=(cinema_dir/"CinemaYouTubeService.java").read_text()
cinema_gradle=(r/"modules/cinema/build.gradle.kts").read_text()
app=(r/"app/src/main/java/com/postlain/kl7gpusystem/MainActivity.java").read_text()
worker=(r.parent/"services/youtube-worker/src/index.js").read_text()

assert "CinemaWorkspace.open(host)" in cinema
assert "CinemaWorkspace.input(this,key)" in app
assert "CinemaWorkspace.close(this)" in app
assert "void cinemaPlaybackChrome(boolean visible)" in h
assert "boolean cinemaBrowseInput(int key)" in h
assert "void cinemaShellContext(String context)" in h
assert "PROMPT_YOUTUBE" in h and "PROMPT_PLAYBACK" in h
assert "GradientDrawable.Orientation.TL_BR" in workspace
assert "new WebView(" not in workspace
assert "m.youtube.com" not in workspace and "m.youtube.com" not in youtube
assert "API SETTINGS" not in workspace and "API SETTINGS" not in youtube
assert "new WebView(" in youtube and "https://www.youtube.com/iframe_api" in youtube
assert "new YT.Player" in youtube and "player.getCurrentTime()" in youtube
assert "playVideo(ConsoleHost host,String id,String title,String channel" in youtube
assert "new HorizontalScrollView(host)" in workspace
assert "HorizontalScrollView(host)" in workspace
assert 'host.L("cinema.continue_watching")' in workspace and 'host.L("cinema.local_library")' in workspace
assert '"Account","Search","Home","Explore","Library","Local"' in workspace
assert 'DISCOVERY_FILTERS' in workspace and 'addDiscoveryFilters()' in workspace
assert 'thumbnailHeight+host.uy(29+29)' in workspace
assert 'thumbnailHeight+host.uy(33+28)' in workspace
assert "void search()" in workspace and "void submitSearch()" in workspace
assert "searchInput.addTextChangedListener" in workspace
# Local media keeps native chrome; YouTube must keep its official controls unobstructed.
assert "host.cinemaPlaybackChrome(true)" in player
assert 'host.cinemaShellContext("PLAYBACK")' in youtube
assert "host.cinemaPlaybackChrome(false)" in youtube
assert "host.cinemaPlaybackChrome(true)" not in youtube
assert "host.stage.removeAllViews()" not in player and "host.stage.removeAllViews()" not in youtube
assert "CinemaWorkspace.resume(host)" in player and "CinemaWorkspace.resume(host)" in youtube
assert "new ExoPlayer.Builder" in player and "new PlayerView" in player
assert "RESIZE_MODE_FIT" in player and "RenderEffect.createBlurEffect" in player
assert "activateFallback(error.getErrorCodeName())" in player
assert "new LibVLC(host,options)" in fallback
assert "media3-exoplayer-hls" in cinema_gradle and "libvlc-all" in cinema_gradle
assert "MediaMetadataRetriever" in catalog and "getFrameAtTime" in catalog
assert "getCacheDir()" in catalog and "METADATA_KEY_VIDEO_WIDTH" in catalog
assert "CinemaCatalog.resume" in workspace and "CinemaCatalog.read" in workspace
assert "postlain-cinema-api.postlain-music.workers.dev" in service
assert "youtube_cache" not in youtube
assert "youtube_cache" not in workspace
assert 'env.YOUTUBE_API_KEY' in worker and 'cache.put' in worker
assert "AIza" not in worker and "AIza" not in workspace and "AIza" not in service
# CINEMA GOAL 02: YouTube owns transport, captions, branding, ads and settings.
assert "controls:1" in youtube and "controls:0" not in youtube
assert "new SeekBar" not in youtube and "chrome.addView(" not in youtube
assert "player.getCurrentTime()" in youtube and "player.loadVideoById(" in youtube
assert "youtube_last_startup_ms" in youtube and "youtube_position_" in youtube
assert "onShowCustomView" in youtube and "onHideCustomView" in youtube
assert "setUserAgentString(" not in youtube and "youtube.com/tv" not in youtube
assert "web.reload()" not in youtube
manifest=(r/"app/src/main/AndroidManifest.xml").read_text()
assert 'android:supportsPictureInPicture="true"' in manifest
assert "smallestScreenSize|screenLayout" in manifest
assert "if(settingsOverlay!=null){page.removeView(settingsOverlay);settingsOverlay=null;}" in player
assert "org.videolan.libvlc.Media" in fallback
print("POSTLAIN CINEMA 2.0 browse, official YouTube transport, Local engine and shell: PASS")

# POSTLAIN DIAGNOSTICS V1: app-only remote probes, no embedded GitHub credential.
diag=(r/"modules/core/src/main/java/com/postlain/kl7gpusystem/DiagnosticsAgent.java").read_text()
sys=(r/"modules/system/src/main/java/com/postlain/kl7gpusystem/SystemScreen.java").read_text()
gateway=(r.parent/"services/diagnostics-worker/src/index.js").read_text()
assert "new DiagnosticsAgent(this)" in h and "diagnostics.install()" in h
assert "diagnostics.resume()" in h and "diagnostics.pause()" in h
assert "diagnostics.shutdown()" in h and "diagnostics.touch(event)" in h
assert "diagnostics.key(event)" in h and "diagnostics.tab(name)" in h
# Diagnostic controls now use stable LINGUA IDs, not raw English labels.
assert 'host.L("diag.remote")' in sys and 'host.L("diag.pair")' in sys
assert "Thread.setDefaultUncaughtExceptionHandler" in diag
assert "pending_crash" in diag and "pending_result" in diag
assert "SecureRandom" in diag and "UUID.randomUUID" in diag
assert "https://postlain-diagnostics.postlain-music.workers.dev" in diag
assert "GITHUB_TOKEN" not in diag and "github.com/repos" not in diag
assert "case \"SNAPSHOT\"" in diag and "case \"SCENARIO\"" in diag
assert "case \"KEY\"" in diag and "keyCode(String key)" in diag
assert "X-Postlain-Device" in diag and "Authorization" in diag
assert "GITHUB_TOKEN" in gateway and "STATE" in gateway
assert "/v1/enroll" in gateway and "/v1/commands" in gateway
assert "/v1/result" in gateway and "/v1/report" in gateway
assert 'c.user?.login===OWNER' in gateway
assert 'issue.user?.login!==OWNER' in gateway
assert "eval(" not in diag and "Runtime.getRuntime().exec(" not in diag
print("POSTLAIN DIAGNOSTICS V1 authenticated two-way app inspection: PASS")

# POSTLAIN CONTINUUM: OTA only while app is in control, with signed binary and firmware.
continuum=(r.parent/"services/continuum-worker/src/index.js").read_text()
firmware=(r/"modules/core/src/main/java/com/postlain/kl7gpusystem/PostlainFirmware.java").read_text()
ui_update=(r/"modules/updater/src/main/java/com/postlain/kl7gpusystem/PostlainUpdateDialog.java").read_text()
assert "postlain-continuum.postlain-music.workers.dev/v2/android/developer/release" in updater
assert '/v2/android/developer/release' in continuum and '/v1/release' in continuum
assert "FALLBACK_API" in updater and "CHECK_INTERVAL_MS=2L*60*1000" in updater
assert "foreground(Activity a,boolean value)" in updater
assert "activityState(Activity a,boolean playback,boolean leftLauncher)" in updater
assert "private static boolean safe(Activity a)" in updater
assert "resumePrepared(Activity a)" in updater
assert "USER_ACTION_NOT_REQUIRED" in updater
assert "verifySignedApk" in updater and "getApkContentsSigners" in updater
assert "Signature[] current" in updater and "APK checksum mismatch" in transfer
assert "UPDATE_PACKAGES_WITHOUT_USER_ACTION" in manifest
assert "PostlainUpdateDialog.showAuto" in updater and "ui.dismiss()" in updater
# APK installation kills the old process. A protected system broadcast records the
# successful replacement, and the next permitted HOME/launcher foreground entry
# acknowledges that replacement. Never force a background Activity launch.
recovery=(r/"modules/updater/src/main/java/com/postlain/kl7gpusystem/PostlainUpdateRecovery.java").read_text()
assert "android.intent.action.MY_PACKAGE_REPLACED" in manifest
assert 'android:exported="false"' in manifest
assert "PostlainUpdateRecovery.prepare" in updater
assert "PostlainUpdateRecovery.recoveredInForeground" in updater
assert "RESTART_PENDING" in recovery and "RESTART_CONFIRMED" in recovery
assert "PendingIntent.getActivity" in recovery
assert "context.startActivity(" not in recovery
assert "POST_NOTIFICATIONS" in manifest
assert "dialog.setCancelable(false)" in ui_update
assert "MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT" in ui_update
assert "postlainPlaybackState(boolean active)" in h and "PostlainUpdater.activityState(this,false,true)" in h
assert "PostlainUpdater.foreground(this,false)" in h and "PostlainUpdater.foreground(this,true)" in h
assert "firmware.boot()" in h and "firmware.start()" in h and "firmware.pause()" in h
assert "firmware.activateIfIdle()" in h and "firmware.animationsEnabled()" in h
assert "ECDSA" in firmware and "SHA256withECDSA" in firmware
assert "new AtomicFile" in firmware and "trial_boots" in firmware
assert "public_key" not in continuum.lower() or "FIRMWARE_SIGNING_PKCS8" in continuum
assert "FIRMWARE_SIGNING_PKCS8" in continuum and 'env.FIRMWARE.get("firmware-developer","json")' in continuum
assert "/v1/release" in continuum and "/v1/firmware" in continuum
assert "eval(" not in firmware and "DexClassLoader" not in firmware
assert "firmware_generation" in diag and "PostlainUpdater.state(host)" in diag
print("POSTLAIN CONTINUUM V1 secure auto-OTA and signed A/B firmware boundaries: PASS")


from pathlib import Path
import re
root = Path(__file__).resolve().parents[1]
host = (root / "kl7-gpu-system-app/modules/core/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text()
native = (root / "kl7-gpu-system-app/app/src/main/cpp/native-lib.cpp").read_text()
for name in re.findall(r"native String (native\w+)\(", host):
    assert f"Java_com_postlain_kl7gpusystem_ConsoleHost_{name}(" in native, name
    assert f"Java_com_postlain_kl7gpusystem_MainActivity_{name}(" not in native, name
assert 'preferredDisplayModeId' in host and 'FLAG_KEEP_SCREEN_ON' in host
assert 'getFloat("console_ui_scale"' not in host
print("POSTLAIN Android JNI ownership and device profile: PASS")

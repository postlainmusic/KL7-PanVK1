# POSTLAIN CINEMA V3 | Native Console TV Workspace

Branch: postlain-console-v4 (single development branch)
Device: TECNO KL7, Android 14, Mali-G57 MC2, no root
Repository rules: POSTLAIN_RULES.md, including mandatory cleanup of one-shot workflow YAML files

## Goal and visual contract

CINEMA is one transparent TV workspace above the existing POSTLAIN Background Engine. It does not own a full-screen background or mobile YouTube web browsing page.

- Global ConsoleHost remains responsible for the POSTLAIN logo, HOME | CINEMA | LIBRARY | SYSTEM, status HUD, time, and context-aware footer.
- Inside CINEMA, native layout uses a 1:2 left sidebar/right content split.
- Sidebar sections: Account, Search, Home, Trending, Music, Gaming, Live, Chill, Shorts, History, Local.
- Right TV content: hero preview, real metadata, video poster and horizontal swimlanes with PS5-style rounded focus and scroll.
- Search: built-in TV D-Pad keyboard, search history and suggestions on the left of the content region, results on the right. Supports touch and hardware keyboard.
- Local: same component language, SAF media folders, Continue Watching, Watchlist and library.
- Fullscreen players overlay the workspace. They do not destroy the underlying views, focus or category.
- Shell header/footer remain present during browsing; playback shell and playbar reveal together when the user interacts, then hide after 3.5 to 4 seconds of inactivity.

No fabricated video results, account login state, metadata, thumbnails or playback quality claims.

## Architectural components

| File | Responsibility |
| --- | --- |
| modules/core/ConsoleHost.java | Global shell, D-Pad/analog routing, transient playback chrome |
| modules/cinema/CinemaScreen.java | CINEMA entry point, local SAF file traversal and playback bridge |
| modules/cinema/CinemaWorkspace.java | Sole native browser UI, sidebar, TV search, YouTube/Local content, loading/error/empty states and focus |
| modules/cinema/CinemaYouTubeService.java | POSTLAIN HTTPS service client, normalized metadata and offline response cache |
| modules/cinema/CinemaYouTube.java | Official IFrame fullscreen player ONLY, timeline/queue/speed and direct return |
| modules/cinema/CinemaCatalog.java | SAF metadata, rotation-aware thumbnail, disk cache, resume and watchlist |
| modules/cinema/CinemaPlayer.java | Media3 local player, controls, aspect/ambient, tracks, queue and resume |
| modules/cinema/CinemaVlcFallback.java | Native LibVLC fallback for unsupported media tracks/codecs |
| services/youtube-worker/src/index.js | Cloudflare Worker using official YouTube Data API and quota-aware server cache |

Permanent GitHub workflows, including postlain-build.yml and release.yml, must be kept. One-time diagnostics/workflow YAML must be deleted after use; never delete permanent builders.

## YouTube / Cloudflare

Worker: postlain-cinema-api
Public service: https://postlain-cinema-api.postlain-music.workers.dev

The Google key is kept as a Cloudflare secret YOUTUBE_API_KEY and is never stored in GitHub or the Android APK. Android uses the service URL by default; operators may override it using the Android string resource postlain_youtube_service_url.

GET /health returns service health and whether the secret is configured.
GET /v1/youtube/search?category=Explore&q=&region=VN&limit=24 returns normalized items with videoId, title, channel, thumbnail, description, duration and views.

- Explore/Trending without a query use YouTube mostPopular, saving quota compared with search.
- Category queries use YouTube search.list followed by videos.list for real duration and view count.
- Cache durations: 15 minutes for popular discovery, one hour for other queries; Android retains last successful JSON response for offline browsing.
- On no connectivity and no cached results, the native screen displays an error and Retry, not YouTube Mobile WebView.
- No user API key prompt. Personal recommendations and signed-in subscriptions require separate Google OAuth and are not falsely promised by a YouTube Data API key.
- Account sidebar currently shows guest mode until OAuth is separately configured.
- The official iframe retains YouTube-provided controls, branding, ad handling and embedding limitations. No raw-stream extractor or forced 4K.

Cloudflare deployment and the one-time GitHub Actions smoke check confirm the key can retrieve official YouTube metadata. Video embedding, actual controller UX and physical-device playback are separate checks.

## Local media

- SAF scans happen off the UI thread; supported file extensions include MP4, MKV, WEBM, MOV, AVI, M4V, TS and HLS, with true codec support depending on the decoder.
- MediaMetadataRetriever extracts representative frame, video duration, width, height and rotation; frame thumbnails are cached. Unreadable thumbnails get descriptive fallbacks.
- Media3 ExoPlayer plays first; LibVLC fallback attempts recovery from unsupported decoders or missing video tracks.
- Portrait videos are centered in FIT. AMBIENT mode keeps the centered video and displays dimmed, blurred real sampled frames on either side when supported.
- Local playbar supports timeline/time preview, play/pause, prev/next, ±10s seek, speed, subtitle/audio options, aspect modes, playlist and resume.
- Local and YouTube playback overlays are removed on Back, restoring the same workspace view and focused card.

## Controller interaction

Browse: D-Pad/analog moves focus; A/Enter selects; X opens Search; B returns to sidebar or exits CINEMA; L1/R1 switches global tabs.
Search: keyboard buttons navigate with D-Pad/analog; text updates suggestions; Search submits to the Cloudflare data service.
Fullscreen: shell chrome and source-specific controls share POSTLAIN visual language; L2/R2 seek ±10s; native playbar contains timeline; B returns directly to browsing.

## Acceptance checks

- [x] CINEMA now renders through a single native transparent workspace.
- [x] YouTube Mobile WebView discovery removed from the implementation.
- [x] Cloudflare service deployed and YOUTUBE_API_KEY secret presence verified via management API.
- [x] GET /health returned READY and both Explore and Music search returned real YouTube metadata in GitHub Actions run 46303422985 (2026-11-30 ICT). The one-shot YAML was then deleted.
- [ ] Test all sidebar tabs, PS5 focus, edge clipping, D-Pad/analog, keyboard and search on TECNO KL7.
- [ ] Test embed restrictions, subtitles/speed, player enter/exit, pause and shell autocollapse on TECNO KL7.
- [ ] Test local MP4/MKV/HEVC/WebM, portrait ambient, seek previews, audio tracks, subtitles and resume on TECNO KL7.
- [ ] Measure FPS, memory, thermal impact and visual polish on physical hardware.

Code/CI and real-device runtime verification remain separate. A successful GitHub Actions build proves an APK can be produced, not that 100% of visual and media cases pass.


## V4 technical playback lab: Official YouTube IFrame

Implementation source: modules/cinema/src/main/java/com/postlain/kl7gpusystem/CinemaYouTube.java

The browse layer still uses only native Android controls. Video playback uses the official IFrame Player API. Embedded media remains under YouTube's control; no stream extraction, ad filtering, HTML overlay injected into the YouTube iframe, fake quality settings, or undocumented audio-track selection.

### Player decisions

- Use official playerVars controls:0 to avoid the duplicate YouTube transport bar. Google documents this value, but YouTube branding, overlays, ads and embedding rules still apply. Never mask mandatory player elements.
- Keep the WebView video surface at its full available size when POSTLAIN playback chrome appears; do not resize or crop the iframe to reserve vertical space for buttons.
- Native Play/Pause, Seek +/-10 seconds, volume 0-100, mute/unmute, speed cycling, queue previous/next and progress/time are connected to supported IFrame Player API calls.
- SeekBar only requests a network seek on release, not on every intermediate drag event.
- Player queue calls loadVideoById on the existing IFrame instance so video changes do not recreate a WebView or reset the underlying JS runtime.
- Native state is synchronized with the official player: read duration/currentTime/playerState/volume/mute/playbackRate; poll more often while playing than while idle. onReady, onStateChange, onPlaybackRateChange, onError and onAutoplayBlocked events are also registered.
- Search and source data remain on POSTLAIN Cloudflare. API key never appears in player or APK.
- A denied embed or blocked autoplay displays a native status message, without silently starting a separate Android application.

### What cannot be promised by the API

- Forcing 1080p/4K or a specific codec. YouTube controls stream adaptation.
- Switching language audio tracks or arbitrary captions programmatically. The documented captions module does not offer a general subtitle/audio track selector.
- Custom thumbnail previews on every timeline position. The IFrame API does not expose them.
- YouTube account recommendations and subscriptions without separately authorized OAuth.

### Runtime diagnostics for the physical TECNO KL7

During playback, POSTLAIN logs first-playing startup latency with tag POSTLAIN_CINEMA and stores it at SharedPreferences postlain_cinema / youtube_last_startup_ms. This is a runtime measurement and cannot be inferred from a CI build.

Record real device scenarios:
1. Play a public embeddable video with a 16:9 frame. Confirm one transport bar, playing state and fullscreen viewport that never moves when bar shows/hides.
2. Press controller Play/Pause, seek -10/+10, switch queue next/previous, and verify actual video/time transitions.
3. Move volume from 80 to 0 to 100, toggle mute, use hardware volume keys; verify volume at both embedded-player and Android system levels.
4. Cycle supported playback speeds and confirm the video changes, not just a button label.
5. Seek and skip while buffering, while paused and while loading. Verify no stale video ID, blank screen or unwanted WebView recreation.
6. Test a video that forbids embedding and disconnected network. Expect a clear error, not forced playback or a fake success.
7. Measure startup and playback FPS/RAM/CPU with device instrumentation. The current CI pipeline validates code and APK signing only.
8. Test Local PiP entry from the settings sheet; Android should not re-create the MainActivity merely because its configuration changed, and settings must not be rendered in the PiP window.

To view filtered playback logs from an authorized ADB shell: adb logcat -s POSTLAIN_CINEMA:I *:S

No assertion of physical hardware pass is implied until the user runs the release on TECNO KL7.

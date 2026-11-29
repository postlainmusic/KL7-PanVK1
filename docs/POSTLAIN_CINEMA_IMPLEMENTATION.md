# POSTLAIN CINEMA | Implementation and acceptance contract

Branch: `postlain-console-v4`
Target device: TECNO KL7 (Android 14, Mali-G57 MC2), no root
Reference UI: POSTLAIN cinematic language, PS5 Media + Netflix swimlanes + YouTube TV playback
Release policy: single Android APK, in-place update, bilingual notes, one modular build pipeline

## Architectural boundaries

- `CinemaCatalog.java`: persisted SAF folders, video display names, width/height/duration, orientation, filesystem thumbnail cache, saved positions and watchlist. Metadata and decoding run on the cinema worker, not the main thread.
- `CinemaScreen.java`: source selector, hero, Continue Watching / Watchlist / Local Media swimlanes, local title search, Edge-Push horizontal focus, folders and local playback entry points.
- `CinemaPlayer.java`: Media3 hardware-first decoder, centered fit/zoom/stretch/ambient, 3.5-second fullscreen playbar, controls, speed, audio tracks, subtitles, buffered/progress scrubber, actual source video stats, sleep timer, playlist previous/next and PiP.
- `CinemaVlcFallback.java`: native LibVLC alternate engine for Media3 errors or audio-only video-track detection. SAF content URIs use an open file descriptor kept alive through playback.
- `CinemaYouTube.java`: official YouTube Data API v3 search using a locally entered API key, embedded YouTube player in POSTLAIN. No unsupported stream scraping or ad bypass; service restrictions and quality options still apply.
- `ConsoleHost.java`: input and lifecycle bridge only. No direct VideoView references or duplicated Cinema player implementation.

## Design invariants / Do not regress

1. Four tabs remain HOME / CINEMA / LIBRARY / SYSTEM; while Cinema video plays, hide the Launcher header and footer entirely and restore both on exit.
2. Vertical video is centered in full-screen FIT mode. Ambient sides use a blurred and dimmed video snapshot when supported, or the cached thumbnail when unavailable.
3. The user must not see audio-only playback for a local file with video when a fallback decoder can recover it. If neither decoder supports the file, show a clear error instead of an unexplained black screen.
4. No empty generic tiles if the system can extract a representative video frame. Cache thumbnails privately. Show format, duration, resolution/orientation.
5. Use native focus and PS5 edge-push. The catalog is independent from the playback engine.
6. Avoid heavy screen-sized software blur on every frame. Use a smaller PixelCopy sample for ambient video and the Android GPU blur effect.
7. Save resume at least every 5 seconds and on exit; save instantly on pause/stop.
8. Prefer signed, predictable incremental Android builds; never modify PanVK or HOME when changing Cinema only.

## Acceptance checks, on real KL7 (not implied by CI success)

- [ ] Portrait video displays centered with ambient sides, no left-aligned column.
- [ ] 16:9 and 21:9 videos fit without distortion and switch to Zoom/Fill.
- [ ] A sample MKV with HEVC has picture plus audio using Media3 or the LibVLC fallback.
- [ ] MP4, WebM, MOV, AVI, TS and HLS compatibility matrix recorded (specific codec and profile).
- [ ] All videos show genuine thumbnail, file name, duration and orientation.
- [ ] Returning from playback restores top tabs, controller footer and previous Cinema UI cleanly.
- [ ] 3.5-second OSD hide, timeline scrubbing, buttons, gamepad and remote keyboard verified.
- [ ] Resume position persists after app restart; PiP and software-decoder fallback tested.
- [ ] YouTube API key search and official embed validated; unavailable streams are reported honestly.
- [ ] FPS, dropped frames, thermals, memory and battery measured under real video workloads.
- [ ] Validate codec audio/subtitle selection including MKV multi-track files.
- [ ] Evaluate advanced enhancements (upscaling, HDR tone mapping, NAS/SMB/DLNA, dialogue enhancement) separately with device-level tests; never imply hardware 4K output on a lower-resolution panel.

## Third-party compliance

Media3: AndroidX Media3 dependencies, check its Apache 2.0 license and notices.
LibVLC: VideoLAN/LibVLC LGPL components and native binaries. Prior to commercial distribution, publish required copyright/license notices, provide access to corresponding LibVLC sources and comply with all applicable LGPL requirements. Do not strip codec and attribution notices. Users must have rights to the media they import.

**QA rule:** No code-only assertion is proof of visual acceptance. A successful Gradle build confirms compilation, not KL7 playback correctness.

# POSTLAIN CINEMA | Historical V3 Implementation Notes

> **Superseded for GOAL 01/02.** The active Android CINEMA 2.0 specification, current official YouTube playback behavior and visual acceptance contract are in [docs/cinema/CINEMA_2_GOALS_ACCEPTANCE.md](cinema/CINEMA_2_GOALS_ACCEPTANCE.md). V3 screenshots and UI ratios below are historical and **must not** be used as current design acceptance.

Branch: postlain-console-v4 (single development branch)
Device: TECNO KL7, Android 14, Mali-G57 MC2, no root
Repository rules: POSTLAIN_RULES.md, including mandatory cleanup of one-shot workflow YAML files

## Goal and visual contract

CINEMA is one transparent TV workspace above the existing POSTLAIN Background Engine. It does not own a full-screen background or mobile YouTube web browsing page.

- Global ConsoleHost remains responsible for the POSTLAIN logo, HOME | CINEMA | LIBRARY | SYSTEM, status HUD, time, and context-aware footer.
- Historical V3 ratio was 1:2; replaced by compact focus-expandable icon rail in CINEMA 2.0.
- Sidebar sections: Account, Search, Home, Trending, Music, Gaming, Live, Chill, Shorts, History, Local.
- Right TV content: hero preview, real metadata, video poster and horizontal swimlanes with PS5-style rounded focus and scroll.
- Search: built-in TV D-Pad keyboard, search history and suggestions on the left of the content region, results on the right. Supports touch and hardware keyboard.
- Local: same component language, SAF media folders, Continue Watching, Watchlist and library.
- Fullscreen players overlay the workspace. They do not destroy the underlying views, focus or category.
- Shell header/footer remain during browsing. For YouTube playback they are fully hidden; only YouTube's official UI is shown. Local media retains native controls.

No fabricated video results, account login state, metadata, thumbnails or playback quality claims.

## Architectural components

| File | Responsibility |
| --- | --- |
| modules/core/ConsoleHost.java | Global shell, D-Pad/analog routing, transient playback chrome |
| modules/cinema/CinemaScreen.java | CINEMA entry point, local SAF file traversal and playback bridge |
| modules/cinema/CinemaWorkspace.java | Sole native browser UI, sidebar, TV search, YouTube/Local content, loading/error/empty states and focus |
| modules/cinema/CinemaYouTubeService.java | POSTLAIN HTTPS service client, normalized metadata and offline response cache |
| modules/cinema/CinemaYouTube.java | Official IFrame fullscreen player with YouTube-owned controls, controller shortcuts, queue and return |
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



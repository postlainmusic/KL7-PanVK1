# POSTLAIN Console Big Update
Status: implementation baseline, 2026-11-29.

## Product contract
Four primary destinations only: HOME (cinematic game exhibition), CINEMA (local media catalog and playback), LIBRARY (unified games/videos), SYSTEM (real settings and device management). Quick Access is an overlay, never a fifth tab. KL7 Launcher is portrait; KL7 Console is landscape.

## Architecture boundaries
- Retain Android Views during the first safe migration slice; extract data/domain services instead of growing MainActivity.
- Room is the durable source of truth for games, media, sources and playback progress.
- Games are enrolled only after explicit user selection. Removing an entry never uninstalls an app or deletes files.
- SAF-granted trees are the only media roots. Media3 ExoPlayer/MediaCodec handles playback; PanVK is not a video decoder.
- Preserve private PanVK and JNI diagnostics. Never replace stock Android drivers or modify system partitions.
- Query real display modes. Accept 4K source artwork; render at an output mode Android actually exposes. Never call upscaled output native 4K.
- Centralize controller input/focus behavior. Every visible setting must work or be marked unavailable/experimental.

## Data model
games: id, title, source type, package/component, artwork, category, favorite, order and timestamps.
media_items: URI, source, type, MIME, title, artwork, series grouping, duration and timestamps.
media_sources: SAF tree URI, display name, enabled state and grant flags.
playback_progress: media id, position, duration and update time.

## 4K contract
Preferred hero artwork is 3840x2160 or higher. Preserve original source URI. UI uses density-independent layout and scalable assets. Decode to active viewport when appropriate. Report real Android display modes; do not force a wasteful 4K framebuffer on a lower-resolution screen.

## Welcome contract
Use appicon/appicon.png as the only master P. One P appears centered, moves left and shrinks; WELCOME TO / POSTLAIN LAUNCHER appears to its right and the combined group finishes centered. No divider, duplicate mark, horizontal bar or percentage. Original atmosphere/audio. Startup only.

## Native invariants
Preserve native-lib.cpp, panvk_compute.cpp, panvk_surface.cpp, panvk_3d.cpp, Mesa build and packaging. No root, flashing or vendor/system writes. Stock Vulkan remains fallback; PanVK remains app-private.

## Release gate
CI success is not completion. Require APK integrity, signature, SHA-256, artifact retrieval, install/launch on TECNO KL7, controller smoke test, media permission/playback test, database persistence test and rollback.

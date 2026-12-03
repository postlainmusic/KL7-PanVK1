# Android native console entrypoint and presentation map
- `MainActivity.kt`: owned Controller HandlerThread serializes JNI create/tick/input/catalog/snapshot/destroy, asynchronously scans launchable apps, handles gamepad/touch, true local Library filters and user-authorized app launches; measures Android View FrameMetrics.
- `LegacyConsoleOverlay.kt`: **active** restored backup View console, native snapshot-derived Home/Library/System/Hub, lazy 10-card Home window, recycled native GridView gallery, focus/edge-push and original 1920x1080 composition.
- `HomeCardRenderer.kt`, `HomeColorEngine.kt`: original edge-color glass tile, focus ring, glow, reflection; bounded animation state.
- `HomeGlass.kt`, `HomeArtworkView.kt`, `MainBackground.kt`, `AdaptiveArtwork.kt`: original atmosphere, real banners and six-item fallback Bitmap LRU.
- `ConsoleStatusIcons.kt`, `ConsoleTabTransition.kt`: real status indicators and original screen motion.
- `PostlainSonicEngine.kt`: local audio cues with persistent mute.
- `PostlainUpdater.kt`: trusted manifest/checksum/certificate verification and OS-consented PackageInstaller.
- `ConsoleOverlay.kt`: **inactive** older hand-painted Canvas debug presentation, retained only for precise rollback.
- No hidden GLSurfaceView renderer is started in the active View console. GLES2 reference code remains isolated in the Android adapters.

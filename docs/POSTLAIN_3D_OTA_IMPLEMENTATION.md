# POSTLAIN 3D Experience, artwork and OTA

## Source owners
- `modules:artwork`: `AdaptiveArtwork` generates low-resolution icon-derived ambient imagery for Android apps without a banner or custom artwork. No enlargement of a sharp app icon into a wallpaper.
- `modules:background`: `MainBackground` persists across HOME/CINEMA/LIBRARY/SYSTEM. It hosts source artwork and a softly filtered app fallback.
- `modules:ui`: `FrostedGlass` samples the actual background and applies Android GPU RenderEffect blur to a separate image layer. Text/icons stay sharp. Glass is captured on opening, not updated every frame.
- `modules:home`: card depth is a native perspective tilt, elevation, edge highlight and reflection. `GameHub` uses compact readable drawer rows and a safe removal confirmation.
- `modules:storage`: `PostlainStorage` uses Android's Storage Access Framework. User creates/selects Internal storage/POSTLAIN_LAUNCHER; its child folders are created after access is granted. Android 11+ cannot grant arbitrary shared-storage root access via the folder picker. The application intentionally does not request MANAGE_EXTERNAL_STORAGE.
- `modules:updater`: `PostlainUpdater` uses verified HTTPS GitHub Release assets and SHA-256, Android PackageInstaller, monotonic versionCode, and auto-cleanup only when the new installed version is confirmed.

## Storage layout
```
/storage/emulated/0/POSTLAIN_LAUNCHER/
  Artwork/ Games/ Cinema/ Music/ Themes/ Drivers/
  Cache/ Config/ Updates/ Backups/ Logs/
```
Exact path depends on the folder selected by the user; the UI requires the folder name. APK update downloads are stored in app-scoped external storage for Android package-install safety; the shared Updates folder is reserved for exported future content.

## Update protocol
1. Existing APK build workflow signs with the existing stable development certificate.
2. It publishes `console-dev` with `POSTLAIN-Console.apk` and `POSTLAIN-Console.apk.sha256`.
3. Release notes embed `POSTLAIN_VERSION_CODE`. App compares this against PackageManager's installed versionCode.
4. When a newer signed build is found, app offers to download. Background worker verifies SHA-256.
5. Installer uses a PackageInstaller session. Android requires user consent / unknown-app-source permission.
6. On the next app launch **after the requested version is confirmed installed**, the APK is removed from update cache. Failed installs remain retryable.

## Performance and important limits
- Native View 3D transforms are real perspective animations; this is not yet a full polygon-based Vulkan/OpenGL 3D UI engine.
- Sampled RenderEffect glass is real GPU blur of a cached image of the background, not a per-frame live refraction shader.
- Actual 60fps performance on TECNO KL7 is not yet measured.
- External automatic wallpaper sourcing (for example SteamGridDB) needs provider access, artwork rights, metadata matching and a safe API-key configuration. Current source priority: user-selected document URI, Android banner, icon-derived fallback.
- Android apps cannot silently install APKs or override system app-install permissions on an unrooted phone.

# Android developer shell rules
- This is a developer harness with `com.postlain.launcher.dev`, not the production release ID.
- GLSurfaceView is the actual native GLES2 surface; serialize controller, library count, and touch input on its GL thread.
- Icon resource is copied from approved branding. Do not modify the original.
- Discover only exported MAIN/LAUNCHER activities via scoped `<queries>` package visibility; no QUERY_ALL_PACKAGES or private-app data scan.
- Launch an Android activity only after explicit user confirmation, with safe failure handling. It is not yet a game-only scanner.
- No HOME role, persisted settings, final UX or production privileges. CI build and on-device validation remain separate gates.

- POSTLAIN Blueprint is authoritative for design. Native Canvas overlay renders real Android app icons, contextual Home/Library/System and original logo; do not import historical backup visual layout. Performance and accessibility need physical device gates.
- Update metadata comes only from https://launcher.postlain.com/api/releases with pinned same-host HTTPS immutable APK URLs, checked content length/SHA-256, package ID, increasing versionCode and signing identity. Android OS installer consent is mandatory. Auto check while foreground (6h throttle), not a background always-on agent.
- Developer APK continuity is NOT guaranteed until a persistent signing key is provisioned securely: current CI uses automatically provisioned debug signing. Fail closed on mismatched signer; never ask the user to delete data to update.

- UI cards sample real icon-edge colors (including white icons), restore native reduced-motion preference from local storage after boot, add analog+hat and shoulder jump mappings, and request landscape cutout-safe fullscreen. Device/controller models require runtime verification.

- User-triggered library search is native Android text entry with query-length cap and scoped installed-app filtering; no background private-content indexing or cloud upload. Result count stays synchronized through native Launcher ABI.

- Diagnostics are LOCAL and export ONLY by user action through the Android share sheet: version/source SHA, device model, Android SDK, average native renderer frame time, error code and app count. Never auto-upload, include app inventory, credentials or paths.

- The optional stable Preview signer is injected solely from 3 GitHub Actions secrets into a temporary runner-side PKCS12; NEVER include private keys or passwords in source. Unconfigured builds remain debug-signed and fail safe inside the app when an update cert differs.

- Header status is factual: battery from ACTION_BATTERY_CHANGED, network transport from ConnectivityManager with ACCESS_NETWORK_STATE, and time from local clock. Do not fabricate controller-battery percentage when Android does not expose it.

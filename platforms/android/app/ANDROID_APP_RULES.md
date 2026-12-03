# Android developer shell rules
- This is a developer harness with `com.postlain.launcher.dev`, not the production release ID.
- GLSurfaceView is the actual native GLES2 surface; serialize controller, library count, and touch input on its GL thread.
- Icon resource is copied from approved branding. Do not modify the original.
- Discover only exported MAIN/LAUNCHER activities via scoped `<queries>` package visibility; no QUERY_ALL_PACKAGES or private-app data scan.
- Launch an Android activity only after explicit user confirmation, with safe failure handling. It is not yet a game-only scanner.
- No HOME role, persisted settings, final UX or production privileges. CI build and on-device validation remain separate gates.

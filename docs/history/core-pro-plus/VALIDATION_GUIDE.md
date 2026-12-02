# CORE PRO+ · TECNO KL7 real-world validation

This guide is for the actual Android APK. **GitHub CI does not replace device validation.**

1. Install the current developer release using the usual verified OTA path. Do not uninstall the previous APK or rotate keys.
2. Open **SYSTEM → Diagnostics → CORE PRO+ capabilities**. The panel must show the lifecycle state, last console tab, read-only permission/capability results, advisory resource budget and real Window frame-timing samples.
3. Check **HOME_ROLE**: available only if POSTLAIN is actually the selected default Home app; otherwise requires consent.
4. Check **USAGE_ACCESS**: if missing from the APK manifest, status must be RESTRICTED even if a special AppOp happens to be granted.
5. Confirm **PRIVILEGED_GPU_CONTROL** and **BACKGROUND_ACTIVITY_LAUNCH** are RESTRICTED, never represented as bypassed.
6. Navigate HOME → LIBRARY → SYSTEM, close/recreate or relaunch POSTLAIN and verify the last console tab is restored. Pending Google Play install must still override the tab on return.
7. Start and pause local Cinema playback; confirm no audio leaks or update popup interrupting playback.
8. Observe frame-timing panel while the UI renders. NO SAMPLES is correct when FrameMetrics are unavailable; no fabricated FPS or GPU claims.
9. Test a hot/low-battery scenario if feasible, recording only actual observed resource behavior and device logs. Resource budget is advisory, not a promise of throttling other apps.
10. Test OTA post-install process restart/foreground return separately, considering Android HOME role and notification fallback. Unverified until observed.

Attach results/screenshots to [issue #9](https://github.com/postlainmusic/KL7-PanVK1/issues/9); do not publish secrets or personal data.

# KL7 verified feedback remediation

## User observed (2026-11-30)
- CORE PRO+ opens under System > Diagnostics.
- Android Window FrameMetrics: 180 samples, mean 28.26 ms, p95 32.59 ms. This is **not verified display FPS or GPU benchmark**.
- Foreground lifecycle, NORMAL resource pressure, HOME role requiring consent, notification consent missing, USAGE_ACCESS not declared.

## Safe initial source correction
- Disable continuous atmospheric redraw requests on CINEMA, LIBRARY and SYSTEM and during Activity pause; resume animated background on HOME when motion is enabled. Preserve static cinematic art, existing scene transitions and colors.
- HOME redraw pacing reduced conservatively from 33/50 ms to 50/66 ms for optional atmosphere layers only. This is **not** a claimed 60 FPS fix. Measure an apples-to-apples screenshot and frame-time sample on real KL7 before/after.
- Diagnostics status now distinguishes `CONNECTION FAILED` and a last confirmed gateway response from an ON setting. An enabled setting is NOT proof of approval or transport success.
- No extra permissions, no remote service edits, no runtime downloaded executable, no keys exposed.

## Validation
- On real KL7 check System/Diagnostics CORE PRO+ frame timing on HOME and SYSTEM after 180 samples for both; record thermal/network conditions.
- Verify HOME animations still work and other tabs remain cinematic without perpetual full-screen animation.
- In Diagnostics/Connection inspect the complete status and last successful gateway time. GitHub owner approval is separate and must not be bypassed.
- Remaining work: notification and HOME-role opt-in permission UX, deliberate Usage Access scope decision, tracing all glass/view invalidations, authenticated diagnostics pairing, OTA foreground return test.

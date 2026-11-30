# GEN01 Phase 01 · KL7 Physical Acceptance Protocol

**Human/device evidence required.** GitHub Actions and Cloudflare cannot certify actual TECNO KL7 screen/input/thermal or post-APK installation without a real device session.

## Test environment

Device: TECNO KL7 Spark 30 Pro, Android 14, MT6789/Mali-G57 MC2, **non-root**. Record actual installed build ID/versionCode, Android patch level, free storage, display mode and attached gamepad if available. Do **not** include personal files, tokens, device IDs or private media in issue logs.

## Required reproducible checklist

| ID | Scenario | Expected evidence |
| --- | --- | --- |
| D-01 | Install existing developer APK / upgrade in-place | Package ID, preserved settings/library, no signature conflict |
| D-02 | Select POSTLAIN as HOME launcher via Android OS | HOME returns to console without unexpected external launcher |
| D-03 | Cold start, rotate, foreground/background, force-stop/reopen | Timed start and no crash loop, current tab/state as expected |
| D-04 | HOME / LIBRARY / CINEMA / SYSTEM, tabs and menus | Fullscreen geometry; no visual clipping; controller + touch |
| D-05 | Switch EN/VI and verify Theme Default | Visible text, focus, persistent preferences, no mojibake |
| D-06 | Offline launch and local media | App usable without Cloudflare, no blocking login/network |
| D-07 | Cinema play/pause/seek and app switch | Video/audio focus clean, no leak or frozen screen |
| D-08 | CONTINUUM signed config check and APK update | Signature, version, installer user consent, post-install foreground state |
| D-09 | Diagnostics CORE PRO+ and capability statuses | Effective user grants match reported states; UNKNOWN where unsupported |
| D-10 | GPU test with stock versus optional PanVK | Distinguish backend; actual rendered frames and device thermal/RAM |

## Recording format

- Report per test: `PASS / FAIL / BLOCKED / NOT TESTED` and build/OS/version.
- Capture time-to-interactive, median/p95 frame time, memory, thermal only if actually instrumented; no manufactured scores.
- Attach sanitized logcat from **POSTLAIN processes only**, not whole-device personal logs.
- For update failures, note package installer result code and whether Android allows background Activity launch; never imply silent rootless installation.

## Acceptance

Phase 01 may mark **source audit verified** separately from physical acceptance. Full GEN01 Phase 01 10% acceptance must cite real-device evidence or an explicit change in the agreed acceptance criteria. Do not fabricate device PASS in CI.

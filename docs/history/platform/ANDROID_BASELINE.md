# GEN01 Phase 01 · Android Baseline / Mốc ổn định Android

**Source and GitHub Actions evidence, not a new physical TECNO KL7 test.** As of 2026-11-30.

## Build identity

- Package `com.postlain.kl7gpusystem`; Android API min 29, target/compile 35.
- AGP 8.7.3, Java 17, arm64-v8a, CMake C++17/JNI/Vulkan, `assembleDebug`.
- `:app` is the sole APK packager. Fourteen Gradle Android libraries are part of the app.
- HOME intent in manifest exists, but is only an **offer** to be the default launcher; user/OS must grant the role.
- `allowBackup=false`; data migration must be explicitly designed.

## Verified GitHub evidence

| Check | Actual evidence | Interpretation |
| --- | --- | --- |
| Core contracts and architecture | [Build run 46332255540](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46332255540) | Step PASS |
| Cached Mesa/PanVK restore | Same run | Exact native cache used; not a new driver compile |
| Java/Gradle Android compile | Same run, `assembleDebug` **BUILD SUCCESSFUL in 33s** | Cached compilation PASS; not clean-build baseline |
| APK output | Same run | APK and checksum uploaded as Actions artifact, versionCode 122101 |
| Release publication | Same run | **FAILED** at `Publish OTA release`: GitHub `Resource not accessible by integration`, tracked [#11](https://github.com/postlainmusic/KL7-PanVK1/issues/11) |
| LINGUA + Cloudflare Ed25519 | [Run 46332273281](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46332273281) | PASS; signed live en/vi payloads attested |
| Latest release freshness | `console-dev` release points to `4fc190ca2239444ca6a9b3be44d1173b057a377b` | Older than last compiled APK; not the latest source |
| Stable commercial signing | [Issue #6](https://github.com/postlainmusic/KL7-PanVK1/issues/6) | **BLOCKED**: public development signing identity |

## Outstanding on-device acceptance / Nghiệm thu điện thoại CHƯA ĐẠT

- On the same TECNO KL7: install/upgrade without data loss; launcher HOME role; cold start, suspend/resume, multi-tab controller navigation, Cinema video/audio, LINGUA/Theme UI, network-offline startup.
- OTA install finishes, app can recover/relaunch where Android permits; measure process restart and foreground state honestly.
- Capture device OS/build, RAM, battery/thermal, launch-to-interactive latency, GPU/stock versus private driver selection and actual rendered-frame statistics with reproducible steps.
- Run physically before claiming stable 60 FPS, privileged GPU controls, arbitrary game compatibility, or production OTA.

## Build budget notes

The existing build workflow rebuilds APK when `ci/**` changes. GEN01 tool and documentation were deliberately placed under `tools/platform_audit.py` and `docs/platform/` to **avoid unrelated Android APK/PanVK compilation**. Do not treat the workflow's failed release step as failed compilation, and do not silently overwrite release target.

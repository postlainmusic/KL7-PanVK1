# CORE PRO+ · Phase 01 baseline audit (2026-11-30)

Status: **IN PROGRESS**. Audit grounded in repository files and prior issue history. No new physical TECNO KL7 measurements are claimed.

## Repository facts

- Public repository postlainmusic/KL7-PanVK1, default branch postlain-console-v4.
- Android application path: kl7-gpu-system-app, package com.postlain.kl7gpusystem, minSdk 29, targetSdk 35, Java 17, native arm64-v8a.
- Existing modules: core, boot, background, home, cinema, library, system, audio, ui, gpu, data, storage, updater, artwork. Do not duplicate or discard these.
- Android app manifests declare INTERNET, ACCESS_NETWORK_STATE, REQUEST_INSTALL_PACKAGES, UPDATE_PACKAGES_WITHOUT_USER_ACTION and POST_NOTIFICATIONS. The HOME intent category is declared, but being the default HOME app requires the actual OS/user role selection.
- MainActivity extends ConsoleHost; ConsoleHost.java is currently a large, cross-cutting Activity (~57k source characters) mixing UI, lifecycle, diagnostics, file handling, GPU/JNI and OTA hooks. Migrating it needs backward-compatible interfaces and small controlled steps.
- Existing native Vulkan/PanVK work is separate from ordinary stock Android Vulkan; GPU capability is a runtime/device fact, not permission to replace system GPU drivers.
- Existing firmware uses ES256 signatures, bounded declarative configuration and app-private A/B data slots, not executable firmware. Native upgrades still use Android PackageInstaller.
- CI includes python3 ci/verify_console_architecture.py, cached Android/PanVK build, APK signing and release. Do not create duplicate build workflows.
- Source references: settings.gradle.kts, app/build.gradle.kts, AndroidManifest.xml, ConsoleHost.java, docs/POSTLAIN_CONSOLE_ARCHITECTURE.md, docs/POSTLAIN_CONTINUUM_V1.md, .github/workflows/postlain-build.yml and POSTLAIN_RULES.md.

## Risks requiring explicit acceptance gates

| Priority | Risk | Status / evidence |
| --- | --- | --- |
| P0 | Public development signing keystore and embedded passphrase | Confirmed in app/ci-debug.keystore.b64 and build.gradle.kts; **production release blocked**, issue #6 |
| P0 | OTA restarts app but may not bring it back to foreground | Confirmed physical feedback, updated native recovery unverified on device, issue #7 |
| P0 | Real Android permission/capability contract absent | Capability read-only probe added as foundation; full permission broker NOT implemented |
| P0 | ConsoleHost lifecycle/UI/diagnostics tightly coupled | Foundation bridge added; architectural migration NOT done |
| P1 | Crash-loop recovery, session restoration and safe mode | Existing firmware config A/B fallback, not general app-process safe mode |
| P1 | Some available UI controls and OTA glass incomplete | Physical visual acceptance not passed, issue #7 |
| P1 | Controller, media, audio resource conflict | Needs real device tests and Resource Governor design |
| P1 | Platform portability | Existing Android-specific implementation; Windows/Linux/macOS/iOS adapters not implemented |
| P2 | Potential license/dependency footprint | Inventory must continue; this is a Mesa-derived monorepo, respect upstream license and policy |

## Capability interpretation

Every exposed capability must disclose: API presence, declared permission, effective user grant, runtime readiness, OS restriction and evidence source separately where relevant. AVAILABLE does not mean unrestricted capability. UNKNOWN is preferable to invented system access. Apps without root/system signing cannot control clocks, silently relaunch arbitrary Activities, or snapshot the memory of other games.

## Initial platform references

- Android platform: https://source.android.com/docs/core/architecture
- Android role: https://developer.android.com/reference/android/app/role/RoleManager
- Android background launch: https://developer.android.com/guide/components/activities/background-starts
- Android PackageInstaller: https://developer.android.com/reference/android/content/pm/PackageInstaller
- Android AppOps: https://developer.android.com/reference/android/app/AppOpsManager
- Android lifecycle: https://developer.android.com/guide/components/activities/activity-lifecycle
- Microsoft GDK: https://learn.microsoft.com/en-us/gaming/gdk/
- Apple XPC: https://developer.apple.com/documentation/xpc
- Valve Gamescope: https://github.com/ValveSoftware/gamescope
- Netflix engineering: https://netflixtechblog.com/
- Discord Gateway: https://discord.com/developers/docs/events/gateway

## Evidence required to close Phase 01

Complete dependency/license and privacy/permission inventory; source-linked risk register; confirm active tests, CI results and physical device baseline, including OS version, HOME role and OTA behavior. This file is an initial checkpoint, not audit sign-off.

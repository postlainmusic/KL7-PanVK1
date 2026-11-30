# POSTLAIN PLATFORM · GEN01 PHASE 03 · TECHNOLOGY VALIDATION

**Status: Windows x64 proof built and smoke-launched in CI. The user confirmed that the window opens, closes and reopens on Windows x64. Automated process-exit verification and comparative benchmarks remain open.**  
**Trạng thái: Windows x64 POC đã build và chạy smoke test trên CI. Người dùng đã xác nhận cửa sổ mở, đóng và mở lại bình thường trên Windows x64. Còn xác minh tiến trình thoát bằng CI và benchmark so sánh.**

## Goal / Mục tiêu

Build the smallest useful Windows x64 desktop proof from the existing JDK 17 Universal Core, measure its packaging and startup, and record technology tradeoffs without claiming a production launcher or game compatibility.

## Implemented slice / Phần đã triển khai

- `platform/windows-poc` provides a minimal Swing window and a read-only `WindowsPlatformHost`.
- The POC compiles the exact `platform/core` Java sources with JDK 17; it does not copy or fork the core.
- `ci/build_windows_poc.ps1` packages an app image with JDK `jpackage`, starts the packaged `.exe`, and writes smoke and size evidence.
- `.github/workflows/postlain-windows-poc.yml` runs on a Windows 2022 x64 runner and retains the runnable app image plus evidence for 14 days.
- No Android files, Cloudflare Workers, secrets, release tags or production services were changed.

## Verified CI evidence / Bằng chứng CI

[Windows POC run 46354006078](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46354006078): **SUCCESS**, code commit `2a75db17a9600cd3a1e3b54619c9ed149aadc7ea`.

| Measurement | CI result | Boundary |
| --- | ---: | --- |
| Windows host detected | `windows` / `desktop.windows.amd64` | Hosted Windows Server 2022 x64 |
| Runtime initialization | 40 ms | One smoke invocation, not a comparative benchmark |
| Packaged launcher cold start | 207 ms | One GitHub-hosted runner sample; environment-specific |
| JDK app-image size | 135,427,120 bytes (about 129 MiB) | Uncompressed app image |
| Downloadable artifact | 49,621,431 bytes (about 47 MiB) | Compressed artifact, expires 2026-12-14 |

The run compiled the shared core, built the Windows app image, launched the packaged EXE, verified the runtime state and uploaded the artifact. 

## User desktop evidence / Bằng chứng trên máy người dùng

The user supplied a screenshot of the open POC window on Windows x64. It shows `desktop.windows.amd64`, runtime `FOREGROUND`, contract schema `1`, desktop UI capability `AVAILABLE`, JDK `17.0.21.1` and core initialization of `13 ms` for that launch. The user also confirmed that the window closes and reopens normally. Process termination after closing the window remains to be verified in CI.

## Technology screening / Sàng lọc công nghệ

| Option | Phase 03 finding | Decision |
| --- | --- | --- |
| Java 17 portable core | Already implemented and verified without Android SDK; direct source reuse minimizes migration risk. | Keep as the measured baseline; do not rewrite during this proof. |
| Kotlin Multiplatform | Shared common code and platform source sets support JVM and native targets. Migrating now would duplicate a working Java core. | Candidate for feature-equivalent benchmarks; no migration decision yet. |
| Rust | Suitable to evaluate for isolated native performance-sensitive adapters, but would add FFI and a second core implementation for current contracts. | Defer a rewrite until representative profiling justifies it. |
| Swing / JDK UI | Included in the JDK, adequate for validating core binding and Windows packaging with few dependencies. | Use only for this disposable proof, not the final experience engine. |
| JavaFX | Portable desktop UI distributed separately from the JDK, with additional runtime and packaging dependencies. | Compare when representative experience screens are defined. |
| Compose Multiplatform Desktop | Kotlin/JVM desktop UI with potential shared Android/desktop UI; adds Kotlin, Gradle plugins and native runtime packaging. | Candidate for later experience prototype. |

References: [Kotlin Multiplatform shared code](https://kotlinlang.org/docs/multiplatform/multiplatform-share-on-platforms.html), [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform), [OpenJFX getting started](https://openjfx.io/openjfx-docs/).

## Acceptance gates / Cửa nghiệm thu

| Gate | Status | Evidence |
| --- | --- | --- |
| P03-01 Existing core compiles into a Windows host | PASS | Windows workflow run above |
| P03-02 Runnable x64 Windows EXE reports the Windows host | PASS (CI smoke) | Packaged EXE smoke report |
| P03-03 App-image size and launcher cold-start recorded | PASS (single sample) | Workflow log and artifact |
| P03-04 Java/Kotlin Multiplatform/Rust performance comparison | OPEN | Requires feature-equivalent workloads; unlike microbenchmarks would be misleading |
| P03-05 Desktop UI comparison on representative screens | OPEN | Current Swing window is a packaging proof only |
| P03-06 Human review on a Windows x64 desktop | PASS (user observed) | Window opens, closes and reopens normally. Process termination after close remains open for CI. |

Phase 03 remains **in progress** until the comparative benchmarks and the Windows clean-exit check are complete. This checkpoint does not satisfy GEN01 30% or inherited device, signing, licensing and global milestone gates.

## Reproduction / Chạy lại

On Windows x64 with JDK 17 installed, run:

```powershell
./ci/build_windows_poc.ps1
```

The app image is under `build/windows-poc/dist/POSTLAIN-Platform-POC/`; launch `POSTLAIN-Platform-POC.exe`.

## Subsequent Windows evidence

The [Phase 07 packaged-window check](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46369835534) opened the normal window, invoked its section action, captured the rendered page and verified process termination within 30 seconds. This closes the outstanding automated clean-exit check. Comparative framework benchmarks remain deferred.

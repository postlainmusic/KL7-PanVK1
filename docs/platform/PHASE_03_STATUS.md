# POSTLAIN PLATFORM · GEN01 PHASE 03 · TECHNOLOGY VALIDATION

**Status: IMPLEMENTATION STARTED. Windows x64 acceptance awaits GitHub Actions and real-user smoke review.**  
**Trạng thái: ĐÃ BẮT ĐẦU TRIỂN KHAI. Chờ GitHub Actions và nghiệm thu chạy thực tế trên Windows x64.**

## Goal / Mục tiêu

Build the smallest useful Windows x64 desktop proof from the existing JDK 17 Universal Core, measure packaged startup and app-image size, and record technology tradeoffs without claiming a production launcher or game compatibility.

## Implemented slice / Phần đã triển khai

- `platform/windows-poc` provides a minimal Swing window and a read-only `WindowsPlatformHost`.
- The POC compiles the exact `platform/core` Java sources with JDK 17; it does not copy or fork the core.
- `ci/build_windows_poc.ps1` packages a self-contained app image with JDK `jpackage`, starts the packaged `.exe`, and writes smoke and size evidence.
- `.github/workflows/postlain-windows-poc.yml` runs on a Windows 2022 x64 runner and retains the runnable app image plus evidence for 14 days.
- No Android files, Cloudflare Workers, secrets, release tags or production services are changed.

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
| P03-01 Existing core compiles into a Windows host | Implemented; CI pending | Windows workflow |
| P03-02 Runnable x64 Windows EXE reports the real Windows host | Implemented; CI pending | Packaged EXE smoke report |
| P03-03 App-image size and launcher cold-start recorded | Implemented; CI pending | `phase03-evidence.txt` artifact |
| P03-04 Java/Kotlin Multiplatform/Rust performance comparison | OPEN | Requires feature-equivalent workloads; unlike microbenchmarks would be misleading |
| P03-05 Desktop UI comparison on representative screens | OPEN | Current Swing window is a packaging proof only |
| P03-06 Human review on a Windows x64 desktop | OPEN | Download CI artifact and confirm it opens and closes cleanly |

Phase 03 remains **in progress** until comparable benchmarks and a human Windows review exist. This checkpoint does not satisfy GEN01 30% or inherited device, signing, licensing and global milestone gates.

## Reproduction / Chạy lại

On Windows x64 with JDK 17 installed, run:

```powershell
./ci/build_windows_poc.ps1
```

The app image is under `build/windows-poc/dist/POSTLAIN-Platform-POC/`; launch `POSTLAIN-Platform-POC.exe`.

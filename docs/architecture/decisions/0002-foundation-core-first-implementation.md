# ADR 0002: Portable Foundation Core C++20 first implementation

Status: Accepted technical implementation baseline, 2026-12-03. PAMA architecture name is unchanged.

## Context and choice

The prior repo had real Python developer tooling but no production native code. Blueprint chapter 1 requires C++20 portable Foundation with stable C ABI, C++ SDK facade, memory/ownership, task scheduling, events, service discovery, configuration, errors and logging. Blueprint chapter 6 requires measured, selective builds; neither APK nor Windows app exists yet.

Implement a **single static native C++20 library** in `foundation/` with one private source translation unit, one C99-compatible ABI contract in `foundation/abi`, and a small header-only C++ SDK in `sdk/cpp`. Expose opaque contexts and a version-negotiated `plf_api_v1` table. This is a true reusable compilation target, not an Android shell or a fake CI workflow.

## First production mechanisms and explicit limitations

- Per-context stdlib-managed allocation/free, config strings and borrowed pointer service registry. Config is in-memory only, not persistent or encrypted.
- Synchronous event dispatch with reentrant callbacks; concurrent unsubscribe does not revoke handlers already snapshotted. Callback users must remain alive until relevant in-flight publishes finish.
- A single worker thread per context with 256 pending queued tasks, FIFO submission order, backpressure and wait-until-idle. Not a resource-policy controller, multi-pool scheduler or real-time thread scheduler. Destroy waits for queued tasks to drain. Self-destroy from callback is **unsupported** and will terminate; caller must manage exclusive lifetime.
- Structured logging record with level/category/message, borrowed synchronous handler. No log persistence, clock, telemetry or upload.
- Explicit uint32 status codes and immutable status labels. The API table includes its size, major/minor version; an incompatible request fails. It does **not** establish future minor-version backward compatibility without tests or OS ABI verification.
- C++ facade is move-only RAII. SDK-level exceptions do not cross the C ABI.

Service lifetime, callback cancellation, task cancellation, worker-pool sizing, allocator policies, stable module interfaces and platform adapters remain future design/work. Buffer allocator currently uses malloc/free; cross-library usage **must** invoke the matching `buffer_release` entry.

## Build and evidence

Use CMake/CTest and a single `postlain_foundation` static target, linking C++ threads. Linux host validation: GCC 14.2 Debug, Clang 17 Release, GCC AddressSanitizer+UndefinedBehaviorSanitizer Debug, all compile and both CTest executables pass. Test loops repeated 20 times in a GCC release build. PAMA dependency guard: 3 source files scanned, 2 root-qualified include edges, 0 issues.

Local build_probe observation on this environment, GCC 14 Release (4-way): cold **compile/link only** 1466.89 ms; immediately repeated no-op build 15.70 ms. Single sampled measurements, excludes configuration, APK/EXE packaging, CI, signing, device validation and later integration. Not a target promise or speedup claim. No GitHub Actions workflow or cross-platform device test was run.

## Rejected options

- Fake launcher APK/Gradle shell simply to make CI green.
- Dozens of premature Foundation libraries, processes or CI jobs.
- OS-driver integration or hidden non-root privilege escalation.
- Stable cross-platform ABI claims based on Linux host checks alone.

## Review point

Before Controllers: define formal controller/service contracts, lifecycle ownership, ABI-compatible cancellation and platform matrix, then compile and profile a real consumer against this Foundation. Android and Windows device/package validation remains separate.

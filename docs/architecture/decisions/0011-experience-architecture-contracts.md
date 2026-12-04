# ADR 0011 | Experience Engine Architecture & Contracts

Status: approved engineering milestone, 2026-12-05. This ADR describes executable contracts, NOT a completed renderer or application.

## Dependency graph and build contract

Future product shell -> independent postlain_experience C++20 STATIC target -> public Platform ABI (postlain_platform_runtime 1.0) -> public Controller ABI (postlain_controller 1.6) -> public Foundation ABI (postlain_foundation 1.6).

Module contract version remains 1.1. EE imports only Platform public C header and links through postlain::platform. Neither Core implementation nor private Controller internals are consumed. Dependency guard rejects reverse imports. EE remains a separate CMake target and does not change Core ABI. Separately compiled static libraries are NOT proof of independent downloadable binary modules or APK-level dynamic updates.

## ABI policy and negotiation

Experience ABI 1.0 is a C99 opaque-handle ABI in experience/abi/postlain_experience.h. Consumers request ple_get_api(1,0), check table struct_size and only read supported members. All interface records have explicit sizes, reserved fields and fixed-width scalar members. Status codes use existing Foundation plf_status. No STL types, C++ exceptions, exceptions crossing ABI, compiler-specific object layout or C++ allocation objects in the contract. Future compatible ABI versions must append functions and maintain exact existing prefix, semantics and enum values. Breaking changes require a new major, explicit migration and C consumer compatibility tests. Header source checks alone do not prove binary interoperability; compiled C ABI tests are mandatory.

## Ownership

App owns Platform host, native window/surface, real GPU context, render thread, input producers and OS lifecycle. The Platform host must outlive its borrowing EE instance. EE performs an actual Platform snapshot handshake during create, but never destroys the Platform host. Native surface is borrowed as an opaque pointer and never dereferenced by EE. App must quiesce real GPU work before releasing native resources. Surface generations are strictly increasing, invalidate old frame tokens and reject stale input. Fault recovery requires a fresh surface lease.

EE owns its opaque context and fixed-capacity event ring only. The caller supplies a ceiling for these EE-owned allocations; create refuses insufficient budgets, and runtime does not grow the ring. The memory ceiling does not include platform, JVM, OS or GPU allocations. Only the creating owner thread may call or destroy the handle. Destroy is explicitly checked and fails while active without releasing ownership. The app must serialize destruction against all possible callers; atomic admission does not make freed pointers safe.

## Lifecycle and failure semantics

CREATED -> READY by prepare, READY -> ACTIVE only with surface, ACTIVE <-> SUSPENDED via suspend/resume. Surface loss or replacement suspends ACTIVE and cancels any open frame; resume requires a surface. Any state -> STOPPED via stop, STOPPED -> READY via prepare. READY/ACTIVE/SUSPENDED -> FAULTED via report_fault, FAULTED -> READY by recover with the previous surface invalidated. Only CREATED or STOPPED may be destroyed. Stop/fault/surface loss abort and count an unfinished frame, clear queued events, and never pretend to cancel external GPU commands. No background retries, hidden timers, implicit restart or GPU force-release. Future external callback timeout/fence handling needs separate implementation and qualification.

## Threading and input model

Each EE handle is confined to its creator thread. Per-instance atomic gate rejects concurrent/reentrant access without a blocking mutex. Every operation, including snapshot, must originate from owner. App render/backend threads and cross-thread input producers must marshal immutable messages to owner via app-provided dispatch; EE's bounded ring is NOT multi-producer. EE adds no worker, scheduler, daemon, polling or telemetry. Host supplies timestamps from a monotonic clock; EE never reads OS time for lifecycle decisions. Events carry surface generation and monotonic input timestamps; full queue returns PLF_QUEUE_FULL and never silently overwrites input.

## Performance and acceptance policy

The event ring is fixed at 1..4096 records, allocated on create. Steady-state begin_frame/end_frame and push_event/pop_event must execute without C++ heap allocation and with bounded work. Snapshot exposes EE-owned bytes versus caller budget, frame started/completed/aborted totals, deadline misses, last and maximum observed frame duration, queue depth and rejection totals. frame_budget_ns is supplied by host, 0 disables deadline accounting; no arbitrary device FPS claim. Instrument 100000 frame+input cycles in C++ test for zero observed operator new/new[] operations, fixed allocation footprint and accurate counters. A host timing sample (ns per operation sequence) is diagnostic, NOT device FPS, GPU time, energy, or a p95/p99 latency acceptance claim. Later rendered EE stage must collect real P50/P95/P99 frame pacing, memory and GPU measurements and set empirically justified targets for 30/60/90/120 FPS. Correctness and non-root behavior precede performance claims.

## Gate and exclusions

Run compiled C99 ABI/Platform integration and C++ thread/soak tests, all affected CTest, dependency guard, repository fact consistency, applicable GCC/Clang/sanitizers, and inspect run logs. Physical Android acceptance is separate (DEVICE NOT TESTED unless physically tested). This milestone does not implement scene graph, graphics output, shader engine, audio, PIP, game launcher, APK or module distribution. The later full EE release must meet all feature and device gates before final APK.

## Verified engineering evidence (2026-12-05)

- GCC Release: all 40 registered native CTests passed, including C99 EE ABI and 100000-cycle stress.
- Clang 21 Debug ASan/UBSan: both EE native tests passed after correcting nothrow allocation-hook instrumentation in test code.
- Offline repository engineering-quality suite: 14/14 passed, dependency and source-derived ABI/CMake/PHD consistency: zero confirmed issues.
- CI: https://github.com/postlainmusic/postlain_launcher/actions/runs/47394531543
- Temporary EE qualification workflow definition deleted after completed PASS. Physical Android DEVICE NOT TESTED. No APK, graphics output or rendered EE was built by this contract milestone.

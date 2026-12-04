# ADR 0010 | Platform Runtime as a third, independent infrastructure library

Date: 2026-12-04
Status: portable v1 source qualified 2026-12-04 (full OS adapters pending).

## Decision
Add a third C++20 static library with a stable C99 ABI. It depends on Controller public C ABI (which links Foundation); neither existing Core may import Platform. Android NDK provides the first reference adapter. All OS capability and permission state is externally supplied, generation-tagged, fail-closed and checked against actual Controller state. Resource bridge only applies budgets within a Controller-owned Foundation context. An event gateway dispatches synchronously: no hidden queue, polling, daemon, system privileges or extra worker.

## Rationale
Keep mechanisms (Foundation), decisions (Controller), OS truth and translation (Platform) independently replaceable. Default idle runtime costs no independent Platform threads. Explicit backward-compatible ABI allows device adapters to evolve without rewriting products or the Core.

## Tradeoffs
- No Android application shell/JNI service currently delivers permission/thermal/GPU events. The native Android adapter reads only public NDK metadata; other capabilities require authorized host inputs.
- No full operating-system abstraction, cross-platform adapter parity, process isolation or 72-hour endurance guarantee. Static library portability is not production device support.
- No immutable guarantee over 15 years; enforce ABI policy and migration tests at every release.

## Qualification
C consumer, mock/NDK adapter, live capability revocation and resource budgets, fault and event soak tests; portable native compiler matrix, sanitizers, cross-compile and offline dependency intelligence. Record actual evidence in PLOG and remove temporary verification workflow after qualification.

## Qualification result
[CI #47288547084](https://github.com/postlainmusic/postlain_launcher/actions/runs/47288547084) 9/9 jobs PASS on `88d09c1`; native C/C++ regressions, sanitizers, Android/iOS ARM64 static cross-build and dependency checks. Physical device NOT TESTED. The target iOS minimum for existing Foundation atomic waiting is 14.0. This acceptance applies only to the portable v1 source milestone, not all 20 master-plan phases.

## Android Intelligence extension
The separately versioned Android intelligence C contract preserves Platform ABI 1.0. Public Vulkan physical-device driver identity, SDK-backed capability/permission snapshot and on-demand CPU/RAM/thermal/battery signals are now integrated with the one-shot KL7 v2 diagnostics. [CI #47291364567](https://github.com/postlainmusic/postlain_launcher/actions/runs/47291364567) passed 10/10 including Android ARM64 APK artifact production. Real-device v2 acceptance and broader 20-phase plan remain separate.

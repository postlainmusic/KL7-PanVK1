# ADR 0010 | Platform Runtime as a third, independent infrastructure library

Date: 2026-12-04
Status: implementation pending qualification.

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

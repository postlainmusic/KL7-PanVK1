# ADR 0007: Foundation ABI 1.2 reliability additions

Status: Implemented source contract; platform verification is credited only from executed tests.

## Compatibility and scope

Keep the exact ABI 1.0 and ABI 1.1 prefix, C99-compatible structs and signatures. `plf_get_api(1,0)` advertises the frozen 1.0 size and `plf_get_api(1,1)` the frozen 1.1 size; 1.2 appends 11 function pointers. Existing functions are not removed or renumbered. Two new error status values are appended.

## New generic mechanisms

- In-memory typed configuration: bool, int64 and finite double as explicit C scalar union. The same key has either string or typed value. Writes change the previous kind. No persistence, encryption or settings policy in Foundation.
- Versioned borrowed service registry: exact major and minimum minor compatible lookup issues a loan ID. Outstanding loans block unregister. Callers own service objects and must release loan IDs before destroying a service or context. Legacy unversioned lookup remains separate.
- Cooperative task handler: tracked task can inspect requested cancellation and return `PLF_CANCELLED`; pending work can be cancelled before execution. Legacy task callbacks are not force-interrupted.
- Synchronous events: quiescent unsubscribe waits for already-snapshotted event callbacks; self-wait in event callback is rejected. Structured logger quiescent clear waits for in-flight log handlers and rejects self-wait.
- No new workers, OS services, GPUs, network, telemetry, persistence or upward dependency.

## Important ownership limits

The context is opaque and callers serialize destruction against active API calls, external publishers and borrowed callbacks. Service loans prevent unregister but do not delete user-owned instances. If a user callback never returns, shutdown and quiescence can block. ABI 1.2 callbacks are borrowed and no callback can safely destroy the context.

## Qualification

Run frozen C99 ABI 1.0, ABI 1.1 tests and ABI 1.2 deterministic regression, SDK and Controller tests. Check Linux GCC/Clang, sanitizer, MSVC, AppleClang and Android ARM64 compile separately; compile is not device validation. Measure incremental/no-op compilation rather than assume speedups. Record real CI links and explicitly unresolved physical device and iOS coverage in PLOG.

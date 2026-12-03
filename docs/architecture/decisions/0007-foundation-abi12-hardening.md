# ADR 0007: Foundation ABI 1.2 reliability additions

Status: Accepted and qualified for the approved Foundation engineering scope, 2026-12-04. Physical-device validation is separate.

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

Verified: GitHub Actions [run #47190614922](https://github.com/postlainmusic/postlain_launcher/actions/runs/47190614922), source commit `b682ad8f454ba78d15f96267e0f40ff7c53228b6`, **9/9 jobs PASS**. Matrix: Linux GCC and Clang each 6/6 native CTests, repeated 15 times; Windows MSVC and macOS AppleClang native CTests; Android NDK ARM64 and iOS ARM64 *static cross-compilation*, without device execution; ASan/UBSan and TSan instrumented native CTests; offline dependency guard, repository intelligence and engineering unit tests. Previous failed test checks compared frozen ABI 1.1 against 1.2 size; fixed by checking the exact 1.1 prefix and separately verifying the 1.2 extension. Final CI runner no-op measurements: GCC 0.005419 seconds, Clang 0.006999 seconds. These are single observed samples, not a performance improvement claim.

Engineering acceptance: **100% within the current owner-approved core-only scope and qualification gates**. Device status: **DEVICE NOT TESTED** (explicitly excluded from engineering completion). No claim that the code was executed on iOS/Android devices or that ABI binaries from every platform were compared. No permanent CI workflow is retained.

# ADR 0006: Foundation Core ABI 1.1 and practical qualification

Status: Accepted source design 2026-12-04. Tests, CI, and device verification are separately reported.

## Rationale and migration

Preserve the exact legacy ABI 1.0 field order/signatures and append ABI 1.1 functions after `status_name`, without changing the ABI 1.0 prefix. `plf_get_api(1, 0)` returns a legacy-sized v1.0 view (`minor=0` and `struct_size` equal to the frozen prefix), preserving old clients that compare struct_size exactly. Modern consumers request 1.1 and verify `struct_size`. Both provider-owned views are immutable. Append status codes, never renumber existing codes. ABI upgrades beyond append-compatible changes require new major and a migration path. This is a source/layout policy, not a verified cross-platform binary compatibility claim.

## Execution and events

Tracked tasks gain monotonically increasing IDs, pending/running/done/error/cancelled state, result, wait, release, bounded 512-record storage and pending-only cancellation. The FIFO worker still allows only 256 queued tasks. Running callbacks cannot be forcibly interrupted. Extended tasks return `plf_status`; thrown C++ exceptions become `PLF_TASK_FAILED`. Legacy task exception outcomes can be observed through an installed structured logger, but cannot be queried by ID.

Typed events require an explicit schema registration per type, matching major, supported minor and exact payload size before forwarding synchronously through legacy event dispatch. Raw events remain intentionally supported. No binary schema generator or persistent event bus is implied.

Config remains in-memory binary-safe key/value, now with erase. Borrowed services are still caller-owned. Allocation remains malloc/free at default alignment and must use matching release. C++ SDK stays header-only.

## Concurrency, compatibility and security boundaries

The caller serializes context destruction against active APIs/callbacks and must keep user data alive through relevant callbacks; never destroy from callback/worker. A previously snapshotted event handler can run after unsubscribe. Task release and wait on the same ID must be externally serialized. Blocking user callbacks can block shutdown indefinitely; no forced interruption is offered. No implicit singleton, OS hooks, telemetry, networking, drivers, identity or product feature code is added.

## Verification gates

Compile and run C99 ABI, C++20 SDK and deterministic cancellation/failure/typed-event qualification tests on available host toolchains. Run dependent Controller CTests and offline tooling/dependency intelligence. GCC/Clang/sanitizer and Android/Windows/Apple builds are individually credited only if actually run; there are no GitHub Actions workflows in the current owner-approved tree. No device performance claim without evidence.

Future requirements for a worker pool, priorities, persisted configuration, custom alignment, deep typed schema compilation or automatic service lifetime management require real consumers/evidence and must respect the Foundation/Controller/Service ownership boundary.

## Compatibility repair and idle semantics (2026-12-04)

A separate compiled C99 `abi_legacy_test.c` intentionally uses the original ABI 1.0 declarations, not the new header. It checks the original exact struct size and calls through the legacy table. The worker keeps a task counted as in-flight until its structured error-log callback returns, so `task_wait_idle` also provides a barrier for logging associated with finished tasks. Extended `task_wait` reports handler completion; it does not on its own wait for the error-log callback. These source/test changes still require actual compilation and execution.

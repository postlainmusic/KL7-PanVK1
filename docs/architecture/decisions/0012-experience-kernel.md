# ADR 0012 | Experience Kernel ABI 1.1

Status: IMPLEMENTED for owner-approved Experience Kernel milestone, 2026-12-05.
Scope: independent postlain_experience static library, no change to Foundation,
Controller or Platform ABIs, no rendered product or automatic APK packaging.

## Binary contract and dependencies
ABI 1.1 appends function pointers after the complete frozen 1.0 table. New
records are C99 with struct_size, reserved zero fields, fixed-width scalar
types and no allocator/STL objects crossing the boundary. Existing clients
may still request ple_get_api(1,0), receiving a 1.1 provider with a compatible
1.0 prefix; new clients request (1,1). (1,2) is unsupported.

Graph is Experience -> Platform 1.0 -> Controller 1.6 -> Foundation 1.6.
EE never creates Platform, workers, backend threads, OS handles or GPU
contexts. All calls are owner-thread-confined and fail fast on concurrent
or reentrant admission. No hidden polling, I/O, network or telemetry.

## Frame lifecycle and shared timeline
Frame start validates state, surface lease, clock monotonicity, budget and
non-overlap. Frame end validates immutable token fields and host timestamp.
cancel_frame validates the same token, aborts without completing it. Forced
surface loss, fault and stop abort open frames and invalidate stale tokens.
The timeline uses *host-supplied monotonic nanoseconds* for both explicit
timeline_step and begin/end frame. It accumulates elapsed time separately
in ACTIVE, SUSPENDED and other (idle) states. The caller must submit a clock
step before lifecycle transitions to mark their precise time: a transition
with no timestamp applies to the latest admitted clock. The first step
anchors the clock (no guessed elapsed time). Clock regressions and duration
overflow fail without mutating state; unsupported physics/VSync are not
inferred. Per-session timeline resets on prepare; frame counters remain
process-instance counters. Frame and timeline logic never allocates.

## Experience state
Exactly 64 preallocated state slots. Key is nonzero uint64, value is int64,
revision is a global monotonically increasing uint64. state_put implements
create-only (expected=0), conditional revision write and unconditional write
(expected=UINT64_MAX). Unchanged values preserve revision; failed compare
and capacity exhaustion leave state untouched. remove requires matching
revision or unconditional request; no pointers or heap ownership cross ABI.
Fault retains state for explicit recovery, stop clears session state.
Revision is not reset across sessions and prevents stale-session CAS.

## Event routing
Up to 16 fixed rules, kind bitmask, optional exact code and unsigned
priority. Highest priority wins, equal priority goes to oldest route ID.
IDs never recycle even when table slots are reused. Each event has exactly
one delivery target (route 0 when no match). Existing push_event and
pop_event remain supported; pop_routed_event exposes route ID and monotonically
increasing event sequence. This is deterministic single-target routing,
NOT pub/sub broadcast or a cross-thread message bus. Producers are marshaled
by the host to the owner thread; no background dispatch.
Removal purges queued events aimed at revoked route, preserving FIFO of
other items. Queue growth, callbacks, event overwrites or implicit reroute
are prohibited. Input timestamps are independent producer-domain ordering,
not automatically synchronized with the shared frame timeline.

## Experience lifecycle
CREATED -> READY -> ACTIVE <-> SUSPENDED -> STOPPED; explicit FAULTED ->
READY recovery still requires a new surface lease. Revision tracks accepted
lifecycle transitions, session_generation increments per successful prepare.
Stop clears state/routes/queue and rejects stale route IDs; failure recovery
preserves state for reactivation when host reattaches. Surface generations
remain monotonic across sessions. App owns host/window/render queue and must
quiesce foreign GPU operations independently before native teardown.

## Runtime and testing criteria
All kernel state and route arrays are preallocated within ple_engine; input
ring is allocated once. Memory budget covers EE instance and ring, NOT GPU,
host, audio, Android app or module storage. state_put/get scan max 64 entries,
routing scans max 16, frame/timeline work is O(1), route_remove is O(capacity)
only on explicit removal. One dedicated C99 integration test, one edges
test and a 100000-cycle C++ soak validate real behavior and no observed
steady-state operator new/new[] calls. Also retain previous C99 ABI/lifecycle
and C++ stress consumers. Full GCC CTest, Clang ASan/UBSan, offline governance,
source-derived docs and dependency gates are mandatory before PASS.

Device frame pacing, audio sync, scene render, VSync, p50/p95/p99 graphics
metrics and release APK are future work; a host-soak timing is not device FPS.
Physical device qualification remains separately labeled DEVICE NOT TESTED.

## Verified qualification evidence (2026-12-05, Vietnam)

- GCC Release full native suite: **43/43 CTest PASS**, including five EE tests.
- Clang ASan/UBSan: **5/5 EE CTest PASS**, no sanitizer errors in the successful run.
- Engineering-quality tooling: **19/19 unittest PASS**; dependency direction and repository ABI/CMake/PHD consistency reported **0 issues**.
- Native stress: **100,000 frame/timeline/state/route cycles** verified with no observed C++ heap allocations in the instrumented hot loop. Host-only, not GPU/display FPS.
- GitHub Actions: https://github.com/postlainmusic/postlain_launcher/actions/runs/47400597083
- Physical device: **DEVICE NOT TESTED**. Rendered graphics: **NOT IMPLEMENTED** by this stage. APK: **NOT BUILT** for this stage. Existing permanent smart build pipeline remains distinct.

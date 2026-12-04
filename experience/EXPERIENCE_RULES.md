# Experience Engine component rules

The owner authorized Architecture & Contracts before full EE features.
Independent C++20 library with stable public C99 ABI 1.0.
EE owns only bounded lifecycle state, fixed input queue, frame tokens and counters.
It borrows a live Platform host and native surface, never controls the GPU or app.

- Dependency flow is EE -> Platform -> Controllers -> Foundation. No upward imports.
- Enforce owner-thread-only access and nonblocking per-instance admission.
- Application owns host, surface, native graphics synchronization, input producers,
  actual renderer and eventual APK. Host outlives the EE instance.
- No hidden worker, extra scheduler, telemetry, polling, network or privileges.
- Caller-provided budget bounds EE-owned creation allocations; frame/event hot
  paths must have no C++ heap allocations, and event queue cannot grow.
- Surface loss/fault must invalidate frame tokens and stale event generations.
- Future ABI additions are append-only, preserving C99 prefix and status codes.
- Never claim actual scene rendering, audio, GPU FPS, physical testing or APK here.

## Experience Kernel ABI 1.1 extension
- Keep the complete ABI 1.0 function table prefix and its existing behavior; append all new function pointers and data records, never rewrite callers.
- Shared timeline is advanced only by host-supplied monotonic nanoseconds (frames and explicit steps), with active/suspended/idle accumulation and reset only on a new prepared session.
- Experience state consists of at most 64 fixed records, revisioned compare-and-swap and explicit deletion; no process globals or persistent disk state.
- Event router supports up to 16 deterministic priority rules with optional code match, a single selected delivery target (route ID 0 fallback), bounded FIFO, and route removal purging pending addressed events.
- Frame cancellation validates original tokens and counts aborts; surface loss/fault invalidates outstanding tokens.
- Stop discards per-session state/rules; fault preserves state and routes until explicit recovery or stop. No hidden owner handoff, callback reentry, GPU fencing or timer threads.
- Kernel hot paths have fixed memory and no dynamic C++ allocation after initialization. Non-device CI, sanitizer and strict C99 compatibility tests must pass.

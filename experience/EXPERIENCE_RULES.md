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

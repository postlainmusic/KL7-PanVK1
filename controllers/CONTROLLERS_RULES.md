# Controllers local rules

Own portable control-plane decisions, lifecycle and static module orchestration. Never own render/input hot paths, privileged OS scheduling, product UI, persistence or device probing.

- Master uses Foundation solely through public C ABI; Foundation never imports Controller. One static C++20 Controller target, no specialist worker threads.
- Public operations use a nonblocking atomic admission gate: races fail with INVALID_STATE, not a blocking mutex. Registered counts remain atomic. Destruction, user pointer lifetime, and concurrent handle ownership require external coordination; callback reentrancy into mutations is rejected. Callback userdata remains borrowed throughout in-flight execution.
- Master may apply eligible bounded worker/queue policies to its Foundation context; Capability, Policy, Resource and recovery planner remain pure, externally triggered and allocation-free on simple paths.
- Never claim a native process sandbox, interrupt an arbitrary callback, grant OS permissions or force suspend user background services.
- Controller actions must be triggered by consumers or events. No hidden timers, periodic polling, telemetry or network.
- Preserve existing ABI 1.0 prefix and version checks. Device support is never inferred from bitmask without a truthful platform adapter.
- Run CTest, dependency guard, sanitizers and relevant cross-toolchain qualification when available. Missing tests are recorded as NOT RUN.

- Opt-in independent activation may use existing Foundation task workers only within the already-approved runtime budget; default activation remains deterministic and serial. The caller must guarantee parallel-safe callbacks and userdata for this API.

- Hot module unloading is synchronous and explicitly requested; preserve optional consumers, reject dangling required references, retain handles on cleanup failure, and never trigger an implicit global restart.

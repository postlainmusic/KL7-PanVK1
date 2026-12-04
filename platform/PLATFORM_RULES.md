# Platform Runtime rules

Platform Runtime is a C++20 static library with a C99-compatible, versioned C ABI.
It is the host's *transport and observation layer*, not a new Core or OS service.

- Foundation schedules; Controller decides; Platform translates truthful host/OS observations and forwards explicitly requested actions.
- Keep OS-specific work under adapters. No root, privilege escalation, undocumented device/driver knobs, network calls or telemetry upload.
- No implicit polling, background thread, JVM dependency, GPU driver hooks, global singletons or hot render/input interception.
- A platform API is never assumed supported by a hardware bit alone. Unknown, restricted and unavailable are distinct.
- All callbacks, userdata, observations and module descriptors are borrowed; owner serializes operations with checked destruction.
- ABI is append-only after its first qualified release. Maintain C99 layout, explicit struct sizes, monotonic generations, version negotiation and tests.
- Resource budgets affect only Controller-owned Foundation work; OS scheduling and hardware controls require separate authorized host adapter implementations.
- Retain the Platform host when Controller teardown fails. Never fake safe cancellation of arbitrary user callbacks.
- Test real C and C++ consumers, malformed adapter observations, permission revocation, repeat events, adapters, fault injection and soak.
- Modules depend on public ABI and contracts, never on a platform implementation detail.

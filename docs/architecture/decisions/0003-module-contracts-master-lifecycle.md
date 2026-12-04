# ADR 0003: Native module contracts and first hierarchical Controller

Status: Accepted initial technical implementation, 2026-12-03. PAMA remains the only architecture name.

## Need and context

Foundation is a working portable C++20 library with versioned C ABI, per-context registry, tasks and logging. The next Blueprint chapter 2/3 capability is a real controller that can orchestrate modules through explicit contracts, without creating UI, fake modules or a dispatcher on the graphics/input hot path.

## Architecture decision

- Add **one** C++20 static `postlain_controller` target linked to `postlain_foundation`, compiling Master and Lifecycle code together. Do not create shared binaries for each logical folder.
- Keep public module metadata and callback contract in `contracts/modules/postlain_module.h`. C99 layout, exact-major/minimum-minor dependency versions, required/optional relationships, device capability mask and synchronous initialize/start/stop/shutdown hooks. Stable ownership rules: ID and dependency strings are copied on register; user data/function pointers borrowed, must outlive Controller.
- Expose an opaque Master Controller handle with `plc_api_v1` C function table and major/minor negotiation. It constructs and owns a Foundation context and passes its borrowed handle to module callbacks.
- Implement a separate internal Lifecycle planner that validates every registered module and returns a deterministic topological order before any callback. Missing **required** dependencies, wrong version, unavailable capabilities and cycles reject activation. A missing/incompatible **optional** dependency is ignored; a present compatible optional dependency participates in ordering and cycle checks.
- Start dependencies before consumers; stop in reverse activation order. Failed initialize/start leads to best-effort shutdown of the failing module and rollback of successfully activated modules. Master drains Foundation queue during orderly shutdown.
- Operations are **single-thread/externally serialized**, not independently thread-safe. Callbacks may call the Foundation API but must not reenter Master mutations or destroy the Controller. In-process callbacks are not sandboxed or independent security boundaries.

## Scope and limits

This is the first Master + Lifecycle specialist pair, **not** completed capability, resource, update, security, recovery or policy Controllers. No dynamic loading, signed external packages, live patching, permission bypass, module isolation, encrypted storage, OS capability discovery, Android shell or Windows app. Capability bitmask is supplied by future platform adapter and is not auto-detected today. C ABI layout and cross-OS binaries require separate target testing before release.

## Validation and future work

GCC 14 C++20 Debug, Clang 17 Release, GCC AddressSanitizer+UndefinedBehaviorSanitizer Debug: configured and compiled Foundation + Controller with 3/3 CTest passes in each. Controller test is a real C consumer exercising registration, lifecycle order, duplicate IDs, required vs optional dependencies, compatible versions, cycles, missing capabilities, failed startup rollback and state queries. Dependency guard found 8 source files, 8 include edges, 0 detected violations. This does **not** verify Android/Windows binaries or actual app boot.

Future Controllers require ownership, concurrency/cancellation limits and platform capability sources to be developed and validated as real features arrive. Controller source stays one static target until measured build times justify separating it.

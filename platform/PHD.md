# Platform Runtime map

- `CMakeLists.txt`: independently compiled `postlain_platform_runtime` C++20 static library and 19 registered platform CTests covering host, ABI, adapters, integration, fault/soak and graphics/compute paths.
- `PLATFORM_RULES.md`: runtime security and ownership boundaries.
- `abi/`: stable C99 platform API, feature and event schema.
- `src/`: Platform Host, Controller integration, explicit event routing, budget bridge, metrics counters.
- `adapters/android/`: NDK device information, public Vulkan GPU query, one-shot telemetry and caller-owned Android capability observation adapter.
- `sdk/`: optional header-only C++ borrowing facade.
- `tests/`: C ABI, permission revocation, mock adapter failure and event-driven soak.
- `docs/`: architecture, limitations, qualification and future adapters.
- No Android app, JNI app shell, privileged service, permanent workflow or background thread.

- `active/`: portable, separately versioned on-demand workload observation and Android process sample implementation; no extra Runtime or background thread. Additional platform regression CTest.

- Deep Resource v1.3: portable explicit allocation ledger and I/O rate in active/, Android Vulkan transfer/fence/timestamp on demand, without Foundation/Controller rewrites.

- `ultimate/`: C99 orchestration and event-driven workload policy; no separate core/daemon; one additional native integration regression.

- One-shot Android cache I/O probe is opt-in under `active/`, with no stored files, service, external app storage access or battery-wasting repeated writes.

- Runtime orchestration ABI 1.2 adds measured callback timing and bounded managed scratch, while Android adapter adds an explicitly registered lifecycle/thermal/memory push bridge and public battery electrical estimate. Platform ABI 1.0, Foundation and Controller remain unchanged.

- GPU compute now has a separate Vulkan 1.0 shader dispatch path, actual storage-buffer checksum, optional time query and source-validated SPIR-V. This is NOT graphics rendering, GPU utilization/frequency or power control. Platform ABI 1.0 remains frozen.

- GPU graphics offscreen verification added independently of actual swapchain/surface; shader compute + raster paths use public Vulkan1.0 and do not register workers, root privileges or background monitoring.

- `adapters/host/`: real public host CPU/RAM device profile and conservative Platform adapter for Linux, Windows, macOS, Android and iOS toolchains; no fabricated OS permissions or GPU support. Desktop toolchains run native host regression, mobile remains cross-compiled/physical pending.
- `sdk/` now includes explicit non-owning Ultimate v1.2 convenience facade, tested alongside Platform Host.

- Ultimate failure accounting now consumes admitted epoch budget on callback failure and protects against repeated unlimited in-epoch retries. Failure totals remain separately reported.

- `ultimate/postlain_unified_coordinator.h/.cpp`: independently versioned integrated, caller-driven CPU/GPU/IO orchestration with thermal/energy/memory decisions, per-lane budget and fairness, measured callback feedback, and logical fault circuit recovery; builds inside existing `postlain_platform_runtime` static library without a fourth core. No authority to tune foreign apps, privileged clocks, or GPU frequencies.

- Host opt-in process boundary provides supervised trusted executable execution for Windows/Linux/macOS with explicit per-call timeout and coordinator fault recovery; Android/iOS app sandbox prevents unrestricted child exec, and callback crashes within a single process are not isolated. Security sandboxing of untrusted code is NOT implemented.

- Public Windows/Linux/macOS OS memory observations and Windows battery percentage feed explicit app-supplied resource policy; Android continues using real public Java SDK observation. Apple Mach page free+inactive is a public estimate, not application allocatable quota or OS memory pressure signal.

# POSTLAIN | Current repository context

Owner-approved scope: three Core infrastructure libraries plus separately compiled Experience Engine Architecture & Contracts, Experience Kernel, Adaptive Technology Bridge and owner-authorized source implementation for EE stages 04–12 (2026-12-05). Historical Launcher/product blueprints remain in Git history, not active instructions.

## Read first
1. `docs/rules/AGENT_RULES.md` and `docs/rules/PROJECT_RULES.md`.
2. Root `PHD.md`, then local `PHD.md` and `*_RULES.md` for the changed component.
3. Actual root/component `CMakeLists.txt`, the public C ABI/contract headers and relevant implementation before editing.
4. `platform/PHD.md`, `foundation/PHD.md`, `controllers/PHD.md`, `experience/PHD.md`, and ADRs 0011–0022 for current maps.

## Source-of-truth and verification
Foundation schedules; Controller decides; Platform Runtime bridges host/OS observations; EE owns a bounded Experience Kernel with shared host-monotonic timeline, revisioned state, deterministic routed input and lifecycle, borrowing Platform. The Technology Bridge above EE owns Vulkan/swapchain/presentation including RGBA8 staging, AAudio output and app-owned NativeActivity input. The Composition Runtime above Bridge implements bounded scene graph, layout/composition, input/focus, timeline animation, visual material tokens, procedural sound, haptic callbacks, adaptive quality, C++ SDK and evidence-based qualification snapshots. Dependencies flow EE -> Platform -> Controller -> Foundation via public interfaces. The module descriptor and header-only C++ SDK support these targets; they are not additional runtime cores.

The native targets and *registered* CTest counts below are derived from CMake, not observed test PASS results. Stages 04–12 have source implementations and integrated host + Android build qualification; full product-grade graphics/text/device-soak coverage remains unverified; Owner-authorized Peak improvement now adds an OPT-IN Vulkan 1.0 instanced graphics scene pipeline for supported flat/gradient rectangles (and real GPU timestamp queries), plus strict fallback to CPU for unsupported material/text content. The instanced Vulkan graphics path was physically measured in v11, with real GPU frame timestamps. Device-wide general compositor coverage is still unproven. Platform tests may be host, mock, cross-compile, or hardware-dependent; consult actual run evidence. Android adapter is first; do not claim unverified platforms, device behavior, GPU control, or CI execution.

Run `python3 tools/automation/repository_intelligence.py --repo . --all --json` after engineering changes. A nonzero exit means a documentation/source governance failure. `--sync-docs` explicitly refreshes generated facts/inventories but never rewrites human-authored descriptions. Check in synchronized documents with code. Also run applicable builds, CTest and ABI consumers, separately.

Protected archives: `assets/`, `feedback/`, `driver_build_only/`, `docs/guides/`, `VISION.md`. Owner explicitly authorized implementation of EE stages 04–12 without additional requested testing in this turn. KL7 v10 had 21.84 FPS active loop, CPU composition P95 59.25ms, 8 audio underruns. KL7 v11 physically established 59.528 FPS, Vulkan GPU P95 4.284307ms, composition P95 0.216846ms, 6 AAudio underflows, and abnormal input P95 1.426s. v12 fixes audio producer input-stage isolation and Visual dirty benchmark, builds all 46/46 CTests and Android arm64 successfully in run 47418445173; v12 physical metrics remain NOT TESTED. No end-user Launcher or production release APK is claimed; qualification API is instrumentation, not a completed physical benchmark.


<!-- POSTLAIN-FACTS:START -->
<!-- Generated from CMake and public ABI headers; not CI results. -->
- Active native libraries: `postlain_foundation`, `postlain_controller`, `postlain_platform_runtime`, `postlain_experience`, `postlain_technology_bridge`, `postlain_composition_runtime`
- Foundation ABI: 1.6
- Controller ABI: 1.6
- Module contract ABI: 1.1
- Platform ABI: 1.0
- Experience ABI: 1.1
- Technology Bridge ABI: 1.3
- Composition ABI: 1.1
- Foundation CTest registrations: 10
- Controllers CTest registrations: 9
- Platform CTest registrations: 19
- Experience CTest registrations: 8
- Total CTest registrations: 46
<!-- POSTLAIN-FACTS:END -->

# POSTLAIN | Current repository context

Owner-approved scope: three Core infrastructure libraries plus separately compiled Experience Engine Architecture & Contracts, Experience Kernel, Adaptive Technology Bridge and owner-authorized source implementation for EE stages 04–12 (2026-12-05). Historical Launcher/product blueprints remain in Git history, not active instructions.

## Read first
1. `docs/rules/AGENT_RULES.md` and `docs/rules/PROJECT_RULES.md`.
2. Root `PHD.md`, then local `PHD.md` and `*_RULES.md` for the changed component.
3. Actual root/component `CMakeLists.txt`, the public C ABI/contract headers and relevant implementation before editing.
4. `platform/PHD.md`, `foundation/PHD.md`, `controllers/PHD.md`, `experience/PHD.md`, and ADRs 0011–0022 for current maps.

## Source-of-truth and verification
Foundation schedules; Controller decides; Platform Runtime bridges host/OS observations; EE owns a bounded Experience Kernel with shared host-monotonic timeline, revisioned state, deterministic routed input and lifecycle, borrowing Platform. The Technology Bridge above EE owns Vulkan/swapchain/presentation including RGBA8 staging, AAudio output and app-owned NativeActivity input. The Composition Runtime above Bridge implements bounded scene graph, layout/composition, input/focus, timeline animation, visual material tokens, procedural sound, haptic callbacks, adaptive quality, C++ SDK and evidence-based qualification snapshots. Dependencies flow EE -> Platform -> Controller -> Foundation via public interfaces. The module descriptor and header-only C++ SDK support these targets; they are not additional runtime cores.

The native targets and *registered* CTest counts below are derived from CMake, not observed test PASS results. Stages 04–12 are SOURCE IMPLEMENTED with qualification evidence explicitly deferred; Owner-authorized Peak improvement now adds an OPT-IN Vulkan 1.0 instanced graphics scene pipeline for supported flat/gradient rectangles (and real GPU timestamp queries), plus strict fallback to CPU for unsupported material/text content. This is source code under CI cross-build verification, NOT yet a KL7 FPS result. Platform tests may be host, mock, cross-compile, or hardware-dependent; consult actual run evidence. Android adapter is first; do not claim unverified platforms, device behavior, GPU control, or CI execution.

Run `python3 tools/automation/repository_intelligence.py --repo . --all --json` after engineering changes. A nonzero exit means a documentation/source governance failure. `--sync-docs` explicitly refreshes generated facts/inventories but never rewrites human-authored descriptions. Check in synchronized documents with code. Also run applicable builds, CTest and ABI consumers, separately.

Protected archives: `assets/`, `feedback/`, `driver_build_only/`, `docs/guides/`, `VISION.md`. Owner explicitly authorized implementation of EE stages 04–12 without additional requested testing in this turn. KL7 v10 hardware diagnostic report established baseline 21.84 FPS loop at 640×360, 70.70 ms frame P95, 59.25 ms CPU composition P95 and 8 AAudio underruns; the new GPU path is not device-qualified. No end-user Launcher or production release APK is claimed; qualification API is instrumentation, not a completed physical benchmark.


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
- Experience CTest registrations: 7
- Total CTest registrations: 45
<!-- POSTLAIN-FACTS:END -->

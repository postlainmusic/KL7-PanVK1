# POSTLAIN | Project Rules

These are the project-wide boundaries. AI execution rules are defined only in [Agent Rules](AGENT_RULES.md). Local component rules apply to their own actual components.

## Owner-approved current scope (2026-12-04)
The repository retains **Foundation Core + Core Controllers + Platform Runtime** and now the owner-approved, independently compiled **Experience Engine Architecture & Contracts** and **Experience Kernel** and **Adaptive Technology Bridge** milestones (2026-12-05). This EE authorization covers a production-capable ABI, lifecycle/ownership/thread/frame/resource contracts, followed by a kernel with shared timeline, revisioned state, bounded event routing and experience-lifecycle management, including tests, documentation and build integration. The separately approved Adaptive Technology Bridge adds Android Vulkan WSI, native surface/swapchain/presentation, AAudio PCM output and NativeActivity input integration, without reinstating an app shell. The full EE scene/render/audio feature set and final APK are later milestones: finish and repair all EE development before APK packaging. Retired Launcher/Android/Windows app shells, identity, distribution and APK workflows are not automatically reinstated. No placeholder products or unapproved permanent/recurring workflows; temporary task-scoped verification workflows remain permitted. The owner explicitly approved one permanent smart build/test workflow named `build_apk.yml` on 2026-12-05: selective native compilation, qualified tests, cache-first operation and APK packaging only on manual request. Its current APK output is the existing KL7 diagnostic fixture, not a product Launcher release.

Keep the independently compiled C++20 static libraries `postlain_foundation`, `postlain_controller`, `postlain_platform_runtime`, and `postlain_experience`, plus independent `postlain_technology_bridge` target. Foundation owns general portable mechanisms; Controllers own module lifecycle, capability/policy/resource decisions and orchestration. Controllers depend only on Foundation's public C ABI and explicit module contracts. Foundation must never depend upward on Controllers. The SDK is a public convenience wrapper, not another runtime core. Platform Runtime depends on Controller's public C ABI; it must not be imported by Foundation or Controllers. EE depends on Platform public C ABI only; no Core depends upward on EE. Android adapter is first; other OS adapters require real implementation and qualification before support is claimed.

## Security, owner data and rollback
- No root/bypasses, game/save access, private data extraction, hidden network activity, unsigned installation or credentials in source.
- Do not touch `/storage/emulated/0/POSTLAIN_LAUNCHER/Games/`, user data, backup repositories, live Cloudflare resources or separately deployed websites as part of core work.
- Preserve user-owned `assets/` (including the metallic P at `assets/branding/appicon.png`), `feedback/`, `driver_build_only/`, `docs/guides/` and `VISION.md` unchanged. They are **protected archives**, not active core build inputs.
- Do not force-push or rewrite history. The pre-cleanup source remains reachable through commit `7b9d831871b740e8ac2c9b20d046837917df9ef4`.
- No fabricated build, ABI, performance, device or deployment claims. No arbitrary benchmarks/budgets without measurements.

## Engineering completion versus physical-device validation
- **100% complete** refers to delivery of all approved code/contracts and passing the applicable automated, host, CI and cross-toolchain acceptance checks. **Testing on physical devices is a separate post-development validation step and is not included in the 100% calculation.**
- A missing device test must never reduce engineering completion from 100% by itself, but must be reported independently as **DEVICE NOT TESTED** (or its actual result). Do not claim runtime/device support was demonstrated without evidence.
- Outstanding functionality, failed build/CI, incomplete automated qualification, or missing approved engineering deliverables still block a 100% claim.

## Repository governance
- Exactly two active project-wide rule sets: `PROJECT_RULES.md` and `AGENT_RULES.md`. Local `<COMPONENT_NAME>_RULES.md` applies only to an actual component.
- Read local rules before editing. Keep directory PHD maps accurate and root PLOG concise, dated in Vietnam local time.
- Use a single coherent, non-force commit directly on main when possible; validate actual impacted CMake/CTest code and offline tooling.
- The owner authorizes agents to create/run/retry/remove temporary, task-specific GitHub Actions workflows for builds, tests, benchmarks and verification **without asking each time**. Remove temporary workflow definitions after the work is validated; keep genuine CI run evidence. Creating a new **permanent or recurring** workflow (for example an APK build pipeline) still requires the owner's explicit prior approval.
- Every workflow must prioritize the fastest **correct** build: caches are preferred by default (dependencies, compilers, build outputs and Gradle where applicable), alongside incremental builds, reused toolchains and minimal duplicate jobs. Cache keys must be compatible with OS/toolchain/build configuration and must not mask stale or incompatible results. Prefer on-demand triggers for temporary workflows. No correctness/verification gate may be skipped merely to save build time.
- Never imply CI ran without actual workflow/job evidence.
- Historical ADRs and archived visual research may describe removed components but do not reauthorize recreating them.

Owner-approved EE Architecture & Contracts and Experience Kernel and Adaptive Technology Bridge supplement the three existing Cores. Full rendered EE, product shells and APK release remain out of scope for that individual milestone. The separately owner-approved permanent `build_apk.yml` CI workflow does not imply that those product features exist.

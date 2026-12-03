# POSTLAIN | Master Repository Architecture

**Architecture:** POSTLAIN Adaptive Modular Architecture (PAMA)  
**Status:** Approved target topology and engineering governance; **NOT implemented, benchmarked or build-validated**.  
**Authority:** [MASTER_BLUEPRINT.md](MASTER_BLUEPRINT.md) (chapters 1–30), [PROJECT_RULES.md](rules/PROJECT_RULES.md), [AGENT_RULES.md](rules/AGENT_RULES.md). In case of conflict, approved product/UX decisions in the Blueprint take precedence over this technical plan. “PAMA” is the permanent architecture name, not a version sequence.

## 1. Design contract

POSTLAIN is a native, installed experience platform *inside supported existing operating systems*, not a new OS. One shared C++20 Foundation and controlled C ABI support a hierarchical orchestration system, shared services, reusable experience technology, hybrid modules and native product shells. The engineering objective is **minimum justified complexity and measurable end-to-end speed**, not maximum folder count.

- A directory is an **ownership boundary**, not automatically a build target, plugin, shared object, process, package, separate repository or CI workflow.
- One canonical modular monorepo on `main`, with specialist driver research excluded from product dependency graphs.
- Foundation remains small and has no upward imports. The Master Controller coordinates life cycles and policy, not frame-by-frame rendering or raw input.
- Mandatory dependency contracts and compatibility negotiation; no circular imports; stable C ABI with controlled, documented major upgrades. Do not send C++ STL containers, exceptions, allocator ownership or platform-specific binary layouts across the stable ABI.
- Essential features are statically available; optional packages are selectively loaded or separately delivered **only where supported by OS/store policy**. Same-process modules are *not* sandboxed.
- Android first, Windows in the same validation programme, both required for the first commercial launch. macOS, iOS and Linux later; no Web/PWA product.
- Preserve official-only themes and original metallic P, consent-based integrations, offline-first operation, non-root compatibility and **Equal Experience, Adaptive Execution**.
- Build and performance benefits are hypotheses until measured across compile, link, package, sign, install and release stages.

## 2. Complete logical ownership map

The following is the **long-term logical taxonomy**, not instructions to create empty folders now. The tree deliberately lists some nested ownership areas without mandating independent binaries for them.

```text
postlain_launcher/
├── foundation/
│   ├── abi/                       # stable C ABI, ownership, compatibility
│   ├── memory/                    # allocators and lifetime mechanisms
│   ├── concurrency/               # primitives
│   ├── scheduler/                 # task execution, NOT policy
│   ├── events/                    # event transport
│   ├── service_registry/          # registration/discovery mechanism
│   ├── configuration/             # configuration primitives, NOT settings UX
│   ├── errors/
│   ├── logging/
│   ├── utilities/
│   └── tests/
├── controllers/
│   ├── master/                    # orchestration and policy arbitration
│   ├── boot/                      # readiness/boot/shutdown sequencing
│   ├── lifecycle/                 # module lifecycle and dependencies
│   ├── capability/                # device policy over measured capabilities
│   ├── activity/                  # concurrent workload policy
│   ├── resource/                  # allocation priorities, NOT scheduler
│   ├── policy/
│   ├── security/                  # policy, NOT cryptography implementation
│   ├── storage/                   # orchestration, NOT database engine
│   ├── update/                    # coordinated rollout and recovery
│   └── recovery/                  # bounded fault recovery/safe mode
├── contracts/
│   ├── abi/                       # high-level component ABI contracts;
│   │                             # foundation/abi owns low-level C boundary
│   ├── api/
│   ├── modules/
│   ├── services/
│   ├── platforms/
│   ├── events/
│   ├── schemas/
│   └── compatibility/
├── sdk/
│   ├── cpp/                       # public C++ facade over stable contracts
│   ├── module/                    # private module-author utilities
│   ├── platform/
│   ├── testing/
│   └── examples/                  # only when actually needed
├── services/
│   ├── data/
│   │   ├── database/
│   │   ├── storage/
│   │   ├── cache/
│   │   ├── migration/
│   │   └── indexing/
│   ├── identity/                  # optional account-backed identity;
│   │                             # local identity remains offline-first
│   ├── cryptography/
│   ├── networking/
│   ├── synchronization/
│   ├── intelligence/              # reusable safe adaptation mechanisms
│   ├── diagnostics/
│   ├── package_management/
│   └── entitlements/              # rights verification, not pricing decisions
├── experience/
│   ├── rendering/
│   │   ├── pipeline/
│   │   ├── compositor/
│   │   ├── resources/
│   │   └── backends/
│   ├── spatial/
│   ├── materials/
│   ├── lighting/
│   ├── motion/
│   ├── procedural/
│   ├── sonic/
│   ├── audiovisual/               # shared A/V event and timing vocabulary
│   ├── interaction/
│   ├── accessibility/
│   ├── adaptive_quality/
│   ├── design_system/
│   └── theme_engine/              # first-party official themes only
├── modules/
│   ├── essential/
│   │   ├── settings/              # authoritative setting registry + UX logic
│   │   ├── library/
│   │   ├── input/
│   │   ├── sessions/
│   │   ├── search/
│   │   ├── notifications/
│   │   ├── diagnostics/           # user/developer-facing diagnostics feature
│   │   └── localization/
│   ├── features/
│   │   ├── gaming/
│   │   ├── media/                 # Cinema + Music ONE entertainment capability
│   │   ├── fidelity/
│   │   ├── productivity/
│   │   ├── creator_intelligence/
│   │   ├── continuity/
│   │   ├── communication/
│   │   ├── graphics/
│   │   ├── performance/
│   │   ├── applications/
│   │   └── technology_center/
│   └── extensions/                # controlled integrations; no theme marketplace
├── products/
│   └── launcher/
│       ├── boot/
│       ├── home/
│       ├── navigation/
│       ├── spaces/
│       ├── universal_hub/
│       ├── discovery/
│       ├── recovery/
│       └── layouts/
│           ├── mobile/
│           ├── console/
│           ├── desktop/
│           └── big_screen/
├── platforms/
│   ├── android/
│   │   ├── app/
│   │   ├── jni/
│   │   └── adapters/
│   ├── windows/
│   │   ├── app/
│   │   └── adapters/
│   ├── macos/                     # later
│   ├── ios/                       # later
│   └── linux/                     # later
├── integrations/
│   ├── gaming/
│   ├── media/
│   ├── communication/
│   ├── productivity/
│   ├── hardware/
│   └── extensions/
├── assets/
│   ├── branding/                  # existing protected original metallic P
│   ├── design/                    # preserve original references
│   ├── themes/
│   │   ├── default/
│   │   ├── free/
│   │   └── signature/
│   ├── typography/
│   ├── localization/
│   ├── materials/
│   └── media/
├── build/
│   ├── cmake/
│   ├── toolchains/
│   ├── targets/
│   ├── dependency_graph/
│   ├── cache/
│   ├── artifacts/
│   ├── versioning/
│   └── packaging/
├── distribution/
│   ├── channels/
│   │   ├── stable/
│   │   ├── beta/
│   │   └── experimental/
│   ├── manifests/
│   ├── signing/                   # configs/references only; NEVER private keys
│   ├── compatibility/
│   ├── updates/
│   └── rollback/
├── tools/
│   ├── automation/
│   ├── codegen/
│   ├── dependency_analysis/
│   ├── diagnostics/
│   ├── profiling/
│   ├── validation/
│   └── release/
├── tests/
│   ├── contracts/
│   ├── integration/
│   ├── end_to_end/
│   ├── compatibility/
│   ├── performance/
│   ├── responsiveness/
│   ├── resource_efficiency/
│   ├── power_thermal/
│   ├── visual_fidelity/
│   ├── sonic_fidelity/
│   ├── reliability/
│   ├── security_privacy/
│   ├── usability/
│   ├── engineering_quality/
│   └── release_quality/
├── third_party/
│   ├── dependencies/
│   ├── patches/
│   └── licenses/
├── docs/
│   ├── MASTER_BLUEPRINT.md
│   ├── REPOSITORY_ARCHITECTURE.md
│   ├── architecture/
│   │   ├── decisions/
│   │   ├── dependencies/
│   │   └── traceability/
│   ├── specifications/
│   ├── roadmap/
│   ├── quality/
│   ├── compatibility/
│   ├── guides/                    # existing historical references preserved
│   └── rules/                     # exactly two active project-wide rule sets
├── diagnostics/                   # existing sanitized metadata retained
├── driver_build_only/             # existing GPU/driver research, NEVER launcher dep
├── feedback/                      # existing screenshots/videos preserved
├── .github/workflows/             # only if separately approved
├── README.md
├── VISION.md
├── PHD.md
└── PLOG.md
```

**Existing vs proposed:** Only pre-existing paths/files actually in Git are present; this document does not assert this tree exists. Existing `docs/guides/`, `assets/`, `diagnostics/`, `feedback/` and `driver_build_only/` remain unchanged. Do **not** generate dozens of empty folders, placeholder manifests, empty projects or local rule files for imaginary components. Each newly implemented component gets its own specific `<COMPONENT_NAME>_RULES.md` and `PHD.md`, following the repository rules.

## 3. Ownership and dependency policy

| Owner | Allowed responsibilities | Must not become |
|---|---|---|
| `foundation` | low-level C ABI, memory, execution primitives, typed transport, basic logging | product, OS adapter, module policy |
| `contracts` | versioned interface contracts, schema, compatibility rules | concrete service or product implementation |
| `sdk` | typed ergonomic developer facades over contracts | alternative source of truth |
| `controllers` | Master/specialist lifecycle, policies and safe orchestration | database, renderer, hot-path input routing |
| `services` | actual shared data/security/network/package/diagnostic mechanisms | competing product UI or super-controller |
| `experience` | reusable rendering, interaction, sonic, theme and accessibility technology | Launcher page composition or product navigation |
| `modules` | reusable feature logic and bounded user-facing capabilities | OS-specific privileged service without adapter |
| `products` | Launcher composition, Home, Hub, spaces, responsive layouts | reimplementations of shared services |
| `platforms` | native app shell, OS API implementations, application composition roots | cross-platform business logic |
| `integrations` | licensed/authorized third-party connectors | unauthorized hooks or external theme publisher |
| `assets` | first-party design and content | secrets or unlicensed proprietary material |
| `build/distribution/tools/tests` | engineering delivery, evidence and gates | hidden production runtime services |

**Allowed dependency direction (compile-time):** `foundation` imports no product code; `contracts` may depend on `foundation/abi`-level types only and must not import implementations; `sdk` depends on `contracts` and foundation APIs; `services`, `experience` and `modules` consume contracts/SDK and explicitly necessary lower-level capabilities. `controllers` consume contracts/SDK and orchestrate registered service/module capabilities via interfaces, without requiring direct dependency on every feature implementation. `products` compose capabilities through public interfaces. `platforms` implement contracts and assemble concrete dependencies at the app composition root. Integrations supply capability implementations behind interfaces. Dependencies between same-layer components are allowed **only** via declared acyclic contracts. Build targets must reject illegal upward imports and dependency cycles. Dependency-injection wiring is not the same as compile-time coupling.

**Canonical ownership examples:**
- `foundation/configuration` defines typed configuration primitives; `services/data` persists private/public values; `controllers/storage` coordinates policy, quotas and failure handling; `modules/essential/settings` owns the single authoritative setting registry and feature behaviors; Launcher renders its views.
- `foundation/scheduler` executes work; `controllers/resource` chooses priorities under security/user/adaptive policy precedence; actual platform scheduling privileges are constrained by `platforms/*/adapters`.
- `services/diagnostics` collects consented, sanitized signals; `modules/essential/diagnostics` presents diagnostic tools; `tools/diagnostics` is developer-only.
- `services/intelligence` houses reusable inference/adaptation mechanisms; `modules/features/creator_intelligence` owns optional creator-facing analysis; controllers retain policy authority, not invisible override power.
- `services/identity` handles optional account identity and secure local identity; `modules/features/continuity` uses authorized shared device/session protocols; `modules/features/communication` provides communication feature behavior.
- `experience/theme_engine` runs signed first-party themes, `assets/themes` holds authored packages, `distribution` handles protected delivery. No community theme SDK or theme marketplace.
- `modules/features/media` is one Cinema + Music product capability; `fidelity` supplies preserve-first transformations and reversible controls where rights permit.
- `integrations` may provide third-party adapters but must validate capabilities, API terms, licensing, consent and security; no universal external-game hooks.

**ABI and lifecycle:** choose explicit semantic version and compatibility negotiation per contract; require documented allocator/thread/ownership rules, cancellation, error codes, event ordering and platform capability gates before implementing any public binary interface. Registry enforces required vs optional dependencies and signed package checks. Stable in-process APIs are not a proof of process isolation.

## 4. Build, cache and independent versions

Build architecture is **dependency-driven**, not “one folder = one Gradle project/.so/workflow.” Default to a compact number of native CMake targets; introduce separate libraries, shared objects, Gradle boundaries or distributed packages only after change-frequency, symbol/ABI, build-time and OS-delivery evidence justify them.

1. Build DAG is explicit; identify compile, generated-code, link, package, signature, publish and device deployment steps separately.
2. A cache/artifact identity accounts for sources, generated inputs, compiler/toolchain, flags, ABI, contract hashes, linked dependencies and platform target. Cache reuse never bypasses invalidated inputs.
3. Changing Home UI should generally reuse unrelated Foundation/Gaming compilation, **but final app relink/repackage may still be required**. Changing a private Foundation implementation need not rebuild dependents if binary-compatible and link mode supports reuse; public header/ABI changes may fan out.
4. Component semantic versions advance only for changed component deliverables; product package version and deployment metadata remain distinct. Do not promise independently installable native components on OSes that prohibit it.
5. Measure warm/cold developer build, changed single module, ABI change, test stage, APK/Windows packaging/signing and end-to-end source-to-release duration. Compare to recorded baseline.
6. No workflow is authorized by this architecture approval. Future CI additions require separate permission and minimal long-lived workflows. Never bundle GPU driver experiments into Launcher APK builds.

## 5. Quality, governance, roadmap

**Quality gate mapping (Blueprint chapter 29):** tests/performance = 1; responsiveness = 2; resource_efficiency = 3; power_thermal = 4; visual_fidelity = 5; sonic_fidelity = 6; reliability = 7; compatibility = 8; security_privacy = 9; usability = 10; engineering_quality = 11; release_quality = 12. Include an independently verified Android + Windows integration matrix, creative art-direction checks and explicit fallbacks. Hardware-specific numeric limits remain unset until baseline measurement.

**Roadmap (Blueprint chapter 30):**
1. Blueprint/architecture traceability and governance (these documents).
2. Build/diagnostics baseline; workflow only after separate approval.
3. Minimal Foundation, stable ABI, C++20 SDK and unit tests.
4. Contracts and hierarchical controllers, service/lifecycle registration.
5. Experience Engine and approved design review.
6. Boot/readiness, Home, Library, Settings, official Default Theme, Android native app.
7. Gaming, Universal Hub, adaptive input/session/performance/graphics.
8. Unified Media and Fidelity.
9. Productivity, Continuity, optional Creator Intelligence and authored Signature Themes.
10. Android + Windows device/integration and qualitative validation.
11. Entitlements, controlled Alpha/Beta, release gates and signed product packages.
12. macOS/iOS/Linux expansion.

**Progressive implementation:** create only real roadmap-owned directories when their first code/content is needed. A new component includes actual sources/public interfaces as relevant, manifest/build definition when justified, local `PHD.md`, its named local rule file and appropriate tests. Keep root `PHD.md`, `docs/PHD.md` and `PLOG.md` synchronized with actual changes.

**Architecture change control:** no architecture “V2/V3” naming. Document narrow future decisions as ADRs including assumptions, rejected alternatives, dependency impact, migration and benchmark evidence. Distinguish an architecture goal, a committed change, a passing build, real device tests and commercial readiness.

**Decisions still open:** actual renderer backend/UI technology, concrete source target boundaries, ABI field layouts, first V1 acceptance inventory, support matrix, measurable budgets, licensing rights, price, entitlement contracts, release packaging constraints and OS-specific capability support. The logical tree does not silently approve those product decisions.

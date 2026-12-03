# POSTLAIN Repository Architecture
Status: planned directory topology, not implemented. Derived from MASTER_BLUEPRINT v1.1 chapters 1–30, especially roadmap chapter 30. Existing repository remains the canonical monorepo; this is an engineering default, not a decision to distribute all components together.

## Target tree
Only create implementation directories when their roadmap work begins. Names below are internal, not approved UI labels.

```
postlain_launcher/
  foundation/
    abi/                 # public C headers, version negotiation, ownership
    sdk/cpp/             # C++20 facade over C ABI
    src/
      memory/
      tasks/
      events/
      services/
      configuration/
      errors/
      logging/
    tests/               # ABI, ownership, concurrency, portability
  controllers/
    master/              # boot/shutdown, coordination
    lifecycle/           # registry, dependency graph, activation
    capability/          # device detection and capability policy
    resource/            # scheduling policy, activity priorities
    security/            # trust, permission policy
    storage/             # configuration and storage orchestration
    update/              # compatibility, rollout, rollback
    recovery/            # fault handling, bounded recovery
  contracts/
    modules/             # manifest schema, lifecycle and dependency contracts
    services/            # versioned service interfaces
    platforms/           # platform capability interfaces
    packages/            # package metadata and compatibility
  experience/
    rendering/           # renderer-neutral interfaces; backend TBD
    spatial/             # 2D/3D composition
    materials/
    lighting/
    motion/
    sonic/               # procedural sonic identity
    synchronization/     # shared AV timeline
    interaction/         # focus, input modality, navigation
    accessibility/
    adaptive_quality/
    design_system/       # protected visual DNA and tokens
    themes/              # official theme runtime and validation
  modules/
    essential/
      settings/
      library/
      input/
      sessions/
      search/
      notifications/
      diagnostics/
      language/
    features/
      gaming/            # game profiles, launch, hub, overlay capability
      media/             # cinema + music, local and authorized providers
      fidelity/          # preserve-first visual/audio processing
      productivity/
      creator_intelligence/
      continuity/
      communication/
      performance/
      graphics/
      applications/
      intelligence/
      identity/          # optional accounts, sharing and sync
      entitlements/
    extensions/          # controlled integrations; external SDK not approved
  products/
    launcher/
      boot/
      home/
      navigation/
      library/
      settings/
      universal_hub/
      spaces/            # presentation composition, not service implementation
      discovery/
      recovery/
  platforms/
    android/
      app/               # Kotlin shell, manifest, resources, packaging
      jni/
      adapters/          # OS services, storage, input, graphics, audio
    windows/
      app/
      adapters/
    macos/               # future
    ios/                 # future
    linux/               # future
  assets/
    branding/            # existing original P; preserve
    design/              # existing references; preserve
    themes/              # future official default/free/signature packages
    localization/
  build/
    cmake/
    toolchains/
    dependency_graph/
    packaging/
  tools/
    automation/
    diagnostics/
    release/
  tests/
    integration/
    compatibility/
    performance/
    experience/
    security/
    release/
  docs/
    MASTER_BLUEPRINT.md
    REPOSITORY_ARCHITECTURE.md
    architecture/        # ADRs as decisions arise
    guides/
    rules/
  driver_build_only/     # existing isolated KL7 research; never launcher dependency
  feedback/              # existing preserved evidence
  .github/workflows/     # future approved CI only
  PHD.md
  PLOG.md
```

## Component layout convention
Each real module owns manifest, public interface, private source, build metadata, and relevant tests; assets and platform-specific implementations only where necessary. Proposed paths: manifest.json, include/, src/, CMakeLists.txt, tests/, optional assets/ and adapters/. Each real directory receives a concise PHD.md when created; each real approved component receives its named COMPONENT_RULES.md. No empty implementation trees or premature rule files.

## Dependency and ABI boundaries
Foundation has no upward dependencies. Contracts must not import concrete implementations. Controllers and modules consume versioned contracts and foundation SDK; controller orchestrates but never mediates graphics/input hot paths. Experience consumes contracts and foundation, not launcher views. Product composition uses controller/services/experience interfaces. Platform adapters implement contracts and are wired at platform composition root; shared components never import OS-specific app shells. No cycles, explicit optional dependencies, ownership and allocator boundaries, no C++ STL/exceptions crossing C ABI. Same-process modules are not security isolation. Essential modules static; dynamic packages only where OS/store policy permits. Major ABI upgrades require compatibility and migration plan.

## Build and version strategy
One source tree does not imply one build target. Per OS/ABI Foundation binary, controller and module targets, explicit dependency DAG, cache keys including source/contract/toolchain/flags/dependency artifact identities. Reuse unchanged outputs; only changed deliverables receive new component versions. ABI changes invalidate affected consumers; APK assembly/signing may still be required. Measure end-to-end baseline before claims. No CI workflow is created by this plan. Android first, Windows in same validation program; commercial release jointly. No Web/PWA. Driver research stays outside build graph.

## Roadmap mapping
1. Blueprint lock and traceability: docs, ADRs, directory map.
2. CI and diagnostics baseline: build, tools, tests; approved workflows only.
3. Foundation: foundation/abi, sdk, src, unit tests.
4. Controllers: contracts, controllers, essential lifecycle integration.
5. Experience: experience/ and design validation.
6. Boot/Home/library/settings/default theme: products/launcher, essential modules, Android shell, assets.
7. Gaming/Universal Hub: gaming, performance, graphics, input and session integration.
8. Media: media and fidelity.
9. Productivity/Continuity/Creator Intelligence/Signature themes: corresponding modules and first-party assets.
10. Device/integration validation: Android + Windows adapters and quality tests.
11. Entitlements/commercial packaging/release: entitlement module, signed package pipeline, Alpha -> Private Beta -> Public Beta -> Quality Gate -> paid launch.
12. macOS, iOS, Linux expansion.

## Validation and unresolved decisions
Traceability covers blueprint chapters 1–12 (foundation, controllers, contracts, build, security, storage, performance, intelligence, quality, SDK), 13–18 (launcher, ecosystem, modules, integration, business), 19–24 (experience, interaction, design, brand, adaptation), 25–28 (spaces, flows, DNA, UX), 29 (cross-cutting tests), 30 (sequencing). Exact UI renderer, navigation, V1 acceptance matrix, numeric budgets, pricing, distribution and external integration rights remain open. No feature or performance is claimed implemented. Preserve original assets, feedback, research and existing rules.

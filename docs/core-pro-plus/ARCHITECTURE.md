# POSTLAIN CORE PRO+ · Foundation architecture

Status: stage A **in progress**. Platform-specific integrations must not be mistaken for completed cross-platform ports.

## Layering

1. Experience: HOME / LIBRARY / CINEMA / SYSTEM and future gaming/music/social modes. Owns layout and focus, not OS privilege.
2. Domain modules: multimedia, application catalog, session continuity, communication, content and updater. All heavy capabilities are lazy/opt-in.
3. Core contracts: supervisor, bounded event delivery, immutable capability registry, state/session contracts and recovery/security policy.
4. Platform adapter: Android framework APIs today; later Windows/Win32, Linux/Wayland, macOS/Swift/Metal and iOS native adapters. Shared logic should not import Android classes.
5. Optional cloud: signed updates, identity, notifications, sync and realtime. No network needed to boot.

## Delivered foundation contracts

- CoreProSupervisor: deterministic start/foreground/background/stop lifecycle, fault isolation of optional services, idempotence and immutable health snapshots. This is NOT a separate process manager.
- CoreProEventBus: synchronous in-process typed events, bounded 32-event diagnostic history, listener failure isolation; no network/IPC and no unbounded queue.
- CoreProCapabilities: immutable snapshots, UNKNOWN by default; no automatic permission granting.
- AndroidCapabilityProbe: read-only Android platform checks on resume, explicit restrictions for background Activity launch and privileged GPU control. Vulkan-advertised is NOT verified graphics runtime.
- AndroidCoreProBridge: Activity-lifecycle integration with no new background thread, dangerous permission or service. Other existing modules remain in place.

## Non-goals until later phases

Do not rewrite ConsoleHost, split native Mesa drivers, build a new global launcher, change UI assets or production signing key, implement cross-app Quick Resume, request root, or start Cloudflare paid services as part of foundation setup.

## API / security rules

- Capability status: AVAILABLE, REQUIRES_CONSENT, RESTRICTED, UNKNOWN; scoped explanation required.
- Version schema before persistence or cross-platform serialization; migration and rollback required.
- A platform adapter never claims a permission that the user/OS has not granted.
- No runtime download or execution of classes, DEX, SO or scripts. Cloudflare config remains signed *data only*.
- Service faults must not crash the launcher shell. Phase 04 must add a safe-mode and crash-loop strategy with real tests before production gate.
- No direct JNI or Android dependency from future pure core modules, no unmanaged background polling or infinite in-memory event logs.
- Preserve the precise approved metallic P identity and existing user feedback (#7).

## Acceptance

1. Independent Java contract tests pass for lifecycle, event failure isolation, bounded history and immutable capability snapshots.
2. Existing Android architecture checks pass and the existing native APK pipeline compiles.
3. TECNO KL7 physical launch, HOME role, content playback, foreground/background and OTA are independently tested and reported.
4. Production signing cannot be called secure while public dev key remains.

## Later architecture decision

Rust or C ABI extraction is conditional: first measure complexity, JNI crossing costs, FFI stability and whether shared code actually needs a portable native runtime. The current Java/C++ foundation avoids migration churn.

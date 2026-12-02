# GEN01 Phase 02 · Universal Architecture Contract Specification

## Delivered interfaces (actual Java source)

Source: `platform/core/src/main/java/com/postlain/platform/`, JDK 17, independent of Android SDK.

| Contract/API | Semantics | Boundary |
| --- | --- | --- |
| PlatformIdentity / PlatformHost | Host OS + device class and read-only capability probe | No OS permission request |
| Capability / CapabilityRegistry | AVAILABLE, REQUIRES_CONSENT, RESTRICTED, UNKNOWN; explicit source/reason, immutable snapshots | Probe exceptions revoke stale capability claims |
| UniversalRuntime | NEW → STARTED → FOREGROUND ↔ BACKGROUND → STOPPED | No implicit threads, root, HTTP or media initialization |
| RuntimeEvents | Synchronous typed events and bounded 32-item history | Failed optional listeners isolated |
| ModuleRegistry | Version 1 module ID + dependency DAG, deterministic order, lifecycle isolation | Failed prerequisites skip dependents |
| StateEnvelope / StateStore / StateMigrations | Immutable bounded payload, schema version, SHA-256, forward migration and downgrade rejection | Backend must handle durable atomic writes separately |
| PlatformPorts | Permissions, input, display, graphics, audio, media, storage, applications, network, updates, security, diagnostics, localization, theme | Host must signal unavailable explicitly; LINGUA and PRISM expose revision for adaptive UI refresh |
| CloudBoundary | Trusted HTTPS origin and payload distinction | Signed **data** is not an OS installer or permission to execute code |
| PlatformVersion | Contract schema constant, explicit incompatible-version rejection | Independent of APK versionCode |
| UniversalExperienceAdapters | Live ports to current PRISM and LINGUA runtimes | Uses existing code, no translation of user/game text |

## Dependency direction

```text
       Android Activity / Windows Host / future native hosts
                       |
                PlatformHost implementation
                       |
               platform/core (pure Java)
               /       |         \
  ModuleRegistry   State contracts  CapabilityRegistry
                       |
            optional Cloudflare API boundary

Existing Android :app → :modules:core → :platform-core
                                  → :modules:ui → :platform-core
          Other existing modules remain in place.
Mesa/PanVK native library is not part of :platform-core.
```

## Capability policy

1. Returning AVAILABLE requires a scoped, observed API/user-grant/mock result; POLICY cannot report AVAILABLE.
2. UNKNOWN is safer than claiming an unavailable or unverified feature.
3. Capability may require consent, no permission can be granted by the core.
4. Android adapter converts the existing CORE PRO+ read-only probe; no second platform probe or new user-facing permission.
5. On exceptions, the universal snapshot becomes empty, and readers get UNKNOWN.
6. A feature not in the snapshot is UNKNOWN even if the host OS is theoretically capable.

## Module failure policy

- Registration freezes after start.
- Cycle, missing dependency, duplicate module ID and self-dependency reject before starting module execution.
- Optional module startup exceptions are quarantined as FAILED; dependent modules become SKIPPED.
- Shutdown is reverse dependency order; observer failures never halt the host.
- Not a process-level sandbox, kernel privilege boundary or full game suspension/resume engine.

## State migration policy

StateEnvelope permits up to 512 KiB, clones byte arrays, carries namespace and integer schema version. A migration chain is forward-only, contiguous and all steps must be valid. Persistence is a separate adapter: mobile Room/SharedPreferences and Windows filesystem/SQLite are **not** replaced by this Phase 02 contract.

## Offline and Cloudflare policy

- Local lifecycle, capability observation, module DAG, LINGUA/PRISM snapshots and state logic have no Cloudflare dependency.
- Cloudflare LINGUA and Continuum currently deliver signed declarative data; APKs require OS install flow.
- No Remote DEX/SO/scripts, no remote execution, no extra Worker deploy, no secret exported to GitHub.
- Versioned API and signed payload tests remain required for each service before commercial use.

## Testing

`python3 ci/verify_universal_platform.py` compiles pure-Java contracts and live experience adapters with `javac --release 17` and executes deterministic mock tests. `POSTLAIN UNIVERSAL ARCHITECTURE` is permanent CI. Android APK is still verified by the existing cached `POSTLAIN BUILD` workflow, not a duplicate packager.

## Non-goals / Không thuộc Phase 02

- Full Windows/iOS binaries; Windows developer prototype is Phase 03.
- Mandatory rewrite to Rust/KMP, UI redesign, GPU driver replacement or native game porting.
- Production release signing rotation, pending KL7 device acceptance, and economic/licensing/legal signoff remain tracked independently.

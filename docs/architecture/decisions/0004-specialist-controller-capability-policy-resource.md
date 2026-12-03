# ADR 0004: First cross-cutting specialist decisions

Status: Implemented locally on Linux host; PAMA architecture remains unchanged. Date: 2026-12-03.

## Decision

Add three actual small specialists to existing `postlain_controller` static C++20 target, **not** separate processes, packages or shared libraries:

1. **Capability:** pure C99 function comparing a platform-provided available capability mask against module/workload requirements, returning missing bits. Lifecycle calls this rather than maintaining a duplicate mask check. No hardware probing occurs in this library.
2. **Policy:** deterministic consent/safety precedence: **safety veto > explicit user choice > adaptive choice > default**. Result reports which source determined the outcome. This is a narrow boolean policy, not a full permission system.
3. **Resource:** advisory workload eligibility and foreground/background priority derived from Capability and Policy. Returns the explicit keep-background hint unchanged, never kills/freezes user processes, reconfigures GPU, manipulates thermal limits or bypasses OS restrictions.

C structs are size-validated; exported functions keep plain C linkage and report Foundation statuses. Request fields are passed explicitly by the caller. Do not assume availability, permissions or operating-system capabilities without real native adapters.

## Architectural boundaries

- No change to Foundation ABI, Master ABI or module descriptor layout.
- One Controller static target remains; add three cpp translation units and one new CTest C consumer.
- Resource depends on Capability and Policy; Lifecycle depends on Capability; Master consumes Lifecycle. No circular imports, no runtime hot path through Master.
- No specialist directories without actual implementation; defer Security, Update, Storage, Recovery and further Controller families until their real consumers/contracts exist.

## Verification and limitations

Actual Linux local builds: GCC Debug, Clang Release and GCC AddressSanitizer/UndefinedBehaviorSanitizer Debug, each **4/4 CTest PASS** (two Foundation tests, prior Master integration test, new specialists C ABI test). PAMA dependency guard: 14 source files scanned, 16 recognized include edges, 0 reported issues. GCC Ninja no-op build: no work to do. These are local source/host results, **not GitHub CI, Android/Windows/device validation, performance improvements, or full build DAG verification**.

No OS adapters, hardware capability discovery, process scheduling, preference storage, digital signatures, or Android/Windows package yet. Future Experience Engine uses an actual platform capability provider, honors signed/permission boundaries, and proves behavior on devices.

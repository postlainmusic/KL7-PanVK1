# ADR 0020 | 10 Adaptive Experience Intelligence

Status: SOURCE IMPLEMENTED, NOT QUALIFIED, 2026-12-05.
Dependency context: Composition C99 ABI 1.0 -> Technology Bridge 1.1 -> Experience Kernel 1.1 -> Platform 1.0 -> Controller 1.6 -> Foundation 1.6.

## Implemented contract and behavior

Adaptive policy consumes frame CPU/GPU telemetry and normalized thermal/energy/power-save signals, applies hysteresis, chooses bounded quality levels and reduces procedural pixel work and motion scheduling under pressure. User preferences include FPS/quality profiles, reduced motion, contrast and sound/haptics.

## Ownership and capacity

Composition is owner-thread-bound, non-reentrant, uses caller-defined memory/node/motion/voice budgets, and borrows EE/Bridge handles. No Core ABI changes or privileged OS control. Native window and its lifecycle remain owned by application/Technology Bridge. Hot-path behavior may still need measured optimization; compiling a library is not proof of runtime efficiency.

## Verification boundary

Normalized pressure inputs must be supplied by host; no invented OS controls, thermal watt estimates, CPU/GPU overclock or unmeasured speedup claim.

No new test was requested or manually initiated for this nine-stage source delivery. Applicable GitHub Actions may still run under the pre-existing permanent workflow; only actual completed run evidence can be cited as PASS. Full integrated/device qualification and release APK remain outside the evidence supplied by this source commit.

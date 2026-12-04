# ADR 0022 | 12 Integrated Qualification

Status: SOURCE IMPLEMENTED, NOT QUALIFIED, 2026-12-05.
Dependency context: Composition C99 ABI 1.0 -> Technology Bridge 1.1 -> Experience Kernel 1.1 -> Platform 1.0 -> Controller 1.6 -> Foundation 1.6.

## Implemented contract and behavior

On-demand evidence report exposes measured host frame quantiles, optional GPU samples, CPU-owned memory/budget, audio output callbacks and underruns, normalized energy/thermal pressure, fault/recovery counters, surface/present state and runtime API minors. An explicit host-supplied gate policy distinguishes passed, failed and unmeasured requirements. Recovery requires a real EE fault counter increment plus newer surface generation observed between checkpoints.

## Ownership and capacity

Composition is owner-thread-bound, non-reentrant, uses caller-defined memory/node/motion/voice budgets, and borrows EE/Bridge handles. No Core ABI changes or privileged OS control. Native window and its lifecycle remain owned by application/Technology Bridge. Hot-path behavior may still need measured optimization; compiling a library is not proof of runtime efficiency.

## Verification boundary

The owner chose implementation-only delivery: no new qualification tests, device measurements, CPU/GPU stress benchmark or APK are claimed. Platform portability builds (Windows/macOS/iOS/Linux), actual driver FPS/pacing/energy and physical KL7 recovery remain unmeasured.

No new test was requested or manually initiated for this nine-stage source delivery. Applicable GitHub Actions may still run under the pre-existing permanent workflow; only actual completed run evidence can be cited as PASS. Full integrated/device qualification and release APK remain outside the evidence supplied by this source commit.

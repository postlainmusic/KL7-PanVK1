# ADR 0016 | 06 Interaction & Focus Engine

Status: SOURCE IMPLEMENTED, NOT QUALIFIED, 2026-12-05.
Dependency context: Composition C99 ABI 1.0 -> Technology Bridge 1.1 -> Experience Kernel 1.1 -> Platform 1.0 -> Controller 1.6 -> Foundation 1.6.

## Implemented contract and behavior

The runtime consumes EE routed input and can dispatch keys, gamepad navigation, directional focus, pointer hit testing, remap tables, activation/back and bounded action events. Accessibility semantics include named node roles, bounds, focusability and focus state. Input remains owner-thread only.

## Ownership and capacity

Composition is owner-thread-bound, non-reentrant, uses caller-defined memory/node/motion/voice budgets, and borrows EE/Bridge handles. No Core ABI changes or privileged OS control. Native window and its lifecycle remain owned by application/Technology Bridge. Hot-path behavior may still need measured optimization; compiling a library is not proof of runtime efficiency.

## Verification boundary

Not an Android AccessibilityService or global input capture. Pointer multi-touch/gestures and complete controller per-device profiles still require a product shell and additional input adapters; Android NDK bridge currently forwards primary pointer.

No new test was requested or manually initiated for this nine-stage source delivery. Applicable GitHub Actions may still run under the pre-existing permanent workflow; only actual completed run evidence can be cited as PASS. Full integrated/device qualification and release APK remain outside the evidence supplied by this source commit.

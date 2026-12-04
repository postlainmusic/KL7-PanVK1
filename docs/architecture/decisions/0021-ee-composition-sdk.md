# ADR 0021 | 11 Experience Composition SDK

Status: SOURCE IMPLEMENTED, NOT QUALIFIED, 2026-12-05.
Dependency context: Composition C99 ABI 1.0 -> Technology Bridge 1.1 -> Experience Kernel 1.1 -> Platform 1.0 -> Controller 1.6 -> Foundation 1.6.

## Implemented contract and behavior

C99 Composition 1.0 exposes all subsystem contracts; a header-only C++20 move-only Session supports button/card/label construction, rendering/presentation and retrieving action events. SDK exports accessibility node semantics for host integration and theme token IDs. Legacy Experience ABI 1.1 and Bridge ABI 1.0 table prefixes are retained by append-only Bridge 1.1.

## Ownership and capacity

Composition is owner-thread-bound, non-reentrant, uses caller-defined memory/node/motion/voice budgets, and borrows EE/Bridge handles. No Core ABI changes or privileged OS control. Native window and its lifecycle remain owned by application/Technology Bridge. Hot-path behavior may still need measured optimization; compiling a library is not proof of runtime efficiency.

## Verification boundary

No product shell, Android AccessibilityNodeProvider, image decoder, persistent settings or packaged app yet. The SDK exposes composition building blocks, not an independently distributed UI toolkit APK.

No new test was requested or manually initiated for this nine-stage source delivery. Applicable GitHub Actions may still run under the pre-existing permanent workflow; only actual completed run evidence can be cited as PASS. Full integrated/device qualification and release APK remain outside the evidence supplied by this source commit.

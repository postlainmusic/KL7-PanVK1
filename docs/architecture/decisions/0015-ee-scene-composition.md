# ADR 0015 | 05 Scene & Composition Engine

Status: SOURCE IMPLEMENTED, NOT QUALIFIED, 2026-12-05.
Dependency context: Composition C99 ABI 1.0 -> Technology Bridge 1.1 -> Experience Kernel 1.1 -> Platform 1.0 -> Controller 1.6 -> Foundation 1.6.

## Implemented contract and behavior

The bounded graph supports generation handles, parent/child hierarchy, cycle rejection, cascading removal, relative spatial layout, inherited opacity, clipping, visibility, z ordering, material/texture binding and copied resource ownership. Rendering uses fixed node/order arrays and preserves ordered alpha blend composition.

## Ownership and capacity

Composition is owner-thread-bound, non-reentrant, uses caller-defined memory/node/motion/voice budgets, and borrows EE/Bridge handles. No Core ABI changes or privileged OS control. Native window and its lifecycle remain owned by application/Technology Bridge. Hot-path behavior may still need measured optimization; compiling a library is not proof of runtime efficiency.

## Verification boundary

No arbitrary 3D scene, complex text shaping, image decoding or video compositor; bitmap font atlas and RGBA textures are supplied by the product. Android window/system composition stays app-owned.

No new test was requested or manually initiated for this nine-stage source delivery. Applicable GitHub Actions may still run under the pre-existing permanent workflow; only actual completed run evidence can be cited as PASS. Full integrated/device qualification and release APK remain outside the evidence supplied by this source commit.

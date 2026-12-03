# ADR 0006: Portable Experience Engine reference core

Status: Accepted, initial host implementation; December 3, 2026. PAMA remains the long-term architecture, not a new version.

## Context

The Blueprint approves an original, premium experience with adaptive execution but **does not approve a concrete UI renderer/backend** or release visual-quality acceptance. The repo contains Foundation, Contracts, Controllers and local engineering diagnostics, but not native Android/Windows Launcher shells. A mocked console screen or premature Vulkan/DirectX selection would be misleading.

## Decision

Build one separately compiled C++20 `postlain_experience` static library, separate from Foundation and Controller binaries, with a version-negotiated C99 function table. This is a reusable **reference and contract** for future native renderers, not the shipping graphics backend.

Actual implemented capabilities:

- Frame-scoped copied quad commands, ascending signed layers and stable insertion order within a layer; visitor callback emits borrowed commands for future renderer consumers.
- CPU reference RGBA8 output into caller-provided buffers. It validates stride/capacity, clips rectangles, uses horizontal 2-color gradients and simple straight-alpha compositing over an opaque background.
- Stateless linear, smoothstep and ease-out cubic interpolation with finite input validation and progress clamping.
- Stateless focus window calculation that scrolls only when selected item leaves the visible range. This matches an approved interaction *primitive* without designing product screens or physical controller mapping.

The API owns an opaque frame, not platform resources. The caller serializes frame operations and must not destroy a frame from inside its visitor. Mutating the frame during a visitor is rejected. Cross-platform ABI alignment and actual SDK/OS deployment must be validated per target.

## Boundaries and rejected alternatives

- No Android surface/Vulkan/OpenGL ES, no Windows DirectX, no GPU driver, OS window/shell, input scanning, audio playback, shader, HDR/color management, font/text rendering, texture decoding, parallax, theme protection, final layout or production compositor.
- Software raster is a correctness reference, **not** a performant production renderer. Simple color interpolation is not linear-light or HDR; no performance or visual fidelity claim.
- Rendering command stream is not the Master Controller's hot path. No module callbacks or Controller dependency is introduced.
- One binary target for rendering/motion/interaction mechanisms; do not build one library per logical directory without measured benefit.
- No new workflow, official artwork changes, fake APK or external dependencies.

## Verification

Local CMake Ninja Linux: GCC Debug, Clang Release, GCC AddressSanitizer/UndefinedBehaviorSanitizer Debug each compile and pass **5/5 CTest tests**, including the new compiled C Experience test and four unchanged native Foundation/Controller tests. The new test covers ABI version negotiation, buffer boundaries, pixel colors, clipping, gradient, alpha, draw-order stability, callback error behavior, motion and focus behavior. Repeated Ninja build reports no work. PAMA dependency guard: **20 source files, 22 recognized include edges, 0 detected issues** within the guard's documented scope. The exact new source and test blobs were compared byte-for-byte by Git SHA with the tested local files.

GitHub Actions: NOT RUN, no workflow authorized. No Android/Windows compile, device test, 60/120 FPS benchmark, power/thermal or product screenshot acceptance. Future work must select lawful native platform adapters, implement actual Launcher boot/Home/Library/Settings against the experience contract, and perform art direction/device quality gates before making user-visible claims.

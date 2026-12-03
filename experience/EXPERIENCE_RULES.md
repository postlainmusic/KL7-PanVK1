# Experience Engine component rules

Owns reusable, portable rendering-command, motion and focus primitives. No product layouts, brand redesign, platform permissions, theme-marketplace behavior or third-party GPU/game hooks.

- Public contract is a versioned C99-compatible API table in `postlain_experience.h`. C++ types/exceptions never cross the ABI.
- Keep the native target independent from Foundation implementation and Controllers. Foundation C ABI status definitions may be used without linking Foundation.
- Callers supply all geometry, colors, timings, focus indices, and output buffers. No hidden global state, network, font decoding, OS capture, audio playback, or GPU detection.
- CPU RGBA rasterizer is a deterministic **reference/testing fallback**, not a shipped Android/Windows GPU compositor or proof of FPS/visual fidelity.
- Frame operations are single-threaded; visitor callbacks are borrowed and must not mutate/destroy the frame. Caller owns all output memory.
- Rendering backend, art direction, HDR, theme signing and input adapters require separate design/integration and actual device validation.

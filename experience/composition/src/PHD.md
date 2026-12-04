# Composition runtime modules

- runtime.cpp: native C function table, single-owner thread admission, strict resource ownership and allocated memory ceiling.
- composition_internal.hpp: bounded scene/motion/voice records, counters, typed handles, internal subsystem contracts.
- gpu_scene.cpp: opt-in zero-CPU-raster Vulkan scene buffer synthesis, strict material equivalence and fallback selection.
- renderer.cpp: deterministic ordered render passes, RGBA8 software compositing, material batches, UTF-8 codepoint-aware bitmap text atlas with graceful missing-glyph fallback, focus overlay and real Vulkan image presentation call.
- scene.cpp: generation-indexed scene hierarchy, cycle prevention, clipping, button label persistence, texture/font copies and style registry.
- interaction.cpp: D-pad/gamepad/touch focus and remapping, owner-thread EE event draining, bounded activation/back actions.
- motion.cpp: linear/cubic/spring motion using active timeline, interruptible tracks, suspension and reduced-motion policy.
- visual.cpp: chromatic grading, exposure, contrast, saturation and procedural grain.
- sonic.cpp: bounded procedural PCM16 stereo voices, frame-accurate PCM sample-cursor scheduling despite producer wake jitter, AAudio bridge submission and host-owned haptic callbacks.
- adaptive.cpp: profile preferences, observed frame-budget, thermal/energy-aware hysteresis and reduced motion.
- sdk.cpp: reusable button/card/label components and accessibility semantics descriptors for platform adapters.
- qualification.cpp: p50/p95/p99 snapshots, owned bytes, audio underruns, fault/recovery evidence, ABI and explicit measured/unmeasured gates.

<!-- POSTLAIN-INVENTORY:START -->
<!-- Generated file/directory names only; descriptions above are human-authored. -->
- `adaptive.cpp`
- `composition_internal.hpp`
- `gpu_scene.cpp`
- `interaction.cpp`
- `motion.cpp`
- `qualification.cpp`
- `renderer.cpp`
- `runtime.cpp`
- `scene.cpp`
- `sdk.cpp`
- `sonic.cpp`
- `visual.cpp`
<!-- POSTLAIN-INVENTORY:END -->

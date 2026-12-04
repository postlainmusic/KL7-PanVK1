# POSTLAIN Composition Runtime local engineering rules

This native C++20 target implements owner-approved EE stages 04–12.
Every API call is single-owner-thread and fail-fast on concurrent/reentrant
access. Inputs and output pointers are borrowed exactly as in public C99 ABI.

1. Dependencies flow product -> Composition -> Technology Bridge -> Experience
   -> Platform -> Controller -> Foundation; all lower layers remain independent.
   Do not add upward imports or modify protected owner assets/archives.
2. App owns prepared ple_engine and attached plt_bridge; both must outlive
   pxc_runtime. Device window, Android Activity, audio route, actual vibrator,
   gamepad input queue and permission/policy remain app responsibilities.
3. Scene graph uses generation handles, explicit parent lifetime and bounded
   nodes. Engine owns copied textures, alpha font atlas, framebuffer, motion
   and voice state. Enforce memory budgets before allocation/commit.
4. Render graph order and alpha compositing must be deterministic. This version
   composes pixels on CPU and submits RGBA8 via Vulkan transfer; SPIR-V cache
   stores VkShaderModules but is NOT evidence of shader-driven GPU scene draws.
5. Event routing consumes owner-thread EE events, remaps controller codes,
   maintains bounded action queue; deliver actions explicitly to host, never
   inject into foreign apps or hide input listeners.
6. Motion advances on EE active timeline only, freezes when suspended, and
   supports interruptions. Reduced-motion preferences take precedence.
7. Font pixels and photo textures are caller-supplied; no proprietary font,
   protected logo or placeholder asset is imported implicitly.
8. Sonic mix is deterministic PCM16 stereo generation; AAudio device output
   requires host-opened matching stereo stream. Haptic output is host callback,
   not a claim of device vibration.
9. Adaptive uses measured frame budgets and caller-supplied normalized thermal,
   energy and pressure data; no invented watts, frame rates or root controls.
10. Qualification distinguishes passed, failed and unmeasured evidence gates.
    Source implementation is not build/test/device qualification. The owner
    explicitly waived a new test pass for this turn; do not assert tests ran.
11. Keep every directory PHD, ADR and source-derived ABI/CMake facts aligned.
    Do not create permanent workflows or release APKs without authorization.

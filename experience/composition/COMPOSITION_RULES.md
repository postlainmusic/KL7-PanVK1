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
4. Render graph order and alpha compositing must be deterministic. The opt-in GPU mode
   renders eligible rounded panels via a Vulkan 1.0 SPIR-V graphics pipeline
   and SSBO instancing. Text, texture, shadows and non-identity visual profile
   must use the complete CPU software fallback. Renderer never claims full
   GPU feature parity or GPU frame rates from CPU timing.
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
    Full EE native/ABI/Android verification is now required after final repair,
    and completed device checks must be distinguished from CI checks.
11. Keep every directory PHD, ADR and source-derived ABI/CMake facts aligned.
    Do not create permanent workflows or release APKs without authorization.

12. Peak qualification must differentiate static frame reuse, actively mutated scene, GPU-native WSI draws and CPU fallback. User hardware metrics are mandatory for KL7 FPS claims; no manufactured 60/90 FPS PASS.

13. Audio stream safety: copy ring segments without callback allocation, prime before opening real playback callbacks and use a monotonic PCM sample cursor. Never erase observed underflows or pretend silence is underrun-free playback; collect final results after callback shutdown. Input and Visual diagnostics must use active-workload measurement and never label stale event latency or cached visual frames as real responsiveness.

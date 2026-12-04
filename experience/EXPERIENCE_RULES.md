# Experience Engine component rules

The owner authorized Architecture & Contracts before full EE features.
Independent C++20 Experience Kernel with stable public C99 ABI 1.1; Technology Bridge ABI 1.3 and Composition Runtime ABI 1.1 are separately compiled.
EE owns only bounded lifecycle state, fixed input queue, frame tokens and counters.
It borrows a live Platform host and native surface, never controls the GPU or app.

- Dependency flow is EE -> Platform -> Controllers -> Foundation. No upward imports.
- Enforce owner-thread-only access and nonblocking per-instance admission.
- Application owns host, surface, native graphics synchronization, input producers,
  actual renderer and eventual APK. Host outlives the EE instance.
- No hidden worker, extra scheduler, telemetry, polling, network or privileges.
- Caller-provided budget bounds EE-owned creation allocations; frame/event hot
  paths must have no C++ heap allocations, and event queue cannot grow.
- Surface loss/fault must invalidate frame tokens and stale event generations.
- Future ABI additions are append-only, preserving C99 prefix and status codes.
- Source implementation and physical-device acceptance are distinct. Do not claim actual GPU shader-based scene draw, device FPS, physical testing or release APK without evidence.

## Experience Kernel ABI 1.1 extension
- Keep the complete ABI 1.0 function table prefix and its existing behavior; append all new function pointers and data records, never rewrite callers.
- Shared timeline is advanced only by host-supplied monotonic nanoseconds (frames and explicit steps), with active/suspended/idle accumulation and reset only on a new prepared session.
- Experience state consists of at most 64 fixed records, revisioned compare-and-swap and explicit deletion; no process globals or persistent disk state.
- Event router supports up to 16 deterministic priority rules with optional code match, a single selected delivery target (route ID 0 fallback), bounded FIFO, and route removal purging pending addressed events.
- Frame cancellation validates original tokens and counts aborts; surface loss/fault invalidates outstanding tokens.
- Stop discards per-session state/rules; fault preserves state and routes until explicit recovery or stop. No hidden owner handoff, callback reentry, GPU fencing or timer threads.
- Kernel hot paths have fixed memory and no dynamic C++ allocation after initialization. Non-device CI, sanitizer and strict C99 compatibility tests must pass.

## Adaptive Technology Bridge (owner authorized 2026-12-05)
- Bridge is a separate library target, depends on Experience's C ABI, never reverse-imported by the Core.
- Android native window belongs to app. Bridge acquires a reference only after a successful GPU setup, releases only after explicit detach; bridge cannot destroy an attached window silently.
- Device-driver behavior is real Vulkan WSI with explicit supported queue and format checks, swapchain image acquisition, barriers, queue submit and present. ABI 1.1 supports persistent RGBA8 staging uploads and bounded actual VkShaderModule cache; scene raster/composition is CPU-backed and uploaded via Vulkan. It is not a SPIR-V GPU graphics pipeline.
- Low latency tries MAILBOX when advertised; other policies use guaranteed FIFO, never force unsupported present modes.
- Audio uses an Android AAudio output stream with a bounded PCM16 SPSC ring and an OS-managed callback. No real-time malloc, locks or customer callbacks.
- Input is dispatched synchronously from app-owned AInputEvent on owner thread; no key capture, injected input or extra listener thread.
- Android backend is compiled only on Android NDK API 26+; desktop builds prove C ABI/ownership and explicitly return NOT_FOUND for hardware paths.
- No GLES/Vulkan1.3 claim, root, privileged driver toggles, clock control, transparent overlay, microphone capture, audio background service or APK product release.

## Composition Runtime 04–12 (explicit owner authorization, 2026-12-05)
- Independent postlain_composition_runtime links only public Bridge 1.1 and Experience Kernel 1.1; Core ABI stays unchanged. C++20 SDK is header-only.
- Bounded caller-provided nodes, animations, voices and memory. Fixed-size frame/event/action buffers. Explicit texture/font ownership; no hidden OS permissions or user file reads.
- Scene hierarchy is acyclic, generation-indexed and session-owned. Layout, clipping, visibility, z layering and focus navigation are deterministic; virtual component and accessibility semantics are host-consumed, not an Android AccessibilityService.
- Framegraph executes bounded CPU material passes; final RGBA8 framebuffer is uploaded through actual Android Vulkan WSI. Vulkan GPU graphics pipeline rendering is a future extension; never claim shader-driven GPU scene output solely from a shader module cache.
- Motion follows Experience shared active timeline and pauses during suspension. Input can be remapped and emits bounded actions.
- Visual identities use material gradients, alpha bitmap font atlas supplied by the app, color grading and procedural grain. No bundled proprietary font or owner branding asset is altered.
- Sonic generates and mixes actual PCM16 stereo frames and can feed real AAudio when the app has opened a matching stereo stream; host callback dispatches scheduled haptic requests without falsely claiming device vibration.
- Adaptive policies use *supplied* normalized thermal/energy signals and measured frame times. No hardware overclock, root scheduler control or fabricated thermal watts.
- Integrated qualification reports actual submitted evidence, distinguishes unmeasured gates, and does not claim tests ran when the owner chose implementation-only delivery.
- This authorization is stages 04–12 *source implementation*, not permission to create a product shell, modify protected archives, force CI workflows or publish an APK.

## Peak upgrade, 2026-12-05
- Real KL7 v10 measured CPU raster pressure is a performance regression baseline, not an acceptable render budget. Extend the Bridge API append-only; keep public ABI 1.0/1.1 function pointer prefixes stable.
- Bridge 1.3 permits Vulkan 1.0 instanced draw for semantically representable rectangles, material gradients/round corners/clipping with persistent GPU SSBO and query timestamps. Renderer must use real Vulkan graphics pipeline and correctly identify CPU fallback for unsupported text/images/shadows.
- No CPU raster benchmark can count as graphics shader GPU FPS. GPU queries report real driver timestamp or explicitly UNKNOWN.
- AAudio underruns remain observable after a stream stops; prime real SPSC queue before stream start.

## Final EE handoff qualification (2026-12-05)

The owner explicitly requested full-stack source repair. Combined host/native all-target, all-CTest, Android arm64 JNI/APK qualification is required and documented in `PLOG.md`. Dedicated v12 diagnostic is not the Launcher; its observed v11 input/audio failures remain real until remeasured. Only scene GPU rectangle primitives are hardware-validated, not full typography/shaders/HDR/visual effects on GPU.

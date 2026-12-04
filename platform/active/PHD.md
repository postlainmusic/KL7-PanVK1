# Platform Active Intelligence
- `postlain_active_intelligence.h`: C99-compatible versioned sample, observation and projection contract separate from Platform ABI 1.0.
- `postlain_active_intelligence.cpp`: zero-background-work deterministic process delta evaluation, Android public process CPU/procfs live RSS and optional procfs I/O samples, no guessed system pressure. No network or OS controls.
- Callers own samples and workload timing; metrics describe entire process, not isolated runtime. Missing counters stay unknown.

- v1.1: thermal-aware optional/interactive/critical workload admission via fresh Android severity + MemoryInfo.lowMemory and optional power-saver signal. Pure, fail-closed advisory function; actual caller must enforce at each work boundary.

- v1.2 thread CPU on-demand samples use CLOCK_THREAD_CPUTIME_ID independently from process CPU. C ABI v1.1 remains stable; explicit fresh (Android SDK) thermal/memory admission is still caller-enforced.

- v1.3 deep resource: `postlain_deep_intelligence.cpp` tracks caller-attributed POSTLAIN-owned byte events and public process I/O throughput; `postlain_gpu_probe.cpp` uses Vulkan 1.0 public instance/queue/4KiB buffer copy/fence and optional queue timestamp; no GPU utilization or voltage assumption.

- v1.4 adds `postlain_io_probe.cpp`: strictly opt-in Android app-private 64KiB cache write/read with integrity check and unlink. Wall times include page cache and cannot establish physical disk bandwidth, read/write saturation or energy.

- Vulkan v1.0 transfer now explicitly resets timestamp query pool before writes and uses HOST->TRANSFER and TRANSFER->HOST buffer barriers. Query reading is nonblocking after fence and unavailable timestamps stay unknown. Old KL7 v8 timestamp duration is not a fully spec-validated timing result; requalification on device is required.

- Active v1.5 native Vulkan 1.0 compute: `postlain_gpu_compute.cpp` loads validated embedded SPIR-V with shader/descriptor/pipeline, dispatches exactly 4 workgroups x 64 threads, verifies all 256 uint32 words via host-visible/coherent storage buffer and shader->host barrier, and optionally times via reset timestamp queries. Any driver failure remains unknown, no fake GPU load or FPS.
- `shaders/`: original GLSL and exact SPIR-V words with independent validation evidence. Physical KL7 compute shader execution is NOT TESTED until a new diagnostic report is supplied.

- Active v1.6 `postlain_gpu_render.cpp`: real Vulkan 1.0 graphics pipeline, raster full-screen triangle to 64x64 RGBA8 offscreen framebuffer, copy GPU image into host staging buffer, verify all 4096 pixel colors and fence. No surface, swapchain, FPS estimate or GPU load/frequency claim; KL7 DEVICE NOT TESTED.

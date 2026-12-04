# ADR 0014 | 04 Rendering Engine

Status: SOURCE IMPLEMENTED, NOT QUALIFIED, 2026-12-05.
Dependency context: Composition C99 ABI 1.0 -> Technology Bridge 1.1 -> Experience Kernel 1.1 -> Platform 1.0 -> Controller 1.6 -> Foundation 1.6.

## Implemented contract and behavior

Rendering uses persistent preallocated CPU framebuffer and an ordered clear/composite/focus framegraph. The Android Vulkan 1.1 Technology Bridge accepts borrowed RGBA8, keeps two coherent staging buffers, copies via vkCmdCopyBufferToImage, synchronizes acquired swapchain images and presents to the real surface. A bounded real VkShaderModule cache and VkPipelineCache object exist. Material batches are computed over consecutive render items without changing alpha order. Cooperative pacing declines early present requests rather than busy-waiting.

## Ownership and capacity

Composition is owner-thread-bound, non-reentrant, uses caller-defined memory/node/motion/voice budgets, and borrows EE/Bridge handles. No Core ABI changes or privileged OS control. Native window and its lifecycle remain owned by application/Technology Bridge. Hot-path behavior may still need measured optimization; compiling a library is not proof of runtime efficiency.

## Verification boundary

This is CPU-rasterized scene composition with a real GPU upload/present path. It is NOT a Vulkan vertex/fragment graphics pipeline or proof of hardware FPS. Driver support, correct transfer on KL7 and shader pipeline execution are unverified.

No new test was requested or manually initiated for this nine-stage source delivery. Applicable GitHub Actions may still run under the pre-existing permanent workflow; only actual completed run evidence can be cited as PASS. Full integrated/device qualification and release APK remain outside the evidence supplied by this source commit.

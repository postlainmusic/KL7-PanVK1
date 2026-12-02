# KL7 GPU device research, preserved for rebuild

Historical observations, NOT a new hardware probe.

- TECNO KL7, Android 14 (API 34), Helio G99 (MT6789), Mali-G57 MC2, 8 GB RAM, non-root.
- Vulkan vendor API 1.1.177, driver 32.1.0; previously observed GPU ID 0x90930010, kbase r54p1, UAPI 11.46, JM frontend.
- Swapchain WSI test PASS; 1000 frames: 8.445 ms average and 118.41 FPS; LOW scene 244.356 FPS (specific internal scene, not general gameplay).
- PanVK library dlopen PASS did not establish Vulkan driver selection.
- GTA V port showed Vulkan 1.3 dynamic-rendering requirement versus vendor Vulkan 1.1, swapchain error and SIGTRAP; no proven solution.

Preserved original files:
- [GPU roadmap](hardware/KL7-GPU-SYSTEM-ROOTLESS-ROADMAP.md)
- [Vulkan WSI port](vulkan/KL7-ANDROID-WSI-PORT.md)
- [Vulkan loader](vulkan/KL7-VULKAN-LOADER-PHASE2.md)
- [On-device runtime experiment](experiments/KL7-RUNTIME-TEST-2026-11-28.md)
- [PanVK kbase](kbase/panvk-kbase.md)
- Other kbase studies in kbase/; additional runtime experiments in experiments/.
- Device acceptance notes in ../../devices/TECNO-KL7/.
- Historical engineering reports in ../../../diagnostics/reports/engineering/.

Original phone data, including private logs, were not accessed or deleted by repository cleanup. No existing GPU driver source remains in the new working tree.

# POSTLAIN GPU, Game Runtime and Data Analyzer Rules

Status: targeted engineering specification, not proof GTA V can run.

## Current priority device
- TECNO KL7 / Spark 30 Pro, Android 14 (SDK 34), ARM64, non-root.
- Mali-G57 MC2, Valhall, expected GPU ID `0x90930010`, Mali JM kernel interface, UAPI reference r54p1. Detect the **actual device** and version-specific capabilities at runtime rather than assuming these values on every phone.
- Retain stock Vulkan fallback and unaffected banking/non-root operation.

## Driver qualification state machine
1. DETECTED: identify actual GPU, kernel interface, ABI and API level.
2. COMPATIBLE: match signed package target and implementable interfaces; reject mismatch.
3. INSTALLED: verify and place package safely; this does **not** prove activation.
4. LOADED: native loader/entry points open correctly; `dlopen` success is **not** rendering proof.
5. VERIFIED: actual Vulkan device/swapchain, textures, shaders, scene, endurance and relevant gameplay gates, with signed evidence and expiration.
6. ACTIVE: prove the intended driver is actually selected by the runtime, not merely inventoried.
7. FAILED/FALLBACK: structured reason; return to verified stock Android Vulkan without crashing.

Capture real rendered frames and measure avg/P95/P99 frame times, FPS, stability, memory and thermal behavior on device. Stock Vulkan microbenchmarks are not PanVK or GTA V FPS. Never invent GPU compatibility evidence.

## GAME RUNTIME
- POSTLAIN GAME RUNTIME is an engine/runtime owned by POSTLAIN, integrated in LIBRARY. External launchers, including NGLauncher, are **reference material only**. Do not make opening NGLauncher via intent the claimed engine.
- Initial game target is GTA V user-owned data, discovered via permissioned external folder selection and safe intelligent format scanning; future emulation systems stay separate.
- Support robust preflight, per-game settings with actual engine impact, gamepad support, rendering/input/audio/filesystem/runtime bridges, adaptive device defaults, optional granular manual controls, logs and runtime-level health checks.
- A “PLAY” button, a preflight handshake, a Vulkan probe, imported files or an intent handoff do **not** constitute gameplay execution. Show honest states, e.g. DATA_READY_EXECUTABLE_MISSING, until an actual executable path runs.
- Do not extract, redistribute, copy or reverse-engineer proprietary NGLauncher components without appropriate rights. Prefer public documentation, allowed observation and licensed open-source equivalents.
- Prioritize functioning first, then optimize performance; KL7-specific graphics and settings should prioritize usable FPS without falsely promising console/PC parity.

## DATA ANALYZER
- Allow indexed scan and incremental analysis of large user-selected folders (including datasets around 64 GB) without requiring full uploads or loading everything into RAM.
- Read format signatures, file tables, manifests, archives, game metadata and supported models/textures/shaders when a compatible lawful parser exists. Support resumable scans, bounds, progress, per-file errors and file integrity checks.
- Distinguish filename recognition / four-byte magic from deep format decoding, encrypted archives, runtime emulation and execution. Never claim completeness for unsupported/encrypted payloads.
- Do not mutate original game files. Store parsed indexes and logs separately and sanitize external inputs against traversal, decompression bombs and malicious formats.
- Diagnostics should explain what remains unavailable so the engine roadmap is evidence-driven.

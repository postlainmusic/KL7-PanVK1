# Android adapter
- `postlain_android_adapter.h`: caller-owned, generation-tagged Android capability observation state and C factory.
- `postlain_android_adapter.cpp`: Android NDK read-only API level, logical CPUs and physical memory; host-provided capability snapshot callback. On non-Android CI it yields a conservative Android identity with unknown numeric device fields.
- `ANDROID_ADAPTER_RULES.md`: platform-specific constraints.
- No simulated root or claimed GPU/thermal/permission access. Kotlin/Java host must supply authorized permission and OS observations.

- `postlain_android_intelligence.h/.cpp`: explicit public NDK Vulkan physical-device query and process CPU/system RAM counters; validated Java-backed Android battery/thermal/memory/display/permission observations; conservative capability and feedback mapping. No background polling or hardware control.

- Android Intelligence 1.1: OS-reported MemoryInfo.lowMemory/threshold and per-logical-CPU normalization; fail-closed on missing required memory provenance and one-shot quiescent observations. Raw occupied-memory fraction is never treated as system pressure.

# Public host adapter
- `postlain_host_adapter.h/.cpp`: one-shot, C99-compatible, supported-platform identity and logical CPU/physical RAM via Windows GetNativeSystemInfo/GlobalMemoryStatusEx, Darwin sysctl, Android/Linux sysconf. Does not infer OS permissions or Vulkan/GPU drivers. Returns an adapter whose capabilities callback is absent, so assessments are UNKNOWN until host observation is explicitly supplied.
- `HOST_ADAPTER_RULES.md`: no privileged controls, fabricated capabilities, asynchronous monitors or idle workers.

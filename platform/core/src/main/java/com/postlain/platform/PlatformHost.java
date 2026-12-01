package com.postlain.platform;
import java.util.Map;
/** Best-effort read-only host introspection. No implicit permission requests or network I/O. */
public interface PlatformHost {
  PlatformIdentity identity();
  Map<String,Capability> inspectCapabilities();
  /** Host-specific operation names never belong in shared core. */
  default Map<String,Capability> projectModuleCapabilities(Map<String,Capability> probes) {
    return java.util.Collections.emptyMap();
  }
}

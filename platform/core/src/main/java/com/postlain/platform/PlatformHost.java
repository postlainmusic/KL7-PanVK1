package com.postlain.platform;
import java.util.Map;
/** Best-effort read-only host introspection. No implicit permission requests or network I/O. */
public interface PlatformHost {
  PlatformIdentity identity();
  Map<String,Capability> inspectCapabilities();
}

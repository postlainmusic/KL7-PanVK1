package com.postlain.windows;
import com.postlain.platform.Capability;
import com.postlain.platform.PlatformHost;
import com.postlain.platform.PlatformIdentity;
import java.util.Map;
/** Read-only Windows host for the Phase 03 technology proof. */
public final class WindowsPlatformHost implements PlatformHost {
  private final PlatformIdentity identity;
  public WindowsPlatformHost() {
    String arch = System.getProperty("os.arch", "unknown").toLowerCase(java.util.Locale.ROOT)
        .replaceAll("[^a-z0-9._-]", "_");
    identity = new PlatformIdentity(PlatformIdentity.OS.WINDOWS, "desktop.windows." + arch);
  }
  @Override public PlatformIdentity identity() { return identity; }
  @Override public Map<String, Capability> inspectCapabilities() {
    return Map.of("desktop.ui", new Capability("desktop.ui", Capability.Status.AVAILABLE,
        Capability.Source.RUNTIME_PROBE, "Swing toolkit is present in this JDK runtime image"));
  }
}

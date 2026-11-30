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
    boolean canOpen = java.awt.Desktop.isDesktopSupported()
        && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.OPEN);
    Capability open = new Capability("desktop.open", canOpen ? Capability.Status.AVAILABLE : Capability.Status.RESTRICTED,
        Capability.Source.RUNTIME_PROBE, "Desktop OPEN action support on the current display");
    return Map.of("desktop.open", open, "desktop.ui", new Capability("desktop.ui", Capability.Status.AVAILABLE,
        Capability.Source.RUNTIME_PROBE, "Swing toolkit is present in this JDK runtime image"));
  }
}

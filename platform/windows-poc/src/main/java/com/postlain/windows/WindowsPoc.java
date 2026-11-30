package com.postlain.windows;
import com.postlain.platform.Capability;
import com.postlain.platform.PlatformIdentity;
import com.postlain.platform.PlatformVersion;
import com.postlain.platform.UniversalRuntime;
import java.awt.BorderLayout;
import java.awt.Font;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
/** Minimal desktop proof that boots the existing Java 17 Universal Core on Windows. */
public final class WindowsPoc {
  private WindowsPoc() {}
  public static void main(String[] args) throws Exception {
    long started = System.nanoTime();
    UniversalRuntime runtime = new UniversalRuntime(new WindowsPlatformHost());
    runtime.start();
    long initMs = (System.nanoTime() - started) / 1_000_000L;
    if (args.length == 2 && "--smoke-test".equals(args[0])) {
      Path report = Path.of(args[1]);
      if (runtime.identity().os() != PlatformIdentity.OS.WINDOWS
          || runtime.state() != UniversalRuntime.State.STARTED
          || !runtime.capabilities().get("desktop.ui").available()
          || PlatformVersion.CONTRACT_SCHEMA != 1) {
        runtime.stop();
        throw new IllegalStateException("Windows host smoke check failed");
      }
      String result = String.join("\n", "POSTLAIN_WINDOWS_POC=PASS",
          "platform=" + runtime.identity().platformKey(),
          "device_class=" + runtime.identity().deviceClass(),
          "runtime_state=" + runtime.state(),
          "contract_schema=" + PlatformVersion.CONTRACT_SCHEMA,
          "runtime_init_ms=" + initMs,
          "java_version=" + System.getProperty("java.version"),
          "os_arch=" + System.getProperty("os.arch"), "");
      Files.writeString(report, result, StandardCharsets.UTF_8);
      runtime.stop();
      return;
    }
    Path closeReport = args.length == 2 && "--verify-window-close".equals(args[0])
        ? Path.of(args[1]) : null;
    SwingUtilities.invokeLater(() -> showWindow(runtime, initMs, closeReport));
  }
  private static void showWindow(UniversalRuntime runtime, long initMs, Path closeReport) {
    runtime.foreground();
    Capability ui = runtime.capabilities().get("desktop.ui");
    JLabel title = new JLabel("POSTLAIN PLATFORM · Windows proof", SwingConstants.CENTER);
    title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
    JLabel body = new JLabel("<html><div style='text-align:center'>"
        + "Universal Core: <b>" + runtime.identity().platformKey() + "</b><br>"
        + "Device class: " + runtime.identity().deviceClass() + "<br>"
        + "Runtime: " + runtime.state() + " · Contract schema " + PlatformVersion.CONTRACT_SCHEMA + "<br>"
        + "Desktop UI capability: " + ui.status() + "<br>"
        + "JDK: " + System.getProperty("java.version") + " · " + System.getProperty("os.arch") + "<br><br>"
        + "Initialization: " + initMs + " ms<br>"
        + "This prototype does not claim game compatibility or elevated access.</div></html>",
        SwingConstants.CENTER);
    JPanel content = new JPanel(new BorderLayout(12, 18));
    content.add(title, BorderLayout.NORTH);
    content.add(body, BorderLayout.CENTER);
    content.setBorder(javax.swing.BorderFactory.createEmptyBorder(28, 28, 28, 28));
    JFrame frame = new JFrame("POSTLAIN Platform");
    frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    frame.setContentPane(content);
    frame.setSize(620, 340);
    frame.setLocationRelativeTo(null);
    frame.addWindowListener(new java.awt.event.WindowAdapter() {
      @Override public void windowClosed(java.awt.event.WindowEvent event) {
        runtime.stop();
        if (closeReport != null) {
          try {
            Files.writeString(closeReport, runtime.state().name(), StandardCharsets.UTF_8);
          } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
          }
        }
      }
    });
    frame.setVisible(true);
  }
}

package com.postlain.windows;

import com.postlain.kl7gpusystem.corepro.CoreProResourcePolicy;
import com.postlain.kl7gpusystem.corepro.CoreProRuntime;
import com.postlain.kl7gpusystem.corepro.CoreProSessionState;
import com.postlain.kl7gpusystem.lingua.LinguaRuntime;
import com.postlain.kl7gpusystem.prism.PrismTheme;
import com.postlain.platform.BundledCatalogs;
import com.postlain.platform.ExperiencePreferences;
import com.postlain.platform.PlatformIdentity;
import com.postlain.platform.PlatformVersion;
import com.postlain.platform.RuntimeEvents;
import com.postlain.platform.UniversalRuntime;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

public final class WindowsPoc {
    private WindowsPoc() {}

    public static void main(String[] args) throws Exception {
        long started = System.nanoTime();
        CoreProRuntime runtime = new CoreProRuntime(new WindowsPlatformHost(),
                CoreProResourcePolicy.Signals::unknown, new CoreProSessionState(), session -> {});
        runtime.start();
        long initMs = (System.nanoTime() - started) / 1_000_000L;
        LinguaRuntime lingua = new LinguaRuntime();
        for (String tag : BundledCatalogs.LANGUAGES) {
            try (InputStream input = WindowsPoc.class.getResourceAsStream("/lingua/" + tag + ".json")) {
                BundledCatalogs.register(lingua, tag, input);
            }
        }
        if (args.length == 2 && "--smoke-test".equals(args[0])) {
            try {
                verify(runtime, lingua, Path.of(args[1]), initMs);
            } finally {
                runtime.stop();
            }
            return;
        }

        WindowsExperienceStore store = WindowsExperienceStore.forCurrentUser();
        ExperiencePreferences saved;
        try {
            saved = store.load();
        } catch (IOException unreadable) {
            saved = ExperiencePreferences.load(null, null);
        }
        ExperiencePreferences initial = saved;
        SwingUtilities.invokeLater(() -> showWindow(runtime, lingua, store, initial));
    }

    private static void verify(CoreProRuntime runtime, LinguaRuntime lingua, Path report, long initMs)
            throws IOException {
        if (runtime.identity().os() != PlatformIdentity.OS.WINDOWS
                || runtime.state() != UniversalRuntime.State.STARTED
                || !runtime.platformCapabilities().get("desktop.ui").available()
                || PlatformVersion.CONTRACT_SCHEMA != 1) {
            throw new IllegalStateException("Windows host smoke check failed");
        }
        UniversalRuntime.State initialState = runtime.state();
        Path sandbox = Files.createTempDirectory("postlain-experience-");
        Path file = sandbox.resolve("experience.cfg");
        try {
            WindowsExperienceStore writer = new WindowsExperienceStore(file);
            writer.save(writer.load().withLanguage("system"));
            writer.save(writer.load().withLanguage("vi"));
            ExperiencePreferences reopened = new WindowsExperienceStore(file).load();
            reopened.applyLanguage(lingua, "en");
            if (!"vi".equals(reopened.language()) || !"TRANG CHỦ".equals(lingua.text("nav.home"))
                    || !PrismTheme.DEFAULT_ID.equals(reopened.theme().id)) {
                throw new IllegalStateException("Offline settings did not survive reloading");
            }
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(sandbox);
        }
        runtime.foreground();
        runtime.enterView(CoreProSessionState.View.SYSTEM);
        runtime.background();
        if (runtime.state() != UniversalRuntime.State.BACKGROUND
                || runtime.session().consoleTab() != CoreProSessionState.View.SYSTEM
                || !runtime.diagnosticReport().contains("Lifecycle: BACKGROUND")
                || runtime.events().snapshot().stream().noneMatch(
                        event -> event.type() == RuntimeEvents.Type.SESSION_CHANGED)) {
            throw new IllegalStateException("Shared CORE PRO+ lifecycle check failed");
        }
        runtime.stop();
        if (runtime.state() != UniversalRuntime.State.STOPPED || !runtime.platformCapabilities().isEmpty()) {
            throw new IllegalStateException("Shared CORE PRO+ shutdown check failed");
        }
        Files.writeString(report, String.join("\n", "POSTLAIN_WINDOWS_POC=PASS",
                "platform=" + runtime.identity().platformKey(),
                "device_class=" + runtime.identity().deviceClass(),
                "runtime_state=" + initialState,
                "core_proplus=PASS",
                "core_proplus_final_state=" + runtime.state(),
                "contract_schema=" + PlatformVersion.CONTRACT_SCHEMA,
                "experience_schema=" + ExperiencePreferences.SCHEMA,
                "offline_experience=PASS",
                "runtime_init_ms=" + initMs,
                "java_version=" + System.getProperty("java.version"),
                "os_arch=" + System.getProperty("os.arch"), ""), StandardCharsets.UTF_8);
    }

    private static void showWindow(CoreProRuntime runtime, LinguaRuntime lingua,
                                   WindowsExperienceStore store, ExperiencePreferences initial) {
        runtime.foreground();
        runtime.enterView(CoreProSessionState.View.SYSTEM);
        initial.applyLanguage(lingua, Locale.getDefault().toLanguageTag());
        PrismTheme theme = initial.theme();
        JFrame window = new JFrame("POSTLAIN Platform");
        window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        JPanel content = new JPanel(new BorderLayout(0, 20));
        content.setBackground(new Color(theme.background, true));
        content.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        JLabel title = new JLabel();
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        title.setForeground(new Color(theme.accent, true));
        content.add(title, BorderLayout.NORTH);

        JPanel settings = new JPanel(new GridLayout(2, 2, 16, 12));
        settings.setOpaque(false);
        JLabel languageLabel = new JLabel();
        JLabel themeLabel = new JLabel();
        JLabel themeValue = new JLabel();
        for (JLabel label : new JLabel[]{languageLabel, themeLabel, themeValue}) {
            label.setForeground(new Color(theme.text, true));
        }
        java.util.ArrayList<String> choices = new java.util.ArrayList<>();
        choices.add(ExperiencePreferences.SYSTEM);
        choices.addAll(BundledCatalogs.LANGUAGES);
        JComboBox<String> language = new JComboBox<>(choices.toArray(new String[0]));
        String initialChoice = initial.language();
        language.setSelectedItem(ExperiencePreferences.SYSTEM.equals(initialChoice)
                || BundledCatalogs.LANGUAGES.contains(initialChoice) ? initialChoice : null);
        language.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean selected, boolean focused) {
                String label = value == null ? "" : lingua.text("language." + value);
                return super.getListCellRendererComponent(list, label, index, selected, focused);
            }
        });
        languageLabel.setLabelFor(language);
        settings.add(languageLabel);
        settings.add(language);
        settings.add(themeLabel);
        settings.add(themeValue);
        content.add(settings, BorderLayout.CENTER);
        JLabel runtimeStatus = new JLabel("POSTLAIN · " + runtime.identity().deviceClass());
        runtimeStatus.setForeground(new Color(theme.muted, true));
        JButton diagnostics = new JButton();
        diagnostics.addActionListener(event -> {
            JTextArea summary = new JTextArea(runtime.diagnosticReport(), 11, 42);
            summary.setEditable(false);
            summary.setCaretPosition(0);
            JOptionPane.showMessageDialog(window, new JScrollPane(summary),
                    lingua.text("system.diagnostics"), JOptionPane.INFORMATION_MESSAGE);
        });
        JPanel footer = new JPanel(new BorderLayout(12, 0));
        footer.setOpaque(false);
        footer.add(runtimeStatus, BorderLayout.CENTER);
        footer.add(diagnostics, BorderLayout.EAST);
        content.add(footer, BorderLayout.SOUTH);

        Runnable refresh = () -> {
            title.setText(lingua.text("language.title"));
            languageLabel.setText(lingua.text("language.interface"));
            themeLabel.setText(lingua.text("system.theme"));
            themeValue.setText(lingua.text("theme.default"));
            diagnostics.setText(lingua.text("system.diagnostics"));
            language.repaint();
        };
        refresh.run();
        java.util.concurrent.atomic.AtomicReference<ExperiencePreferences> current =
                new java.util.concurrent.atomic.AtomicReference<>(initial);
        language.addActionListener(event -> {
            String selected = (String) language.getSelectedItem();
            ExperiencePreferences previous = current.get();
            if (selected == null || selected.equals(previous.language())) return;
            ExperiencePreferences next = previous.withLanguage(selected);
            try {
                store.save(next);
            } catch (IOException failure) {
                language.setSelectedItem(previous.language());
                JOptionPane.showMessageDialog(window,
                        "vi".equals(lingua.locale().getLanguage())
                            ? "Không lưu được cấu hình." : "Couldn't save preferences.",
                        "POSTLAIN", JOptionPane.ERROR_MESSAGE);
                return;
            }
            current.set(next);
            next.applyLanguage(lingua, Locale.getDefault().toLanguageTag());
            refresh.run();
        });
        window.setContentPane(content);
        window.setMinimumSize(new java.awt.Dimension(470, 230));
        window.pack();
        window.setLocationRelativeTo(null);
        window.addWindowListener(new WindowAdapter() {
            @Override public void windowIconified(WindowEvent event) { runtime.background(); }
            @Override public void windowDeiconified(WindowEvent event) { runtime.foreground(); }
            @Override public void windowClosed(WindowEvent event) { runtime.stop(); }
        });
        window.setVisible(true);
    }
}

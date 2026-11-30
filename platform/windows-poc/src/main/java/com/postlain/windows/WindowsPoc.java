package com.postlain.windows;

import com.postlain.kl7gpusystem.corepro.CoreProExperienceNavigator;
import com.postlain.kl7gpusystem.corepro.CoreProInputContract;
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
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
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
        runtime.enterView(CoreProSessionState.View.HOME);
        initial.applyLanguage(lingua, Locale.getDefault().toLanguageTag());
        PrismTheme theme = initial.theme();
        JFrame window = new JFrame("POSTLAIN Platform");
        window.getRootPane().putClientProperty("postlain-runtime", runtime);
        window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        window.getContentPane().setBackground(color(theme.background));

        JPanel shell = new JPanel(new BorderLayout(0, 16));
        shell.setBackground(color(theme.background));
        shell.setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        JPanel masthead = new JPanel(new BorderLayout());
        masthead.setOpaque(false);
        JLabel brand = new JLabel("POSTLAIN");
        brand.setForeground(color(theme.text));
        brand.setFont(brand.getFont().deriveFont(Font.BOLD, 17f));
        JLabel platform = new JLabel("WINDOWS  /  " + runtime.identity().deviceClass().toUpperCase(Locale.ROOT));
        platform.setForeground(color(theme.muted));
        platform.setFont(platform.getFont().deriveFont(Font.PLAIN, 11f));
        masthead.add(brand, BorderLayout.WEST);
        masthead.add(platform, BorderLayout.EAST);
        top.add(masthead);

        JPanel body = new JPanel(new BorderLayout(20, 0));
        body.setOpaque(false);
        JPanel nav = new JPanel(new GridLayout(4, 1, 0, 8));
        nav.setOpaque(false);
        nav.getAccessibleContext().setAccessibleName("POSTLAIN sections");
        JPanel pages = new JPanel(new java.awt.CardLayout());
        pages.setOpaque(false);
        Map<CoreProSessionState.View, JPanel> pageMap =
                new EnumMap<>(CoreProSessionState.View.class);
        pageMap.put(CoreProSessionState.View.HOME, messagePage(theme, "home.collection",
                "boot.welcome", "home.empty", lingua));
        pageMap.put(CoreProSessionState.View.CINEMA, messagePage(theme, "cinema.space",
                "cinema.space", "cinema.guest_description", lingua));
        pageMap.put(CoreProSessionState.View.LIBRARY, messagePage(theme, "system.games",
                "system.games", "library.empty", lingua));
        AtomicReference<Runnable> refreshLabels = new AtomicReference<>(() -> {});
        JPanel systemPage = systemPage(theme, lingua, store, initial, window, refreshLabels);
        pageMap.put(CoreProSessionState.View.SYSTEM, systemPage);
        for (Map.Entry<CoreProSessionState.View, JPanel> entry : pageMap.entrySet()) {
            pages.add(entry.getValue(), entry.getKey().name());
        }
        body.add(nav, BorderLayout.WEST);
        body.add(pages, BorderLayout.CENTER);

        JLabel footer = new JLabel("POSTLAIN · " + lingua.text("nav.home")
                + "  ·  Ctrl+Tab / Ctrl+Shift+Tab  ·  Esc " + lingua.text("ui.back"));
        footer.setForeground(color(theme.muted));
        footer.setFont(footer.getFont().deriveFont(Font.PLAIN, 11f));
        top.add(Box.createVerticalStrut(12));
        top.add(footer);
        shell.add(top, BorderLayout.NORTH);
        shell.add(body, BorderLayout.CENTER);

        AtomicReference<CoreProSessionState.View> active =
                new AtomicReference<>(CoreProSessionState.View.HOME);
        Map<CoreProSessionState.View, JButton> navButtons =
                new EnumMap<>(CoreProSessionState.View.class);
        for (CoreProSessionState.View view : new CoreProSessionState.View[]{
                CoreProSessionState.View.HOME, CoreProSessionState.View.CINEMA,
                CoreProSessionState.View.LIBRARY, CoreProSessionState.View.SYSTEM}) {
            JButton button = new JButton();
            button.setHorizontalAlignment(SwingConstants.LEFT);
            button.setFocusPainted(true);
            button.setForeground(color(theme.text));
            button.setBackground(new Color(0xff121c2b, true));
            button.setOpaque(true);
            button.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(0x334d6482, true), 1),
                    BorderFactory.createEmptyBorder(12, 14, 12, 14)));
            button.getAccessibleContext().setAccessibleName(lingua.text(navKey(view)));
            button.setAction(new AbstractAction(lingua.text(navKey(view))) {
                @Override public void actionPerformed(java.awt.event.ActionEvent event) {
                    showSection(runtime, active, pages, navButtons, theme, view);
                }
            });
            button.setText(lingua.text(navKey(view)));
            navButtons.put(view, button);
            nav.add(button);
        }

        Runnable updateLabels = () -> {
            for (Map.Entry<CoreProSessionState.View, JButton> entry : navButtons.entrySet()) {
                String label = lingua.text(navKey(entry.getKey()));
                entry.getValue().setText(label);
                entry.getValue().getAccessibleContext().setAccessibleName(label);
            }
            footer.setText("POSTLAIN · " + lingua.text("nav.home")
                    + "  ·  Ctrl+Tab / Ctrl+Shift+Tab  ·  Esc " + lingua.text("ui.back"));
            for (JPanel page : pageMap.values()) updatePageLabels(page, lingua);
        };
        refreshLabels.set(updateLabels);
        Runnable next = () -> dispatch(runtime, active, pages, navButtons, theme,
                CoreProInputContract.Action.NEXT_SECTION);
        Runnable previous = () -> dispatch(runtime, active, pages, navButtons, theme,
                CoreProInputContract.Action.PREVIOUS_SECTION);
        Runnable back = () -> dispatch(runtime, active, pages, navButtons, theme,
                CoreProInputContract.Action.BACK);
        window.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
                KeyStroke.getKeyStroke("control TAB"), "postlain-next");
        window.getRootPane().getActionMap().put("postlain-next", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { next.run(); }
        });
        window.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
                KeyStroke.getKeyStroke("control shift TAB"), "postlain-previous");
        window.getRootPane().getActionMap().put("postlain-previous", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { previous.run(); }
        });
        window.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
                KeyStroke.getKeyStroke("ESCAPE"), "postlain-back");
        window.getRootPane().getActionMap().put("postlain-back", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { back.run(); }
        });

        window.addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent event) {
                boolean compact = window.getWidth() < 820;
                if (compact && nav.getParent() == body) {
                    body.remove(nav);
                    nav.setLayout(new GridLayout(1, 4, 8, 0));
                    top.add(nav, 1);
                } else if (!compact && nav.getParent() == top) {
                    top.remove(nav);
                    nav.setLayout(new GridLayout(4, 1, 0, 8));
                    body.add(nav, BorderLayout.WEST);
                }
                shell.revalidate();
                shell.repaint();
            }
        });
        window.setContentPane(shell);
        window.setMinimumSize(new java.awt.Dimension(620, 420));
        window.setSize(1120, 700);
        window.setLocationRelativeTo(null);
        window.addWindowListener(new WindowAdapter() {
            @Override public void windowIconified(WindowEvent event) { runtime.background(); }
            @Override public void windowDeiconified(WindowEvent event) { runtime.foreground(); }
            @Override public void windowClosed(WindowEvent event) { runtime.stop(); }
        });
        updateLabels.run();
        window.setVisible(true);
        showSection(runtime, active, pages, navButtons, theme, CoreProSessionState.View.HOME);
    }

    private static JPanel messagePage(PrismTheme theme, String eyebrowKey, String titleKey,
                                     String bodyKey, LinguaRuntime lingua) {
        JPanel card = new JPanel(new BorderLayout(0, 20));
        card.setBackground(new Color(0xff0a111d, true));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x334d6482, true), 1),
                BorderFactory.createEmptyBorder(30, 32, 30, 32)));
        JLabel eyebrow = new JLabel();
        eyebrow.setName("eyebrow:" + eyebrowKey);
        eyebrow.setForeground(color(theme.accent));
        eyebrow.setFont(eyebrow.getFont().deriveFont(Font.BOLD, 12f));
        JLabel heading = new JLabel();
        heading.setName("heading:" + titleKey);
        heading.setForeground(color(theme.text));
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 30f));
        JLabel copy = new JLabel();
        copy.setName("copy:" + bodyKey);
        copy.setForeground(color(theme.muted));
        copy.setFont(copy.getFont().deriveFont(Font.PLAIN, 15f));
        copy.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));
        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.add(eyebrow);
        text.add(Box.createVerticalStrut(22));
        text.add(heading);
        text.add(copy);
        card.add(text, BorderLayout.NORTH);
        card.getAccessibleContext().setAccessibleName("POSTLAIN section");
        updatePageLabels(card, lingua);
        return card;
    }

    private static JPanel systemPage(PrismTheme theme, LinguaRuntime lingua,
                                     WindowsExperienceStore store, ExperiencePreferences initial,
                                     JFrame window, AtomicReference<Runnable> refreshLabels) {
        JPanel page = new JPanel(new BorderLayout(0, 18));
        page.setBackground(new Color(0xff0a111d, true));
        page.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x334d6482, true), 1),
                BorderFactory.createEmptyBorder(24, 28, 24, 28)));
        JLabel title = new JLabel();
        title.setName("heading:language.title");
        title.setForeground(color(theme.text));
        title.setFont(title.getFont().deriveFont(Font.BOLD, 25f));
        JPanel settings = new JPanel(new GridLayout(2, 2, 16, 16));
        settings.setOpaque(false);
        JLabel languageLabel = new JLabel();
        languageLabel.setName("label:language.interface");
        languageLabel.setForeground(color(theme.text));
        JLabel themeLabel = new JLabel();
        themeLabel.setName("label:system.theme");
        themeLabel.setForeground(color(theme.text));
        JLabel themeValue = new JLabel();
        themeValue.setName("label:theme.default");
        themeValue.setForeground(color(theme.text));
        java.util.ArrayList<String> choices = new java.util.ArrayList<>();
        choices.add(ExperiencePreferences.SYSTEM);
        choices.addAll(BundledCatalogs.LANGUAGES);
        JComboBox<String> language = new JComboBox<>(choices.toArray(new String[0]));
        language.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean selected, boolean focused) {
                String label = value == null ? "" : lingua.text("language." + value);
                return super.getListCellRendererComponent(list, label, index, selected, focused);
            }
        });
        languageLabel.setLabelFor(language);
        String selected = initial.language();
        language.setSelectedItem(ExperiencePreferences.SYSTEM.equals(selected)
                || BundledCatalogs.LANGUAGES.contains(selected) ? selected : null);
        settings.add(languageLabel);
        settings.add(language);
        settings.add(themeLabel);
        settings.add(themeValue);
        page.add(title, BorderLayout.NORTH);
        page.add(settings, BorderLayout.CENTER);
        JButton diagnostics = new JButton();
        diagnostics.setName("button:system.diagnostics");
        diagnostics.addActionListener(event -> {
            CoreProRuntime runtime = (CoreProRuntime) window.getRootPane().getClientProperty("postlain-runtime");
            if (runtime == null) return;
            JTextArea summary = new JTextArea(runtime.diagnosticReport(), 11, 42);
            summary.setEditable(false);
            summary.getAccessibleContext().setAccessibleName(lingua.text("system.diagnostics"));
            summary.setCaretPosition(0);
            JOptionPane.showMessageDialog(window, new JScrollPane(summary),
                    lingua.text("system.diagnostics"), JOptionPane.INFORMATION_MESSAGE);
        });
        page.add(diagnostics, BorderLayout.SOUTH);
        AtomicReference<ExperiencePreferences> current = new AtomicReference<>(initial);
        language.addActionListener(event -> {
            String choice = (String) language.getSelectedItem();
            ExperiencePreferences previous = current.get();
            if (choice == null || choice.equals(previous.language())) return;
            ExperiencePreferences next = previous.withLanguage(choice);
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
            refreshLabels.get().run();
            language.repaint();
        });
        updatePageLabels(page, lingua);
        return page;
    }

    private static void updatePageLabels(JPanel page, LinguaRuntime lingua) {
        for (Component child : page.getComponents()) {
            if (child instanceof JLabel) updateLabel((JLabel) child, lingua);
            if (child instanceof JPanel) updatePanelLabels((JPanel) child, lingua);
            if (child instanceof JButton) {
                JButton button = (JButton) child;
                if (button.getName() != null && button.getName().startsWith("button:")) {
                    String key = button.getName().substring("button:".length());
                    button.setText(lingua.text(key));
                    button.getAccessibleContext().setAccessibleName(lingua.text(key));
                }
            }
        }
    }

    private static void updatePanelLabels(JPanel panel, LinguaRuntime lingua) {
        for (Component child : panel.getComponents()) {
            if (child instanceof JLabel) updateLabel((JLabel) child, lingua);
            if (child instanceof JPanel) updatePanelLabels((JPanel) child, lingua);
            if (child instanceof JButton) {
                JButton button = (JButton) child;
                if (button.getName() != null && button.getName().startsWith("button:")) {
                    String key = button.getName().substring("button:".length());
                    button.setText(lingua.text(key));
                }
            }
        }
    }

    private static void updateLabel(JLabel label, LinguaRuntime lingua) {
        if (label.getName() == null) return;
        int split = label.getName().indexOf(':');
        if (split < 0) return;
        label.setText(lingua.text(label.getName().substring(split + 1)));
    }

    private static void showSection(CoreProRuntime runtime, AtomicReference<CoreProSessionState.View> active,
                                    JPanel pages, Map<CoreProSessionState.View, JButton> buttons,
                                    PrismTheme theme, CoreProSessionState.View destination) {
        if (destination == null || destination == CoreProSessionState.View.PHONE) return;
        active.set(destination);
        runtime.enterView(destination);
        ((java.awt.CardLayout) pages.getLayout()).show(pages, destination.name());
        for (Map.Entry<CoreProSessionState.View, JButton> entry : buttons.entrySet()) {
            boolean selected = entry.getKey() == destination;
            entry.getValue().setText("  " + sectionGlyph(entry.getKey()) + "  " + entry.getValue().getAccessibleContext().getAccessibleName());
            entry.getValue().setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(selected ? color(theme.accent)
                            : new Color(0x334d6482, true), selected ? 2 : 1),
                    BorderFactory.createEmptyBorder(11, 13, 11, 13)));
            entry.getValue().setBackground(selected
                    ? new Color(0xff1a2a3e, true) : new Color(0xff121c2b, true));
        }
        JButton selectedButton = buttons.get(destination);
        if (selectedButton != null) selectedButton.requestFocusInWindow();
    }

    private static void dispatch(CoreProRuntime runtime,
                                 AtomicReference<CoreProSessionState.View> active,
                                 JPanel pages, Map<CoreProSessionState.View, JButton> buttons,
                                 PrismTheme theme, CoreProInputContract.Action action) {
        CoreProSessionState.View next = CoreProExperienceNavigator.reduce(active.get(),
                new CoreProInputContract.Command(CoreProInputContract.Source.KEYBOARD, action, true));
        showSection(runtime, active, pages, buttons, theme, next);
    }

    private static String sectionGlyph(CoreProSessionState.View view) {
        switch (view) {
            case HOME: return "◈";
            case CINEMA: return "▣";
            case LIBRARY: return "▦";
            case SYSTEM: return "⚙";
            default: return "·";
        }
    }

    private static String navKey(CoreProSessionState.View view) {
        return "nav." + view.name().toLowerCase(Locale.ROOT);
    }

    private static JPanel messagePage(PrismTheme theme, String eyebrowKey, String titleKey,
                                     String bodyKey, LinguaRuntime lingua, boolean unused) {
        return messagePage(theme, eyebrowKey, titleKey, bodyKey, lingua);
    }

    private static Color color(int argb) { return new Color(argb, true); }
}

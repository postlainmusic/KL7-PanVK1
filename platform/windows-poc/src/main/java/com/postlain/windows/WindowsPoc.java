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
import java.awt.Desktop;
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
import javax.swing.DefaultListModel;
import javax.swing.JFileChooser;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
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
        if (args.length == 0) { WindowsDiagnostics.install(); WindowsUpdater.start(); }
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

        if (args.length == 2 && "--window-check".equals(args[0])) {
            Path report = Path.of(args[1]);
            SwingUtilities.invokeAndWait(() -> {
                showWindow(runtime, lingua, new WindowsExperienceStore(report.resolveSibling("fixture.cfg")),
                        ExperiencePreferences.load(null, "vi"));
                JFrame frame = java.util.Arrays.stream(java.awt.Window.getWindows())
                        .filter(x -> x instanceof JFrame && x.isShowing()).map(x -> (JFrame)x)
                        .findFirst().orElseThrow();
                try {
                    frame.getRootPane().getActionMap().get("postlain-next").actionPerformed(null);
                    if (runtime.session().consoleTab() != CoreProSessionState.View.CINEMA)
                        throw new IllegalStateException("Section action did not navigate");
                    java.awt.image.BufferedImage snapshot = new java.awt.image.BufferedImage(
                            frame.getWidth(), frame.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
                    java.awt.Graphics2D graphics = snapshot.createGraphics();
                    try { frame.printAll(graphics); } finally { graphics.dispose(); }
                    javax.imageio.ImageIO.write(snapshot, "png", report.toFile());
                } catch (IOException failure) { throw new java.io.UncheckedIOException(failure); }
                finally { frame.dispose(); }
            });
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
        WindowsController.buttons(); // Load the packaged JNI bridge even on runners without a controller.
        UniversalRuntime.State initialState = runtime.state();
        Path sandbox = Files.createTempDirectory("postlain-experience-");
        Path file = sandbox.resolve("experience.cfg");
        try {
            Path menu = sandbox.resolve("menu");
            Files.createDirectories(menu);
            Files.writeString(menu.resolve("Postlain Test.lnk"), "");
            Path steamApps = sandbox.resolve("Steam").resolve("steamapps");
            Files.createDirectories(steamApps);
            Files.writeString(steamApps.resolve("appmanifest_480.acf"),
                    "\"AppState\" { \"name\" \"Phase 7 Fixture\" }");
            Path media = sandbox.resolve("media");
            Files.createDirectories(media);
            Files.write(media.resolve("fixture.mp4"), new byte[]{0, 0, 0, 0});
            Files.write(media.resolve("ignore.txt"), new byte[]{1});
            WindowsDesktopCatalog fixtureCatalog = new WindowsDesktopCatalog(
                    java.util.Collections.singletonList(menu),
                    java.util.Collections.singletonList(sandbox.resolve("Steam")));
            java.util.List<WindowsDesktopCatalog.Entry> discovered = fixtureCatalog.discover();
            if (discovered.size() != 2 || fixtureCatalog.videoFiles(media).size() != 1) {
                throw new IllegalStateException("Windows game or local media discovery failed");
            }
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
            try (java.util.stream.Stream<Path> fixture = Files.walk(sandbox)) {
                for (Path item : fixture.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(item);
                }
            }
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
                "windows_discovery=PASS",
                "local_media_index=PASS",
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
        WindowsDesktopCatalog desktopCatalog = new WindowsDesktopCatalog();
        JFrame window = new JFrame("POSTLAIN Platform");
        java.net.URL windowIcon = WindowsPoc.class.getResource("/postlain-brand.png");
        if (windowIcon != null) window.setIconImage(new javax.swing.ImageIcon(windowIcon).getImage());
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
        java.net.URL logo = WindowsPoc.class.getResource("/postlain-brand.png");
        if (logo != null) {
            javax.swing.ImageIcon icon = new javax.swing.ImageIcon(logo);
            brand.setIcon(new javax.swing.ImageIcon(icon.getImage().getScaledInstance(38, 38, java.awt.Image.SCALE_SMOOTH)));
        }
        brand.setForeground(color(theme.text));
        brand.setFont(brand.getFont().deriveFont(Font.BOLD, 17f));
        JLabel platform = new JLabel("WINDOWS  /  " + runtime.identity().deviceClass().toUpperCase(Locale.ROOT));
        platform.setForeground(color(theme.muted));
        platform.setFont(platform.getFont().deriveFont(Font.PLAIN, 11f));
        JPanel left = new JPanel(new BorderLayout());
        left.setOpaque(false);
        left.add(brand, BorderLayout.WEST);
        JPanel right = new JPanel(new BorderLayout());
        right.setOpaque(false);
        right.add(platform, BorderLayout.EAST);
        int edge = Math.max(brand.getPreferredSize().width, platform.getPreferredSize().width);
        left.setPreferredSize(new java.awt.Dimension(edge, 50));
        right.setPreferredSize(new java.awt.Dimension(edge, 50));
        masthead.add(left, BorderLayout.WEST);
        masthead.add(right, BorderLayout.EAST);
        top.add(masthead);

        JPanel body = new JPanel(new BorderLayout(20, 0));
        body.setOpaque(false);
        JPanel nav = new JPanel(new GridLayout(1, 4, 8, 0));
        nav.setOpaque(false);
        nav.getAccessibleContext().setAccessibleName("POSTLAIN sections");
        JPanel pages = new JPanel(new java.awt.CardLayout());
        pages.setOpaque(false);
        Map<CoreProSessionState.View, JPanel> pageMap =
                new EnumMap<>(CoreProSessionState.View.class);
        AtomicReference<Runnable> openLibrary = new AtomicReference<>(() -> {});
        pageMap.put(CoreProSessionState.View.HOME, homePage(theme, lingua, openLibrary));
        pageMap.put(CoreProSessionState.View.CINEMA, cinemaPage(theme, lingua, desktopCatalog, window));
        pageMap.put(CoreProSessionState.View.LIBRARY, libraryPage(theme, lingua, desktopCatalog, window));
        AtomicReference<Runnable> refreshLabels = new AtomicReference<>(() -> {});
        JPanel systemPage = systemPage(theme, lingua, store, initial, window, refreshLabels);
        pageMap.put(CoreProSessionState.View.SYSTEM, systemPage);
        for (Map.Entry<CoreProSessionState.View, JPanel> entry : pageMap.entrySet()) {
            pages.add(entry.getValue(), entry.getKey().name());
        }
        masthead.add(nav, BorderLayout.CENTER);
        body.add(pages, BorderLayout.CENTER);

        JLabel footer = new JLabel("POSTLAIN · Ctrl+Tab / Ctrl+Shift+Tab · Esc → " + lingua.text("nav.home"));
        footer.setForeground(color(theme.muted));
        footer.setFont(footer.getFont().deriveFont(Font.PLAIN, 11f));
        shell.add(footer, BorderLayout.SOUTH);
        shell.add(top, BorderLayout.NORTH);
        shell.add(body, BorderLayout.CENTER);

        AtomicReference<CoreProSessionState.View> active =
                new AtomicReference<>(CoreProSessionState.View.HOME);
        Map<CoreProSessionState.View, JButton> navButtons =
                new EnumMap<>(CoreProSessionState.View.class);
        for (String section : com.postlain.platform.DesignContract.sections()) {
            CoreProSessionState.View view = CoreProSessionState.View.valueOf(section);
            JButton button = new JButton();
            button.setHorizontalAlignment(SwingConstants.CENTER);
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
        openLibrary.set(() -> showSection(runtime, active, pages, navButtons, theme,
                CoreProSessionState.View.LIBRARY));

        Runnable updateLabels = () -> {
            for (Map.Entry<CoreProSessionState.View, JButton> entry : navButtons.entrySet()) {
                String label = lingua.text(navKey(entry.getKey()));
                entry.getValue().setText(label);
                entry.getValue().getAccessibleContext().setAccessibleName(label);
            }
            footer.setText("POSTLAIN · Ctrl+Tab / Ctrl+Shift+Tab · Esc → " + lingua.text("nav.home"));
            for (JPanel page : pageMap.values()) updatePageLabels(page, lingua);
        };
        refreshLabels.set(updateLabels);
        Runnable next = () -> dispatch(runtime, active, pages, navButtons, theme,
                CoreProInputContract.Action.NEXT_SECTION);
        Runnable previous = () -> dispatch(runtime, active, pages, navButtons, theme,
                CoreProInputContract.Action.PREVIOUS_SECTION);
        Runnable back = () -> {
            if (isFullscreen(window)) toggleFullscreen(window);
            else dispatch(runtime, active, pages, navButtons, theme, CoreProInputContract.Action.BACK);
        };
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
        window.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
                KeyStroke.getKeyStroke("F11"), "postlain-fullscreen");
        window.getRootPane().getActionMap().put("postlain-fullscreen", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { toggleFullscreen(window); }
        });

        window.setContentPane(shell);
        window.setMinimumSize(new java.awt.Dimension(860, 480));
        window.setSize(1280, 720);
        window.setLocationRelativeTo(null);
        window.addWindowListener(new WindowAdapter() {
            @Override public void windowIconified(WindowEvent event) { runtime.background(); }
            @Override public void windowDeiconified(WindowEvent event) { runtime.foreground(); }
            @Override public void windowClosed(WindowEvent event) { runtime.stop(); WindowsUpdater.onExit(); }
        });
        updateLabels.run();
        WindowsController.attach(window, next, previous, back);
        window.setVisible(true);
        showSection(runtime, active, pages, navButtons, theme, CoreProSessionState.View.HOME);
    }

    private static JPanel homePage(PrismTheme theme, LinguaRuntime lingua,
                                    AtomicReference<Runnable> openLibrary) {
        JPanel page = messagePage(theme, "home.collection", "boot.welcome", "home.empty", lingua);
        JButton library = actionButton(theme, lingua, "nav.library");
        library.addActionListener(event -> openLibrary.get().run());
        JPanel actions = new JPanel(new BorderLayout());
        actions.setOpaque(false);
        actions.add(library, BorderLayout.WEST);
        page.add(actions, BorderLayout.SOUTH);
        return page;
    }

    private static JPanel libraryPage(PrismTheme theme, LinguaRuntime lingua,
                                      WindowsDesktopCatalog catalog, JFrame window) {
        JPanel page = new JPanel(new BorderLayout(0, 14));
        page.setBackground(new Color(0xff0a111d, true));
        page.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x334d6482, true), 1),
                BorderFactory.createEmptyBorder(24, 28, 24, 28)));
        JLabel title = new JLabel();
        title.setName("heading:system.games");
        title.setForeground(color(theme.text));
        title.setFont(title.getFont().deriveFont(Font.BOLD, 25f));
        page.add(title, BorderLayout.NORTH);

        DefaultListModel<WindowsDesktopCatalog.Entry> model = new DefaultListModel<>();
        JList<WindowsDesktopCatalog.Entry> games = new JList<>(model);
        games.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        games.getAccessibleContext().setAccessibleName(lingua.text("system.games"));
        games.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean selected, boolean focused) {
                String text = value instanceof WindowsDesktopCatalog.Entry
                        ? ((WindowsDesktopCatalog.Entry) value).name() : "";
                return super.getListCellRendererComponent(list, text, index, selected, focused);
            }
        });
        JScrollPane scroll = new JScrollPane(games);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(0x334d6482, true), 1));
        page.add(scroll, BorderLayout.CENTER);

        JLabel status = new JLabel();
        status.setName("message:library.empty");
        status.setForeground(color(theme.muted));
        JButton scan = actionButton(theme, lingua, "status.check");
        JButton add = actionButton(theme, lingua, "library.add");
        JButton launch = actionButton(theme, lingua, "home.play");
        launch.setEnabled(false);
        games.addListSelectionListener(event -> launch.setEnabled(games.getSelectedValue() != null));
        Runnable launchSelected = () -> {
            WindowsDesktopCatalog.Entry entry = games.getSelectedValue();
            if (entry == null) return;
            try { catalog.launch(entry); }
            catch (IOException failure) { showLaunchError(window, lingua); }
        };
        launch.addActionListener(event -> launchSelected.run());
        games.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent event) {
                if (event.getClickCount() == 2) launchSelected.run();
            }
        });
        games.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke("ENTER"), "launch-selected");
        games.getActionMap().put("launch-selected", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent event) { launchSelected.run(); }
        });
        scan.addActionListener(event -> {
            scan.setEnabled(false);
            status.setText("…");
            new SwingWorker<java.util.List<WindowsDesktopCatalog.Entry>, Void>() {
                @Override protected java.util.List<WindowsDesktopCatalog.Entry> doInBackground() {
                    return catalog.discover();
                }
                @Override protected void done() {
                    try {
                        java.util.List<WindowsDesktopCatalog.Entry> entries = get();
                        model.clear();
                        for (WindowsDesktopCatalog.Entry entry : entries) model.addElement(entry);
                        status.setText(entries.isEmpty() ? lingua.text("library.empty")
                                : lingua.format("library.count", entries.size()));
                        if (!entries.isEmpty()) games.setSelectedIndex(0);
                    } catch (Exception failure) {
                        status.setText(lingua.text("library.empty"));
                    } finally {
                        scan.setEnabled(true);
                    }
                }
            }.execute();
        });
        add.addActionListener(event -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle(lingua.text("library.add_title"));
            chooser.setFileFilter(new FileNameExtensionFilter(
                    "Windows shortcuts and applications", "lnk", "url", "exe"));
            if (chooser.showOpenDialog(window) != JFileChooser.APPROVE_OPTION) return;
            try {
                WindowsDesktopCatalog.Entry entry = catalog.userSelected(chooser.getSelectedFile().toPath());
                model.addElement(entry);
                games.setSelectedIndex(model.size() - 1);
                status.setText(lingua.format("library.count", model.size()));
            } catch (IOException failure) {
                showLaunchError(window, lingua);
            }
        });
        JPanel actions = new JPanel(new GridLayout(1, 3, 10, 0));
        actions.setOpaque(false);
        actions.add(scan); actions.add(add); actions.add(launch);
        JPanel footer = new JPanel(new BorderLayout(0, 8));
        footer.setOpaque(false);
        footer.add(status, BorderLayout.NORTH);
        footer.add(actions, BorderLayout.SOUTH);
        page.add(footer, BorderLayout.SOUTH);
        return page;
    }

    private static JPanel cinemaPage(PrismTheme theme, LinguaRuntime lingua,
                                     WindowsDesktopCatalog catalog, JFrame window) {
        JPanel page = new JPanel(new BorderLayout(0, 14));
        page.setBackground(new Color(0xff0a111d, true));
        page.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x334d6482, true), 1),
                BorderFactory.createEmptyBorder(24, 28, 24, 28)));
        JLabel title = new JLabel();
        title.setName("heading:cinema.space");
        title.setForeground(color(theme.text));
        title.setFont(title.getFont().deriveFont(Font.BOLD, 25f));
        page.add(title, BorderLayout.NORTH);

        DefaultListModel<Path> model = new DefaultListModel<>();
        JList<Path> videos = new JList<>(model);
        videos.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        videos.getAccessibleContext().setAccessibleName(lingua.text("cinema.local"));
        videos.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean selected, boolean focused) {
                String text = value instanceof Path ? ((Path) value).getFileName().toString() : "";
                return super.getListCellRendererComponent(list, text, index, selected, focused);
            }
        });
        JScrollPane scroll = new JScrollPane(videos);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(0x334d6482, true), 1));
        page.add(scroll, BorderLayout.CENTER);

        JLabel status = new JLabel();
        status.setName("message:cinema.empty_local");
        status.setForeground(color(theme.muted));
        JButton folder = actionButton(theme, lingua, "cinema.add_folder");
        JButton play = actionButton(theme, lingua, "home.play");
        play.setEnabled(false);
        videos.addListSelectionListener(event -> play.setEnabled(videos.getSelectedValue() != null));
        Runnable playSelected = () -> {
            Path selected = videos.getSelectedValue();
            if (selected == null) return;
            try { catalog.openVideo(selected); }
            catch (IOException failure) { showLaunchError(window, lingua); }
        };
        play.addActionListener(event -> playSelected.run());
        videos.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent event) {
                if (event.getClickCount() == 2) playSelected.run();
            }
        });
        videos.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke("ENTER"), "play-selected");
        videos.getActionMap().put("play-selected", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent event) { playSelected.run(); }
        });
        folder.addActionListener(event -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle(lingua.text("cinema.add_folder"));
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            chooser.setAcceptAllFileFilterUsed(false);
            if (chooser.showOpenDialog(window) != JFileChooser.APPROVE_OPTION) return;
            try {
                java.util.List<Path> found = catalog.videoFiles(chooser.getSelectedFile().toPath());
                model.clear();
                for (Path video : found) model.addElement(video);
                status.setText(found.isEmpty() ? lingua.text("cinema.empty_local")
                        : lingua.format("locale.sample", found.size()));
                if (!found.isEmpty()) videos.setSelectedIndex(0);
            } catch (IOException failure) {
                status.setText(lingua.text("cinema.empty_local"));
            }
        });
        JPanel actions = new JPanel(new GridLayout(1, 2, 10, 0));
        actions.setOpaque(false);
        actions.add(folder); actions.add(play);
        JPanel footer = new JPanel(new BorderLayout(0, 8));
        footer.setOpaque(false);
        footer.add(status, BorderLayout.NORTH);
        footer.add(actions, BorderLayout.SOUTH);
        page.add(footer, BorderLayout.SOUTH);
        return page;
    }

    private static JButton actionButton(PrismTheme theme, LinguaRuntime lingua, String key) {
        JButton button = new JButton();
        button.setName("button:" + key);
        button.setText(lingua.text(key));
        button.setForeground(color(theme.text));
        button.setBackground(new Color(0xff142235, true));
        button.setOpaque(true);
        button.setFocusPainted(true);
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x55718da8, true), 1),
                BorderFactory.createEmptyBorder(9, 12, 9, 12)));
        button.getAccessibleContext().setAccessibleName(lingua.text(key));
        return button;
    }

    private static void showLaunchError(JFrame window, LinguaRuntime lingua) {
        JOptionPane.showMessageDialog(window,
                "vi".equals(lingua.locale().getLanguage())
                        ? "Không thể mở mục đã chọn." : "Couldn't open the selected item.",
                "POSTLAIN", JOptionPane.ERROR_MESSAGE);
    }

    private static boolean isFullscreen(JFrame window) {
        return window.getGraphicsConfiguration().getDevice().getFullScreenWindow() == window
                || Boolean.TRUE.equals(window.getRootPane().getClientProperty("postlain-maximized"));
    }

    private static void toggleFullscreen(JFrame window) {
        java.awt.GraphicsDevice device = window.getGraphicsConfiguration().getDevice();
        if (device.getFullScreenWindow() == window) {
            device.setFullScreenWindow(null);
            window.getRootPane().putClientProperty("postlain-maximized", Boolean.FALSE);
        } else if (Boolean.TRUE.equals(window.getRootPane().getClientProperty("postlain-maximized"))) {
            window.setExtendedState(JFrame.NORMAL);
            window.getRootPane().putClientProperty("postlain-maximized", Boolean.FALSE);
        } else if (device.isFullScreenSupported()) {
            device.setFullScreenWindow(window);
            window.getRootPane().putClientProperty("postlain-maximized", Boolean.FALSE);
        } else {
            window.setExtendedState(JFrame.MAXIMIZED_BOTH);
            window.getRootPane().putClientProperty("postlain-maximized", Boolean.TRUE);
        }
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
            boolean vi = "vi".equals(lingua.locale().getLanguage());
            Object[] diagChoices = {vi ? "Gửi báo cáo / Ghép thiết bị" : "Send report / Pair device",
                    vi ? "Tắt gửi log" : "Disable reporting", vi ? "Đóng" : "Close"};
            int action = JOptionPane.showOptionDialog(window, new JScrollPane(summary),
                    lingua.text("system.diagnostics") + " · " + WindowsDiagnostics.status(),
                    JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, diagChoices, diagChoices[2]);
            if (action == 0) WindowsDiagnostics.send(window, vi);
            if (action == 1) WindowsDiagnostics.disable();
        });
        JButton fullscreen = new JButton();
        fullscreen.setName("button:appearance.fullscreen");
        fullscreen.addActionListener(event -> toggleFullscreen(window));
        JPanel systemActions = new JPanel(new GridLayout(1, 3, 10, 0));
        systemActions.setOpaque(false);
        systemActions.add(fullscreen);
        systemActions.add(diagnostics);
        JButton updates = new JButton("CONTINUUM");
        updates.addActionListener(event -> {
            WindowsUpdater.checkNow();
            JOptionPane.showMessageDialog(window, WindowsUpdater.status(), "POSTLAIN CONTINUUM", JOptionPane.INFORMATION_MESSAGE);
        });
        systemActions.add(updates);
        page.add(systemActions, BorderLayout.SOUTH);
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
        String kind = label.getName().substring(0, split);
        String key = label.getName().substring(split + 1);
        if ("count".equals(kind)) {
            Object count = label.getClientProperty("postlain-count");
            label.setText(lingua.format(key, count instanceof Number ? count : 0));
        } else {
            label.setText(lingua.text(key));
        }
    }

    private static void showSection(CoreProRuntime runtime, AtomicReference<CoreProSessionState.View> active,
                                    JPanel pages, Map<CoreProSessionState.View, JButton> buttons,
                                    PrismTheme theme, CoreProSessionState.View destination) {
        if (destination == null || destination == CoreProSessionState.View.PHONE) return;
        active.set(destination);
        runtime.enterView(destination);
        WindowsDiagnostics.section(destination.name());
        ((java.awt.CardLayout) pages.getLayout()).show(pages, destination.name());
        for (Map.Entry<CoreProSessionState.View, JButton> entry : buttons.entrySet()) {
            boolean selected = entry.getKey() == destination;
            entry.getValue().setText(entry.getValue().getAccessibleContext().getAccessibleName());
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

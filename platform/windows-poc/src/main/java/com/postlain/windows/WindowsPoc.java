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
import java.awt.Dimension;
import java.awt.FlowLayout;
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
        WindowsExperience.installLook();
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
            try (InputStream input = WindowsPoc.class.getResourceAsStream("/lingua/system/" + tag + ".json")) {
                BundledCatalogs.registerSystemMessages(lingua, tag, input);
            }
        }
        if (args.length == 1 && "--aura-check".equals(args[0])) { try { WindowsAuraHost.verifyBridge(); } finally { runtime.stop(); } return; }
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
            System.setProperty("postlain.window.fixture", "true");
            SwingUtilities.invokeAndWait(() -> {
                showWindow(runtime, lingua, new WindowsExperienceStore(report.resolveSibling("fixture.cfg")),
                        ExperiencePreferences.load(null, "vi"));
                JFrame frame = java.util.Arrays.stream(java.awt.Window.getWindows())
                        .filter(x -> x instanceof JFrame && x.isShowing()).map(x -> (JFrame)x)
                        .findFirst().orElseThrow();
                try {
                    JLabel version = (JLabel) frame.getRootPane().getClientProperty("postlain-version");
                    if (version == null || !version.getText().contains("Build " + WindowsBuildInfo.SEQUENCE)
                            || WindowsBuildInfo.SEQUENCE < 1 || WindowsBuildInfo.COMMIT.length() != 40)
                        throw new IllegalStateException("Installed build identity missing");
                    if (!isFullscreen(frame) || !frame.getBounds().equals(frame.getGraphicsConfiguration().getBounds()))
                        throw new IllegalStateException("Default fullscreen incorrect");
                    frame.validate();
                    java.awt.image.BufferedImage fullscreen = new java.awt.image.BufferedImage(
                            frame.getWidth(), frame.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
                    java.awt.Graphics2D fullGraphics = fullscreen.createGraphics();
                    try { frame.printAll(fullGraphics); } finally { fullGraphics.dispose(); }
                    javax.imageio.ImageIO.write(fullscreen, "png", report.resolveSibling("window-fullscreen.png").toFile());
                    frame.getRootPane().getActionMap().get("postlain-fullscreen").actionPerformed(null);
                    if (isFullscreen(frame) || !frame.isShowing())
                        throw new IllegalStateException("F11 did not restore windowed mode");
                    frame.getRootPane().getActionMap().get("postlain-fullscreen").actionPerformed(null);
                    if (!isFullscreen(frame) || !frame.isShowing())
                        throw new IllegalStateException("F11 did not restore fullscreen");
                    frame.getRootPane().getActionMap().get("postlain-fullscreen").actionPerformed(null);
                    UpdateNotice notice = (UpdateNotice) frame.getRootPane().getClientProperty("postlain-update-notice");
                    notice.render(new WindowsUpdater.Notice(WindowsUpdater.Phase.DOWNLOADING, 42));
                    if (!notice.isVisible() || !notice.progress.isVisible() || notice.progress.getValue() != 42
                            || notice.restart.isVisible()) throw new IllegalStateException("Update progress UI failed");
                    notice.render(new WindowsUpdater.Notice(WindowsUpdater.Phase.READY, -1));
                    if (!notice.isVisible() || !notice.restart.isVisible() || notice.progress.isVisible())
                        throw new IllegalStateException("Update ready UI failed");
                    frame.validate();
                    java.awt.image.BufferedImage updateSnapshot = new java.awt.image.BufferedImage(
                            frame.getWidth(), frame.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
                    java.awt.Graphics2D updateGraphics = updateSnapshot.createGraphics();
                    try { frame.printAll(updateGraphics); } finally { updateGraphics.dispose(); }
                    javax.imageio.ImageIO.write(updateSnapshot, "png", report.resolveSibling("window-update-notice.png").toFile());
                    notice.render(new WindowsUpdater.Notice(WindowsUpdater.Phase.UP_TO_DATE, -1));
                    if (notice.isVisible()) throw new IllegalStateException("Update notice did not clear");
                    for (int i = 0; i < 4; i++) {
                        CoreProSessionState.View expected = CoreProSessionState.View.valueOf(
                                com.postlain.platform.DesignContract.sections()[i]);
                        if (runtime.session().consoleTab() != expected)
                            throw new IllegalStateException("Section action did not navigate to " + expected);
                        frame.validate();
                        java.awt.image.BufferedImage snapshot = new java.awt.image.BufferedImage(
                                frame.getWidth(), frame.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
                        java.awt.Graphics2D graphics = snapshot.createGraphics();
                        try { frame.printAll(graphics); } finally { graphics.dispose(); }
                        javax.imageio.ImageIO.write(snapshot, "png",
                                report.resolveSibling("window-" + expected.name().toLowerCase(Locale.ROOT) + ".png").toFile());
                        if (expected == CoreProSessionState.View.CINEMA)
                            javax.imageio.ImageIO.write(snapshot, "png", report.toFile());
                        frame.getRootPane().getActionMap().get("postlain-next").actionPerformed(null);
                    }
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
        if (args.length == 0 && WindowsAuraHost.run(store, saved, lingua, runtime)) { runtime.stop(); return; }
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
            WindowsCollection selectedCollection = new WindowsCollection(writer.collectionPath());
            selectedCollection.add(discovered.get(0));
            WindowsCollection reopenedCollection = new WindowsCollection(writer.collectionPath());
            reopenedCollection.load();
            if (reopenedCollection.entries.size() != 1) throw new IllegalStateException("Collection persistence failed");
            reopenedCollection.remove(reopenedCollection.entries.get(0));
            if (!Files.exists(discovered.get(0).path())) throw new IllegalStateException("Removal deleted source");
            var parsedVideo=WindowsCinema.parse("{\"items\":[{\"videoId\":\"abcdefghijk\",\"title\":\"A \\\"title\\\"\",\"channel\":\"Channel\"}]}");
            if(parsedVideo.size()!=1 || !parsedVideo.get(0).title().equals("A \"title\""))throw new IllegalStateException("Cinema data parse failed");
            Path gogRoot=sandbox.resolve("gog");Files.createDirectories(gogRoot);Files.write(gogRoot.resolve("fixture.exe"),new byte[]{0});
            String registry="HKEY_LOCAL_MACHINE\\SOFTWARE\\GOG.com\\Games\\123\n    gameName    REG_SZ    Test GOG\n    path    REG_SZ    "+gogRoot+"\n    exe    REG_SZ    fixture.exe\n";
            if(WindowsGameDiscovery.parseGog(registry).size()!=1)throw new IllegalStateException("GOG manifest recognition failed");
            Path customSteam=sandbox.resolve("custom-steam");Files.createDirectories(customSteam.resolve("steamapps"));Files.write(customSteam.resolve("steam.exe"),new byte[]{0});
            if(!customSteam.toAbsolutePath().normalize().equals(WindowsGameDiscovery.parseSteamRegistry("    SteamPath    REG_SZ    "+customSteam)))throw new IllegalStateException("Steam registry location recognition failed");
            Path epicRoot=sandbox.resolve("epic");Files.createDirectories(epicRoot);
            Path epicManifest=epicRoot.resolve("fixture.item");
            String epicInstall=gogRoot.toString().replace("\\","\\\\");
            Files.writeString(epicManifest,"{\"DisplayName\":\"Test Epic\",\"AppName\":\"fixture\",\"InstallLocation\":\""+epicInstall+"\",\"LaunchExecutable\":\"fixture.exe\"}");
            var epic=WindowsGameDiscovery.epicGames(epicRoot);
            if(epic.size()!=1||!gogRoot.resolve("fixture.exe").toAbsolutePath().normalize().equals(new WindowsDesktopCatalog().confirmedExecutable(epic.get(0))))throw new IllegalStateException("Epic manifest executable recognition failed");
            Files.writeString(epicManifest,"{\"AppName\":\"fixture\",\"InstallLocation\":\""+epicInstall+"\",\"LaunchExecutable\":\"../outside.exe\"}");
            if(WindowsGameDiscovery.epicExecutable(epicManifest,"fixture")!=null)throw new IllegalStateException("Epic path containment failed");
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
        JFrame window = new JFrame("POSTLAIN LAUNCHER");
        java.net.URL windowIcon = WindowsPoc.class.getResource("/postlain-brand.png");
        if (windowIcon != null) window.setIconImage(new javax.swing.ImageIcon(windowIcon).getImage());
        window.getRootPane().putClientProperty("postlain-runtime", runtime);
        window.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        window.getContentPane().setBackground(color(theme.background));

        Atmosphere shell = new Atmosphere(theme);
        window.getRootPane().putClientProperty("postlain-atmosphere", shell);
        shell.setLayout(new BorderLayout(0, 22));
        shell.setBackground(color(theme.background));
        shell.setBorder(BorderFactory.createEmptyBorder(22, 42, 18, 42));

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
        brand.setFont(brand.getFont().deriveFont(Font.BOLD, 19f));
        JLabel platform = new JLabel(WindowsBuildInfo.label());
        platform.setToolTipText("POSTLAIN Windows · F11");
        platform.getAccessibleContext().setAccessibleName(WindowsBuildInfo.label());
        platform.setForeground(color(theme.muted));
        platform.setFont(platform.getFont().deriveFont(Font.PLAIN, 11f));
        JPanel left = new JPanel(new BorderLayout());
        left.setOpaque(false);
        left.add(brand, BorderLayout.WEST);
        JPanel right = new JPanel(new BorderLayout());
        right.setOpaque(false);
        JLabel presence=new JLabel(" ");presence.setForeground(color(theme.text));presence.setFont(presence.getFont().deriveFont(14f));
        right.add(presence,BorderLayout.NORTH);right.add(platform, BorderLayout.SOUTH);
        int edge = Math.max(brand.getPreferredSize().width, Math.max(170,platform.getPreferredSize().width));
        left.setPreferredSize(new java.awt.Dimension(edge, 50));
        right.setPreferredSize(new java.awt.Dimension(edge, 50));
        masthead.add(left, BorderLayout.WEST);
        masthead.add(right, BorderLayout.EAST);
        top.add(masthead);
        UpdateNotice updateNotice = new UpdateNotice(theme, lingua, window);
        top.add(updateNotice);
        window.getRootPane().putClientProperty("postlain-update-notice", updateNotice);
        javax.swing.Timer noticeTimer = new javax.swing.Timer(500, event -> {
            updateNotice.render(WindowsUpdater.notice());
            platform.setToolTipText(WindowsBuildInfo.label() + " · " + WindowsUpdater.status());
            presence.setText((WindowsController.connected()?"PAD · ":"")+java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
        });
        if (!Boolean.getBoolean("postlain.window.fixture")) noticeTimer.start();

        JPanel body = new JPanel(new BorderLayout(20, 0));
        body.setOpaque(false);
        JPanel nav = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.CENTER,
                com.postlain.experience.ExperienceLayout.navGap(.65), 0));
        nav.setOpaque(false);
        nav.getAccessibleContext().setAccessibleName("POSTLAIN sections");
        JPanel pages = new JPanel(new java.awt.CardLayout());
        pages.setOpaque(false);
        Map<CoreProSessionState.View, JPanel> pageMap =
                new EnumMap<>(CoreProSessionState.View.class);
        AtomicReference<Runnable> openLibrary = new AtomicReference<>(() -> {});
        WindowsCollection savedCollection = new WindowsCollection(store.collectionPath());
        savedCollection.load();
        window.getRootPane().putClientProperty("postlain-collection",savedCollection);
        DefaultListModel<WindowsDesktopCatalog.Entry> collection = savedCollection.entries;
        WindowsArtwork artwork = new WindowsArtwork();
        pageMap.put(CoreProSessionState.View.HOME, homePage(theme, lingua, openLibrary, collection, desktopCatalog, window, savedCollection, artwork));
        pageMap.put(CoreProSessionState.View.CINEMA, com.postlain.platform.CinemaAvailability.ENABLED
            ? cinemaPage(theme, lingua, desktopCatalog, window) : cinemaLockedPage(theme, lingua));
        pageMap.put(CoreProSessionState.View.LIBRARY, libraryPage(theme, lingua, desktopCatalog, window, collection, savedCollection, artwork));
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
        footer.setFont(footer.getFont().deriveFont(Font.PLAIN, 14f));
        window.getRootPane().putClientProperty("postlain-version", platform);
        noticeTimer.addActionListener(event -> footer.setText("A / Enter    Select     B / Esc    Back     LB / RB    Tabs     ·     " + updateNotice.footerText()));
        shell.add(footer, BorderLayout.SOUTH);
        shell.add(top, BorderLayout.NORTH);
        shell.add(body, BorderLayout.CENTER);

        AtomicReference<CoreProSessionState.View> active =
                new AtomicReference<>(CoreProSessionState.View.HOME);
        Map<CoreProSessionState.View, JButton> navButtons =
                new EnumMap<>(CoreProSessionState.View.class);
        for (String section : com.postlain.platform.DesignContract.sections()) {
            CoreProSessionState.View view = CoreProSessionState.View.valueOf(section);
            JButton button = new ConsoleButton(theme, true);
            button.setHorizontalAlignment(SwingConstants.CENTER);
            button.setFocusPainted(false);
            button.setForeground(color(theme.text));
            button.setBackground(new Color(0xff121c2b, true));
            button.setOpaque(false);
            button.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(0x334d6482, true), 1),
                    BorderFactory.createEmptyBorder(12, com.postlain.experience.ExperienceLayout.navPadding(.65),
                            12, com.postlain.experience.ExperienceLayout.navPadding(.65))));
            button.getAccessibleContext().setAccessibleName(lingua.text(navKey(view)));
            button.setAction(new AbstractAction(lingua.text(navKey(view))) {
                @Override public void actionPerformed(java.awt.event.ActionEvent event) {
                    showSection(runtime, active, pages, navButtons, theme, view);
                }
            });
            button.setText(lingua.text(navKey(view)));
            button.setFont(button.getFont().deriveFont(Font.PLAIN, 21f));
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
            footer.setText(updateNotice.footerText());
            for (JPanel page : pageMap.values()) updatePageLabels(page, lingua);
            updateNotice.render(WindowsUpdater.notice());
        };
        refreshLabels.set(updateLabels);
        Runnable next = () -> dispatch(runtime, active, pages, navButtons, theme,
                CoreProInputContract.Action.NEXT_SECTION);
        Runnable previous = () -> dispatch(runtime, active, pages, navButtons, theme,
                CoreProInputContract.Action.PREVIOUS_SECTION);
        Runnable back = () -> dispatch(runtime, active, pages, navButtons, theme, CoreProInputContract.Action.BACK);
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
        // Borderless fullscreen is the console's default, not a maximized decorated window.
        window.getRootPane().putClientProperty("postlain-windowed-bounds", window.getBounds());
        window.setUndecorated(true);
        window.setBounds(window.getGraphicsConfiguration().getBounds());
        window.addWindowListener(new WindowAdapter() {
            @Override public void windowIconified(WindowEvent event) { runtime.background(); }
            @Override public void windowDeiconified(WindowEvent event) { runtime.foreground(); }
            @Override public void windowClosed(WindowEvent event) {
                // Changing native window decorations recreates the peer, not the application.
                if (window.isDisplayable() || Boolean.TRUE.equals(window.getRootPane().getClientProperty("postlain-shutdown"))) return;
                window.getRootPane().putClientProperty("postlain-shutdown", Boolean.TRUE);
                noticeTimer.stop();
                runtime.stop();
                WindowsUpdater.onExit();
                if (WindowsUpdater.available()) System.exit(0);
            }
        });
        updateLabels.run();
        WindowsController.attach(window, next, previous, back);
        window.setVisible(true);
        showSection(runtime, active, pages, navButtons, theme, CoreProSessionState.View.HOME);
        if (!Boolean.getBoolean("postlain.window.fixture")) {
            Runnable refreshGames=()->WindowsDiscoverySession.refresh(window,desktopCatalog,savedCollection);
            window.getRootPane().putClientProperty("postlain-discover",refreshGames);
            refreshGames.run();
            javax.swing.Timer discoveryTimer=new javax.swing.Timer(90000,ev->{if(window.isActive())refreshGames.run();}); discoveryTimer.start();
            window.addWindowListener(new WindowAdapter(){ @Override public void windowClosed(WindowEvent ev){if(!window.isDisplayable())discoveryTimer.stop();}});
            WindowsScene.boot(window, lingua, () -> navButtons.get(CoreProSessionState.View.HOME).requestFocusInWindow());
            WindowsExperience.attachAudio(window);
            javax.swing.Timer ambient = new javax.swing.Timer(33, e -> { if (window.isShowing() && !window.getGlassPane().isVisible() && WindowsExperience.motion()) shell.repaint(); });
            ambient.start();
            window.addWindowListener(new WindowAdapter(){ @Override public void windowClosed(WindowEvent e){ if(!window.isDisplayable()) ambient.stop(); } });
        }
    }

    private static JPanel homePage(PrismTheme theme, LinguaRuntime lingua,
                                    AtomicReference<Runnable> openLibrary,
                                    DefaultListModel<WindowsDesktopCatalog.Entry> collection,
                                    WindowsDesktopCatalog catalog, JFrame window, WindowsCollection saved, WindowsArtwork artwork) {
        JPanel page = new JPanel(new BorderLayout(0, 18));
        page.setOpaque(false);
        JPanel hero = new JPanel(new java.awt.GridBagLayout());
        hero.setOpaque(false);
        JPanel copy = new JPanel();
        copy.setOpaque(false);
        copy.setLayout(new BoxLayout(copy, BoxLayout.Y_AXIS));
        JLabel eyebrow = new JLabel();
        eyebrow.setText("POSTLAIN");
        eyebrow.setForeground(color(theme.accent));
        eyebrow.setFont(eyebrow.getFont().deriveFont(Font.BOLD, 14f));
        JLabel heading = new JLabel();
        heading.setName("heading:home.collection");
        heading.setForeground(color(theme.text));
        heading.setFont(heading.getFont().deriveFont(Font.PLAIN, (float) com.postlain.experience.ExperienceScene.HERO_TITLE_SIZE));
        hero.addComponentListener(new ComponentAdapter(){ @Override public void componentResized(ComponentEvent event){ heading.setFont(heading.getFont().deriveFont(Font.PLAIN,Math.max(30f,Math.min(76f,hero.getWidth()/23f)))); } });
        JLabel detail = new JLabel();
        detail.setName("copy:home.empty");
        detail.setForeground(color(theme.muted));
        detail.setFont(detail.getFont().deriveFont(16f));
        JButton library = actionButton(theme, lingua, "home.add"); library.putClientProperty("postlain-primary",true);
        library.addActionListener(event -> openLibrary.get().run());
        JButton launch = actionButton(theme, lingua, "home.play"); launch.putClientProperty("postlain-primary",true);
        launch.setEnabled(false);
        JList<WindowsDesktopCatalog.Entry> rail = new JList<>(collection);
        styleGrid(rail, theme, saved, artwork);
        rail.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        rail.setLayoutOrientation(JList.HORIZONTAL_WRAP);
        rail.setVisibleRowCount(1);
        rail.setFixedCellWidth(com.postlain.experience.ExperienceLayout.px(com.postlain.experience.ExperienceTokens.HOME_SLOT_WIDTH, .65));
        rail.setFixedCellHeight(190);
        Runnable sync = () -> {
            WindowsDesktopCatalog.Entry selected = rail.getSelectedValue();
            heading.setName(selected == null ? "heading:home.collection" : null);
            detail.setName(selected == null ? "copy:home.empty" : null);
            heading.setText(selected == null ? lingua.text("home.collection") : selected.name());
            eyebrow.setText(selected == null ? "POSTLAIN" : lingua.text("home.selected"));
            Atmosphere scene = (Atmosphere) window.getRootPane().getClientProperty("postlain-atmosphere");
            scene.setArtwork(saved.artwork(selected), artwork);
            detail.setText(selected == null ? lingua.text("home.empty") : selected.source().name().replace('_', ' '));
            launch.setEnabled(selected != null);
            launch.setVisible(selected != null);
        };
        rail.addListSelectionListener(event -> sync.run());
        collection.addListDataListener(new javax.swing.event.ListDataListener() {
            public void intervalAdded(javax.swing.event.ListDataEvent e) { if (rail.isSelectionEmpty()) rail.setSelectedIndex(0); }
            public void intervalRemoved(javax.swing.event.ListDataEvent e) { sync.run(); }
            public void contentsChanged(javax.swing.event.ListDataEvent e) { sync.run(); }
        });
        launch.addActionListener(event -> {
            if (rail.getSelectedValue() == null) return;
            try { catalog.launch(rail.getSelectedValue()); saved.markPlayed(rail.getSelectedValue()); }
            catch (IOException failure) { showLaunchError(window, lingua); }
        });
        JPanel actions = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 12, 0));
        actions.setOpaque(false);
        actions.add(launch); actions.add(library);
        eyebrow.setAlignmentX(Component.LEFT_ALIGNMENT); heading.setAlignmentX(Component.LEFT_ALIGNMENT); detail.setAlignmentX(Component.LEFT_ALIGNMENT); actions.setAlignmentX(Component.LEFT_ALIGNMENT);
        copy.add(eyebrow); copy.add(Box.createVerticalStrut(12)); copy.add(heading);
        copy.add(Box.createVerticalStrut(10)); copy.add(detail);
        copy.add(Box.createVerticalStrut(24)); copy.add(actions);
        java.awt.GridBagConstraints g = new java.awt.GridBagConstraints();
        g.weightx = 1; g.anchor = java.awt.GridBagConstraints.WEST;
        g.insets = new java.awt.Insets(24, com.postlain.experience.ExperienceLayout.px(com.postlain.experience.ExperienceScene.HERO_LEFT,.8), 24, 28);
        hero.add(copy, g);
        page.add(hero, BorderLayout.CENTER);
        JScrollPane railScroll = new JScrollPane(rail);
        styleScroll(railScroll, theme);
        railScroll.setPreferredSize(new java.awt.Dimension(100, 235));
        JPanel collectionRail = new JPanel(new BorderLayout(0, 12)); collectionRail.setOpaque(false);
        JLabel collectionTitle = new JLabel(); collectionTitle.setName("heading:library.all"); collectionTitle.setForeground(color(theme.text)); collectionTitle.setFont(collectionTitle.getFont().deriveFont(19f));
        collectionRail.add(collectionTitle, BorderLayout.NORTH); collectionRail.add(railScroll, BorderLayout.CENTER);
        railScroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_NEVER);
        railScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        rail.putClientProperty("postlain-rail", Boolean.TRUE);
        rail.addListSelectionListener(event -> {
            if (event.getValueIsAdjusting() || rail.getSelectedIndex() < 0) return;
            javax.swing.JViewport viewport = railScroll.getViewport();
            int step = Math.max(1, rail.getFixedCellWidth());
            int first = viewport.getViewPosition().x / step;
            int visible = com.postlain.experience.ExperienceFocus.visibleCount(viewport.getExtentSize().width, step);
            int target = com.postlain.experience.ExperienceFocus.edgeFirst(collection.size(), visible, first, rail.getSelectedIndex());
            if (target != first) viewport.setViewPosition(new java.awt.Point(target * step, 0));
        });
        rail.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke("ENTER"), "launch-selected");
        rail.getActionMap().put("launch-selected", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent event) { launch.doClick(); }
        });
        page.add(collectionRail, BorderLayout.SOUTH);
        Runnable railVisibility = () -> collectionRail.setVisible(!collection.isEmpty());
        collection.addListDataListener(new javax.swing.event.ListDataListener(){public void intervalAdded(javax.swing.event.ListDataEvent e){railVisibility.run();}public void intervalRemoved(javax.swing.event.ListDataEvent e){railVisibility.run();}public void contentsChanged(javax.swing.event.ListDataEvent e){railVisibility.run();}}); railVisibility.run();
        if (!collection.isEmpty()) rail.setSelectedIndex(0);
        sync.run();
        window.getRootPane().putClientProperty("postlain-home-refresh", sync);
        return page;
    }

    private static JPanel libraryPage(PrismTheme theme, LinguaRuntime lingua,
                                      WindowsDesktopCatalog catalog, JFrame window,
                                      DefaultListModel<WindowsDesktopCatalog.Entry> model, WindowsCollection saved, WindowsArtwork artwork) {
        JPanel page = new JPanel(new BorderLayout(0, 14));
        page.setOpaque(false);
        page.setBorder(BorderFactory.createEmptyBorder(12, 28, 12, 28));
        JLabel title = new JLabel();
        title.setName("heading:system.games");
        title.setForeground(color(theme.text));
        title.setFont(title.getFont().deriveFont(Font.PLAIN, 34f));
        page.add(title, BorderLayout.NORTH);

        DefaultListModel<WindowsDesktopCatalog.Entry> filtered = new DefaultListModel<>();
        JList<WindowsDesktopCatalog.Entry> games = new JList<>(filtered);
        javax.swing.JTextField search = new javax.swing.JTextField();
        search.setToolTipText(lingua.text("library.search_hint"));
        search.getAccessibleContext().setAccessibleName(lingua.text("library.search"));
        search.setBackground(new Color(0x20364b)); search.setForeground(color(theme.text)); search.setCaretColor(color(theme.text)); search.setFont(search.getFont().deriveFont(17f));
        search.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(color(theme.muted)),BorderFactory.createEmptyBorder(8,12,8,12)));
        JPanel filterHeader = new JPanel(new BorderLayout(18,0)); filterHeader.setOpaque(false);
        filterHeader.add(title,BorderLayout.CENTER);
        JPanel searchBox=new JPanel(new BorderLayout(8,0)); searchBox.setOpaque(false);
        JLabel searchLabel=new JLabel(lingua.text("library.search")); searchLabel.setName("label:library.search"); searchLabel.setForeground(color(theme.muted)); searchLabel.setLabelFor(search);
        JButton clear=new ConsoleButton(theme,false); clear.setText("×"); clear.getAccessibleContext().setAccessibleName(lingua.text("library.search")); clear.addActionListener(e->{search.setText("");search.requestFocusInWindow();});
        searchBox.add(searchLabel,BorderLayout.WEST);searchBox.add(search,BorderLayout.CENTER);searchBox.add(clear,BorderLayout.EAST); filterHeader.add(searchBox,BorderLayout.EAST);
        search.setPreferredSize(new java.awt.Dimension(260,36)); page.add(filterHeader,BorderLayout.NORTH);
        JComboBox<String> mode=new JComboBox<>(new String[]{"All","Recently played","Favorites"}); searchBox.add(mode,BorderLayout.NORTH);
        Runnable filter = () -> {
            var selected = games.getSelectedValue();
            String query = search.getText().strip().toLowerCase(Locale.ROOT);
            filtered.clear();
            java.util.List<WindowsDesktopCatalog.Entry> visible=new java.util.ArrayList<>();
            for(int i=0;i<model.size();i++){var item=model.get(i);if(item.name().toLowerCase(Locale.ROOT).contains(query)&&(mode.getSelectedIndex()==0||mode.getSelectedIndex()==1&&saved.played(item)>0||mode.getSelectedIndex()==2&&saved.favorite(item)))visible.add(item);}
            if(mode.getSelectedIndex()==1)visible.sort(java.util.Comparator.comparingLong(saved::played).reversed()); for(var item:visible)filtered.addElement(item);
            if(selected!=null) games.setSelectedValue(selected,true);
        };
        mode.addActionListener(ev->filter.run());
        search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
            public void insertUpdate(javax.swing.event.DocumentEvent e){filter.run();}
            public void removeUpdate(javax.swing.event.DocumentEvent e){filter.run();}
            public void changedUpdate(javax.swing.event.DocumentEvent e){filter.run();}
        });
        model.addListDataListener(new javax.swing.event.ListDataListener(){
            public void intervalAdded(javax.swing.event.ListDataEvent e){filter.run();}
            public void intervalRemoved(javax.swing.event.ListDataEvent e){filter.run();}
            public void contentsChanged(javax.swing.event.ListDataEvent e){filter.run();}
        });
        filter.run();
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
        styleGrid(games, theme, saved, artwork);
        JScrollPane scroll = new JScrollPane(games);
        adaptiveGallery(games, scroll);
        styleScroll(scroll, theme);
        JPanel gallery=new JPanel(new java.awt.CardLayout());gallery.setOpaque(false);gallery.add(scroll,"content");
        JPanel empty=emptyGallery(theme,lingua,"library.empty","library.add",()->{});gallery.add(empty,"empty");page.add(gallery,BorderLayout.CENTER);
        Runnable showGallery=()->{ ((java.awt.CardLayout)gallery.getLayout()).show(gallery,filtered.isEmpty()?"empty":"content"); JLabel message=(JLabel)empty.getClientProperty("message"); message.setName("message:"+(model.isEmpty()?"library.empty":"library.no_results")); updateLabel(message,lingua); ((JButton)empty.getClientProperty("action")).setVisible(model.isEmpty()); };
        filtered.addListDataListener(new javax.swing.event.ListDataListener(){public void intervalAdded(javax.swing.event.ListDataEvent e){showGallery.run();}public void intervalRemoved(javax.swing.event.ListDataEvent e){showGallery.run();}public void contentsChanged(javax.swing.event.ListDataEvent e){showGallery.run();}});showGallery.run();

        JLabel status = new JLabel();
        status.setName(model.isEmpty()?"message:library.empty":"count:library.count");
        status.putClientProperty("postlain-count", model.size());
        status.setForeground(color(theme.muted));
        model.addListDataListener(new javax.swing.event.ListDataListener(){
            private void update(){status.setName(model.isEmpty()?"message:library.empty":"count:library.count");status.putClientProperty("postlain-count",model.size());updateLabel(status,lingua);}
            public void intervalAdded(javax.swing.event.ListDataEvent e){update();}
            public void intervalRemoved(javax.swing.event.ListDataEvent e){update();}
            public void contentsChanged(javax.swing.event.ListDataEvent e){update();}
        });
        JButton scan = actionButton(theme, lingua, "status.check"); scan.setName("button:windows.scan"); scan.setText("Scan games");
        JButton add = actionButton(theme, lingua, "library.add"); filterHeader.add(add,BorderLayout.WEST);
        ((JButton)empty.getClientProperty("action")).addActionListener(e->add.doClick());
        JButton launch = actionButton(theme, lingua, "home.play");
        launch.setEnabled(false);
        games.addListSelectionListener(event -> launch.setEnabled(games.getSelectedValue() != null));
        Runnable launchSelected = () -> {
            WindowsDesktopCatalog.Entry entry = games.getSelectedValue();
            if (entry == null) return;
            try { catalog.launch(entry); saved.markPlayed(entry); }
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
        scan.addActionListener(event -> WindowsDiscoverySession.refresh(window,catalog,saved));
        window.getRootPane().putClientProperty("postlain-discovery-status",status);
        window.getRootPane().putClientProperty("postlain-discovery-button",scan);
        add.addActionListener(event -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle(lingua.text("library.add_title"));
            chooser.setFileFilter(new FileNameExtensionFilter(
                    "Windows shortcuts and applications", "lnk", "url", "exe"));
            if (chooser.showOpenDialog(window) != JFileChooser.APPROVE_OPTION) return;
            try {
                WindowsDesktopCatalog.Entry entry = catalog.userSelected(chooser.getSelectedFile().toPath());
                saved.add(entry);
                games.setSelectedValue(entry, true);
                status.setText(lingua.format("library.count", model.size()));
            } catch (IOException failure) {
                showLaunchError(window, lingua);
            }
        });
        JButton cover = new ConsoleButton(theme, false);
        cover.setName("button:games.artwork");
        cover.setText(lingua.text("games.artwork"));
        cover.addActionListener(event -> {
            var selected = games.getSelectedValue();
            if (selected == null) return;
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(new FileNameExtensionFilter("Images", "png", "jpg", "jpeg", "bmp"));
            if (chooser.showOpenDialog(window) != JFileChooser.APPROVE_OPTION) return;
            Path file = chooser.getSelectedFile().toPath();
            try {
                WindowsArtwork.read(file);
                saved.setArtwork(selected, file);
                games.repaint();
                Object refresh = window.getRootPane().getClientProperty("postlain-home-refresh");
                if (refresh instanceof Runnable action) action.run();
            } catch (IOException failure) { showLaunchError(window, lingua); }
        });
        JButton remove = new ConsoleButton(theme, false);
        remove.setName("button:library.remove");
        remove.setText(lingua.text("library.remove"));
        remove.addActionListener(event -> {
            var selected = games.getSelectedValue();
            if (selected == null) return;
            if (JOptionPane.showConfirmDialog(window, selected.name(), lingua.text("library.remove"),
                    JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            try { saved.remove(selected); } catch (IOException failure) { showLaunchError(window, lingua); }
        });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 12, 0));
        actions.setOpaque(false);
        actions.add(scan); actions.add(launch); actions.add(cover); actions.add(remove);
        JButton favorite = actionButton(theme,lingua,"windows.favorite"); favorite.setText("☆ "+WindowsExperience.label(lingua,"windows.favorite")); actions.add(favorite);
        favorite.addActionListener(ev->{var entry=games.getSelectedValue();if(entry!=null)try{saved.toggleFavorite(entry);if(mode.getSelectedIndex()==2)filter.run();favorite.setText(saved.favorite(entry)?"★ "+WindowsExperience.label(lingua,"windows.favorite"):"☆ "+WindowsExperience.label(lingua,"windows.favorite"));}catch(IOException ex){showLaunchError(window,lingua);}});
        Runnable selection=()->{var entry=games.getSelectedValue();cover.setVisible(entry!=null);remove.setVisible(entry!=null);launch.setVisible(entry!=null);favorite.setVisible(entry!=null);favorite.setText(saved.favorite(entry)?"★ "+WindowsExperience.label(lingua,"windows.favorite"):"☆ "+WindowsExperience.label(lingua,"windows.favorite"));}; games.addListSelectionListener(ev->selection.run());selection.run();
        JPanel footer = new JPanel(new BorderLayout(0, 8));
        footer.setOpaque(false);
        footer.add(status, BorderLayout.NORTH);
        footer.add(actions, BorderLayout.SOUTH);
        page.add(footer, BorderLayout.SOUTH);
        return page;
    }

    private static JPanel cinemaLockedPage(PrismTheme theme, LinguaRuntime lingua) {
        JPanel page = new JPanel(new java.awt.GridBagLayout());
        page.setOpaque(false);
        JLabel message = new JLabel(com.postlain.platform.CinemaAvailability.message(lingua.selected()), SwingConstants.CENTER);
        message.setForeground(color(theme.text));
        message.setFont(message.getFont().deriveFont(Font.PLAIN, 24f));
        page.add(message);
        lingua.addListener((locale, revision) -> SwingUtilities.invokeLater(() ->
            message.setText(com.postlain.platform.CinemaAvailability.message(locale))));
        return page;
    }

    private static JPanel cinemaPage(PrismTheme theme, LinguaRuntime lingua,
                                     WindowsDesktopCatalog catalog, JFrame window) {
        JPanel page = new JPanel(new BorderLayout(0, 14));
        page.setOpaque(false);
        page.setBorder(BorderFactory.createEmptyBorder(12, 28, 12, 28));
        JLabel title = new JLabel();
        title.setName("heading:cinema.space");
        title.setForeground(color(theme.text));
        title.setFont(title.getFont().deriveFont(Font.PLAIN, 34f));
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
        styleGrid(videos, theme, null, null);
        JScrollPane scroll = new JScrollPane(videos);
        adaptiveGallery(videos, scroll);
        styleScroll(scroll, theme);
        JPanel gallery=new JPanel(new java.awt.CardLayout());gallery.setOpaque(false);gallery.add(scroll,"content");
        JPanel empty=emptyGallery(theme,lingua,"cinema.empty_local","cinema.add_folder",()->{});gallery.add(empty,"empty");page.add(gallery,BorderLayout.CENTER);
        Runnable showGallery=()->((java.awt.CardLayout)gallery.getLayout()).show(gallery,model.isEmpty()?"empty":"content");
        model.addListDataListener(new javax.swing.event.ListDataListener(){public void intervalAdded(javax.swing.event.ListDataEvent e){showGallery.run();}public void intervalRemoved(javax.swing.event.ListDataEvent e){showGallery.run();}public void contentsChanged(javax.swing.event.ListDataEvent e){showGallery.run();}});showGallery.run();

        JLabel status = new JLabel();
        status.setName("message:cinema.empty_local");
        status.setForeground(color(theme.muted));
        JButton folder = actionButton(theme, lingua, "cinema.add_folder");
        ((JButton)empty.getClientProperty("action")).addActionListener(e->folder.doClick());
        JButton play = actionButton(theme, lingua, "home.play");
        play.setEnabled(false);
        videos.addListSelectionListener(event -> play.setEnabled(videos.getSelectedValue() != null));
        Runnable playSelected = () -> {
            Path selected = videos.getSelectedValue();
            if (selected == null) return;
            try { java.util.List<String> queue=new java.util.ArrayList<>();for(int i=0;i<model.size();i++)queue.add(model.get(i).toString());WindowsPlayer.open("local",queue,videos.getSelectedIndex()); }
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
        java.util.prefs.Preferences localMedia=java.util.prefs.Preferences.userNodeForPackage(WindowsPoc.class);
        java.util.function.Consumer<Path> refreshMedia=directory->{
            folder.setEnabled(false);
            status.setText("Scanning…");
            new SwingWorker<java.util.List<Path>,Void>(){
                protected java.util.List<Path> doInBackground() throws Exception{return catalog.videoFiles(directory);}
                protected void done(){folder.setEnabled(true);try{
                    java.util.List<Path> found=get();model.clear();for(Path video:found)model.addElement(video);
                    status.setText(found.isEmpty()?lingua.text("cinema.empty_local"):lingua.format("locale.sample",found.size()));
                    if(!found.isEmpty())videos.setSelectedIndex(0);
                }catch(Exception error){status.setText(lingua.text("cinema.empty_local"));}}
            }.execute();
        };
        folder.addActionListener(event -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle(lingua.text("cinema.add_folder"));
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            chooser.setAcceptAllFileFilterUsed(false);
            if (chooser.showOpenDialog(window) != JFileChooser.APPROVE_OPTION) return;
            Path selected=chooser.getSelectedFile().toPath();
            localMedia.put("cinema.local.folder",selected.toString());
            refreshMedia.accept(selected);
        });
        if(!Boolean.getBoolean("postlain.window.fixture")){
            String previous=localMedia.get("cinema.local.folder","");
            if(!previous.isBlank())try{Path path=Path.of(previous);if(Files.isDirectory(path))refreshMedia.accept(path);}catch(RuntimeException ignored){}
        }
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 12, 0));
        actions.setOpaque(false);
        actions.add(folder); actions.add(play);
        JPanel footer = new JPanel(new BorderLayout(0, 8));
        footer.setOpaque(false);
        footer.add(status, BorderLayout.NORTH);
        footer.add(actions, BorderLayout.SOUTH);
        page.add(footer, BorderLayout.SOUTH);
        JPanel sourceShell = new JPanel(new BorderLayout(32,0)); sourceShell.setBorder(BorderFactory.createEmptyBorder(12,28,12,28)); sourceShell.setOpaque(false);
        JPanel sourceRail = new JPanel(); sourceRail.setOpaque(false); sourceRail.setLayout(new BoxLayout(sourceRail,BoxLayout.Y_AXIS)); sourceRail.setPreferredSize(new Dimension(205,100));
        JButton youtube = new ConsoleButton(theme,false); youtube.setText("YouTube"); youtube.setAlignmentX(Component.LEFT_ALIGNMENT); youtube.setMaximumSize(new Dimension(205,60));
        JButton local = actionButton(theme,lingua,"cinema.section.local"); local.setAlignmentX(Component.LEFT_ALIGNMENT); local.setMaximumSize(new Dimension(205,60));
        sourceRail.add(youtube); sourceRail.add(Box.createVerticalStrut(12)); sourceRail.add(local);
        JPanel sources = new JPanel(new java.awt.CardLayout()); sources.setOpaque(false);
        JPanel youtubePage=WindowsCinema.panel(theme,lingua,window);
        sources.add(youtubePage,"youtube"); sources.add(page,"local");
        Runnable selectYoutube = () -> { ((java.awt.CardLayout)sources.getLayout()).show(sources,"youtube"); youtube.putClientProperty("postlain-active",true); local.putClientProperty("postlain-active",false); youtube.repaint(); local.repaint(); };
        youtube.addActionListener(event -> selectYoutube.run());
        local.addActionListener(event -> { ((java.awt.CardLayout)sources.getLayout()).show(sources,"local"); youtube.putClientProperty("postlain-active",false); local.putClientProperty("postlain-active",true); youtube.repaint(); local.repaint(); });
        sourceShell.add(sourceRail,BorderLayout.WEST); sourceShell.add(sources,BorderLayout.CENTER); selectYoutube.run();
        return sourceShell;
    }

    private static JPanel emptyGallery(PrismTheme theme,LinguaRuntime lingua,String key,String action,Runnable run) {
        JPanel page=new JPanel(new java.awt.GridBagLayout());page.setOpaque(false);
        JPanel content=new JPanel();content.setOpaque(false);content.setLayout(new BoxLayout(content,BoxLayout.Y_AXIS));
        JLabel mark=new JLabel(new WindowsAuraIcon(key.startsWith("cinema")?"play":"library",64));mark.setFont(mark.getFont().deriveFont(Font.PLAIN,60f));mark.setForeground(color(theme.accent));mark.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel title=new JLabel();title.setName("message:"+key);title.setFont(title.getFont().deriveFont(Font.PLAIN,19f));title.setForeground(color(theme.text));title.setAlignmentX(Component.CENTER_ALIGNMENT);updateLabel(title,lingua);
        JButton button=actionButton(theme,lingua,action);button.putClientProperty("postlain-primary",true);button.setAlignmentX(Component.CENTER_ALIGNMENT);button.addActionListener(e->run.run());
        content.add(mark);content.add(Box.createVerticalStrut(12));content.add(title);content.add(Box.createVerticalStrut(24));content.add(button);page.add(content);page.putClientProperty("action",button);page.putClientProperty("message",title);return page;
    }

    private static JButton actionButton(PrismTheme theme, LinguaRuntime lingua, String key) {
        JButton button = new ConsoleButton(theme, false);
        button.setName("button:" + key);
        button.setText(WindowsExperience.label(lingua,key));
        button.setForeground(color(theme.text));
        button.setBackground(new Color(0xff142235, true));
        button.setOpaque(false);
        button.setFocusPainted(true);
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x55718da8, true), 1),
                BorderFactory.createEmptyBorder(14, 26, 14, 26)));
        button.getAccessibleContext().setAccessibleName(WindowsExperience.label(lingua,key));
        return button;
    }

    private static void showLaunchError(JFrame window, LinguaRuntime lingua) {
        JOptionPane.showMessageDialog(window,
                "vi".equals(lingua.locale().getLanguage())
                        ? "Không thể mở mục đã chọn." : "Couldn't open the selected item.",
                "POSTLAIN", JOptionPane.ERROR_MESSAGE);
    }

    private static boolean isFullscreen(JFrame window) {
        return window.isUndecorated();
    }

    private static void toggleFullscreen(JFrame window) {
        boolean fullscreen = isFullscreen(window);
        java.awt.Rectangle bounds = window.getGraphicsConfiguration().getBounds();
        if (!fullscreen) window.getRootPane().putClientProperty("postlain-windowed-bounds", window.getBounds());
        Component focused = window.getFocusOwner();
        window.dispose();
        window.setUndecorated(!fullscreen);
        window.setExtendedState(JFrame.NORMAL);
        if (fullscreen) {
            Object previous = window.getRootPane().getClientProperty("postlain-windowed-bounds");
            if (previous instanceof java.awt.Rectangle restored) window.setBounds(restored);
            else { window.setSize(1280, 720); window.setLocationRelativeTo(null); }
        } else window.setBounds(bounds);
        window.setVisible(true);
        if (focused != null) focused.requestFocusInWindow();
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
        page.setOpaque(false);
        page.setBorder(BorderFactory.createEmptyBorder(12, 28, 12, 28));
        JLabel title = new JLabel();
        title.setName("heading:nav.system");
        title.setForeground(color(theme.text));
        title.setFont(title.getFont().deriveFont(Font.PLAIN, 34f));
        JPanel settings = new JPanel();
        settings.setLayout(new BoxLayout(settings, BoxLayout.Y_AXIS));
        settings.setOpaque(false);
        JLabel languageLabel = new JLabel();
        languageLabel.setName("label:language.interface");
        languageLabel.setForeground(color(theme.text));
        java.util.ArrayList<String> choices = new java.util.ArrayList<>();
        choices.add(ExperiencePreferences.SYSTEM);
        choices.addAll(BundledCatalogs.LANGUAGES);
        JComboBox<String> language = new JComboBox<>(choices.toArray(new String[0]));
        language.setBackground(new Color(0x24394e)); language.setForeground(color(theme.text)); language.setFont(language.getFont().deriveFont(17f));
        language.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean selected, boolean focused) {
                String label = value == null ? "" : lingua.text("language." + value);
                Component c = super.getListCellRendererComponent(list, label, index, selected, focused);
                c.setBackground(selected?new Color(0x395b78):new Color(0x203449));c.setForeground(color(theme.text));return c;
            }
        });
        languageLabel.setLabelFor(language);
        String selected = initial.language();
        language.setSelectedItem(ExperiencePreferences.SYSTEM.equals(selected)
                || BundledCatalogs.LANGUAGES.contains(selected) ? selected : null);
        JButton fullscreen = new ConsoleButton(theme, false);
        fullscreen.setName("button:appearance.fullscreen");
        fullscreen.addActionListener(event -> toggleFullscreen(window));
        javax.swing.JCheckBox motion=new javax.swing.JCheckBox(lingua.text("appearance.motion"),WindowsExperience.motion()); motion.setOpaque(false);motion.setForeground(color(theme.text));motion.addActionListener(ev->WindowsExperience.setMotion(motion.isSelected()));
        javax.swing.JCheckBox audio=new javax.swing.JCheckBox(lingua.text("audio.navigation"),WindowsExperience.audio());audio.setOpaque(false);audio.setForeground(color(theme.text));audio.addActionListener(ev->WindowsExperience.setAudio(audio.isSelected()));
        settings.add(systemGroup(theme, "system.group.appearance", fullscreen,motion,audio));
        JPanel languageRow = new JPanel(new BorderLayout(16, 0));
        languageRow.setOpaque(false);
        languageRow.add(languageLabel, BorderLayout.WEST);
        languageRow.add(language, BorderLayout.EAST);
        settings.add(systemGroup(theme, "language.title", languageRow));
        page.add(title, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(settings);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(20);
        page.add(scroll, BorderLayout.CENTER);
        JButton diagnostics = new ConsoleButton(theme, false);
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
        JButton updates = new ConsoleButton(theme, false);
        updates.setName("button:updates.check");
        JLabel build = new JLabel(WindowsBuildInfo.label());
        build.setForeground(color(theme.text));
        JLabel updateStatus = new JLabel(WindowsUpdater.status());
        updateStatus.setForeground(color(theme.text));
        updates.addActionListener(event -> {
            updates.setEnabled(false);
            updateStatus.setText(lingua.text("system.update.checking"));
            WindowsUpdater.checkNow(() -> {
                String key = switch (WindowsUpdater.notice().phase()) {
                    case UP_TO_DATE -> "system.update.current";
                    case READY -> "system.update.available";
                    case RETRYING, INACTIVE -> "system.update.failed";
                    default -> null;
                };
                String state = key == null ? WindowsUpdater.status() : lingua.text(key);
                long latest = WindowsUpdater.latestVerified();
                updateStatus.setText(latest > 0 ? state + " · " + latest : state);
                updateStatus.setToolTipText(WindowsUpdater.status());
                updates.setEnabled(true);
            });
        });
        JPanel updateActions = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
        updateActions.setOpaque(false);
        updateActions.add(updates);
        updateActions.add(diagnostics);
        JButton controllerInfo=actionButton(theme,lingua,"system.controllers"); controllerInfo.addActionListener(ev->JOptionPane.showMessageDialog(window,"XInput · D-pad / A / B / LB / RB","POSTLAIN",JOptionPane.INFORMATION_MESSAGE));
        settings.add(systemGroup(theme,"system.group.device",controllerInfo));
        JButton scanNow=actionButton(theme,lingua,"windows.scan");scanNow.setText("Scan games");scanNow.addActionListener(ev->{Object action=window.getRootPane().getClientProperty("postlain-discover");if(action instanceof Runnable r)r.run();});
        settings.add(systemGroup(theme,"system.group.library",scanNow));
        settings.add(systemGroup(theme, "system.group.support", build, updateStatus, updateActions));
        JPanel groupRail=new JPanel();groupRail.setOpaque(false);groupRail.setLayout(new BoxLayout(groupRail,BoxLayout.Y_AXIS));
        groupRail.setPreferredSize(new Dimension(320,100));
        JPanel groupCards=new JPanel(new java.awt.CardLayout());groupCards.setOpaque(false);
        String[] groupKeys={"system.group.appearance","language.title","system.group.device","system.group.library","system.group.support"};
        Component[] sections=settings.getComponents(); settings.removeAll();
        for(int i=0;i<sections.length;i++){ final String id=groupKeys[i]; JPanel section=(JPanel)sections[i];
            JPanel surface=new JPanel(new BorderLayout());surface.setOpaque(false);surface.setBorder(BorderFactory.createEmptyBorder(24,32,24,32));surface.add(section,BorderLayout.NORTH); groupCards.add(surface,id);
            JButton choice=actionButton(theme,lingua,id);choice.setHorizontalAlignment(SwingConstants.LEADING);choice.setMaximumSize(new Dimension(Integer.MAX_VALUE,60));choice.setPreferredSize(new Dimension(320,60));
            choice.addActionListener(e->{((java.awt.CardLayout)groupCards.getLayout()).show(groupCards,id);for(Component c:groupRail.getComponents())if(c instanceof JButton b){b.putClientProperty("postlain-active",b==choice);b.repaint();}});
            groupRail.add(choice);groupRail.add(Box.createVerticalStrut(8));if(i==0)choice.putClientProperty("postlain-active",true);
        }
        JPanel systemBody=new JPanel(new BorderLayout(36,0));systemBody.setOpaque(false);systemBody.add(groupRail,BorderLayout.WEST);systemBody.add(groupCards,BorderLayout.CENTER);scroll.setViewportView(systemBody);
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

    private static JPanel systemGroup(PrismTheme theme, String key, JComponent... controls) {
        JPanel section = new JPanel();
        section.setLayout(new BoxLayout(section, BoxLayout.Y_AXIS));
        section.setOpaque(false);
        section.setBorder(BorderFactory.createEmptyBorder(8, 0, 18, 0));
        JLabel heading = new JLabel();
        heading.setName("heading:" + key);
        heading.setFont(heading.getFont().deriveFont(Font.PLAIN, 27f));
        heading.setForeground(color(theme.text));
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        section.add(heading);
        for (JComponent control : controls) {
            control.setAlignmentX(Component.LEFT_ALIGNMENT);
            Dimension preferred = control.getPreferredSize();
            control.setMaximumSize(new Dimension(Integer.MAX_VALUE, Math.max(36, preferred.height)));
            section.add(Box.createVerticalStrut(8));
            section.add(control);
        }
        section.setAlignmentX(Component.LEFT_ALIGNMENT);
        return section;
    }

    private static void updatePageLabels(JPanel page, LinguaRuntime lingua) {
        for (Component child : page.getComponents()) {
            if (child instanceof JScrollPane scroll && scroll.getViewport().getView() instanceof JPanel content) {
                updatePanelLabels(content, lingua);
            }
            if (child instanceof JLabel) updateLabel((JLabel) child, lingua);
            if (child instanceof JPanel) updatePanelLabels((JPanel) child, lingua);
            if (child instanceof JScrollPane sc && sc.getViewport().getView() instanceof JPanel contents) updatePanelLabels(contents, lingua);
            if (child instanceof JButton) {
                JButton button = (JButton) child;
                if (button.getName() != null && button.getName().startsWith("button:")) {
                    String key = button.getName().substring("button:".length());
                    button.setText(WindowsExperience.label(lingua,key));
                    button.getAccessibleContext().setAccessibleName(lingua.text(key));
                }
            }
        }
    }

    private static void updatePanelLabels(JPanel panel, LinguaRuntime lingua) {
        for (Component child : panel.getComponents()) {
            if (child instanceof JLabel) updateLabel((JLabel) child, lingua);
            if (child instanceof JPanel) updatePanelLabels((JPanel) child, lingua);
            if (child instanceof JScrollPane sc && sc.getViewport().getView() instanceof JPanel contents) updatePanelLabels(contents, lingua);
            if (child instanceof JButton) {
                JButton button = (JButton) child;
                if (button.getName() != null && button.getName().startsWith("button:")) {
                    String key = button.getName().substring("button:".length());
                    button.setText(WindowsExperience.label(lingua,key));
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
            label.setText("windows.youtube_external".equals(key) ? ("vi".equals(lingua.locale().getLanguage()) ? "Mở YouTube trong trình duyệt" : "Opens YouTube in your browser") : lingua.text(key).replace("\\n", " · ").replace("\n", " · "));
        }
    }

    private static void showSection(CoreProRuntime runtime, AtomicReference<CoreProSessionState.View> active,
                                    JPanel pages, Map<CoreProSessionState.View, JButton> buttons,
                                    PrismTheme theme, CoreProSessionState.View destination) {
        if (destination == null || destination == CoreProSessionState.View.PHONE) return;
        active.set(destination);
        java.awt.Window parent = SwingUtilities.getWindowAncestor(pages);
        if (parent instanceof JFrame frame && frame.getRootPane().getClientProperty("postlain-atmosphere") instanceof Atmosphere scene) { scene.home = destination == CoreProSessionState.View.HOME; scene.cinema = destination == CoreProSessionState.View.CINEMA; }
        if (parent != null) parent.repaint();
        runtime.enterView(destination);
        WindowsDiagnostics.section(destination.name());
        ((java.awt.CardLayout) pages.getLayout()).show(pages, destination.name());
        for (Map.Entry<CoreProSessionState.View, JButton> entry : buttons.entrySet()) {
            boolean selected = entry.getKey() == destination;
            entry.getValue().setText(entry.getValue().getAccessibleContext().getAccessibleName());
            entry.getValue().putClientProperty("postlain-active", selected);
            entry.getValue().repaint();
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

    // Shared shell surface: update feedback stays visible across all four destinations.
    private static final class UpdateNotice extends JPanel {
        private final LinguaRuntime lingua;
        private final LinguaRuntime desktopMessages = new LinguaRuntime();
        private final JLabel message = new JLabel();
        private final javax.swing.JProgressBar progress = new javax.swing.JProgressBar(0, 100);
        private final JButton restart;
        UpdateNotice(PrismTheme theme, LinguaRuntime lingua, JFrame window) {
            super(new BorderLayout(16, 0));
            this.lingua = lingua;
            // Desktop-only messages are built into the Windows app. Do not change the signed Android catalog.
            desktopMessages.register("en", Map.of(
                    "updates.windows.checking", "Checking for updates automatically",
                    "updates.windows.verifying", "Verifying update signature",
                    "updates.windows.downloading", "Downloading update",
                    "updates.windows.checking_installer", "Verifying downloaded installer",
                    "updates.windows.ready", "Update ready · installs when you exit",
                    "updates.windows.retrying", "Could not check for updates · will retry automatically",
                    "updates.windows.installing", "Installing update",
                    "updates.windows.restart", "Restart & update",
                    "updates.windows.inactive", "Automatic updates unavailable",
                    "updates.windows.up_to_date", "Up to date"));
            desktopMessages.register("vi", Map.of(
                    "updates.windows.checking", "Đang tự động kiểm tra cập nhật",
                    "updates.windows.verifying", "Đang xác minh chữ ký cập nhật",
                    "updates.windows.downloading", "Đang tải bản cập nhật",
                    "updates.windows.checking_installer", "Đang xác minh bộ cài đã tải",
                    "updates.windows.ready", "Bản cập nhật sẵn sàng · tự cài khi thoát",
                    "updates.windows.retrying", "Chưa kiểm tra được cập nhật · sẽ tự thử lại",
                    "updates.windows.installing", "Đang cài bản cập nhật",
                    "updates.windows.restart", "Cập nhật ngay",
                    "updates.windows.inactive", "Không thể tự động cập nhật",
                    "updates.windows.up_to_date", "Đã ở phiên bản mới nhất"));
            setBackground(new Color(0x182637));
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 3, 0, 0, color(theme.accent)),
                    BorderFactory.createEmptyBorder(8, 16, 8, 12)));
            message.setForeground(color(theme.text));
            message.setFont(message.getFont().deriveFont(Font.PLAIN, 14f));
            add(message, BorderLayout.CENTER);
            JPanel controls = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 10, 0));
            controls.setOpaque(false);
            progress.setPreferredSize(new java.awt.Dimension(142, 16));
            progress.setForeground(color(theme.accent));
            progress.setBackground(color(theme.background));
            progress.setStringPainted(true);
            restart = new ConsoleButton(theme, false);
            restart.addActionListener(event -> {
                if (WindowsUpdater.available()) window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
            });
            controls.add(progress);
            controls.add(restart);
            add(controls, BorderLayout.EAST);
            render(WindowsUpdater.notice());
        }
        String footerText() {
            desktopMessages.select(lingua.selected());
            String state = desktopMessages.text("updates.windows." + WindowsUpdater.notice().phase().name().toLowerCase(Locale.ROOT));
            return "Ctrl+Tab / Ctrl+Shift+Tab · Esc · F11  |  CONTINUUM  ·  " + state
                    + (WindowsUpdater.latestVerified() > 0 ? " · Build " + WindowsUpdater.latestVerified() : "");
        }
        void render(WindowsUpdater.Notice state) {
            desktopMessages.select(lingua.selected());
            WindowsUpdater.Phase phase = state.phase();
            boolean show = phase != WindowsUpdater.Phase.UP_TO_DATE && (phase != WindowsUpdater.Phase.INACTIVE || !WindowsUpdater.failure().isEmpty());
            boolean busy = phase == WindowsUpdater.Phase.CHECKING || phase == WindowsUpdater.Phase.VERIFYING
                    || phase == WindowsUpdater.Phase.DOWNLOADING || phase == WindowsUpdater.Phase.CHECKING_INSTALLER;
            boolean ready = phase == WindowsUpdater.Phase.READY;
            String key = "updates.windows." + phase.name().toLowerCase(Locale.ROOT);
            if (show) {
                String label = "CONTINUUM  ·  " + desktopMessages.text(key);
                if (WindowsUpdater.latestVerified() > 0) label += "  ·  Build " + WindowsUpdater.latestVerified();
                if (!WindowsUpdater.failure().isEmpty()) message.setToolTipText(WindowsUpdater.failure());
                else message.setToolTipText(null);
                if (!label.equals(message.getText())) {
                    message.setText(label);
                    message.getAccessibleContext().setAccessibleName(label);
                }
            }
            boolean determinate = phase == WindowsUpdater.Phase.DOWNLOADING && state.progress() >= 0;
            progress.setVisible(busy);
            progress.setIndeterminate(busy && !determinate);
            progress.setStringPainted(determinate);
            if (determinate) progress.setValue(state.progress());
            progress.getAccessibleContext().setAccessibleName(lingua.text("updates.status"));
            restart.setText(desktopMessages.text("updates.windows.restart"));
            restart.getAccessibleContext().setAccessibleName(restart.getText());
            restart.setVisible(ready);
            if (isVisible() != show) { setVisible(show); revalidate(); repaint(); }
        }
    }

    private static final class Atmosphere extends JPanel {
        private final PrismTheme theme;
        private Path selected;
        private WindowsArtwork artwork;
        boolean home = true, cinema = false;
        private final long began = System.nanoTime();
        Atmosphere(PrismTheme theme) { this.theme = theme; }
        void setArtwork(Path path, WindowsArtwork cache) { selected = path; artwork = cache; repaint(); }
        @Override protected void paintComponent(java.awt.Graphics graphics) {
            java.awt.Graphics2D g = (java.awt.Graphics2D) graphics.create();
            try {
                int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                if (!home || selected == null) { WindowsScene.silk(g,w,h,(System.nanoTime()-began)/1e9,cinema); return; }
                g.setPaint(new java.awt.GradientPaint(0, 0, color(theme.background), w, h, new Color(0x172536)));
                g.fillRect(0, 0, w, h);
                g.setPaint(new java.awt.RadialGradientPaint(w * .74f, h * .28f, Math.max(w, h) * .65f,
                        new float[]{0, 1}, new Color[]{new Color(0x325c7b9a, true), new Color(0x00000000, true)}));
                g.fillRect(0, 0, w, h);
                if (home && artwork != null && selected != null) WindowsArtwork.cover(g, artwork.image(selected, this::repaint), 0,0,w,h);
                int[] shade = com.postlain.experience.ExperienceScene.horizontalShade();
                g.setPaint(new java.awt.LinearGradientPaint(0,0,w,0,new float[]{0,.52f,1},new Color[]{color(shade[0]),color(shade[1]),color(shade[2])}));
                g.fillRect(0,0,w,h);
                int[] bottom = com.postlain.experience.ExperienceScene.bottomShade();
                g.setPaint(new java.awt.LinearGradientPaint(0,h,0,0,new float[]{0,.45f,1},new Color[]{color(bottom[0]),color(bottom[1]),color(bottom[2])}));
                g.fillRect(0,0,w,h);
                if (selected == null || !home) {
                    g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                    for (int i=0;i<9;i++) {
                        g.setColor(new Color(118,166,224,12+i*2));
                        java.awt.geom.Path2D wave = new java.awt.geom.Path2D.Double();
                        wave.moveTo(w*.23,h*(.83+i*.012));
                        wave.curveTo(w*.50,h*(.46+i*.017),w*.76,h*(.95-i*.018),w*1.04,h*(.54+i*.012));
                        g.setStroke(new java.awt.BasicStroke(1.2f));
                        g.draw(wave);
                    }
                }
            } finally { g.dispose(); }
        }
    }

    private static final class ConsoleButton extends JButton {
        private final PrismTheme theme;
        private final boolean navigation;
        ConsoleButton(PrismTheme theme, boolean navigation) {
            this.theme = theme;
            this.navigation = navigation;
            setForeground(color(theme.text));
            setFont(getFont().deriveFont(Font.BOLD, navigation ? (float) com.postlain.experience.ExperienceLayout.navTextSize(.85) : 18f));
            setRolloverEnabled(true);
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setBorder(BorderFactory.createEmptyBorder(14, 24, 14, 24));
            addFocusListener(new java.awt.event.FocusAdapter() {
                public void focusGained(java.awt.event.FocusEvent e) { repaint(); }
                public void focusLost(java.awt.event.FocusEvent e) { repaint(); }
            });
        }
        @Override protected void paintComponent(java.awt.Graphics graphics) {
            java.awt.Graphics2D g = (java.awt.Graphics2D) graphics.create();
            try {
                g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth(), h = getHeight();
                boolean active = Boolean.TRUE.equals(getClientProperty("postlain-active"));
                boolean focused = isFocusOwner();
                boolean primary = Boolean.TRUE.equals(getClientProperty("postlain-primary")) && isEnabled();
                Color foreground = primary ? new Color(0x111c2b) : color(theme.text);
                if (!foreground.equals(getForeground())) setForeground(foreground);
                g.setColor(primary ? (getModel().isPressed() ? new Color(0xb6d8fb) : new Color(0xe4edf9)) : getModel().isPressed() ? new Color(0x55718da8, true)
                        : focused || getModel().isRollover() ? new Color(0x34718da8, true)
                        : primary ? new Color(0xe4edf9) : navigation ? new Color(0, true) : new Color(0x465c7896, true));
                if(!navigation || focused || active) g.fillRoundRect(2, 2, w - 4, h - 4, 16, 16);
                if (focused && !navigation) {
                    g.setColor(color(theme.accent));
                    g.setStroke(new java.awt.BasicStroke(2));
                    g.drawRoundRect(2, 2, w - 5, h - 5, 16, 16);
                }
                if (active) {
                    g.setColor(color(theme.accent));
                    int line = com.postlain.experience.ExperienceLayout.navUnderline(.75);
                    int thickness = com.postlain.experience.ExperienceLayout.navUnderlineHeight(.85);
                    g.fillRoundRect((w - line) / 2, h - 5, line, thickness, thickness, thickness);
                }
            } finally { g.dispose(); }
            super.paintComponent(graphics);
        }
    }

    private static void styleScroll(JScrollPane scroll, PrismTheme theme) {
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(BorderFactory.createEmptyBorder());
    }

    private static void adaptiveGallery(JList<?> list, JScrollPane scroll) {
        scroll.getViewport().addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent e) {
                int width = scroll.getViewport().getExtentSize().width;
                if (width <= 0) return;
                com.postlain.experience.ExperienceLayout.Gallery geometry =
                        com.postlain.experience.ExperienceLayout.gallery(width, Math.max(.65, Math.min(1.0, width/1600.0)));
                list.setFixedCellWidth(geometry.cellWidth + geometry.gap);
                list.setFixedCellHeight(geometry.artworkHeight + geometry.gap + 30);
            }
        });
    }

    private static <T> void styleGrid(JList<T> list, PrismTheme theme, WindowsCollection saved, WindowsArtwork artwork) {
        list.setOpaque(false);
        list.setBackground(color(theme.background));
        list.setForeground(color(theme.text));
        list.setSelectionBackground(new Color(0x294766));
        list.setSelectionForeground(color(theme.text));
        list.setLayoutOrientation(JList.HORIZONTAL_WRAP);
        list.setVisibleRowCount(-1);
        list.setFixedCellWidth(208);
        list.setFixedCellHeight(116);
        list.setCellRenderer((items, value, index, selected, focus) -> {
            Path art = value instanceof WindowsDesktopCatalog.Entry entry && saved != null ? saved.artwork(entry) : null;
            WindowsLocalMedia.Info mediaInfo=value instanceof Path path?WindowsLocalMedia.get(path,list::repaint):null;
            java.awt.image.BufferedImage image = mediaInfo!=null?mediaInfo.image():artwork == null ? null : artwork.image(art, list::repaint);
            JPanel tile = new JPanel(new BorderLayout(0, 8)) {
                @Override protected void paintComponent(java.awt.Graphics graphics) {
                    super.paintComponent(graphics);
                    java.awt.Graphics2D g = (java.awt.Graphics2D)graphics.create();
                    try {
                        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                        g.clip(new java.awt.geom.RoundRectangle2D.Double(5,5,getWidth()-10,getHeight()-10,22,22));
                        g.setPaint(new java.awt.GradientPaint(0,0,new Color(0x385775),getWidth(),getHeight(),new Color(0x142131)));
                        g.fillRect(5,5,getWidth()-10,getHeight()-10);
                        if(image != null) WindowsArtwork.cover(g,image,5,5,getWidth()-10,getHeight()-10);
                        g.setPaint(new java.awt.GradientPaint(0,0,new Color(0x40000000,true),0,getHeight(),new Color(0xe0000000,true)));
                        g.fillRect(5,5,getWidth()-10,getHeight()-10);
                    } finally { g.dispose(); }
                }
            };
            tile.setOpaque(false);
            tile.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createEmptyBorder(5, 5, 5, 5),
                    BorderFactory.createCompoundBorder(
                            BorderFactory.createLineBorder(focus ? color(theme.accent) : selected ? new Color(0x6686a9) : new Color(0x00000000,true), focus ? 3 : 1,true),
                            BorderFactory.createEmptyBorder(14, 14, 14, 14))));
            JLabel kind = new JLabel(value instanceof Path ? (mediaInfo==null?"VIDEO":mediaInfo.label()) : value instanceof WindowsDesktopCatalog.Entry game ? game.source().name().replace("_"," ") : "PC");
            kind.setForeground(color(theme.accent));
            kind.setFont(kind.getFont().deriveFont(Font.BOLD, 11f));
            JLabel title = new JLabel(value instanceof Path ? ((Path) value).getFileName().toString() : value instanceof WindowsDesktopCatalog.Entry entry ? entry.name() : String.valueOf(value));
            title.setForeground(color(theme.text));
            title.setFont(title.getFont().deriveFont(Font.PLAIN, 19f));
            if (image!=null && mediaInfo!=null)tile.add(kind,BorderLayout.NORTH);
            if (image == null) { tile.add(kind, BorderLayout.NORTH); JLabel icon = new JLabel(new WindowsAuraIcon(value instanceof Path ? "play" : "library",48), SwingConstants.CENTER); icon.setFont(icon.getFont().deriveFont(40f)); icon.setForeground(color(theme.muted)); tile.add(icon,BorderLayout.CENTER); }
            tile.add(title, BorderLayout.SOUTH);
            return tile;
        });
    }

    private static Color color(int argb) { return new Color(argb, true); }
}

package com.postlain.windows;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** User-scoped Windows shortcuts, Steam manifests, and explicitly chosen local media folders. */
public final class WindowsDesktopCatalog {
    private static final int MAX_ENTRIES = 250;
    private static final Set<String> VIDEO_EXTENSIONS = new HashSet<>();
    static {
        Collections.addAll(VIDEO_EXTENSIONS, ".mp4", ".mkv", ".avi", ".mov", ".wmv", ".m4v", ".webm");
    }

    public enum Source { START_MENU, STEAM, USER_SELECTED, EPIC, GOG }

    public static final class Entry {
        private final String name;
        private final Path path;
        private final String steamAppId;
        private final Source source;

        Entry(String name, Path path, String steamAppId, Source source) {
            this.name = name;
            this.path = path;
            this.steamAppId = steamAppId;
            this.source = source;
        }

        public String name() { return name; }
        public Path path() { return path; }
        public Source source() { return source; }
        String steamAppId() { return steamAppId; }
        @Override public String toString() { return name; }
    }

    private final List<Path> shortcutRoots;
    private final List<Path> steamRoots;

    public WindowsDesktopCatalog() {
        this(defaultShortcutRoots(), defaultSteamRoots());
    }

    WindowsDesktopCatalog(List<Path> shortcutRoots, List<Path> steamRoots) {
        this.shortcutRoots = immutablePaths(shortcutRoots);
        this.steamRoots = immutablePaths(steamRoots);
    }

    public List<Entry> discover() {
        Map<String, Entry> found = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Path root : shortcutRoots) scanShortcuts(root, found);
        for (Path root : steamRoots) scanSteam(root, found);
        ArrayList<Entry> result = new ArrayList<>(found.values());
        result.sort(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
        if (result.size() > MAX_ENTRIES) result.subList(MAX_ENTRIES, result.size()).clear();
        return Collections.unmodifiableList(result);
    }

    List<Entry> confirmedGames() {
        Map<String, Entry> found = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Path root : steamRoots) scanSteam(root, found);
        found.values().removeIf(e -> !installedSteam(e));
        for (Entry e : WindowsGameDiscovery.epicGames()) found.putIfAbsent("epic:"+e.steamAppId(),e);
        for (Entry e : WindowsGameDiscovery.gogGames()) found.putIfAbsent("gog:"+e.steamAppId(),e);
        return found.values().stream().sorted(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER)).limit(MAX_ENTRIES).toList();
    }
    private static boolean installedSteam(Entry e) {
        try {
            String directory="", flags="";
            for(String line:Files.readAllLines(e.path())){
                String value=quotedValue(line,"installdir");if(!value.isEmpty())directory=value;
                value=quotedValue(line,"StateFlags");if(!value.isEmpty())flags=value;
            }
            Path common=e.path().getParent().resolve("common").toAbsolutePath().normalize();
            Path installed=common.resolve(directory).normalize();
            return !directory.isBlank() && (Integer.parseInt(flags)&4)!=0 && installed.startsWith(common) && !installed.equals(common) && Files.isDirectory(installed);
        } catch(IOException|RuntimeException error){return false;}
    }
    Path automaticArtwork(Entry entry) {
        if (entry == null || entry.source() != Source.STEAM) return null;
        ArrayList<Path> roots = new ArrayList<>(steamRoots);
        Path parent=entry.path().getParent(); if(parent!=null && parent.getParent()!=null) roots.add(parent.getParent());
        for(Path root:roots) for(String name:List.of(entry.steamAppId()+"_library_hero.jpg",entry.steamAppId()+"_header.jpg",entry.steamAppId()+"/library_hero.jpg",entry.steamAppId()+"/header.jpg")) {
            Path candidate=root.resolve("appcache").resolve("librarycache").resolve(name);
            if(Files.isRegularFile(candidate)) return candidate;
        }
        return null;
    }

    /** Only manifest-confirmed or explicitly selected executables; never guess based on process name. */
    Path confirmedExecutable(Entry entry) {
        if(entry==null)return null;
        if(entry.source()==Source.EPIC)return WindowsGameDiscovery.epicExecutable(entry.path(),entry.steamAppId());
        Path path=entry.path();
        if((entry.source()==Source.GOG||entry.source()==Source.USER_SELECTED)&&Files.isRegularFile(path)&&".exe".equals(extension(path)))
            return path.toAbsolutePath().normalize();
        return null;
    }

    public Entry userSelected(Path path) throws IOException {
        if (path == null || !Files.isRegularFile(path)) throw new IOException("Selected file is unavailable");
        String extension = extension(path);
        if (!".lnk".equals(extension) && !".url".equals(extension) && !".exe".equals(extension)) {
            throw new IOException("Choose a Windows shortcut or application");
        }
        String file = path.getFileName().toString();
        int dot = file.lastIndexOf('.');
        String name = dot > 0 ? file.substring(0, dot) : file;
        return new Entry(name, path.toAbsolutePath().normalize(), null, Source.USER_SELECTED);
    }

    static Entry restore(String name, Path path, String steamId, Source source) throws IOException {
        if (name == null || name.isBlank() || name.length() > 512 || path == null || !Files.isRegularFile(path))
            throw new IOException("Unavailable saved entry");
        if (source == Source.EPIC) {
            if (steamId == null || !steamId.matches("[A-Za-z0-9_-]{1,200}") || !".item".equals(extension(path))) throw new IOException("Invalid Epic entry");
        } else if (source == Source.GOG) {
            if (steamId == null || !steamId.matches("[0-9]{1,20}") || !".exe".equals(extension(path))) throw new IOException("Invalid GOG entry");
        } else if (source == Source.STEAM) {
            if (steamId == null || !steamId.matches("[0-9]{1,12}")) throw new IOException("Invalid Steam ID");
        } else if (!java.util.Set.of(".lnk", ".url", ".exe").contains(extension(path)))
            throw new IOException("Invalid shortcut");
        return new Entry(name, path.toAbsolutePath().normalize(), steamId, source);
    }

    public void launch(Entry entry) throws IOException {
        if (entry == null) throw new IOException("No application selected");
        if (!Desktop.isDesktopSupported()) throw new IOException("Windows desktop launching is unavailable");
        Desktop desktop = Desktop.getDesktop();
        if (entry.source == Source.GOG) {
            if (!Files.isRegularFile(entry.path)) throw new IOException("GOG game missing");
            new ProcessBuilder(entry.path.toString()).directory(entry.path.getParent().toFile()).start(); return;
        }
        if (entry.source == Source.EPIC) {
            if (!Files.isRegularFile(entry.path) || entry.steamAppId == null || !entry.steamAppId.matches("[A-Za-z0-9_-]{1,200}") || !desktop.isSupported(Desktop.Action.BROWSE)) throw new IOException("Epic launch unavailable");
            desktop.browse(URI.create("com.epicgames.launcher://apps/" + entry.steamAppId + "?action=launch&silent=true")); return;
        }
        if (entry.source == Source.STEAM) {
            if (!Files.isRegularFile(entry.path) || entry.steamAppId == null || !entry.steamAppId.matches("[0-9]{1,12}")
                    || !desktop.isSupported(Desktop.Action.BROWSE)) {
                throw new IOException("Steam launch is unavailable");
            }
            desktop.browse(URI.create("steam://rungameid/" + entry.steamAppId));
            return;
        }
        if (!Files.isRegularFile(entry.path) || !desktop.isSupported(Desktop.Action.OPEN)) {
            throw new IOException("The selected shortcut is no longer available");
        }
        desktop.open(entry.path.toFile());
    }

    /** Lists common video files in one user-selected folder; does not crawl the disk. */
    public List<Path> videoFiles(Path folder) throws IOException {
        if (folder == null || !Files.isDirectory(folder)) throw new IOException("Video folder is unavailable");
        ArrayList<Path> videos = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder)) {
            for (Path file : files) {
                if (!Files.isRegularFile(file) || !VIDEO_EXTENSIONS.contains(extension(file))) continue;
                videos.add(file.toAbsolutePath().normalize());
                if (videos.size() >= MAX_ENTRIES) break;
            }
        }
        videos.sort(Comparator.comparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER));
        return Collections.unmodifiableList(videos);
    }

    public void openVideo(Path file) throws IOException {
        if (file == null || !Files.isRegularFile(file) || !Desktop.isDesktopSupported()
                || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            throw new IOException("Local video playback is unavailable");
        }
        Desktop.getDesktop().open(file.toFile());
    }

    private static List<Path> defaultShortcutRoots() {
        ArrayList<Path> roots = new ArrayList<>();
        addEnvPath(roots, "APPDATA", "Microsoft", "Windows", "Start Menu", "Programs");
        addEnvPath(roots, "PROGRAMDATA", "Microsoft", "Windows", "Start Menu", "Programs");
        return roots;
    }

    private static List<Path> defaultSteamRoots() {
        ArrayList<Path> roots = new ArrayList<>();
        addSteamRoot(roots, System.getenv("ProgramFiles(x86)"));
        addSteamRoot(roots, System.getenv("ProgramFiles"));
        addEnvPath(roots, "LOCALAPPDATA", "Programs", "Steam");
        Path registered=WindowsGameDiscovery.steamRegistryRoot();if(registered!=null)roots.add(registered);
        return roots;
    }

    private static void addSteamRoot(List<Path> roots, String programFiles) {
        if (programFiles != null && !programFiles.isBlank()) roots.add(Path.of(programFiles, "Steam"));
    }

    private static void addEnvPath(List<Path> roots, String env, String... parts) {
        String value = System.getenv(env);
        if (value != null && !value.isBlank()) roots.add(Path.of(value, parts));
    }

    private static List<Path> immutablePaths(List<Path> paths) {
        return paths == null ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(paths));
    }

    private static void scanShortcuts(Path root, Map<String, Entry> found) {
        if (root == null || !Files.isDirectory(root)) return;
        try (java.util.stream.Stream<Path> paths = Files.walk(root, 4)) {
            paths.filter(Files::isRegularFile)
                    .filter(path -> {
                        String ext = extension(path);
                        return ".lnk".equals(ext) || ".url".equals(ext);
                    })
                    .filter(path -> {
                        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                        return !name.contains("uninstall") && !name.contains("readme");
                    })
                    .limit(MAX_ENTRIES)
                    .forEach(path -> {
                        Path absolute = path.toAbsolutePath().normalize();
                        String name = path.getFileName().toString();
                        int dot = name.lastIndexOf('.');
                        if (dot > 0) name = name.substring(0, dot);
                        found.putIfAbsent(absolute.toString(), new Entry(name, absolute, null, Source.START_MENU));
                    });
        } catch (IOException | SecurityException ignored) {
            // One unreadable Start Menu root must not hide results from other roots.
        }
    }

    private static void scanSteam(Path steamRoot, Map<String, Entry> found) {
        if (steamRoot == null || !Files.isDirectory(steamRoot)) return;
        ArrayList<Path> libraries = new ArrayList<>();
        libraries.add(steamRoot);
        Path folders = steamRoot.resolve("steamapps").resolve("libraryfolders.vdf");
        if (Files.isRegularFile(folders) && safeSize(folders) <= 1_000_000) {
            try {
                for (String line : Files.readAllLines(folders)) {
                    String value = quotedValue(line, "path");
                    if (!value.isEmpty()) libraries.add(Path.of(value.replace("\\\\", "\\")));
                }
            } catch (IOException | RuntimeException ignored) {
                // Keep the default library if the optional VDF is unreadable.
            }
        }
        Set<String> visited = new HashSet<>();
        for (Path library : libraries) {
            if (library == null || !visited.add(library.toAbsolutePath().normalize().toString().toLowerCase(Locale.ROOT))) continue;
            Path apps = library.resolve("steamapps");
            if (!Files.isDirectory(apps)) continue;
            try (DirectoryStream<Path> manifests = Files.newDirectoryStream(apps, "appmanifest_*.acf")) {
                for (Path manifest : manifests) {
                    if (safeSize(manifest) > 1_000_000) continue;
                    String filename = manifest.getFileName().toString();
                    String appId = filename.substring("appmanifest_".length(), filename.length() - ".acf".length());
                    if (!appId.matches("[0-9]{1,12}")) continue;
                    String name = "Steam game " + appId;
                    try {
                        for (String line : Files.readAllLines(manifest)) {
                            String value = quotedValue(line, "name");
                            if (!value.isEmpty()) { name = value; break; }
                        }
                    } catch (IOException ignored) {}
                    found.putIfAbsent("steam:" + appId, new Entry(name, manifest, appId, Source.STEAM));
                    if (found.size() >= MAX_ENTRIES) return;
                }
            } catch (IOException | SecurityException ignored) {
                // Steam may be absent or an individual library may be offline.
            }
        }
    }

    private static long safeSize(Path path) {
        try { return Files.size(path); } catch (IOException ignored) { return Long.MAX_VALUE; }
    }

    private static String quotedValue(String line, String key) {
        String marker = "\"" + key + "\"";
        int keyAt = line.indexOf(marker);
        if (keyAt < 0) return "";
        int open = line.indexOf('"', keyAt + marker.length());
        if (open < 0) return "";
        int close = line.indexOf('"', open + 1);
        return close <= open ? "" : line.substring(open + 1, close);
    }

    private static String extension(Path path) {
        String name = path.getFileName() == null ? "" : path.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot).toLowerCase(Locale.ROOT);
    }
}

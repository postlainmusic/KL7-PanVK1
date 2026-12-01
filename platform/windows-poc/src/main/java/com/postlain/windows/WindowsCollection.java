package com.postlain.windows;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.DefaultListModel;

/** Local user-owned selection. Never scans or enrolls games on startup. */
final class WindowsCollection {
    private final Path file;
    final DefaultListModel<WindowsDesktopCatalog.Entry> entries = new DefaultListModel<>();
    private final Map<Path, Path> artwork = new HashMap<>();
    WindowsCollection(Path file) { this.file = file; }
    Path artwork(WindowsDesktopCatalog.Entry entry) { return entry == null ? null : artwork.get(entry.path()); }
    void load() {
        if (!Files.isRegularFile(file)) return;
        Properties data = new Properties();
        try {
            if (Files.size(file) > 1024 * 1024) return;
            try (InputStream in = Files.newInputStream(file)) { data.load(in); }
            int count = Math.min(250, Math.max(0, Integer.parseInt(data.getProperty("count", "0"))));
            for (int i = 0; i < count; i++) {
                String k = "entry." + i + ".";
                try {
                    var entry = WindowsDesktopCatalog.restore(data.getProperty(k+"name"), Path.of(data.getProperty(k+"path")),
                            data.getProperty(k+"steam"), WindowsDesktopCatalog.Source.valueOf(data.getProperty(k+"source")));
                    entries.addElement(entry);
                    String art = data.getProperty(k+"art");
                    if (art != null && Files.isRegularFile(Path.of(art))) artwork.put(entry.path(), Path.of(art));
                } catch (IOException | RuntimeException ignored) { }
            }
        } catch (IOException | RuntimeException ignored) { }
    }
    void add(WindowsDesktopCatalog.Entry entry) throws IOException {
        for (int i = 0; i < entries.size(); i++) if (entries.get(i).path().equals(entry.path())) return;
        if (entries.size() >= 250) throw new IOException("Collection full");
        entries.addElement(entry);
        try { save(); } catch (IOException failure) { entries.removeElement(entry); throw failure; }
    }
    void setArtwork(WindowsDesktopCatalog.Entry entry, Path path) throws IOException {
        Path old = artwork.put(entry.path(), path);
        try { save(); } catch (IOException failure) {
            if (old == null) artwork.remove(entry.path()); else artwork.put(entry.path(), old);
            throw failure;
        }
    }
    void remove(WindowsDesktopCatalog.Entry entry) throws IOException {
        int index = entries.indexOf(entry);
        if (index < 0) return;
        Path old = artwork.remove(entry.path());
        entries.remove(index);
        try { save(); } catch (IOException failure) {
            entries.add(index, entry);
            if (old != null) artwork.put(entry.path(), old);
            throw failure;
        }
    }
    private void save() throws IOException {
        Properties data = new Properties();
        data.setProperty("count", String.valueOf(entries.size()));
        for (int i = 0; i < entries.size(); i++) {
            var e = entries.get(i);
            String k = "entry." + i + ".";
            data.setProperty(k+"name", e.name()); data.setProperty(k+"path", e.path().toString());
            data.setProperty(k+"source", e.source().name());
            if (e.steamAppId() != null) data.setProperty(k+"steam", e.steamAppId());
            if (artwork(e) != null) data.setProperty(k+"art", artwork(e).toString());
        }
        Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(file.getParent(), "collection-", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(temp)) { data.store(out, "POSTLAIN local collection"); }
            try { Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temp); }
    }
}

package com.postlain.windows;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.DefaultListModel;

/** Local user-owned collection, including confirmed installed games and persistent exclusions. */
final class WindowsCollection {
    private final Path file;
    final DefaultListModel<WindowsDesktopCatalog.Entry> entries = new DefaultListModel<>();
    private final Map<Path, Path> artwork = new HashMap<>();
    private final Set<String> hidden = new HashSet<>();
    private final Map<String,Long> recentlyPlayed = new HashMap<>();
    private final Set<String> favorites = new HashSet<>();
    WindowsCollection(Path file) { this.file = file; }
    Path artwork(WindowsDesktopCatalog.Entry entry) { return entry == null ? null : artwork.get(entry.path()); }
    void load() {
        if (!Files.isRegularFile(file)) return;
        Properties data = new Properties();
        try {
            if (Files.size(file) > 1024 * 1024) return;
            try (InputStream in = Files.newInputStream(file)) { data.load(in); }
            for(String key:data.stringPropertyNames()) {
                if(key.startsWith("hidden."))hidden.add(data.getProperty(key));
                if(key.startsWith("favorite."))favorites.add(data.getProperty(key));
                if(key.startsWith("played."))try{recentlyPlayed.put(key.substring(7),Long.parseLong(data.getProperty(key)));}catch(NumberFormatException ignored){}
            }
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
        for (int i = 0; i < entries.size(); i++) if (WindowsGameDiscovery.identity(entries.get(i)).equals(WindowsGameDiscovery.identity(entry))) return;
        if (entries.size() >= 250) throw new IOException("Collection full");
        hidden.remove(WindowsGameDiscovery.identity(entry)); entries.addElement(entry);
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
        String id=WindowsGameDiscovery.identity(entry); hidden.add(id);
        Path old = artwork.remove(entry.path());
        entries.remove(index);
        try { save(); } catch (IOException failure) {
            hidden.remove(id); entries.add(index, entry);
            if (old != null) artwork.put(entry.path(), old);
            throw failure;
        }
    }
    boolean favorite(WindowsDesktopCatalog.Entry e){return e!=null&&favorites.contains(WindowsGameDiscovery.identity(e));}
    long played(WindowsDesktopCatalog.Entry e){return recentlyPlayed.getOrDefault(WindowsGameDiscovery.identity(e),0L);}
    void markPlayed(WindowsDesktopCatalog.Entry e){recentlyPlayed.put(WindowsGameDiscovery.identity(e),System.currentTimeMillis());try{save();}catch(IOException ignored){}}
    void toggleFavorite(WindowsDesktopCatalog.Entry e)throws IOException{String id=WindowsGameDiscovery.identity(e);if(!favorites.add(id))favorites.remove(id);save();}
    void mergeDiscovered(List<WindowsDesktopCatalog.Entry> found, WindowsDesktopCatalog catalog) throws IOException {
        Set<String> existing=new HashSet<>();
        for(int i=entries.size()-1;i>=0;i--){
            var e=entries.get(i); if((e.source()==WindowsDesktopCatalog.Source.STEAM||e.source()==WindowsDesktopCatalog.Source.EPIC||e.source()==WindowsDesktopCatalog.Source.GOG)&&!Files.isRegularFile(e.path())){entries.remove(i);continue;}
            existing.add(WindowsGameDiscovery.identity(e));
        }
        for(var e:found){
            String key=WindowsGameDiscovery.identity(e);
            if(hidden.contains(key))continue;
            if(!existing.add(key)) { for(int i=0;i<entries.size();i++){var current=entries.get(i);if(WindowsGameDiscovery.identity(current).equals(key)&&artwork(current)==null){Path art=catalog.automaticArtwork(e);if(art!=null)artwork.put(current.path(),art);break;}}continue; }
            if(entries.size()>=250)continue;
            Path art=catalog.automaticArtwork(e);if(art!=null)artwork.put(e.path(),art);
            entries.addElement(e);
        }
        save();
    }
    private void save() throws IOException {
        Properties data = new Properties();
        int h=0;for(String id:hidden)data.setProperty("hidden."+(h++),id);
        h=0;for(String id:favorites)data.setProperty("favorite."+(h++),id);
        for(var item:recentlyPlayed.entrySet())data.setProperty("played."+item.getKey(),String.valueOf(item.getValue()));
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

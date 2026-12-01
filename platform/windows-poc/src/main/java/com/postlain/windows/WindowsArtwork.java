package com.postlain.windows;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.ImageInputStream;
import javax.swing.*;

/** Bounded local artwork; no invented covers or network dependency. */
final class WindowsArtwork {
    private final Map<Path, BufferedImage> images = new LinkedHashMap<>(16,.75f,true);
    private final Set<Path> pending = new HashSet<>();
    BufferedImage image(Path path, Runnable repaint) {
        if (path == null) return null;
        if (images.containsKey(path)) return images.get(path);
        if (pending.add(path)) new SwingWorker<BufferedImage,Void>() {
            protected BufferedImage doInBackground() { try { return read(path); } catch (IOException e) { return null; } }
            protected void done() {
                pending.remove(path);
                try { images.put(path, get()); } catch (Exception e) { images.put(path,null); }
                while (images.size() > 12) images.remove(images.keySet().iterator().next());
                repaint.run();
            }
        }.execute();
        return null;
    }
    static BufferedImage read(Path path) throws IOException {
        if (!Files.isRegularFile(path) || Files.size(path) > 48L*1024*1024) throw new IOException("Invalid artwork");
        try (ImageInputStream input = ImageIO.createImageInputStream(path.toFile())) {
            if (input == null) throw new IOException("Invalid artwork");
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Unsupported image");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || (long)width*height > 150_000_000L) throw new IOException("Artwork too large");
                int sample = Math.max(1, (Math.max(width,height)+1919)/1920);
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(sample,sample,0,0);
                return reader.read(0,param);
            } finally { reader.dispose(); }
        }
    }
    static void cover(Graphics2D g, BufferedImage image, int x, int y, int w, int h) {
        if (image == null || w <= 0 || h <= 0) return;
        double scale = Math.max(w/(double)image.getWidth(), h/(double)image.getHeight());
        int iw = (int)Math.ceil(image.getWidth()*scale), ih = (int)Math.ceil(image.getHeight()*scale);
        Shape old = g.getClip();
        g.clipRect(x,y,w,h);
        g.drawImage(image,x+(w-iw)/2,y+(h-ih)/2,iw,ih,null);
        g.setClip(old);
    }
}

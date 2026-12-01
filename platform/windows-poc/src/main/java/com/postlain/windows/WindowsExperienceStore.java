package com.postlain.windows;

import com.postlain.platform.ExperiencePreferences;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

final class WindowsExperienceStore {
    private final Path path;

    WindowsExperienceStore(Path path) { this.path = path; }

    static WindowsExperienceStore forCurrentUser() {
        String local = System.getenv("LOCALAPPDATA");
        Path base = local == null || local.isBlank()
                ? Path.of(System.getProperty("user.home"), "AppData", "Local")
                : Path.of(local);
        return new WindowsExperienceStore(base.resolve("POSTLAIN").resolve("experience.cfg"));
    }

    Path collectionPath() { return path.resolveSibling(path.getFileName() + ".collection"); }

    ExperiencePreferences load() throws IOException {
        try (InputStream input = Files.newInputStream(path)) {
            byte[] data = input.readNBytes(201);
            return ExperiencePreferences.load(new String(data, StandardCharsets.UTF_8), null);
        } catch (NoSuchFileException absent) {
            return ExperiencePreferences.load(null, null);
        }
    }

    void save(ExperiencePreferences preferences) throws IOException {
        Files.createDirectories(path.getParent());
        Path pending = Files.createTempFile(path.getParent(), "experience-", ".tmp");
        try {
            Files.writeString(pending, preferences.serialize(), StandardCharsets.UTF_8);
            Files.move(pending, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(pending);
        }
    }
}

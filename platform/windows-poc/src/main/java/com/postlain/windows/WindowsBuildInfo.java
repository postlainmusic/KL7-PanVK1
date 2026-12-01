package com.postlain.windows;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Immutable identity of the installed package, not the server's newest release. */
final class WindowsBuildInfo {
    static final String VERSION = "0.5.0";
    static final long SEQUENCE = sequence();
    static final String COMMIT = commit();
    private WindowsBuildInfo() {}
    private static String resource(String name) {
        try (InputStream input = WindowsBuildInfo.class.getResourceAsStream(name)) {
            return input == null ? "" : new String(input.readNBytes(128), StandardCharsets.UTF_8).replace("\uFEFF", "").strip();
        } catch (Exception unavailable) { return ""; }
    }
    private static long sequence() {
        try { return Math.max(0, Long.parseLong(resource("/postlain-sequence.txt"))); }
        catch (NumberFormatException invalid) { return 0; }
    }
    private static String commit() {
        String value = resource("/postlain-build.txt");
        return value.matches("[a-f0-9]{40}") ? value : "development";
    }
    static String label() {
        return "v" + VERSION + " · Build " + SEQUENCE + " · " + (COMMIT.length() == 40 ? COMMIT.substring(0, 8) : COMMIT);
    }
}

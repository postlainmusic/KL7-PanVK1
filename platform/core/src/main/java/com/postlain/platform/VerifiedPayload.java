package com.postlain.platform;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

/** Bounded digest checks for app-owned modules; a valid digest is not runtime qualification. */
public final class VerifiedPayload {
    private VerifiedPayload() {}

    public static String sha256(File file, long maximumBytes) throws IOException {
        if (file == null || maximumBytes <= 0) throw new IllegalArgumentException("Invalid bounds");
        if (Files.isSymbolicLink(file.toPath()) || !file.isFile())
            throw new IOException("Missing or linked module file");
        long size = file.length();
        if (size < 1 || size > maximumBytes) throw new IOException("Module file outside bounds");
        final MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 unavailable", e); }
        long total = 0;
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] chunk = new byte[32768];
            int count;
            while ((count = input.read(chunk)) != -1) {
                total += count;
                if (total > maximumBytes) throw new IOException("Module file grew beyond bound");
                digest.update(chunk, 0, count);
            }
        }
        if (total != size) throw new IOException("Module file changed while hashing");
        StringBuilder hex = new StringBuilder(64);
        for (byte b : digest.digest()) hex.append(String.format(Locale.ROOT, "%02x", b & 255));
        return hex.toString();
    }

    public static boolean matches(File file, String expected, long maximumBytes) throws IOException {
        if (expected == null || !expected.matches("[a-f0-9]{64}"))
            throw new IllegalArgumentException("Invalid payload digest");
        byte[] actual = sha256(file, maximumBytes).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(actual, expected.getBytes(StandardCharsets.US_ASCII));
    }
}

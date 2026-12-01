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
        if (file == null || !com.postlain.foundation.PortablePayloadPolicy.maximumValid(maximumBytes))
            throw new IllegalArgumentException("Invalid bounds");
        if (Files.isSymbolicLink(file.toPath()) || !file.isFile())
            throw new IOException("Missing or linked module file");
        long size = file.length();
        if (!com.postlain.foundation.PortablePayloadPolicy.withinBounds(size,maximumBytes))
            throw new IOException("Module file outside bounds");
        final MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 unavailable", e); }
        long total = 0;
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] chunk = new byte[32768];
            int count;
            while ((count = input.read(chunk)) != -1) {
                total += count;
                if (!com.postlain.foundation.PortablePayloadPolicy.withinBounds(total,maximumBytes))
                    throw new IOException("Module file grew beyond bound");
                digest.update(chunk, 0, count);
            }
        }
        if (total != size) throw new IOException("Module file changed while hashing");
        return com.postlain.foundation.PortablePayloadPolicy.lowerHex(digest.digest());
    }

    public static boolean matches(File file, String expected, long maximumBytes) throws IOException {
        com.postlain.foundation.PortableFoundation.requireDigestHex(expected);
        byte[] actual = sha256(file, maximumBytes).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(actual, expected.getBytes(StandardCharsets.US_ASCII));
    }
}

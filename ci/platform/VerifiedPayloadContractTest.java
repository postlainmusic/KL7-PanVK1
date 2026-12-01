package com.postlain.platform;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class VerifiedPayloadContractTest {
    private static int assertions;
    private static void check(boolean yes) {
        assertions++;
        if (!yes) throw new AssertionError("Payload integrity assertion " + assertions);
    }
    private static void rejects(Runnable action) {
        boolean rejected = false;
        try { action.run(); } catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected);
    }
    public static void main(String[] args) throws Exception {
        Path file = Files.createTempFile("postlain-payload", ".bin");
        try {
            Files.writeString(file, "abc");
            String good = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
            check(good.equals(VerifiedPayload.sha256(file.toFile(), 1024)));
            check(VerifiedPayload.matches(file.toFile(), good, 1024));
            check(!VerifiedPayload.matches(file.toFile(), "0".repeat(64), 1024));
            rejects(() -> {
                try { VerifiedPayload.matches(file.toFile(), "../invalid", 1024); }
                catch (IOException e) { throw new AssertionError(e); }
            });
            try {
                VerifiedPayload.sha256(file.toFile(), 2);
                throw new AssertionError("Oversized payload accepted");
            } catch (IOException expected) { assertions++; }
            Files.writeString(file, "altered");
            check(!VerifiedPayload.matches(file.toFile(), good, 1024));
            Files.writeString(file, "");
            try {
                VerifiedPayload.sha256(file.toFile(), 1024);
                throw new AssertionError("Empty payload accepted");
            } catch (IOException expected) { assertions++; }
        } finally { Files.deleteIfExists(file); }
        System.out.println("POSTLAIN PAYLOAD INTEGRITY: PASS (" + assertions + " assertions)");
    }
}

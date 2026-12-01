package com.postlain.windows;

import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Properties;
import java.util.concurrent.*;
import javax.swing.*;

final class WindowsUpdater {
    private static final String REPO = "postlainmusic/KL7-PanVK1";
    private static final String BASE = "https://github.com/" + REPO + "/releases/download/";
    private static final String GATEWAY = "https://postlain-continuum.postlain-music.workers.dev/v2/windows-x64/developer/";
    private static final String SIGNER = REPO + "/.github/workflows/postlain-windows-poc.yml";
    private static final long LIMIT = 200L * 1024 * 1024;
    private static final ScheduledExecutorService IO = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "POSTLAIN-continuum"); t.setDaemon(true); return t;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    enum Phase { INACTIVE, CHECKING, VERIFYING, DOWNLOADING, CHECKING_INSTALLER, READY, UP_TO_DATE, RETRYING, INSTALLING }
    record Notice(Phase phase, int progress) {}
    private static volatile Notice notice = new Notice(Phase.INACTIVE, -1);
    static Notice notice() { return notice; }
    private static void phase(Phase phase) { notice = new Notice(phase, -1); }
    private static volatile String status = "Updates not initialized";
    private static volatile long latestVerified;
    private static volatile String failure = "";
    static long latestVerified() { return latestVerified; }
    static String failure() { return failure; }
    private static void unavailable(String reason) {
        failure = reason; status = "Updates unavailable: " + reason;
        WindowsDiagnostics.updateEvent("unavailable_" + reason);
    }
    private static volatile Ready ready;
    private static volatile boolean started;
    private static Path app;
    private static long installed;
    private record Ready(Path installer, String sha, long sequence) {}
    private WindowsUpdater() {}

    static void start() {
        if (started) return;
        try {
            String local = System.getenv("LOCALAPPDATA");
            if (local == null) { unavailable("missing-localappdata"); return; }
            app = Path.of(local, "POSTLAIN", "app").toRealPath();
            Path executable = Path.of(System.getProperty("jpackage.app-path",
                    ProcessHandle.current().info().command().orElse(""))).toRealPath();
            if (!executable.equals(app.resolve("POSTLAIN-Platform-POC.exe").toRealPath())) { unavailable("portable-or-custom-path"); return; }
            installed = WindowsBuildInfo.SEQUENCE;
            if (installed < 1) { unavailable("missing-build-sequence"); return; }
            started = true;
            phase(Phase.CHECKING);
            IO.scheduleWithFixedDelay(WindowsUpdater::check, 8, 120, TimeUnit.SECONDS);
        } catch (Exception e) { unavailable("install-path-unavailable"); }
    }
    static String status() { return status; }
    static void checkNow(Runnable completed) {
        if (!started) start();
        IO.execute(() -> {
            try { check(); }
            finally { SwingUtilities.invokeLater(completed); }
        });
    }
    static boolean available() { return ready != null; }
    private static void check() {
        if (!started || ready != null) return;
        Path staging = null;
        try {
            status = "Checking for updates";
            failure = "";
            phase(Phase.CHECKING);
            Path root = app.getParent().resolve("updates");
            Files.createDirectories(root);
            staging = Files.createTempDirectory(root, "check-");
            Path manifest = staging.resolve("windows-update.properties");
            Path bundle = staging.resolve("windows-update.bundle.jsonl");
            String distribution = null;
            try {
                Path pointer = staging.resolve("latest.properties");
                download(GATEWAY + "latest.properties", pointer, 8192);
                Properties route = new Properties();
                try (InputStream in = Files.newInputStream(pointer)) { route.load(in); }
                String run = route.getProperty("run", ""), attempt = route.getProperty("attempt", "");
                if (!run.matches("[0-9]{1,20}") || !attempt.matches("[0-9]{1,10}")) throw new IOException("Invalid gateway pointer");
                distribution = GATEWAY + run + "/" + attempt + "/";
                download(distribution + "windows-update.properties", manifest, 8192);
                download(distribution + "windows-update.bundle.jsonl", bundle, 2 * 1024 * 1024);
                phase(Phase.VERIFYING);
                verify(manifest, bundle);
                Properties signed = new Properties();
                try (InputStream in = Files.newInputStream(manifest)) { signed.load(in); }
                if (!signed.getProperty("sequence","").equals(route.getProperty("sequence")) ||
                        !signed.getProperty("commit","").equals(route.getProperty("commit"))) throw new IOException("Gateway pointer mismatch");
                WindowsDiagnostics.updateEvent("gateway_verified");
            } catch (Exception gatewayFailure) {
                distribution = null;
                Files.deleteIfExists(manifest); Files.deleteIfExists(bundle);
                download(BASE + "windows-continuum/windows-update.properties", manifest, 8192);
                download(BASE + "windows-continuum/windows-update.bundle.jsonl", bundle, 2 * 1024 * 1024);
                phase(Phase.VERIFYING);
                verify(manifest, bundle);
                WindowsDiagnostics.updateEvent("github_fallback_verified");
            }
            Properties properties = new Properties();
            try (InputStream in = Files.newInputStream(manifest)) { properties.load(in); }
            long sequence = Long.parseLong(properties.getProperty("sequence", "0"));
            String commit = properties.getProperty("commit", "");
            String hash = properties.getProperty("sha256", "");
            if (!"1".equals(properties.getProperty("schema")) ||
                    !"windows-x64".equals(properties.getProperty("platform")) ||
                    !commit.matches("[a-f0-9]{40}") || !hash.matches("[a-f0-9]{64}"))
                throw new IOException("Invalid signed update manifest");
            latestVerified = sequence;
            if (sequence <= installed) { status = "Up to date"; phase(Phase.UP_TO_DATE); return; }
            status = "Downloading update";
            phase(Phase.DOWNLOADING);
            Path exe = root.resolve("installer-" + hash + ".exe");
            if (!Files.isRegularFile(exe) || !hash.equals(digest(exe))) {
                Files.deleteIfExists(exe);
                Path temporary = staging.resolve("POSTLAIN.exe");
                try {
                    download(distribution != null ? distribution + "POSTLAIN.exe" : BASE + "windows-dev-" + commit.substring(0, 12) + "/POSTLAIN.exe", temporary, LIMIT);
                } catch (Exception downloadFailure) {
                    if (distribution == null) throw downloadFailure;
                    Files.deleteIfExists(temporary);
                    download(BASE + "windows-dev-" + commit.substring(0, 12) + "/POSTLAIN.exe", temporary, LIMIT);
                }
                if (!hash.equals(digest(temporary))) throw new IOException("Installer hash mismatch");
                Files.move(temporary, exe, StandardCopyOption.REPLACE_EXISTING);
            }
            phase(Phase.CHECKING_INSTALLER);
            if (!hash.equals(digest(exe))) throw new IOException("Installer hash mismatch");
            ready = new Ready(exe, hash, sequence);
            status = "Update ready — installs when you close POSTLAIN";
            phase(Phase.READY);
            WindowsDiagnostics.updateEvent("ready");
        } catch (Exception e) {
            failure = notice.phase().name().toLowerCase(java.util.Locale.ROOT) + "-" + e.getClass().getSimpleName();
            status = "Update check unavailable — retrying (" + failure + ")";
            phase(Phase.RETRYING);
            WindowsDiagnostics.updateEvent("check_failed_" + failure);
        } finally {
            if (staging != null) cleanup(staging);
        }
    }
    private static void verify(Path manifest, Path bundle) throws Exception {
        Path verifier = app.resolve("app/continuum/gh.exe");
        Path roots = app.resolve("app/continuum/trusted_root.jsonl");
        if (!Files.isRegularFile(verifier) || !Files.isRegularFile(roots)) throw new IOException("Missing verifier");
        ProcessBuilder pb = new ProcessBuilder(verifier.toString(), "attestation", "verify", manifest.toString(),
                "--repo", REPO, "--signer-workflow", SIGNER,
                "--source-ref", "refs/heads/postlain-console-v4", "--deny-self-hosted-runners",
                "--bundle", bundle.toString(), "--custom-trusted-root", roots.toString());
        pb.environment().remove("GH_TOKEN"); pb.environment().remove("GITHUB_TOKEN");
        pb.environment().put("GH_PROMPT_DISABLED", "1");
        pb.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD);
        Process process = pb.start();
        if (!process.waitFor(45, TimeUnit.SECONDS)) { process.destroyForcibly(); throw new IOException("Verification timeout"); }
        if (process.exitValue() != 0) throw new IOException("Attestation rejected");
    }
    private static void download(String url, Path target, long max) throws Exception {
        URI uri = URI.create(url);
        for (int redirect = 0; redirect < 5; redirect++) {
            String host = uri.getHost();
            if (!"https".equals(uri.getScheme()) || host == null ||
                    !(host.equals("github.com") || host.equals("release-assets.githubusercontent.com") ||
                    host.equals("objects.githubusercontent.com") || host.equals("postlain-continuum.postlain-music.workers.dev")) || uri.getUserInfo() != null)
                throw new IOException("Untrusted download host");
            HttpResponse<InputStream> response = HTTP.send(HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(120)).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                int code = response.statusCode();
                if (code >= 300 && code < 400) {
                    uri = uri.resolve(response.headers().firstValue("Location").orElseThrow());
                    continue;
                }
                if (code != 200) throw new IOException("HTTP " + code);
                long length = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
                boolean installer = target.getFileName().toString().equals("POSTLAIN.exe");
                try (OutputStream out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
                    byte[] buffer = new byte[65536]; long total = 0; int count;
                    while ((count = body.read(buffer)) != -1) {
                        total += count;
                        if (total > max) throw new IOException("Download too large");
                        out.write(buffer, 0, count);
                        if (installer && length > 0) notice = new Notice(Phase.DOWNLOADING, (int) Math.min(100, total * 100 / length));
                    }
                }
                return;
            }
        }
        throw new IOException("Too many redirects");
    }
    private static String digest(Path file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) != -1) md.update(b, 0, n);
        }
        return HexFormat.of().formatHex(md.digest());
    }
    static void onExit() {
        Ready update = ready;
        if (update == null) return;
        try {
            if (update.sequence <= installed || !update.sha.equals(digest(update.installer)))
                throw new IOException("Update verification failed");
            phase(Phase.INSTALLING);
            new ProcessBuilder(update.installer.toString(), "/VERYSILENT", "/SUPPRESSMSGBOXES",
                    "/NORESTART", "/CLOSEAPPLICATIONS", "/POSTLAINUPDATE=1",
                    "/POSTLAINPID=" + ProcessHandle.current().pid(),
                    "/LOG=" + app.getParent().resolve("updates").resolve("install-" + update.sequence + ".log"),
                    "/DIR=" + app).directory(app.getParent().toFile()).start();
            WindowsDiagnostics.updateEvent("install_started");
        } catch (Exception e) { WindowsDiagnostics.updateEvent("install_failed"); }
    }
    private static void cleanup(Path dir) {
        try (var paths = Files.walk(dir)) {
            for (Path p : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        } catch (IOException ignored) {}
    }
}

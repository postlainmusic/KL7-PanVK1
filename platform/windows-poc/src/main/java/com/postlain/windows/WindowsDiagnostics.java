package com.postlain.windows;

import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.prefs.Preferences;
import java.util.regex.*;
import javax.swing.*;

final class WindowsDiagnostics {
    private static final String URL = "https://postlain-diagnostics.postlain-music.workers.dev";
    private static final Preferences PREF = Preferences.userRoot().node("POSTLAIN/diagnostics");
    private static final Path ROOT = Path.of(System.getenv().getOrDefault("LOCALAPPDATA",
            Path.of(System.getProperty("user.home"), "AppData", "Local").toString()), "POSTLAIN", "logs");
    private static final Path CRASH = ROOT.resolve("pending-crash.json");
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "POSTLAIN-diagnostics"); t.setDaemon(true); return t;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private static final String BUILD = build();
    private static volatile String status = "Offline";
    private static volatile boolean installed;
    private WindowsDiagnostics() {}

    static void install() {
        if (installed) return;
        installed = true;
        log("startup");
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                StringBuilder stack = new StringBuilder();
                for (StackTraceElement frame : error.getStackTrace()) {
                    if (stack.length() > 2500) break;
                    stack.append(frame.getClassName()).append('.').append(frame.getMethodName())
                            .append(':').append(frame.getLineNumber()).append('\n');
                }
                log("crash " + error.getClass().getName());
                Files.createDirectories(ROOT);
                Files.writeString(CRASH, report("crash", error.getClass().getName(), stack.toString()));
            } catch (Exception ignored) {}
            if (previous != null) previous.uncaughtException(thread, error);
            else error.printStackTrace(System.err);
        });
        if (enabled()) IO.execute(() -> sync(false));
    }
    static void section(String section) {
        if (installed && section.matches("HOME|CINEMA|LIBRARY|SYSTEM")) log("section " + section);
    }
    static void updateEvent(String event) { if (installed) log("continuum " + event); }
    static boolean enabled() { return PREF.getBoolean("enabled", false); }
    static String status() { return status; }
    static void disable() { PREF.putBoolean("enabled", false); status = "Disabled"; }
    static void sendConsented() { if (installed) { PREF.putBoolean("enabled", true); IO.execute(() -> sync(true)); } }
    static void rendererCrash(String type,String stack) { if(!installed||!type.matches("[A-Za-z0-9_.]{1,180}"))return;try{String safe=stack.replaceAll("[^A-Za-z0-9_.$\\n]","");if(safe.length()>2500)safe=safe.substring(0,2500);log("aura crash "+type);Files.createDirectories(ROOT);Files.writeString(CRASH,report("crash","WPF "+type,safe));}catch(IOException ignored){} }
    static void rendererEvent(String event) { if (installed && event.matches("[a-z_]{1,60}")) log("aura " + event); }
    static void send(JFrame owner, boolean vi) {
        if (!installed) return;
        if (!enabled()) {
            int answer = JOptionPane.showConfirmDialog(owner,
                vi ? "Cho phép gửi phiên bản, trạng thái ứng dụng và stack trace đã lọc lên GitHub? Báo cáo có thể công khai. Không gửi tên file, tài khoản hoặc nội dung cá nhân."
                   : "Allow build, app status and filtered crash stack traces to be sent to GitHub? Reports may be public. No personal files, account details or content are sent.",
                "POSTLAIN Diagnostics", JOptionPane.YES_NO_OPTION);
            if (answer != JOptionPane.YES_OPTION) return;
            PREF.putBoolean("enabled", true);
        }
        IO.execute(() -> {
            sync(true);
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(owner, status,
                    "POSTLAIN Diagnostics", JOptionPane.INFORMATION_MESSAGE));
        });
    }
    private static String build() {
        try (InputStream in = WindowsDiagnostics.class.getResourceAsStream("/postlain-build.txt")) {
            return in == null ? "development" : new String(in.readNBytes(80), StandardCharsets.UTF_8).trim();
        } catch (IOException e) { return "development"; }
    }
    private static synchronized void log(String event) {
        try {
            Files.createDirectories(ROOT);
            Path file = ROOT.resolve("postlain.log");
            if (Files.exists(file) && Files.size(file) > 256000)
                Files.move(file, ROOT.resolve("postlain.previous.log"), StandardCopyOption.REPLACE_EXISTING);
            Files.writeString(file, Instant.now() + " build=" + BUILD + " " + event + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {}
    }
    private static String quote(String value) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            if (c == '"' || c == '\\') out.append('\\').append(c);
            else if (c < 32) out.append(String.format("\\u%04x", (int)c));
            else out.append(c);
        }
        return out.append('"').toString();
    }
    static String report(String kind, String summary, String stack) {
        Runtime rt = Runtime.getRuntime();
        return "{\"kind\":" + quote(kind) + ",\"summary\":" + quote(summary)
                + ",\"detail\":{\"platform\":\"windows\",\"build\":" + quote(BUILD)
                + ",\"java_heap_mb\":" + ((rt.totalMemory()-rt.freeMemory())/1048576)
                + ",\"stack\":" + quote(stack) + "}}";
    }
    private static String field(String json, String name) {
        Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([a-zA-Z0-9_-]+)\"").matcher(json);
        return m.find() ? m.group(1) : "";
    }
    private static String issue(String json) {
        Matcher m = Pattern.compile("\"issue\"\\s*:\\s*(\\d+)").matcher(json);
        return m.find() ? m.group(1) : "";
    }
    private static String request(String route, String payload, String id, String secret) throws Exception {
        if (!enabled()) throw new IOException("disabled");
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(URL + route)).timeout(Duration.ofSeconds(12))
                .header("Accept", "application/json");
        if (id != null) b.header("X-Postlain-Device", id).header("Authorization", "Bearer " + secret);
        if (payload == null) b.GET();
        else b.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(payload));
        HttpResponse<InputStream> response = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            String body = new String(in.readNBytes(65537), StandardCharsets.UTF_8);
            if (body.length() > 65536 || response.statusCode() < 200 || response.statusCode() >= 300)
                throw new IOException("HTTP " + response.statusCode());
            return body;
        }
    }
    private static void sync(boolean manual) {
        if (!enabled()) return;
        try {
            String id = PREF.get("id", ""), secret = PREF.get("secret", "");
            if (!id.matches("[0-9a-f-]{36}") || !secret.matches("[0-9a-f]{64}")) {
                id = UUID.randomUUID().toString();
                byte[] bytes = new byte[32]; new SecureRandom().nextBytes(bytes);
                secret = HexFormat.of().formatHex(bytes);
                PREF.put("id", id); PREF.put("secret", secret);
                PREF.flush();
            }
            String enrollment = request("/v1/enroll", "{\"id\":" + quote(id) + ",\"secret\":" + quote(secret)
                    + ",\"platform\":\"windows\",\"build\":" + quote(BUILD) + "}", null, null);
            String approval = request("/v1/commands", null, id, secret);
            if (!"approved".equals(field(approval, "status"))) {
                status = "Pending owner approval — GitHub issue #" + issue(enrollment);
                return;
            }
            if (Files.exists(CRASH)) {
                String pending = Files.readString(CRASH);
                if (pending.length() <= 12000) {
                    String reply = request("/v1/report", pending, id, secret);
                    if ("stored".equals(field(reply, "status"))) Files.deleteIfExists(CRASH);
                }
            }
            if (manual) {
                String reply = request("/v1/report", report("manual", "Windows diagnostic check", ""), id, secret);
                status = "stored".equals(field(reply, "status")) ? "Report #" + issue(reply) : "Report " + field(reply, "status");
            } else status = "Approved";
            log("diagnostics " + (manual ? "manual" : "startup") + " completed");
        } catch (Exception e) { status = "Gateway unavailable (" + e.getClass().getSimpleName() + ")"; log("diagnostics unavailable"); }
    }
}

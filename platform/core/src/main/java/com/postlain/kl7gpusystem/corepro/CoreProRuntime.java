package com.postlain.kl7gpusystem.corepro;

import com.postlain.platform.Capability;
import com.postlain.platform.PlatformHost;
import com.postlain.platform.PlatformIdentity;
import com.postlain.platform.RuntimeEvents;
import com.postlain.platform.UniversalRuntime;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class CoreProRuntime {
    private final UniversalRuntime lifecycle;
    private final Supplier<CoreProResourcePolicy.Signals> sampleResources;
    private final Consumer<CoreProSessionState> saveSession;
    private final CoreProResourcePolicy resources = new CoreProResourcePolicy();
    private final CoreProFrameTimeline frameTimeline = new CoreProFrameTimeline();
    private final CoreProMediaSession media = new CoreProMediaSession();
    private final CoreProContentIndex content = new CoreProContentIndex(128);
    private final CoreProOutbox outbox = new CoreProOutbox(64);
    private final CoreProPresencePolicy presence = new CoreProPresencePolicy();
    private final CoreProRealtimeState realtime = new CoreProRealtimeState();
    private CoreProSessionState session;

    public CoreProRuntime(PlatformHost host, Supplier<CoreProResourcePolicy.Signals> sampleResources,
                          CoreProSessionState initialSession, Consumer<CoreProSessionState> saveSession) {
        lifecycle = new UniversalRuntime(host);
        this.sampleResources = Objects.requireNonNull(sampleResources);
        this.saveSession = Objects.requireNonNull(saveSession);
        session = Objects.requireNonNull(initialSession);
        updateExperience();
    }

    public synchronized void start() {
        if (state() != UniversalRuntime.State.NEW) return;
        refreshResources();
        lifecycle.start();
    }

    public synchronized void foreground() {
        if (state() == UniversalRuntime.State.NEW) start();
        if (state() != UniversalRuntime.State.STARTED && state() != UniversalRuntime.State.BACKGROUND) return;
        refreshResources();
        lifecycle.foreground();
    }

    public synchronized void background() {
        lifecycle.background();
    }

    public synchronized void stop() {
        if (state() == UniversalRuntime.State.STOPPED) return;
        media.stop();
        realtime.disable();
        outbox.clear();
        lifecycle.stop();
    }

    public synchronized void refresh() {
        if (state() == UniversalRuntime.State.STOPPED) return;
        refreshResources();
        lifecycle.refreshCapabilities();
    }

    private void refreshResources() {
        CoreProResourcePolicy.Signals signals;
        try {
            signals = sampleResources.get();
        } catch (RuntimeException unavailable) {
            signals = null;
        }
        resources.updateSignals(signals == null ? CoreProResourcePolicy.Signals.unknown() : signals);
    }

    public synchronized void enterView(CoreProSessionState.View view) {
        Objects.requireNonNull(view);
        if (state() == UniversalRuntime.State.STOPPED) return;
        CoreProSessionState next = session.enter(view);
        boolean changed = next != session;
        if (changed) saveSession.accept(next);
        session = next;
        updateExperience();
        if (changed) events().publish(RuntimeEvents.Type.SESSION_CHANGED, session.view().name());
    }

    public synchronized void onCinemaPlayback(boolean playing) {
        if (state() == UniversalRuntime.State.STOPPED) return;
        if (playing) {
            media.begin(CoreProMediaSession.Channel.CINEMA);
            resources.setExperience(CoreProResourcePolicy.Experience.CINEMA);
        } else {
            media.pause();
        }
    }

    private void updateExperience() {
        resources.setExperience(session.view() == CoreProSessionState.View.CINEMA
                ? CoreProResourcePolicy.Experience.CINEMA : CoreProResourcePolicy.Experience.ESSENTIAL);
    }

    public PlatformIdentity identity() { return lifecycle.identity(); }
    public UniversalRuntime.State state() { return lifecycle.state(); }
    public RuntimeEvents events() { return lifecycle.events(); }
    public Map<String, Capability> platformCapabilities() { return lifecycle.capabilities().snapshot(); }
    public synchronized CoreProSessionState session() { return session; }
    public CoreProResourcePolicy.Budget resourceBudget() { return resources.snapshot(); }
    public void recordFrame(long durationNanos) { frameTimeline.record(durationNanos); }
    public CoreProFrameTimeline.Snapshot frameStatistics() { return frameTimeline.snapshot(); }
    public CoreProContentIndex contentIndex() { return content; }
    public CoreProOutbox outbox() { return outbox; }
    public CoreProPresencePolicy presencePolicy() { return presence; }
    public CoreProRealtimeState.State realtimeState() { return realtime.state(); }
    public CoreProMediaSession.Playback playbackState() { return media.playback(); }

    /** Reports each module's specific host operation; unknown evidence stays unknown. */
    public Map<String,Capability> moduleCapabilities() {
        boolean windows = identity().os() == PlatformIdentity.OS.WINDOWS;
        Map<String,Capability> probes = platformCapabilities();
        Map<String,Capability> modules = new java.util.LinkedHashMap<>();
        String[][] operations = windows ? new String[][] {
            {"Library.openShortcut","desktop.open"}, {"Cinema.openLocal","desktop.open"},
            {"Gaming.openApplication","desktop.open"}, {"System.window","desktop.ui"},
            {"Continuum.install","windows.installer"}
        } : new String[][] {
            {"Library.homeRole","android.home_role"}, {"Cinema.chooseFolder","android.document_tree_picker"},
            {"Gaming.vulkan","android.vulkan_advertised"}, {"System.notifications","android.notification_permission"},
            {"Continuum.install","android.package_install_request"}
        };
        for (String[] operation : operations) {
            Capability capability = probes.get(operation[1]);
            modules.put(operation[0], capability == null ? Capability.unknown(operation[1]) : capability);
        }
        return java.util.Collections.unmodifiableMap(modules);
    }

    public synchronized String diagnosticReport() {
        CoreProResourcePolicy.Budget budget = resourceBudget();
        CoreProFrameTimeline.Snapshot frames = frameStatistics();
        StringBuilder report = new StringBuilder("POSTLAIN CORE PRO+ / ").append(identity().platformKey());
        report.append("\nLifecycle: ").append(state());
        report.append("\nLast console tab: ").append(session.consoleTab());
        report.append("\nResource pressure: ").append(budget.pressure);
        report.append("\nExperience: ").append(budget.experience);
        report.append("\nOptional animations allowed by policy: ").append(budget.optionalAnimationAllowed);
        report.append("\nUnmetered background sync budget: ").append(budget.backgroundSyncAllowed);
        report.append("\nOwned parallel IO budget: ").append(budget.maximumOwnedIoJobs);
        report.append("\nRecent runtime events: ").append(events().snapshot().size());
        report.append("\nFrame timing: ");
        if (frames.samples == 0) {
            report.append("NO SAMPLES");
        } else {
            report.append(String.format(Locale.ROOT, "%d samples, average %.2f ms, p95 %.2f ms",
                    frames.samples, frames.averageMilliseconds, frames.p95Milliseconds));
        }
        for (Map.Entry<String,Capability> module : moduleCapabilities().entrySet()) {
            report.append("\n").append(module.getKey()).append(": ").append(module.getValue().status());
        }
        return report.append('\n').toString();
    }
}

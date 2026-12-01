package com.postlain.kl7gpusystem.corepro;

import com.postlain.platform.Capability;
import com.postlain.platform.PlatformHost;
import com.postlain.platform.PlatformIdentity;
import com.postlain.platform.RuntimeEvents;
import com.postlain.platform.UniversalRuntime;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class CoreProRuntime {
    private final UniversalRuntime lifecycle;
    private final PlatformHost platformHost;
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
        platformHost = Objects.requireNonNull(host);
        lifecycle = new UniversalRuntime(platformHost);
        this.sampleResources = Objects.requireNonNull(sampleResources);
        this.saveSession = Objects.requireNonNull(saveSession);
        session = Objects.requireNonNull(initialSession);
        updateExperience();
    }

    public synchronized void start() {
        if (!com.postlain.foundation.PortableCoreOrchestration.mayStart(state().name())) return;
        refreshResources();
        lifecycle.start();
    }

    public synchronized void foreground() {
        if (com.postlain.foundation.PortableCoreOrchestration.mayStart(state().name())) start();
        if (!com.postlain.foundation.PortableCoreOrchestration.mayForeground(state().name())) return;
        refreshResources();
        lifecycle.foreground();
    }

    public synchronized void background() {
        lifecycle.background();
    }

    public synchronized void stop() {
        if (!com.postlain.foundation.PortableCoreOrchestration.mayStop(state().name())) return;
        media.stop();
        realtime.disable();
        outbox.clear();
        lifecycle.stop();
    }

    public synchronized void refresh() {
        if (!com.postlain.foundation.PortableCoreOrchestration.mayRefresh(state().name())) return;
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
        if (!com.postlain.foundation.PortableCoreOrchestration.mayRefresh(state().name())) return;
        CoreProSessionState next = session.enter(view);
        boolean changed = com.postlain.foundation.PortableCoreOrchestration.mayChangeView(
                state().name(), session.view().name(), next.view().name());
        if (changed) saveSession.accept(next);
        session = next;
        updateExperience();
        if (changed) events().publish(RuntimeEvents.Type.SESSION_CHANGED, session.view().name());
    }

    public synchronized void onCinemaPlayback(boolean playing) {
        if (!com.postlain.foundation.PortableCoreOrchestration.mayRefresh(state().name())) return;
        if (playing) {
            media.begin(CoreProMediaSession.Channel.CINEMA);
            resources.setExperience(CoreProResourcePolicy.Experience.valueOf(
                com.postlain.foundation.PortableCoreOrchestration.playbackExperience(true, session.view().name())));
        } else {
            media.pause();
        }
    }

    private void updateExperience() {
        resources.setExperience(CoreProResourcePolicy.Experience.valueOf(
                com.postlain.foundation.PortableCoreOrchestration.experienceFor(session.view().name())));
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

    /** Host-provided module observations. No Android operation map in portable core. */
    public Map<String,Capability> moduleCapabilities() {
        Map<String,Capability> projected=platformHost.projectModuleCapabilities(platformCapabilities());
        return java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(
                Objects.requireNonNull(projected,"Host module capabilities")));
    }

    public synchronized String diagnosticReport() {
        CoreProResourcePolicy.Budget budget = resourceBudget();
        CoreProFrameTimeline.Snapshot frames = frameStatistics();
        Map<String,String> projected = new java.util.LinkedHashMap<>();
        for (Map.Entry<String,Capability> module : moduleCapabilities().entrySet()) {
            projected.put(module.getKey(), module.getValue().status().name());
        }
        com.postlain.foundation.PortableCoreOrchestration.Diagnostic data =
            new com.postlain.foundation.PortableCoreOrchestration.Diagnostic(
                identity().platformKey(), state().name(), session.consoleTab().name(),
                budget.pressure.name(), budget.experience.name(),
                budget.optionalAnimationAllowed, budget.backgroundSyncAllowed,
                budget.maximumOwnedIoJobs, events().snapshot().size(),
                frames.samples, frames.averageMilliseconds, frames.p95Milliseconds,
                frames.p99Milliseconds, projected);
        return String.join("\n",
            com.postlain.foundation.PortableCoreOrchestration.diagnosticLines(data)) + "\n";
    }
}

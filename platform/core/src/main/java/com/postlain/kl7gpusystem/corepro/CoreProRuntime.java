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
    // The portable coordinator owns navigation state; this Java type only performs host effects.
    private final com.postlain.foundation.PortableCoreProCoordinator coordinator;

    public CoreProRuntime(PlatformHost host, Supplier<CoreProResourcePolicy.Signals> sampleResources,
                          CoreProSessionState initialSession, Consumer<CoreProSessionState> saveSession) {
        platformHost = Objects.requireNonNull(host);
        lifecycle = new UniversalRuntime(platformHost);
        this.sampleResources = Objects.requireNonNull(sampleResources);
        this.saveSession = Objects.requireNonNull(saveSession);
        CoreProSessionState restored = Objects.requireNonNull(initialSession);
        coordinator = new com.postlain.foundation.PortableCoreProCoordinator(
                restored.view().name(), restored.consoleTab().name());
        updateExperience();
    }

    public synchronized void start() {
        if (!coordinator.start(state().name()).getRefreshResources()) return;
        refreshResources();
        lifecycle.start();
    }

    public synchronized void foreground() {
        if (coordinator.start(state().name()).getAction() == com.postlain.foundation.PortableCoreCommandPlan.Action.START) start();
        if (!coordinator.foreground(state().name()).getRefreshResources()) return;
        refreshResources();
        lifecycle.foreground();
    }

    public synchronized void background() {
        lifecycle.background();
    }

    public synchronized void stop() {
        com.postlain.foundation.PortableCoreCommandPlan.Decision command =
                coordinator.stop(state().name());
        if (command.getAction() == com.postlain.foundation.PortableCoreCommandPlan.Action.NONE) return;
        if (command.getStopMedia()) media.stop();
        if (command.getClearRealtime()) realtime.disable();
        if (command.getClearOutbox()) outbox.clear();
        lifecycle.stop();
    }

    public synchronized void refresh() {
        com.postlain.foundation.PortableCoreCommandPlan.Decision command =
                coordinator.refresh(state().name());
        if (command.getAction() == com.postlain.foundation.PortableCoreCommandPlan.Action.NONE) return;
        if (command.getRefreshResources()) refreshResources();
        if (command.getRefreshCapabilities()) lifecycle.refreshCapabilities();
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
        com.postlain.foundation.PortableCoreProCoordinator.Transition transition =
                coordinator.prepareView(state().name(), view.name());
        com.postlain.foundation.PortableCoreCommandPlan.Decision command = transition.getDecision();
        if (command.getAction() == com.postlain.foundation.PortableCoreCommandPlan.Action.NONE) return;
        if (command.getSaveSession()) {
            com.postlain.foundation.PortableCoreProCoordinator.SessionSnapshot next = transition.getAfter();
            // Persist first: a failing host callback must not mutate portable session state.
            saveSession.accept(CoreProSessionState.restore(CoreProSessionState.SCHEMA,
                    next.getView(), next.getConsoleTab()));
            coordinator.commitView(transition);
        }
        resources.setExperience(CoreProResourcePolicy.Experience.valueOf(command.getExperience()));
        if (command.getPublishSessionChanged())
            events().publish(RuntimeEvents.Type.SESSION_CHANGED, transition.getAfter().getView());
    }

    public synchronized void onCinemaPlayback(boolean playing) {
        com.postlain.foundation.PortableCoreCommandPlan.Decision command =
                coordinator.cinema(state().name(), playing);
        if (command.getAction() == com.postlain.foundation.PortableCoreCommandPlan.Action.BEGIN_CINEMA) {
            media.begin(CoreProMediaSession.Channel.CINEMA);
            resources.setExperience(CoreProResourcePolicy.Experience.valueOf(command.getExperience()));
        } else if (command.getAction() == com.postlain.foundation.PortableCoreCommandPlan.Action.PAUSE_CINEMA) {
            media.pause();
        }
    }

    private void updateExperience() {
        resources.setExperience(CoreProResourcePolicy.Experience.valueOf(
                coordinator.experience()));
    }

    public PlatformIdentity identity() { return lifecycle.identity(); }
    public UniversalRuntime.State state() { return lifecycle.state(); }
    public RuntimeEvents events() { return lifecycle.events(); }
    public Map<String, Capability> platformCapabilities() { return lifecycle.capabilities().snapshot(); }
    public synchronized CoreProSessionState session() {
        com.postlain.foundation.PortableCoreProCoordinator.SessionSnapshot current = coordinator.session();
        return CoreProSessionState.restore(CoreProSessionState.SCHEMA,
                current.getView(), current.getConsoleTab());
    }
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
                identity().platformKey(), state().name(), coordinator.session().getConsoleTab(),
                budget.pressure.name(), budget.experience.name(),
                budget.optionalAnimationAllowed, budget.backgroundSyncAllowed,
                budget.maximumOwnedIoJobs, events().snapshot().size(),
                frames.samples, frames.averageMilliseconds, frames.p95Milliseconds,
                frames.p99Milliseconds, projected);
        return String.join("\n",
            com.postlain.foundation.PortableCoreOrchestration.diagnosticLines(data)) + "\n";
    }
}

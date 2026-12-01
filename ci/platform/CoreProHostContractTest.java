package com.postlain.kl7gpusystem.corepro;

import android.content.Context;
import com.postlain.platform.PlatformHost;
import com.postlain.platform.RuntimeEvents;
import com.postlain.platform.UniversalRuntime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public final class CoreProHostContractTest {
    public static void main(String[] args) {
        List<RuntimeEvents.Type> android = exercise(
                new AndroidUniversalPlatformHost(new Context(), new CoreProCapabilities()));
        List<RuntimeEvents.Type> neutral = exercise(new SimulatedPlatformHost());
        List<RuntimeEvents.Type> expected = List.of(
                RuntimeEvents.Type.STARTED, RuntimeEvents.Type.FOREGROUND,
                RuntimeEvents.Type.SESSION_CHANGED, RuntimeEvents.Type.SESSION_CHANGED,
                RuntimeEvents.Type.BACKGROUND, RuntimeEvents.Type.STOPPED);
        if (!android.equals(neutral) || !expected.equals(android)) {
            throw new AssertionError("Expected the same lifecycle and session events on both hosts");
        }
        System.out.println("SHARED CORE PRO+ ANDROID AND NEUTRAL TEST HOST CONTRACT: PASS");
    }

    private static List<RuntimeEvents.Type> exercise(PlatformHost host) {
        AtomicReference<CoreProSessionState> saved = new AtomicReference<>();
        CoreProRuntime runtime = new CoreProRuntime(host,
                () -> new CoreProResourcePolicy.Signals(true, 2, false, 50, true, false),
                new CoreProSessionState(), saved::set);
        List<RuntimeEvents.Type> events = new ArrayList<>();
        runtime.events().subscribe(event -> {
            if (event.type() != RuntimeEvents.Type.CAPABILITIES_CHANGED) events.add(event.type());
        });
        runtime.start();
        if (runtime.identity().os() == com.postlain.platform.PlatformIdentity.OS.ANDROID &&
                (runtime.moduleCapabilities().size() != 5 ||
                 runtime.moduleCapabilities().values().stream().anyMatch(java.util.Objects::isNull)))
            throw new AssertionError("Missing module observations");
        runtime.foreground();
        runtime.foreground();
        runtime.enterView(CoreProSessionState.View.CINEMA);
        runtime.onCinemaPlayback(true);
        if (runtime.resourceBudget().experience != CoreProResourcePolicy.Experience.CINEMA
                || runtime.resourceBudget().pressure != CoreProResourcePolicy.Pressure.CONSTRAINED
                || runtime.playbackState() != CoreProMediaSession.Playback.PLAYING) {
            throw new AssertionError("Shared resource policy or playback state");
        }
        runtime.enterView(CoreProSessionState.View.PHONE);
        if (saved.get().consoleTab() != CoreProSessionState.View.CINEMA
                || saved.get().view() != CoreProSessionState.View.PHONE) {
            throw new AssertionError("Shared navigation state");
        }
        runtime.recordFrame(12_000_000);
        runtime.background();
        if (!runtime.diagnosticReport().contains("Lifecycle: BACKGROUND")
                || !runtime.diagnosticReport().contains("Frame timing: 1 samples")) {
            throw new AssertionError("Shared diagnostic report");
        }
        runtime.stop();
        runtime.stop();
        if (runtime.state() != UniversalRuntime.State.STOPPED
                || runtime.playbackState() != CoreProMediaSession.Playback.IDLE
                || !runtime.platformCapabilities().isEmpty()) {
            throw new AssertionError("Shared stop state");
        }
        return events;
    }
}

package com.postlain.kl7gpusystem.corepro;

import android.content.Context;
import com.postlain.platform.Capability;
import com.postlain.platform.UniversalRuntime;
import java.util.Collections;
import java.util.Map;

public final class AndroidCoreProBridge {
    private final Context context;
    private final CoreProCapabilities capabilities = new CoreProCapabilities();
    private final CoreProRuntime runtime;

    public AndroidCoreProBridge(Context context) {
        if (context == null) throw new IllegalArgumentException("context");
        this.context = context.getApplicationContext();
        AndroidSessionJournal sessions = new AndroidSessionJournal(this.context);
        runtime = new CoreProRuntime(new AndroidUniversalPlatformHost(this.context, capabilities),
                () -> AndroidResourceProbe.sample(this.context), sessions.load(), sessions::save);
    }

    public void start() {
        if (runtime.state() != UniversalRuntime.State.NEW) return;
        refreshAndroidCapabilities();
        runtime.start();
    }

    public void foreground() {
        if (runtime.state() == UniversalRuntime.State.STOPPED) return;
        refreshAndroidCapabilities();
        if (runtime.state() == UniversalRuntime.State.FOREGROUND) runtime.refresh();
        else runtime.foreground();
    }

    public void background() { runtime.background(); }
    public void stop() { runtime.stop(); }

    public void refreshNow() {
        if (runtime.state() == UniversalRuntime.State.STOPPED) return;
        refreshAndroidCapabilities();
        runtime.refresh();
    }

    private void refreshAndroidCapabilities() {
        try {
            capabilities.replace(AndroidCapabilityProbe.inspect(context));
        } catch (RuntimeException unavailable) {
            capabilities.replace(Collections.emptyMap());
        }
    }

    public Map<String, Capability> platformCapabilities() { return runtime.platformCapabilities(); }
    public Map<CoreProCapabilities.Key, CoreProCapabilities.Entry> capabilities() { return capabilities.snapshot(); }
    public CoreProSupervisor.State state() { return CoreProSupervisor.State.valueOf(runtime.state().name()); }
    public String lastConsoleTab() { return runtime.session().consoleTab().name(); }
    public void recordView(String view) { runtime.enterView(CoreProSessionState.safeView(view)); }
    public String navigateInput(CoreProInputContract.Source source, CoreProInputContract.Action action) {
        CoreProSessionState.View next = CoreProExperienceNavigator.reduce(runtime.session().consoleTab(),
                new CoreProInputContract.Command(source, action, true));
        runtime.enterView(next);
        return next.name();
    }
    public CoreProResourcePolicy.Budget resourceBudget() { return runtime.resourceBudget(); }
    public void recordFrame(long durationNanos) { runtime.recordFrame(durationNanos); }
    public CoreProFrameTimeline.Snapshot frameStatistics() { return runtime.frameStatistics(); }
    public CoreProContentIndex contentIndex() { return runtime.contentIndex(); }
    public CoreProOutbox outbox() { return runtime.outbox(); }
    public CoreProPresencePolicy presencePolicy() { return runtime.presencePolicy(); }
    public CoreProRealtimeState.State realtimeState() { return runtime.realtimeState(); }
    public void onCinemaPlayback(boolean playing) { runtime.onCinemaPlayback(playing); }
    public CoreProMediaSession.Playback playbackState() { return runtime.playbackState(); }
    public String diagnosticReport() { return runtime.diagnosticReport(); }
}

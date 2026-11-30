package com.postlain.kl7gpusystem.corepro;

import android.content.Context;
import java.util.Map;

/**
 * Phase-03 foundation adapter. Owns no Android Service, Handler, thread or polling.
 * Called ONLY from the host Activity lifecycle; no privileged side effects.
 */
public final class AndroidCoreProBridge {
    private final Context context;
    private final CoreProEventBus events = new CoreProEventBus();
    private final CoreProSupervisor supervisor = new CoreProSupervisor(events);
    private final CoreProCapabilities capabilities = new CoreProCapabilities();
    private final CoreProResourcePolicy resources = new CoreProResourcePolicy();
    private final CoreProFrameTimeline frameTimeline = new CoreProFrameTimeline();
    private final CoreProMediaSession media = new CoreProMediaSession();
    private final CoreProContentIndex content = new CoreProContentIndex(128);
    private final CoreProOutbox outbox = new CoreProOutbox(64);
    private final CoreProPresencePolicy presence = new CoreProPresencePolicy();
    private final CoreProRealtimeState realtime = new CoreProRealtimeState();
    private final AndroidSessionJournal sessions;
    private final com.postlain.platform.UniversalRuntime universal;

    public AndroidCoreProBridge(Context context) {
        if (context == null) throw new IllegalArgumentException("context");
        this.context = context.getApplicationContext();
        this.sessions = new AndroidSessionJournal(this.context);
        this.universal = new com.postlain.platform.UniversalRuntime(
                new AndroidUniversalPlatformHost(this.context, capabilities));
    }

    public void start() {
        supervisor.start();
        refresh();
        universal.start();
    }

    public void foreground() {
        supervisor.foreground();
        refresh();
        universal.foreground();
    }

    public void background() { universal.background(); supervisor.background(); }
    public void stop() { universal.stop(); realtime.disable(); outbox.clear(); supervisor.stop(); }

    public void refreshNow() { refresh(); universal.refreshCapabilities(); }

    /** Android observations exposed through the universal, fail-closed registry. */
    public java.util.Map<String, com.postlain.platform.Capability> platformCapabilities() {
        return universal.capabilities().snapshot();
    }

    public Map<CoreProCapabilities.Key, CoreProCapabilities.Entry> capabilities() {
        return capabilities.snapshot();
    }

    public CoreProSupervisor.State state() { return supervisor.state(); }
    public String lastConsoleTab(){return sessions.lastConsoleTab();}
    public void recordView(String view){
        sessions.enter(view);
        resources.setExperience("CINEMA".equals(view)?CoreProResourcePolicy.Experience.CINEMA:
                                CoreProResourcePolicy.Experience.ESSENTIAL);
    }
    public CoreProResourcePolicy.Budget resourceBudget(){return resources.snapshot();}
    public void recordFrame(long durationNanos){frameTimeline.record(durationNanos);}
    public CoreProFrameTimeline.Snapshot frameStatistics(){return frameTimeline.snapshot();}
    public CoreProContentIndex contentIndex(){return content;}
    public CoreProOutbox outbox(){return outbox;}
    public CoreProPresencePolicy presencePolicy(){return presence;}
    public CoreProRealtimeState.State realtimeState(){return realtime.state();}
    public void onCinemaPlayback(boolean playing){
        if(playing){
            media.begin(CoreProMediaSession.Channel.CINEMA);
            resources.setExperience(CoreProResourcePolicy.Experience.CINEMA);
        } else {
            media.pause();
        }
    }
    public CoreProMediaSession.Playback playbackState(){return media.playback();}

    private void refresh() {
        if (supervisor.state() == CoreProSupervisor.State.STOPPED) return;
        try {
            capabilities.replace(AndroidCapabilityProbe.inspect(context));
            resources.updateSignals(AndroidResourceProbe.sample(context));
            events.publish(CoreProEventBus.Kind.CAPABILITIES_REFRESHED);
        } catch (RuntimeException ignored) {
            // Unknown capability is safer than a crash or a fabricated permission.
        }
    }
}

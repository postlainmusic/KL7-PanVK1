import com.postlain.kl7gpusystem.corepro.CoreProCapabilities;
import com.postlain.kl7gpusystem.corepro.CoreProEventBus;
import com.postlain.kl7gpusystem.corepro.CoreProSupervisor;
import com.postlain.kl7gpusystem.corepro.CoreProSessionState;
import com.postlain.kl7gpusystem.corepro.CoreProResourcePolicy;
import com.postlain.kl7gpusystem.corepro.CoreProUpdatePolicy;
import com.postlain.kl7gpusystem.corepro.CoreProFrameTimeline;
import com.postlain.kl7gpusystem.corepro.CoreProMediaSession;
import com.postlain.kl7gpusystem.corepro.CoreProContentIndex;
import com.postlain.kl7gpusystem.corepro.CoreProInputContract;
import com.postlain.kl7gpusystem.corepro.CoreProCloudProtocol;
import com.postlain.kl7gpusystem.corepro.CoreProOutbox;
import com.postlain.kl7gpusystem.corepro.CoreProPresencePolicy;
import com.postlain.kl7gpusystem.corepro.CoreProDeviceHandoff;
import com.postlain.kl7gpusystem.corepro.CoreProRealtimeState;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class CoreProContractTest {
    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        CoreProEventBus bus = new CoreProEventBus();
        List<String> calls = new ArrayList<>();
        int[] delivered = {0};
        bus.subscribe(event -> { throw new IllegalStateException("listener failure"); });
        CoreProEventBus.Subscription healthy = bus.subscribe(event -> delivered[0]++);
        CoreProSupervisor supervisor = new CoreProSupervisor(bus);
        supervisor.register("session", new CoreProSupervisor.Service() {
            public void onStart() { calls.add("start"); }
            public void onForeground() { calls.add("foreground"); }
            public void onBackground() { calls.add("background"); }
            public void onStop() { calls.add("stop"); }
        });
        supervisor.register("faulty", new CoreProSupervisor.Service() {
            public void onStart() { throw new IllegalStateException("optional service failure"); }
        });
        supervisor.register("network", new CoreProSupervisor.Service() {
            public void onForeground() { calls.add("network foreground"); }
        });

        supervisor.start();
        supervisor.start();
        check(supervisor.serviceHealth().get("faulty").equals("FAILED:start"),
                "Failing optional module must be quarantined");
        supervisor.foreground();
        supervisor.foreground();
        supervisor.background();
        supervisor.foreground();
        supervisor.stop();
        supervisor.stop();
        check(supervisor.state() == CoreProSupervisor.State.STOPPED, "Stopped state");
        check(calls.equals(List.of("start", "foreground", "network foreground",
                                  "background", "foreground", "network foreground", "stop")),
                "Expected deterministic callbacks " + calls);
        check(delivered[0] >= 6, "Healthy listener must receive all lifecycle/failure events");
        check(bus.listenerFailureCount() == delivered[0], "Failed listener counted and isolated");
        healthy.close();
        try {
            supervisor.register("late", new CoreProSupervisor.Service() {});
            throw new AssertionError("Unexpected late registration");
        } catch (IllegalStateException expected) {}

        for (int i = 0; i < 64; ++i) bus.publish(CoreProEventBus.Kind.CAPABILITIES_REFRESHED);
        check(bus.recentEvents().size() == 32, "Bounded event history");
        check(bus.recentEvents().get(31).sequence > bus.recentEvents().get(0).sequence,
                "Monotonic sequence");

        CoreProCapabilities registry = new CoreProCapabilities();
        Map<CoreProCapabilities.Key, CoreProCapabilities.Entry> before = registry.snapshot();
        check(before.size() == CoreProCapabilities.Key.values().length, "All keys represented");
        check(before.get(CoreProCapabilities.Key.HOME_ROLE).status
                  == CoreProCapabilities.Status.UNKNOWN, "Default is unknown, not allowed");
        EnumMap<CoreProCapabilities.Key, CoreProCapabilities.Entry> next =
                new EnumMap<>(CoreProCapabilities.Key.class);
        next.put(CoreProCapabilities.Key.HOME_ROLE,
                new CoreProCapabilities.Entry(CoreProCapabilities.Key.HOME_ROLE,
                        CoreProCapabilities.Status.REQUIRES_CONSENT, "user selected"));
        registry.replace(next);
        check(registry.snapshot().get(CoreProCapabilities.Key.HOME_ROLE).status
                == CoreProCapabilities.Status.REQUIRES_CONSENT, "Actual capability update");
        check(before.get(CoreProCapabilities.Key.HOME_ROLE).status
                == CoreProCapabilities.Status.UNKNOWN, "Snapshot must be immutable");
        try {
            registry.snapshot().clear();
            throw new AssertionError("Mutable snapshot");
        } catch (UnsupportedOperationException expected) {}
        CoreProSessionState x = new CoreProSessionState().enter(CoreProSessionState.View.LIBRARY)
                .enter(CoreProSessionState.View.PHONE);
        check(x.consoleTab()==CoreProSessionState.View.LIBRARY,"Phone mode retains console tab");
        check(CoreProSessionState.restore(999,"SYSTEM","SYSTEM").consoleTab()
                ==CoreProSessionState.View.HOME,"Unknown schema defaults to HOME");
        CoreProResourcePolicy.Budget normal = CoreProResourcePolicy.evaluate(
                CoreProResourcePolicy.Experience.ESSENTIAL,
                new CoreProResourcePolicy.Signals(false,0,false,85,true,false));
        check(normal.autoAssetDownloadAllowed&&normal.backgroundSyncAllowed,"Healthy unmetered network");
        CoreProResourcePolicy.Budget gaming = CoreProResourcePolicy.evaluate(
                CoreProResourcePolicy.Experience.GAMING,
                new CoreProResourcePolicy.Signals(false,0,false,85,true,false));
        check(!gaming.backgroundSyncAllowed&&!gaming.optionalAnimationAllowed,"Gaming reserves budget");
        CoreProResourcePolicy.Budget low = CoreProResourcePolicy.evaluate(
                CoreProResourcePolicy.Experience.CINEMA,
                new CoreProResourcePolicy.Signals(true,4,true,10,false,true));
        check(low.pressure==CoreProResourcePolicy.Pressure.CRITICAL
                &&low.maximumOwnedIoJobs==1,"Thermal and memory pressure");
        check(CoreProUpdatePolicy.evaluate(false,false,false,false,normal,true)
                ==CoreProUpdatePolicy.Decision.DEFER_BACKGROUND,"No inactive-Activity update");
        check(CoreProUpdatePolicy.evaluate(true,true,false,false,normal,true)
                ==CoreProUpdatePolicy.Decision.DEFER_ACTIVE_MEDIA,"Playback update deferral");
        check(CoreProUpdatePolicy.evaluate(true,false,false,true,gaming,true)
                ==CoreProUpdatePolicy.Decision.DEFER_NETWORK,"Optional assets deferred while gaming");
        CoreProFrameTimeline frames = new CoreProFrameTimeline();
        check(frames.snapshot().samples==0
                &&Double.isNaN(frames.snapshot().averageMilliseconds),
                "Unavailable frame measurements cannot be fabricated");
        frames.record(10_000_000);frames.record(20_000_000);frames.record(30_000_000);
        check(frames.snapshot().samples==3,"Actual sampled frame count");
        check(Math.abs(frames.snapshot().averageMilliseconds-20.0)<0.001,
                "Measured mean 20ms");
        check(Math.abs(frames.snapshot().p95Milliseconds-30.0)<0.001,
                "Measured p95 30ms");
        check(Math.abs(frames.snapshot().p99Milliseconds-30.0)<0.001,
                "Measured p99 30ms");
        CoreProMediaSession media = new CoreProMediaSession();
        media.begin(CoreProMediaSession.Channel.CINEMA);
        check(media.active(),"Cinema started");
        media.pause();
        check(!media.active() && media.playback()==CoreProMediaSession.Playback.PAUSED,
                "Cinema session paused");
        media.stop();
        check(media.channel()==CoreProMediaSession.Channel.NONE,"Cinema released");
        CoreProContentIndex index=new CoreProContentIndex(2);
        index.put(new CoreProContentIndex.Entry("game:a","Game A","local",CoreProContentIndex.Type.GAME));
        index.put(new CoreProContentIndex.Entry("game:b","Game B","local",CoreProContentIndex.Type.GAME));
        index.get("game:a");
        index.put(new CoreProContentIndex.Entry("game:c","Game C","local",CoreProContentIndex.Type.GAME));
        check(index.size()==2&&index.get("game:b")==null&&index.get("game:a")!=null,
                "LRU capacity and recently used item");
        CoreProInputContract.Command cmd=new CoreProInputContract.Command(
                CoreProInputContract.Source.CONTROLLER,CoreProInputContract.Action.CONFIRM,true);
        check(cmd.pressed&&cmd.action==CoreProInputContract.Action.CONFIRM,
                "Semantic controller action");
        check(CoreProCloudProtocol.negotiate(1,1)==CoreProCloudProtocol.Negotiation.COMPATIBLE,
                "Protocol v1 supported");
        check(CoreProCloudProtocol.negotiate(2,3)
                ==CoreProCloudProtocol.Negotiation.CLIENT_UPGRADE_REQUIRED,
                "Reject incompatible future server protocol");
        CoreProOutbox outbox=new CoreProOutbox(2);
        CoreProOutbox.Event one=new CoreProOutbox.Event("session:1",
                CoreProOutbox.Kind.SESSION_HINT,1000);
        check(outbox.offer(one)&&outbox.offer(one)&&outbox.size()==1,
                "Idempotent queue insertion");
        check(outbox.offer(new CoreProOutbox.Event("session:2",
                CoreProOutbox.Kind.SESSION_HINT,1000)),"Second enqueue");
        check(!outbox.offer(new CoreProOutbox.Event("session:3",
                CoreProOutbox.Kind.SESSION_HINT,1000)),"No silent overflow eviction");
        check(outbox.nextDue(1000)==one,"First due entry");
        outbox.failure("session:1",1000);
        check(one.retries()==1&&one.nextAttemptAt()>1000,"Retry scheduled with backoff");
        check(outbox.acknowledge("session:1")&&outbox.size()==1,"Ack removes one entry");
        CoreProPresencePolicy presence=new CoreProPresencePolicy();
        check(!presence.publishAllowed(true),"Presence OFF by default");
        check(!presence.configure(CoreProPresencePolicy.Visibility.PUBLIC,false,true),
                "Consent required to publish");
        check(presence.configure(CoreProPresencePolicy.Visibility.FRIENDS,true,true)
                &&presence.publishAllowed(true),"Opt-in friends-only presence");
        presence.revoke();
        check(!presence.publishAllowed(true),"Privacy revoke");
        CoreProDeviceHandoff.Offer offer=new CoreProDeviceHandoff.Offer(1,1000,2000);
        check(!CoreProDeviceHandoff.mayAccept(offer,1500,true,false),
                "Handoff without device proof rejected");
        check(CoreProDeviceHandoff.mayAccept(offer,1500,true,true),
                "Handoff requires consent and external verified device proof");
        check(!CoreProDeviceHandoff.mayAccept(offer,2001,true,true),
                "Expired offer rejected");
        CoreProRealtimeState connection=new CoreProRealtimeState();
        check(!connection.begin(false,true,normal),"Realtime default opt-out");
        check(connection.begin(true,true,normal),"Explicit local opt-in");
        connection.failed(1000);
        check(!connection.retryDue(1001)&&connection.retryDue(5000),
                "Bounded reconnection delay");
        check(!connection.begin(true,true,normal),"Cannot bypass backoff");
        check(!connection.retry(1001,true,true,normal),"Retry not yet due");
        check(connection.retry(5000,true,true,normal),"Retry after backoff");
        connection.connected();
        check(connection.state()==CoreProRealtimeState.State.ONLINE,"Transport state after external connect");
        connection.disable();
        check(connection.state()==CoreProRealtimeState.State.DISABLED,
                "Disable cancels reconnect");
        System.out.println("CORE PRO+ CONTRACT TESTS: PASS");
    }
}

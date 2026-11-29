import com.postlain.kl7gpusystem.corepro.CoreProCapabilities;
import com.postlain.kl7gpusystem.corepro.CoreProEventBus;
import com.postlain.kl7gpusystem.corepro.CoreProSupervisor;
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
        System.out.println("CORE PRO+ CONTRACT TESTS: PASS");
    }
}

package com.postlain.kl7gpusystem.corepro;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Foreground-aware service lifecycle. No threads, polling or privileged actions.
 * Failed optional services are quarantined while the rest remain operational.
 */
public final class CoreProSupervisor {
    public enum State { NEW, STARTED, FOREGROUND, BACKGROUND, STOPPED }

    public interface Service {
        default void onStart() {}
        default void onForeground() {}
        default void onBackground() {}
        default void onStop() {}
    }

    private static final class Slot {
        final String id;
        final Service service;
        boolean started;
        boolean failed;
        String fault = "";
        Slot(String id, Service service) { this.id = id; this.service = service; }
    }

    private final CoreProEventBus bus;
    private final LinkedHashMap<String, Slot> services = new LinkedHashMap<>();
    private State state = State.NEW;

    public CoreProSupervisor(CoreProEventBus bus) {
        this.bus = Objects.requireNonNull(bus, "bus");
    }

    public synchronized void register(String id, Service service) {
        if (state != State.NEW) throw new IllegalStateException("Registration only before start");
        if (id == null || !id.matches("[a-z][a-z0-9._-]{0,63}")) {
            throw new IllegalArgumentException("Invalid service id");
        }
        Objects.requireNonNull(service, "service");
        if (services.containsKey(id)) throw new IllegalArgumentException("Duplicate service: " + id);
        services.put(id, new Slot(id, service));
    }

    public synchronized void start() {
        if (state != State.NEW) return;
        state = State.STARTED;
        for (Slot slot : services.values()) {
            try {
                slot.service.onStart();
                slot.started = true;
            } catch (RuntimeException failure) {
                fail(slot, "start");
            }
        }
        bus.publish(CoreProEventBus.Kind.STARTED);
    }

    public synchronized void foreground() {
        if (state == State.NEW) start();
        if (state != State.STARTED && state != State.BACKGROUND) return;
        state = State.FOREGROUND;
        for (Slot slot : services.values()) {
            if (slot.started && !slot.failed) {
                try { slot.service.onForeground(); }
                catch (RuntimeException failure) { fail(slot, "foreground"); }
            }
        }
        bus.publish(CoreProEventBus.Kind.FOREGROUND);
    }

    public synchronized void background() {
        if (state != State.FOREGROUND) return;
        state = State.BACKGROUND;
        for (Slot slot : services.values()) {
            if (slot.started && !slot.failed) {
                try { slot.service.onBackground(); }
                catch (RuntimeException failure) { fail(slot, "background"); }
            }
        }
        bus.publish(CoreProEventBus.Kind.BACKGROUND);
    }

    public synchronized void stop() {
        if (state == State.STOPPED) return;
        List<Slot> reverse = new ArrayList<>(services.values());
        Collections.reverse(reverse);
        for (Slot slot : reverse) {
            if (slot.started) {
                try { slot.service.onStop(); }
                catch (RuntimeException failure) { fail(slot, "stop"); }
                slot.started = false;
            }
        }
        state = State.STOPPED;
        bus.publish(CoreProEventBus.Kind.STOPPED);
    }

    private void fail(Slot slot, String phase) {
        slot.failed = true;
        slot.fault = phase;
        bus.publish(CoreProEventBus.Kind.SERVICE_FAILED);
    }

    public synchronized State state() { return state; }

    public synchronized Map<String, String> serviceHealth() {
        LinkedHashMap<String, String> result = new LinkedHashMap<>();
        for (Slot slot : services.values()) {
            result.put(slot.id, slot.failed ? "FAILED:" + slot.fault
                    : slot.started ? "RUNNING" : "NOT_STARTED");
        }
        return Collections.unmodifiableMap(result);
    }
}

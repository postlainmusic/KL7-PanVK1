package com.postlain.kl7gpusystem.corepro;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Synchronous, in-process and bounded. Listeners run on the publishing thread.
 * This is NOT an IPC transport or a background service.
 */
public final class CoreProEventBus {
    public enum Kind { STARTED, FOREGROUND, BACKGROUND, STOPPED, CAPABILITIES_REFRESHED, SERVICE_FAILED }
    public interface Listener { void onEvent(Event event); }
    public interface Subscription extends AutoCloseable { @Override void close(); }

    public static final class Event {
        public final Kind kind;
        public final long sequence;
        public final long timestampMillis;
        private Event(Kind kind, long sequence) {
            this.kind = kind;
            this.sequence = sequence;
            this.timestampMillis = System.currentTimeMillis();
        }
    }

    private static final int HISTORY_LIMIT = 32;
    private final ArrayDeque<Event> history = new ArrayDeque<>();
    private final ArrayList<Listener> listeners = new ArrayList<>();
    private long sequence;
    private long listenerFailures;

    public Subscription subscribe(Listener listener) {
        Objects.requireNonNull(listener, "listener");
        synchronized (this) { listeners.add(listener); }
        return () -> {
            synchronized (CoreProEventBus.this) { listeners.remove(listener); }
        };
    }

    public void publish(Kind kind) {
        Objects.requireNonNull(kind, "kind");
        final Event event;
        final List<Listener> delivery;
        synchronized (this) {
            event = new Event(kind, ++sequence);
            if (history.size() == HISTORY_LIMIT) history.removeFirst();
            history.addLast(event);
            delivery = new ArrayList<>(listeners);
        }
        for (Listener listener : delivery) {
            try {
                listener.onEvent(event);
            } catch (RuntimeException failure) {
                // One faulty listener must not crash unrelated system services.
                synchronized (this) { listenerFailures++; }
            }
        }
    }

    public synchronized List<Event> recentEvents() {
        return Collections.unmodifiableList(new ArrayList<>(history));
    }

    public synchronized long listenerFailureCount() { return listenerFailures; }
}

package com.postlain.kl7gpusystem;

/** Runtime state describes observed evidence, never assumes an external game is playing. */
final class RuntimeSessionState {
    enum Stage { CREATED, PREFLIGHT, PREPARED, DISPATCHED, RUNNING, SUSPENDED, STOPPED, FAILED }

    private RuntimeSessionState() {}

    static boolean canAdvance(Stage from, Stage to) {
        if (from == null || to == null || from == to) return false;
        if (to == Stage.FAILED) return from != Stage.STOPPED && from != Stage.FAILED;
        switch (from) {
            case CREATED: return to == Stage.PREFLIGHT;
            case PREFLIGHT: return to == Stage.PREPARED;
            case PREPARED: return to == Stage.DISPATCHED;
            case DISPATCHED: return to == Stage.RUNNING || to == Stage.STOPPED;
            case RUNNING: return to == Stage.SUSPENDED || to == Stage.STOPPED;
            case SUSPENDED: return to == Stage.RUNNING || to == Stage.STOPPED;
            default: return false;
        }
    }

    static Stage advance(Stage from, Stage to) {
        if (!canAdvance(from, to))
            throw new IllegalArgumentException("Invalid runtime transition " + from + " -> " + to);
        return to;
    }
}

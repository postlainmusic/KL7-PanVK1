package com.postlain.foundation

/**
 * Single portable owner of Core PRO+ console navigation state and command planning.
 *
 * The Android/JVM host performs actual lifecycle callbacks, session persistence,
 * playback, resource probes and event delivery. This class never performs I/O.
 * It is consumed through the existing CoreProRuntime Java ABI adapter.
 */
class PortableCoreProCoordinator(initialView: String, initialConsoleTab: String) {
    data class SessionSnapshot(val view: String, val consoleTab: String)

    /**
     * A prepared transition is immutable. The host persists [after] before
     * calling [commitView]; failed persistence leaves the current session intact.
     */
    data class Transition(
        val before: SessionSnapshot,
        val after: SessionSnapshot,
        val decision: PortableCoreCommandPlan.Decision,
        val expectedRevision: Long
    )

    private var current: SessionSnapshot
    private var revision = 0L

    init {
        require(PortableSessionPolicy.safeView(initialView) == initialView) { "Unknown initial view" }
        require(PortableSessionPolicy.safeView(initialConsoleTab) == initialConsoleTab &&
            initialConsoleTab != "PHONE") { "Unknown initial console tab" }
        current = SessionSnapshot(initialView, initialConsoleTab)
    }

    fun session(): SessionSnapshot = current
    fun revision(): Long = revision

    fun experience(): String = PortableCoreOrchestration.experienceFor(current.view)
    fun start(lifecycle: String): PortableCoreCommandPlan.Decision = PortableCoreCommandPlan.start(lifecycle)
    fun foreground(lifecycle: String): PortableCoreCommandPlan.Decision = PortableCoreCommandPlan.foreground(lifecycle)
    fun background(lifecycle: String): PortableCoreCommandPlan.Decision = PortableCoreCommandPlan.background(lifecycle)
    fun stop(lifecycle: String): PortableCoreCommandPlan.Decision = PortableCoreCommandPlan.stop(lifecycle)
    fun refresh(lifecycle: String): PortableCoreCommandPlan.Decision = PortableCoreCommandPlan.refresh(lifecycle)
    fun cinema(lifecycle: String, playing: Boolean): PortableCoreCommandPlan.Decision =
        PortableCoreCommandPlan.cinema(lifecycle, playing, current.view)

    fun prepareView(lifecycle: String, nextView: String): Transition {
        require(PortableSessionPolicy.safeView(nextView) == nextView) { "Unknown destination view" }
        val previous = current
        val decision = PortableCoreCommandPlan.changeView(lifecycle, previous.view, nextView)
        if (decision.action == PortableCoreCommandPlan.Action.NONE ||
            !decision.saveSession) {
            return Transition(previous, previous, decision, revision)
        }
        val reduced = PortableSessionPolicy.enter(previous.view, previous.consoleTab, nextView)
        return Transition(previous, SessionSnapshot(reduced.first, reduced.second), decision, revision)
    }

    /**
     * Compare-and-swap prevents stale host callbacks from overwriting a newer
     * session. Returns false for intentional no-op transitions.
     */
    fun commitView(transition: Transition): Boolean {
        check(transition.expectedRevision == revision && transition.before == current) {
            "Stale Core PRO+ navigation transition"
        }
        if (!transition.decision.saveSession) return false
        check(transition.decision.action == PortableCoreCommandPlan.Action.CHANGE_VIEW) {
            "Invalid Core PRO+ transition"
        }
        current = transition.after
        revision++
        return true
    }
}

package com.postlain.foundation

/**
 * Portable single source of truth for lifecycle states and revisioned transitions.
 * Android/JVM hosts perform module callbacks, capability probes and event dispatch.
 */
class PortableRuntimeCoordinator {
    data class Transition(
        val before: String,
        val after: String,
        val plan: PortableRuntimeOperations.Plan,
        val expectedRevision: Long
    )
    private val lifecycle = PortableRuntimeLifecycle()
    private var revision = 0L
    fun state(): String = lifecycle.state()
    fun revision(): Long = revision
    fun start(): Transition = prepare("STARTED", PortableRuntimeOperations.start(state()))
    fun foreground(): Transition = prepare("FOREGROUND", PortableRuntimeOperations.foreground(state()))
    fun background(): Transition = prepare("BACKGROUND", PortableRuntimeOperations.background(state()))
    fun stop(): Transition = prepare("STOPPED", PortableRuntimeOperations.stop(state()))
    fun refresh(): PortableRuntimeOperations.Plan = PortableRuntimeOperations.refresh(state())
    private fun prepare(after: String, plan: PortableRuntimeOperations.Plan): Transition =
        Transition(state(), after, plan, revision)

    /** Commit only after successful required host effects; stale transitions are rejected. */
    fun commit(transition: Transition): Boolean {
        check(transition.before == state() && transition.expectedRevision == revision) {
            "Stale portable runtime transition"
        }
        val required = when (transition.after) {
            "STARTED" -> transition.plan.startModules
            "FOREGROUND" -> transition.plan.foregroundModules
            "BACKGROUND" -> transition.plan.backgroundModules
            "STOPPED" -> transition.plan.stopModules
            else -> false
        }
        if (!required) return false
        when (transition.after) {
            "STARTED" -> lifecycle.start()
            "FOREGROUND" -> lifecycle.foreground()
            "BACKGROUND" -> lifecycle.background()
            "STOPPED" -> lifecycle.stop()
        }
        revision++
        return true
    }
}

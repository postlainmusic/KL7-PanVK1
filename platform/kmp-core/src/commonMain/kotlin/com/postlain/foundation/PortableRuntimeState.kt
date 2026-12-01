package com.postlain.foundation

/** Pure bounded event timeline; subscribers and thread ownership remain host concerns. */
data class PortableEvent(val type: String, val detail: String)

class PortableEventHistory(private val limit: Int) {
    init { require(limit in 1..256) { "limit" } }
    private val history = mutableListOf<PortableEvent>()
    fun publish(type: String, detail: String) {
        if (history.size == limit) history.removeAt(0)
        history.add(PortableEvent(type, detail))
    }
    fun snapshot(): List<PortableEvent> = history.toList()
}

/** Immutable snapshots with revisions; platform probes are performed by adapters. */
class PortableRevisionedSnapshot<T>(initial: T) {
    private var value = initial
    private var revision = 0L
    fun snapshot(): T = value
    fun revision(): Long = revision
    fun replace(next: T) { value = next; revision++ }
}

class PortableCapabilityTable<T> {
    private val state = PortableRevisionedSnapshot<Map<String,T>>(emptyMap())
    fun snapshot(): Map<String,T> = state.snapshot()
    fun revision(): Long = state.revision()
    fun replace(next: Map<String,T>) {
        require(next.size <= 512) { "Excessive capabilities" }
        state.replace(next.toMap())
    }
}

object PortableStateRules {
    @JvmStatic fun rejectRollback(previousVersion: Int?, newVersion: Int): Boolean =
        previousVersion != null && newVersion < previousVersion
    @JvmStatic fun validMigrationStep(from: Int, to: Int): Boolean =
        from > 0 && from < Int.MAX_VALUE && to == from + 1
    @JvmStatic fun validTarget(current: Int, target: Int): Boolean =
        current >= 1 && target >= current
}

class PortableRuntimeLifecycle {
    private var status = "NEW"
    fun state(): String = status
    fun canStart(): Boolean = status == "NEW"
    fun canForeground(): Boolean = status == "STARTED" || status == "BACKGROUND"
    fun canBackground(): Boolean = status == "FOREGROUND"
    fun stopped(): Boolean = status == "STOPPED"
    fun start() { if (canStart()) status = "STARTED" }
    fun foreground() { if (canForeground()) status = "FOREGROUND" }
    fun background() { if (canBackground()) status = "BACKGROUND" }
    fun stop() { status = "STOPPED" }
}

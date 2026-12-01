package com.postlain.foundation

/** Pure domain module graph: no Android, no network, no module code loading. */
interface PortableModulePort {
    fun onStart()
    fun onForeground()
    fun onBackground()
    fun onStop()
}

fun interface PortableModuleFailure {
    fun onFailure(id: String, phase: String)
}

class PortableModuleGraph(private val failure: PortableModuleFailure) {
    private class Slot(val id: String, val port: PortableModulePort, val deps: Set<String>) {
        var health = "REGISTERED"
        var entered = false
        var stopped = false
    }
    private val modules = linkedMapOf<String,Slot>()
    private var order = emptyList<Slot>()
    private var started = false

    fun register(id: String, port: PortableModulePort, dependencies: Set<String>) {
        check(!started) { "Frozen" }
        require(PortableFoundation.validId(id)) { "id" }
        require(!modules.containsKey(id)) { "Duplicate module" }
        dependencies.forEach { require(PortableFoundation.validId(it)) { "Dependency" } }
        require(id !in dependencies) { "Self dependency" }
        modules[id] = Slot(id, port, dependencies.toSet())
    }
    private fun visit(id: String, visiting: MutableSet<String>, done: MutableSet<String>,
                      result: MutableList<Slot>) {
        if (id in done) return
        require(visiting.add(id)) { "Cycle at $id" }
        val slot = modules[id] ?: throw IllegalArgumentException("Missing dependency $id")
        slot.deps.forEach { visit(it, visiting, done, result) }
        visiting.remove(id)
        done.add(id)
        result.add(slot)
    }
    private fun running(slot: Slot): Boolean = slot.deps.all { modules[it]?.health == "RUNNING" }
    private fun fail(slot: Slot, phase: String) {
        slot.health = "FAILED"
        failure.onFailure(slot.id,phase)
    }
    private fun quarantine() {
        for (slot in order) if (slot.health == "RUNNING" && !running(slot)) {
            slot.health = "SKIPPED"
            failure.onFailure(slot.id, "dependency")
        }
    }
    fun start() {
        if (started) return
        val plan = mutableListOf<Slot>()
        val done = linkedSetOf<String>()
        modules.keys.forEach { visit(it, linkedSetOf(), done, plan) }
        order = plan.toList()
        started = true
        for (slot in order) {
            if (!running(slot)) { slot.health = "SKIPPED"; continue }
            slot.entered = true
            try { slot.port.onStart(); slot.health = "RUNNING" }
            catch (_: RuntimeException) { fail(slot,"start") }
        }
    }
    fun foreground() {
        for (slot in order) {
            if (slot.health != "RUNNING") continue
            if (!running(slot)) { quarantine(); continue }
            try { slot.port.onForeground() }
            catch (_: RuntimeException) { fail(slot,"foreground"); quarantine() }
        }
    }
    fun background() {
        for (slot in order.asReversed()) {
            if (slot.health != "RUNNING") continue
            if (!running(slot)) { quarantine(); continue }
            try { slot.port.onBackground() }
            catch (_: RuntimeException) { fail(slot,"background"); quarantine() }
        }
    }
    fun stop() {
        for (slot in order.asReversed()) {
            if (slot.entered && !slot.stopped) {
                slot.stopped = true
                try { slot.port.onStop() } catch (_: RuntimeException) {}
            }
            slot.health = "STOPPED"
        }
    }
    fun health(): Map<String,String> = modules.mapValues { it.value.health }
}

interface PortableServicePort {
    fun onStart()
    fun onForeground()
    fun onBackground()
    fun onStop()
}

fun interface PortableServiceEvents {
    fun publish(kind: String)
}

class PortableServiceSupervisor(private val events: PortableServiceEvents) {
    private class Slot(val id: String,val service: PortableServicePort) {
        var started = false
        var failed = false
        var fault = ""
    }
    private val services = linkedMapOf<String,Slot>()
    private var current = "NEW"

    fun register(id: String, service: PortableServicePort) {
        check(current == "NEW") { "Registration only before start" }
        require(PortableFoundation.validId(id)) { "Invalid service id" }
        require(!services.containsKey(id)) { "Duplicate service: $id" }
        services[id] = Slot(id,service)
    }
    private fun fail(slot: Slot,phase: String) {
        slot.failed = true; slot.fault = phase
        events.publish("SERVICE_FAILED")
    }
    fun start() {
        if (current != "NEW") return
        current = "STARTED"
        for (slot in services.values) try {
            slot.service.onStart(); slot.started = true
        } catch (_: RuntimeException) { fail(slot,"start") }
        events.publish("STARTED")
    }
    fun foreground() {
        if (current == "NEW") start()
        if (current != "STARTED" && current != "BACKGROUND") return
        current = "FOREGROUND"
        for (slot in services.values) if (slot.started && !slot.failed) try {
            slot.service.onForeground()
        } catch (_: RuntimeException) { fail(slot,"foreground") }
        events.publish("FOREGROUND")
    }
    fun background() {
        if (current != "FOREGROUND") return
        current = "BACKGROUND"
        for (slot in services.values) if (slot.started && !slot.failed) try {
            slot.service.onBackground()
        } catch (_: RuntimeException) { fail(slot,"background") }
        events.publish("BACKGROUND")
    }
    fun stop() {
        if (current == "STOPPED") return
        for (slot in services.values.toList().asReversed()) if (slot.started) {
            try { slot.service.onStop() } catch (_: RuntimeException) { fail(slot,"stop") }
            slot.started = false
        }
        current = "STOPPED"
        events.publish("STOPPED")
    }
    fun state(): String = current
    fun health(): Map<String,String> = services.mapValues { (_,slot) ->
        if (slot.failed) "FAILED:" + slot.fault
        else if (slot.started) "RUNNING" else "NOT_STARTED"
    }
}

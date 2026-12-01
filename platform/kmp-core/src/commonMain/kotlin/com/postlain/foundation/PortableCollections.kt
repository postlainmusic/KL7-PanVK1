package com.postlain.foundation

/** Deterministic bounded collections; host owns persistence, clocks and callbacks. */
class PortableContentCache<T>(private val limit: Int) {
    init { require(limit in 1..2048) { "cache limit" } }
    private val values = linkedMapOf<String,T>()
    fun put(id: String, value: T) {
        values.remove(id)
        values[id] = value
        while (values.size > limit) values.remove(values.keys.first())
    }
    fun get(id: String): T? {
        val result = values.remove(id) ?: return null
        values[id] = result
        return result
    }
    fun size(): Int = values.size
    fun snapshot(): List<T> = values.values.toList()
    fun clear() { values.clear() }
}

interface PortableDueItem {
    fun id(): String
    fun nextAttemptAt(): Long
    fun failed(now: Long)
}

class PortableRetryState(createdAt: Long) {
    private var retries = 0
    private var nextAttemptAt = createdAt
    fun retries(): Int = retries
    fun nextAttemptAt(): Long = nextAttemptAt
    fun failed(now: Long) {
        retries++
        if (retries >= 8) { nextAttemptAt = Long.MAX_VALUE; return }
        val delay = (1000L shl retries.coerceAtMost(7)).coerceAtMost(120_000L)
        nextAttemptAt = if (now > Long.MAX_VALUE - delay) Long.MAX_VALUE else now + delay
    }
}

class PortableOutbox<T:PortableDueItem>(private val limit: Int) {
    init { require(limit in 1..256) { "limit" } }
    private val items = linkedMapOf<String,T>()
    fun offer(item: T): Boolean {
        if (items.containsKey(item.id())) return true
        if (items.size >= limit) return false
        items[item.id()] = item
        return true
    }
    fun nextDue(now: Long): T? = items.values.firstOrNull { it.nextAttemptAt() <= now }
    fun acknowledge(id: String): Boolean = items.remove(id) != null
    fun failure(id: String, now: Long) { items[id]?.failed(now) }
    fun size(): Int = items.size
    fun clear() { items.clear() }
}

class PortableRingBuffer<T>(private val limit: Int) {
    init { require(limit in 1..256) { "limit" } }
    private val values = mutableListOf<T>()
    fun add(item: T) {
        if (values.size == limit) values.removeAt(0)
        values.add(item)
    }
    fun snapshot(): List<T> = values.toList()
}

class PortableSequence {
    private var next=0L
    fun advance(): Long { next++; return next }
}

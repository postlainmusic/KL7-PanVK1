package com.postlain.foundation

/** Platform-neutral resource and lifecycle policies; host performs all I/O. */
data class PortableResourceBudget(
    val pressure: String,
    val optionalAnimationAllowed: Boolean,
    val backgroundSyncAllowed: Boolean,
    val autoAssetDownloadAllowed: Boolean,
    val maximumOwnedIoJobs: Int,
)

object PortableResourcePolicy {
    @JvmStatic fun evaluate(experience: String, lowMemory: Boolean, thermalStatus: Int,
        powerSave: Boolean, batteryPercent: Int, networkValidated: Boolean,
        networkMetered: Boolean): PortableResourceBudget {
        val lowBattery = batteryPercent in 0..15
        val pressure = when {
            thermalStatus >= 4 || (lowMemory && powerSave) -> "CRITICAL"
            lowMemory || thermalStatus >= 2 || powerSave || lowBattery -> "CONSTRAINED"
            else -> "NORMAL"
        }
        val effects = pressure == "NORMAL" && experience != "GAMING"
        val sync = networkValidated && !networkMetered && pressure != "CRITICAL" && experience != "GAMING"
        val assets = sync && pressure == "NORMAL" && experience != "CINEMA"
        val jobs = if (pressure == "NORMAL" && experience != "GAMING") 2 else 1
        return PortableResourceBudget(pressure, effects, sync, assets, jobs)
    }
}

data class PortableFrameSnapshot(
    val samples: Int, val averageMilliseconds: Double,
    val p95Milliseconds: Double, val p99Milliseconds: Double
)

class PortableFrameTimeline {
    private val nanos = LongArray(180)
    private var count = 0
    private var index = 0
    fun record(durationNanos: Long) {
        if (durationNanos <= 0L || durationNanos > 10_000_000_000L) return
        nanos[index] = durationNanos
        index = (index + 1) % 180
        if (count < 180) count++
    }
    fun snapshot(): PortableFrameSnapshot {
        if (count == 0) return PortableFrameSnapshot(0, Double.NaN, Double.NaN, Double.NaN)
        val sample = nanos.copyOf(count).sorted()
        val mean = sample.sumOf { it.toDouble() } / count / 1_000_000.0
        val p95 = (kotlin.math.ceil(count * 0.95).toInt() - 1).coerceAtLeast(0)
        val p99 = (kotlin.math.ceil(count * 0.99).toInt() - 1).coerceAtLeast(0)
        return PortableFrameSnapshot(count, mean, sample[p95] / 1_000_000.0, sample[p99] / 1_000_000.0)
    }
}

class PortableMediaState {
    private var channel = "NONE"
    private var playback = "IDLE"
    fun begin(next: String) {
        require(next != "NONE") { "channel" }
        channel = next
        playback = "PLAYING"
    }
    fun pause() { if (playback == "PLAYING") playback = "PAUSED" }
    fun resume() { if (playback == "PAUSED") playback = "PLAYING" }
    fun stop() { playback = "IDLE"; channel = "NONE" }
    fun channel(): String = channel
    fun playback(): String = playback
    fun active(): Boolean = playback == "PLAYING"
}

object PortableSessionPolicy {
    @JvmStatic fun resourceExperience(view: String): String =
        if (view == "CINEMA") "CINEMA" else "ESSENTIAL"
    private val views = setOf("HOME", "LIBRARY", "CINEMA", "SYSTEM", "PHONE")
    @JvmStatic fun safeView(raw: String?): String = if (raw != null && raw in views) raw else "HOME"
    @JvmStatic fun enter(current: String, consoleTab: String, next: String): Pair<String, String> =
        next to (if (next == "PHONE") consoleTab else next)
    @JvmStatic fun restore(schema: Int, view: String?, tab: String?): Pair<String, String> {
        if (schema != 1) return "HOME" to "HOME"
        val t = safeView(tab).let { if (it == "PHONE") "HOME" else it }
        return safeView(view) to t
    }
}

object PortableHandoffPolicy {
    @JvmStatic fun mayAccept(schema: Int, issuedAt: Long, expiresAt: Long, now: Long,
                            userConsented: Boolean, authenticatedProof: Boolean): Boolean =
        schema == 1 && now >= issuedAt && expiresAt >= now && expiresAt >= issuedAt &&
            expiresAt - issuedAt <= 600_000L && userConsented && authenticatedProof
}

object PortableNavigationReducer {
    private val tabs = listOf("HOME", "CINEMA", "LIBRARY", "SYSTEM")
    @JvmStatic fun reduce(active: String?, action: String?, pressed: Boolean): String? {
        if (active == null || action == null || !pressed) return active
        val index = tabs.indexOf(active)
        if (index == -1) return "HOME"
        return when(action) {
            "NEXT_SECTION" -> tabs[(index+1)%tabs.size]
            "PREVIOUS_SECTION" -> tabs[(index+tabs.size-1)%tabs.size]
            "BACK" -> if (index == 0) active else "HOME"
            else -> active
        }
    }
}

class PortableRealtimeState {
    private var status = "DISABLED"
    private var failures = 0
    private var nextRetryAt = Long.MAX_VALUE
    fun begin(explicitConsent: Boolean, authenticated: Boolean, budgetAllowsSync: Boolean): Boolean {
        if (!explicitConsent || !authenticated || !budgetAllowsSync || status != "DISABLED") return false
        status = "CONNECTING"
        return true
    }
    fun retry(now: Long, consent: Boolean, authenticated: Boolean, budgetAllowsSync: Boolean): Boolean {
        if (!retryDue(now) || !consent || !authenticated || !budgetAllowsSync) return false
        status = "CONNECTING"
        return true
    }
    fun connected() {
        check(status == "CONNECTING") { "no connection attempted" }
        status = "ONLINE"
        failures = 0
        nextRetryAt = Long.MAX_VALUE
    }
    fun failed(now: Long) {
        if (status == "DISABLED") return
        failures = (failures + 1).coerceAtMost(10)
        val delay = (1000L shl failures.coerceAtMost(7)).coerceAtMost(120_000L)
        nextRetryAt = if (now > Long.MAX_VALUE - delay) Long.MAX_VALUE else now + delay
        status = "BACKOFF"
    }
    fun retryDue(now: Long): Boolean = status == "BACKOFF" && now >= nextRetryAt
    fun disable() { status = "DISABLED"; failures = 0; nextRetryAt = Long.MAX_VALUE }
    fun state(): String = status
}

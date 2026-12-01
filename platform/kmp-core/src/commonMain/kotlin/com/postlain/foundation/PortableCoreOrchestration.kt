package com.postlain.foundation

/** Portable decisions and diagnostic presentation; all host I/O belongs to adapters. */
object PortableCoreOrchestration {
    @JvmStatic fun mayStart(state: String): Boolean = state == "NEW"
    @JvmStatic fun mayForeground(state: String): Boolean =
        state == "NEW" || state == "STARTED" || state == "BACKGROUND"
    @JvmStatic fun mayRefresh(state: String): Boolean = state != "STOPPED"
    @JvmStatic fun mayChangeView(state: String, current: String, next: String): Boolean =
        state != "STOPPED" && current != next
    @JvmStatic fun experienceFor(view: String): String =
        PortableSessionPolicy.resourceExperience(view)
    @JvmStatic fun playbackExperience(playing: Boolean, view: String): String =
        if (playing) "CINEMA" else experienceFor(view)
    @JvmStatic fun mayStop(state: String): Boolean = state != "STOPPED"

    /**
     * Immutable host-provided diagnostic snapshot. This model contains no Android,
     * Java, filesystem, logging or platform formatting dependencies.
     */
    data class Diagnostic(
        val platform: String,
        val lifecycle: String,
        val consoleTab: String,
        val resourcePressure: String,
        val experience: String,
        val optionalAnimations: Boolean,
        val backgroundSync: Boolean,
        val maximumIoJobs: Int,
        val recentEvents: Int,
        val frameSamples: Int,
        val frameAverageMs: Double,
        val frameP95Ms: Double,
        val frameP99Ms: Double,
        val modules: Map<String, String>
    )

    @JvmStatic fun diagnosticLines(value: Diagnostic): List<String> {
        val lines = mutableListOf(
            "POSTLAIN CORE PRO+ / " + value.platform,
            "Lifecycle: " + value.lifecycle,
            "Last console tab: " + value.consoleTab,
            "Resource pressure: " + value.resourcePressure,
            "Experience: " + value.experience,
            "Optional animations allowed by policy: " + value.optionalAnimations,
            "Unmetered background sync budget: " + value.backgroundSync,
            "Owned parallel IO budget: " + value.maximumIoJobs,
            "Recent runtime events: " + value.recentEvents
        )
        val frame = if (value.frameSamples == 0) {
            "NO SAMPLES"
        } else {
            value.frameSamples.toString() + " samples, average " +
                formatFixedTwo(value.frameAverageMs) + " ms, p95 " +
                formatFixedTwo(value.frameP95Ms) + " ms, p99 " +
                formatFixedTwo(value.frameP99Ms) + " ms"
        }
        lines.add("Frame timing: " + frame)
        value.modules.forEach { (name, status) -> lines.add(name + ": " + status) }
        return lines
    }

    /**
     * Locale independent decimal output, including rounding at two places.
     * Diagnostics are informational and never feed a security policy.
     */
    private fun formatFixedTwo(input: Double): String {
        if (!input.isFinite()) return input.toString()
        val rounded = kotlin.math.floor(input * 100.0 + 0.5).toLong()
        val whole = rounded / 100
        val fractional = (rounded % 100).toString().padStart(2, '0')
        return "$whole.$fractional"
    }
}

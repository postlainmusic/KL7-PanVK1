package com.postlain.foundation

/**
 * Platform-independent orchestration policy. Platform hosts own probes, persistence,
 * logging, event dispatch and lifecycle side effects.
 */
object PortableCoreOrchestration {
    @JvmStatic
    fun mayStart(state: String): Boolean = state == "NEW"

    @JvmStatic
    fun mayForeground(state: String): Boolean =
        state == "NEW" || state == "STARTED" || state == "BACKGROUND"

    @JvmStatic
    fun mayRefresh(state: String): Boolean = state != "STOPPED"

    @JvmStatic
    fun mayChangeView(state: String, current: String, next: String): Boolean =
        state != "STOPPED" && current != next

    @JvmStatic
    fun experienceFor(view: String): String =
        PortableSessionPolicy.resourceExperience(view)

    @JvmStatic
    fun playbackExperience(playing: Boolean, view: String): String =
        if (playing) "CINEMA" else experienceFor(view)

    @JvmStatic
    fun mayStop(state: String): Boolean = state != "STOPPED"
}

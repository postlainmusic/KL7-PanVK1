package com.postlain.foundation

/**
 * Side-effect-free CorePro command planning.
 *
 * A platform adapter executes the requested effects. The core never owns
 * Android lifecycle callbacks, file IO, media playback or event delivery.
 */
object PortableCoreCommandPlan {
    enum class Action {
        NONE, START, FOREGROUND, BACKGROUND, STOP, REFRESH,
        CHANGE_VIEW, BEGIN_CINEMA, PAUSE_CINEMA
    }

    data class Decision(
        val action: Action,
        val refreshResources: Boolean = false,
        val refreshCapabilities: Boolean = false,
        val saveSession: Boolean = false,
        val publishSessionChanged: Boolean = false,
        val clearRealtime: Boolean = false,
        val clearOutbox: Boolean = false,
        val stopMedia: Boolean = false,
        val experience: String? = null
    )

    @JvmStatic fun start(state: String): Decision =
        if (PortableCoreOrchestration.mayStart(state))
            Decision(Action.START, refreshResources = true) else Decision(Action.NONE)

    @JvmStatic fun foreground(state: String): Decision =
        if (PortableCoreOrchestration.mayForeground(state))
            Decision(Action.FOREGROUND, refreshResources = true)
        else Decision(Action.NONE)

    @JvmStatic fun background(state: String): Decision =
        if (state == "FOREGROUND") Decision(Action.BACKGROUND) else Decision(Action.NONE)

    @JvmStatic fun stop(state: String): Decision =
        if (PortableCoreOrchestration.mayStop(state))
            Decision(Action.STOP, stopMedia = true, clearRealtime = true, clearOutbox = true)
        else Decision(Action.NONE)

    @JvmStatic fun refresh(state: String): Decision =
        if (PortableCoreOrchestration.mayRefresh(state))
            Decision(Action.REFRESH, refreshResources = true, refreshCapabilities = true)
        else Decision(Action.NONE)

    @JvmStatic fun changeView(state: String, current: String, next: String): Decision {
        if (!PortableCoreOrchestration.mayRefresh(state)) return Decision(Action.NONE)
        val changed = PortableCoreOrchestration.mayChangeView(state, current, next)
        return Decision(
            Action.CHANGE_VIEW,
            saveSession = changed,
            publishSessionChanged = changed,
            experience = PortableCoreOrchestration.experienceFor(next)
        )
    }

    @JvmStatic fun cinema(state: String, playing: Boolean, view: String): Decision =
        if (!PortableCoreOrchestration.mayRefresh(state)) Decision(Action.NONE)
        else if (playing) Decision(Action.BEGIN_CINEMA,
            experience = PortableCoreOrchestration.playbackExperience(true, view))
        else Decision(Action.PAUSE_CINEMA)
}

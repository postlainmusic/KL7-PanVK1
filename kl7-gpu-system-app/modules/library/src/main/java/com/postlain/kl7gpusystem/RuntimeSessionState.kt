package com.postlain.kl7gpusystem

internal object RuntimeSessionState {
    enum class Stage { CREATED, PREFLIGHT, PREPARED, DISPATCHED, RUNNING, SUSPENDED, STOPPED, FAILED }
    @JvmStatic fun canAdvance(from: Stage?, to: Stage?): Boolean =
        com.postlain.foundation.PortableGameRuntime.canAdvance(from?.name,to?.name)
    @JvmStatic fun advance(from: Stage?, to: Stage?): Stage {
        require(canAdvance(from,to)) { "Invalid runtime transition $from -> $to" }
        return requireNotNull(to)
    }
}

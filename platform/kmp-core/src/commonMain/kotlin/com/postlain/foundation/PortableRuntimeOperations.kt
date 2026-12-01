package com.postlain.foundation

/**
 * Lifecycle decisions are portable; host performs module callbacks, capability
 * probing, event publication and persistence. All returned values are immutable.
 */
object PortableRuntimeOperations {
    data class Plan(
        val startModules: Boolean = false,
        val foregroundModules: Boolean = false,
        val backgroundModules: Boolean = false,
        val stopModules: Boolean = false,
        val refreshCapabilities: Boolean = false
    )
    @JvmStatic fun start(state: String): Plan =
        Plan(startModules = state == "NEW")
    @JvmStatic fun foreground(state: String): Plan =
        Plan(foregroundModules = state == "STARTED" || state == "BACKGROUND")
    @JvmStatic fun background(state: String): Plan =
        Plan(backgroundModules = state == "FOREGROUND")
    @JvmStatic fun stop(state: String): Plan =
        Plan(stopModules = state != "STOPPED")
    @JvmStatic fun refresh(state: String): Plan =
        Plan(refreshCapabilities = state != "STOPPED")
}

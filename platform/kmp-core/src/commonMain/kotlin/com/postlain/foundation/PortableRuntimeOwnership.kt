package com.postlain.foundation

/**
 * Deterministic runtime state, stores and defaults.
 * Java/JVM Android facades provide I/O and enum-shaped ABI only.
 */
class PortableResourceSession {
    private var mode = "ESSENTIAL"
    private var budget = PortableResourcePolicy.evaluate(mode, false, -1, false, -1, false, true)
    private var lowMemory = false
    private var thermalStatus = -1
    private var powerSave = false
    private var battery = -1
    private var networkValidated = false
    private var networkMetered = true
    fun experience(): String = mode
    fun snapshot(): PortableResourceBudget = budget
    fun setExperience(value: String) {
        require(value in setOf("ESSENTIAL","CINEMA","MUSIC","GAMING","CONNECTED"))
        mode = value
        recompute()
    }
    fun updateSignals(low: Boolean, thermal: Int, save: Boolean, batteryPercent: Int,
        validated: Boolean, metered: Boolean) {
        lowMemory=low
        thermalStatus=thermal
        powerSave=save
        battery=batteryPercent
        networkValidated=validated
        networkMetered=metered
        recompute()
    }
    private fun recompute() {
        budget=PortableResourcePolicy.evaluate(mode,lowMemory,thermalStatus,powerSave,battery,networkValidated,networkMetered)
    }
}

class PortableAtomicStateStore<T : Any> {
    private data class Slot<T>(val schema: Int, val value: T)
    private val values = linkedMapOf<String, Slot<T>>()
    fun load(namespace: String): T? = values[namespace]?.value
    /** False means rollback; no state is mutated when rejected. */
    fun save(namespace: String, version: Int, value: T): Boolean {
        if (PortableStateRules.rejectRollback(values[namespace]?.schema,version)) return false
        values[namespace]=Slot(version,value)
        return true
    }
}

object PortableIdentity {
    @JvmStatic fun normalizeDeviceClass(value: String): String = value.lowercase()
    @JvmStatic fun platformKey(osName: String): String = osName.lowercase()
}

object PortableThemeDefaults {
    data class Value(
        val id: String = "postlain.default",
        val background: Int = 0xff03060c.toInt(),
        val text: Int = 0xfff2f6fc.toInt(),
        val muted: Int = 0xff97a4b7.toInt(),
        val accent: Int = 0xff7ebeff.toInt(),
        val font: String = "sans-serif",
        val lightFont: String = "sans-serif-light",
        val mediumFont: String = "sans-serif-medium",
        val motion: Boolean = true,
        val sounds: Boolean = true
    )
    @JvmStatic fun value(): Value = Value()
}

object PortableSceneDefaults {
    @JvmStatic fun horizontalShade(): IntArray = intArrayOf(0xe3060d1b.toInt(),0xa50a1630.toInt(),0x1006101e)
    @JvmStatic fun bottomShade(): IntArray = intArrayOf(0xe6070a19.toInt(),0x50122036,0x000a1020)
}

package com.postlain.kl7gpusystem.corepro

import com.postlain.foundation.PortableRevisionedSnapshot
import java.util.Collections
import java.util.EnumMap

/** Revisioned immutable capability snapshots. */
class CoreProCapabilities {
    enum class Key { HOME_ROLE,PACKAGE_INSTALL_REQUEST,NOTIFICATION_PERMISSION,USAGE_ACCESS,
        VULKAN_ADVERTISED,PICTURE_IN_PICTURE,DOCUMENT_TREE_PICKER,
        BACKGROUND_ACTIVITY_LAUNCH,PRIVILEGED_GPU_CONTROL }
    enum class Status { AVAILABLE,REQUIRES_CONSENT,RESTRICTED,UNKNOWN }

    class Entry(@JvmField val key: Key,@JvmField val status: Status,
                reason: String?) {
        @JvmField val reason: String = reason.orEmpty()
    }

    private val state=PortableRevisionedSnapshot<Map<Key,Entry>>(unknown())
    fun snapshot(): Map<Key,Entry> = state.snapshot()
    @Synchronized fun replace(update: Map<Key,Entry>) {
        val result=EnumMap<Key,Entry>(Key::class.java)
        for (key in Key.values()) {
            val entry=update[key]
            require(entry == null || entry.key == key) { "Mismatched capability" }
            result[key]=entry ?: Entry(key,Status.UNKNOWN,"Not probed")
        }
        state.replace(Collections.unmodifiableMap(result))
    }
    companion object {
        private fun unknown(): Map<Key,Entry> {
            val values=EnumMap<Key,Entry>(Key::class.java)
            for(key in Key.values()) values[key]=Entry(key,Status.UNKNOWN,"Not probed")
            return Collections.unmodifiableMap(values)
        }
    }
}

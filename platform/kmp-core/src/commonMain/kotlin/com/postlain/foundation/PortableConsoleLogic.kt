package com.postlain.foundation

/**
 * Shared console decisions. Android adapters provide package IDs, normalized
 * labels, timestamps and localization without exposing framework classes.
 */
object PortableConsoleHome {
    @JvmStatic fun initialIndex(packageIds: List<String>, focusedPackage: String?): Int {
        var selection = 0
        packageIds.forEachIndexed { index, id ->
            if (id == focusedPackage) selection = index
        }
        return selection
    }
}

object PortableConsoleLibrary {
    /**
     * Labels and query are normalized by the platform locale-independent adapter.
     * Recent uses descending timestamps with source-order ties, matching stable
     * Java sorting. Search filtering happens after ordering.
     */
    @JvmStatic fun selectIndices(
        normalizedLabels: List<String>,
        playedAt: List<Long>,
        filter: String?,
        normalizedQuery: String?
    ): List<Int> {
        require(normalizedLabels.size == playedAt.size) { "Library columns disagree" }
        val indices = normalizedLabels.indices.toMutableList()
        if (filter == "RECENT") indices.sortWith(
            compareByDescending<Int> { playedAt[it] }.thenBy { it }
        )
        val query = normalizedQuery.orEmpty()
        return indices.filter { normalizedLabels[it].contains(query) }
    }

    @JvmStatic fun filterSelected(active: String?, expected: String): Boolean =
        (active ?: "NAME") == expected

    @JvmStatic fun hasSearch(query: String?): Boolean = !query.isNullOrEmpty()
}

object PortableConsoleSystem {
    private val categories = setOf("APPEARANCE", "LANGUAGE", "DEVICE", "LIBRARY", "SUPPORT")
    private val titles = mapOf(
        "ADVANCED DIAGNOSTICS" to "system.diagnostics.advanced",
        "CONTROLLER" to "system.controllers",
        "PERMISSIONS" to "device.permissions",
        "DISPLAY" to "device.display",
        "MEDIA SOURCES" to "games.folders",
        "GRAPHICS & ENGINE" to "system.graphics"
    )
    private val profiles = listOf("battery", "balanced", "performance")
    @JvmStatic fun safeCategory(category: String?): String =
        if (category in categories) category!! else "APPEARANCE"
    @JvmStatic fun detailTitleKey(section: String?): String? = titles[section]
    @JvmStatic fun deviceProfileIndex(profile: String?): Int = profiles.indexOf(profile)
    @JvmStatic fun categorySelected(active: String?, category: String?): Boolean =
        safeCategory(active) == safeCategory(category)
}

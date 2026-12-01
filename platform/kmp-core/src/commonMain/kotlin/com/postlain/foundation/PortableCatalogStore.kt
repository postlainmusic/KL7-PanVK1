package com.postlain.foundation

/** Catalog lookup and fallback order are shared; platform adapters handle BCP47 and formatting. */
class PortableCatalogStore {
    private val catalogs = linkedMapOf<String, Map<String, String>>()
    private val bundled = linkedMapOf<String, Map<String, String>>()

    fun register(tag: String, entries: Map<String, String>, systemMessages: Boolean) {
        (if (systemMessages) bundled else catalogs)[tag] = entries.toMap()
    }
    fun catalogTags(): List<String> = catalogs.keys.sorted()
    fun hasCatalog(tag: String): Boolean = catalogs.containsKey(tag)
    fun messageFor(tag: String, id: String): String? = catalogs[tag]?.get(id) ?: bundled[tag]?.get(id)
    fun hasMessage(selected: String, fallback: String, id: String): Boolean =
        messageFor(selected, id) != null || messageFor(fallback, id) != null

    fun resolve(selected: String, language: String, script: String, id: String, fallback: String): String {
        messageFor(selected, id)?.let { return it }
        if (script.isNotEmpty()) messageFor("$language-$script", id)?.let { return it }
        messageFor(language, id)?.let { return it }
        return messageFor(fallback, id) ?: id
    }
}

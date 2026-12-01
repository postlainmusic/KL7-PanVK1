package com.postlain.foundation

/** Portable experience/theme/language policies. Host controls fonts and rendering. */
object PortableAppearance {
    @JvmStatic fun themeIdValid(id: String?): Boolean =
        id != null && id.length in 1..64 &&
            id.all { it in 'a'..'z' || it in '0'..'9' || it in "._-" }

    @JvmStatic fun resolveLegacyColor(color: Int, background: Int, text: Int,
                                      muted: Int, accent: Int): Int = when (color) {
        0xff03060c.toInt() -> background
        0xfff2f6fc.toInt() -> text
        0xff97a4b7.toInt() -> muted
        0xff7ebeff.toInt() -> accent
        else -> color
    }

    @JvmStatic fun navigationSections(): List<String> =
        listOf("HOME", "CINEMA", "LIBRARY", "SYSTEM")

    @JvmStatic fun developmentMessage(locale: String?): String =
        if (locale?.lowercase()?.startsWith("vi") == true)
            "Tính năng đang phát triển, vui lòng quay lại sau."
        else "This feature is in development. Please check back later."
}

object PortableLanguagePolicy {
    private val rtlScripts = setOf("Arab","Hebr","Thaa","Nkoo","Adlm","Syrc","Rohg")
    private val rtlLanguages = setOf("ar","he","fa","ur","ps","dv","yi","sd")

    @JvmStatic fun validLocaleTag(tag: String?): Boolean =
        tag != null && tag.length in 2..128 && tag.matches(Regex("[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*"))

    @JvmStatic fun isRtl(script: String?, language: String?): Boolean =
        if (!script.isNullOrEmpty()) script in rtlScripts else language in rtlLanguages

    @JvmStatic fun bundledLanguages(): List<String> = listOf("en", "vi")

    @JvmStatic fun resolveAvailableLocale(
        requested: String, fullCatalog: Boolean, primaryCatalog: Boolean
    ): String = if (fullCatalog || primaryCatalog) requested else "en"

    @JvmStatic fun validatedCatalog(entries: Map<String, String>): Map<String, String> {
        require(entries.all { (key, value) -> validCatalogEntry(key, value) }) {
            "Invalid catalog entry"
        }
        return entries.toMap()
    }

    @JvmStatic fun validCatalogEntry(key: String?, value: String?): Boolean {
        if (key == null || !key.matches(Regex("[a-z][a-z0-9]*(?:[._][a-z0-9]+)*")))
            return false
        if (value.isNullOrBlank() || value.length > 8192) return false
        return value.none { it in '\u202a'..'\u202e' || it in '\u2066'..'\u2069' }
    }
}

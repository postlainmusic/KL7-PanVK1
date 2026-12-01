package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PortableLanguageOwnershipTest {
    @Test fun allBundledLocaleDataAndFallbackIsPortable() {
        assertEquals(listOf("en", "vi"), PortableLanguagePolicy.bundledLanguages())
        assertEquals("vi-VN", PortableLanguagePolicy.resolveAvailableLocale("vi-VN", false, true))
        assertEquals("fr-FR", PortableLanguagePolicy.resolveAvailableLocale("fr-FR", true, false))
        assertEquals("en", PortableLanguagePolicy.resolveAvailableLocale("fr-FR", false, false))
    }
    @Test fun catalogsAreValidatedBeforeActivation() {
        assertEquals(mapOf("home.title" to "POSTLAIN"),
            PortableLanguagePolicy.validatedCatalog(mapOf("home.title" to "POSTLAIN")))
        assertFailsWith<IllegalArgumentException> {
            PortableLanguagePolicy.validatedCatalog(mapOf("NOT_VALID" to "bad"))
        }
    }
}

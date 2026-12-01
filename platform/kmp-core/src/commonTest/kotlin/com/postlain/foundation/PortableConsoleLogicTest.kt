package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PortableConsoleLogicTest {
    @Test fun homeRestoresLastMatchingFocusedPackage() {
        assertEquals(0, PortableConsoleHome.initialIndex(emptyList(), "missing"))
        assertEquals(0, PortableConsoleHome.initialIndex(listOf("one", "two"), "missing"))
        assertEquals(2, PortableConsoleHome.initialIndex(listOf("one", "two", "one"), "one"))
        assertEquals(0, PortableConsoleHome.initialIndex(listOf("one"), null))
    }

    @Test fun libraryRecentOrderingAndFilterPreserveInputIndex() {
        val labels = listOf("alpha", "beta", "alphabeta", "other")
        val played = listOf(10L, 25L, 25L, 2L)
        assertEquals(listOf(0, 1, 2, 3),
            PortableConsoleLibrary.selectIndices(labels, played, "NAME", ""))
        assertEquals(listOf(1, 2, 0, 3),
            PortableConsoleLibrary.selectIndices(labels, played, "RECENT", ""))
        assertEquals(listOf(2, 0),
            PortableConsoleLibrary.selectIndices(labels, played, "RECENT", "alpha"))
        assertEquals(emptyList(),
            PortableConsoleLibrary.selectIndices(labels, played, "RECENT", "missing"))
        assertEquals(listOf(0, 1, 2, 3),
            PortableConsoleLibrary.selectIndices(labels, played, null, null))
    }

    @Test fun libraryRejectsMismatchedInputs() {
        assertFailsWith<IllegalArgumentException> {
            PortableConsoleLibrary.selectIndices(listOf("one"), emptyList(), "NAME", "")
        }
    }

    @Test fun systemSectionsAreFailSafeAndLocalizationIsExternal() {
        assertEquals("APPEARANCE", PortableConsoleSystem.safeCategory(null))
        assertEquals("APPEARANCE", PortableConsoleSystem.safeCategory("INVALID"))
        assertEquals("SUPPORT", PortableConsoleSystem.safeCategory("SUPPORT"))
        assertEquals("device.permissions", PortableConsoleSystem.detailTitleKey("PERMISSIONS"))
        assertEquals(null, PortableConsoleSystem.detailTitleKey("ANDROID CONFIGURATION"))
        assertEquals(null, PortableConsoleSystem.detailTitleKey("OTHER"))
        assertEquals(-1, PortableConsoleSystem.deviceProfileIndex("unknown"))
        assertEquals(1, PortableConsoleSystem.deviceProfileIndex("balanced"))
    }
}

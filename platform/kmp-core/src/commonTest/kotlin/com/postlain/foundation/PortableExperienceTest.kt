package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

/** Portable navigation/geometry proof independent of Android views. */
class PortableExperienceTest {
    @Test fun galleryIsBoundedAcrossViewports() {
        for (width in listOf(1,320,640,860,1280,1920,3840)) {
            for (scale in listOf(.4,.55,1.0,1.5)) {
                val g=PortableExperience.gallery(width,scale,390,24,6,0.47)
                assertTrue(g.columns in 1..6 && g.cellWidth >= 1 && g.artworkHeight >= 1)
                assertTrue(g.columns * (g.cellWidth+g.gap) <= width)
            }
        }
        assertEquals(4,PortableExperience.gallery(1736,1.0,390,24,6,.47).columns)
    }
    @Test fun edgePushIsStable() {
        assertEquals(0,PortableExperience.edgeFirst(12,4,0,3))
        assertEquals(1,PortableExperience.edgeFirst(12,4,0,4))
        assertEquals(2,PortableExperience.edgeFirst(12,4,4,2))
        assertEquals(0,PortableExperience.edgeFirst(2,4,5,1))
    }
    @Test fun gridNavigationMatchesJavaContract() {
        assertEquals(7,PortableExperience.move(10,4,3,"DOWN"))
        assertEquals(9,PortableExperience.move(10,4,7,"DOWN"))
        assertEquals(9,PortableExperience.move(10,4,9,"DOWN"))
        assertEquals(-1,PortableExperience.move(0,4,3,"UP"))
    }
    @Test fun scalingRejectsBadInput() {
        assertFailsWith<IllegalArgumentException>{PortableExperience.px(10.0,0.0)}
        assertEquals(1,PortableExperience.px(0.0,1.0))
    }
}

package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortableCoreOrchestrationTest {
    @Test fun lifecycleTransitionsAreHostIndependent() {
        assertTrue(PortableCoreOrchestration.mayStart("NEW"))
        assertFalse(PortableCoreOrchestration.mayStart("FOREGROUND"))
        assertTrue(PortableCoreOrchestration.mayForeground("NEW"))
        assertFalse(PortableCoreOrchestration.mayForeground("STOPPED"))
        assertFalse(PortableCoreOrchestration.mayRefresh("STOPPED"))
        assertFalse(PortableCoreOrchestration.mayStop("STOPPED"))
    }

    @Test fun navigationAndPlaybackAreDeterministic() {
        assertFalse(PortableCoreOrchestration.mayChangeView("STOPPED", "HOME", "CINEMA"))
        assertFalse(PortableCoreOrchestration.mayChangeView("FOREGROUND", "HOME", "HOME"))
        assertTrue(PortableCoreOrchestration.mayChangeView("FOREGROUND", "HOME", "CINEMA"))
        assertEquals("ESSENTIAL", PortableCoreOrchestration.experienceFor("HOME"))
        assertEquals("CINEMA", PortableCoreOrchestration.playbackExperience(true, "HOME"))
        assertEquals("ESSENTIAL", PortableCoreOrchestration.playbackExperience(false, "HOME"))
    }
    @Test fun diagnosticsContainHostSnapshotWithoutHostApis() {
        val d = PortableCoreOrchestration.Diagnostic(
            "android.phone", "BACKGROUND", "CINEMA", "CONSTRAINED",
            "CINEMA", false, false, 1, 4, 1, 12.0, 12.0, 12.0,
            linkedMapOf("Cinema.chooseFolder" to "AVAILABLE")
        )
        val lines = PortableCoreOrchestration.diagnosticLines(d)
        assertEquals("POSTLAIN CORE PRO+ / android.phone", lines.first())
        assertTrue("Frame timing: 1 samples, average 12.00 ms, p95 12.00 ms, p99 12.00 ms" in lines)
        assertTrue("Cinema.chooseFolder: AVAILABLE" in lines)
    }
}


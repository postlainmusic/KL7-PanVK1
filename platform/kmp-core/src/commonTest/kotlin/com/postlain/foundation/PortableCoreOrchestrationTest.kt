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
}

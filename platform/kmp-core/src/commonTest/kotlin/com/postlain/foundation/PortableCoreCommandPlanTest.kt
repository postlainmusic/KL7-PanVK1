package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortableCoreCommandPlanTest {
    @Test fun lifecycleCommandsRejectTerminalState() {
        assertEquals(PortableCoreCommandPlan.Action.NONE, PortableCoreCommandPlan.start("STOPPED").action)
        assertEquals(PortableCoreCommandPlan.Action.NONE, PortableCoreCommandPlan.foreground("STOPPED").action)
        assertEquals(PortableCoreCommandPlan.Action.NONE, PortableCoreCommandPlan.stop("STOPPED").action)
        assertEquals(PortableCoreCommandPlan.Action.NONE, PortableCoreCommandPlan.refresh("STOPPED").action)
        assertEquals(PortableCoreCommandPlan.Action.NONE, PortableCoreCommandPlan.cinema("STOPPED", true, "HOME").action)
    }

    @Test fun hostEffectsAreExplicitAndPortable() {
        assertTrue(PortableCoreCommandPlan.start("NEW").refreshResources)
        assertEquals(PortableCoreCommandPlan.Action.BACKGROUND, PortableCoreCommandPlan.background("FOREGROUND").action)
        val stopped = PortableCoreCommandPlan.stop("FOREGROUND")
        assertTrue(stopped.stopMedia)
        assertTrue(stopped.clearRealtime)
        assertTrue(stopped.clearOutbox)
        val refresh = PortableCoreCommandPlan.refresh("BACKGROUND")
        assertTrue(refresh.refreshResources)
        assertTrue(refresh.refreshCapabilities)
    }

    @Test fun navigationAndPlaybackKeepEstablishedBehavior() {
        val same = PortableCoreCommandPlan.changeView("FOREGROUND", "HOME", "HOME")
        assertFalse(same.saveSession)
        assertFalse(same.publishSessionChanged)
        assertEquals("ESSENTIAL", same.experience)
        val changed = PortableCoreCommandPlan.changeView("FOREGROUND", "HOME", "CINEMA")
        assertTrue(changed.saveSession)
        assertTrue(changed.publishSessionChanged)
        assertEquals("ESSENTIAL", changed.experience)
        assertEquals("CINEMA", PortableCoreCommandPlan.cinema("BACKGROUND", true, "HOME").experience)
        assertEquals(PortableCoreCommandPlan.Action.PAUSE_CINEMA,
            PortableCoreCommandPlan.cinema("BACKGROUND", false, "HOME").action)
    }
}

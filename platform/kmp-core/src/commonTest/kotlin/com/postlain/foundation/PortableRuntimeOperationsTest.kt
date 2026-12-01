package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortableRuntimeOperationsTest {
    @Test fun newRuntimeStartsOnlyOnce() {
        assertTrue(PortableRuntimeOperations.start("NEW").startModules)
        assertFalse(PortableRuntimeOperations.start("STARTED").startModules)
    }
    @Test fun lifecycleAndRefreshDecisions() {
        assertTrue(PortableRuntimeOperations.foreground("STARTED").foregroundModules)
        assertTrue(PortableRuntimeOperations.foreground("BACKGROUND").foregroundModules)
        assertFalse(PortableRuntimeOperations.foreground("STOPPED").foregroundModules)
        assertTrue(PortableRuntimeOperations.background("FOREGROUND").backgroundModules)
        assertFalse(PortableRuntimeOperations.background("BACKGROUND").backgroundModules)
        assertFalse(PortableRuntimeOperations.refresh("STOPPED").refreshCapabilities)
        assertTrue(PortableRuntimeOperations.stop("NEW").stopModules)
        assertFalse(PortableRuntimeOperations.stop("STOPPED").stopModules)
    }
}

package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortableRuntimeOwnershipTest {
    @Test fun resourceStateRetainsLastSignalAndMode() {
        val state = PortableResourceSession()
        assertEquals("ESSENTIAL",state.experience())
        state.updateSignals(true, 4, false, 9, true, false)
        assertEquals("CRITICAL",state.snapshot().pressure)
        state.setExperience("GAMING")
        assertEquals("GAMING",state.experience())
        assertFalse(state.snapshot().backgroundSyncAllowed)
        assertEquals(1,state.snapshot().maximumOwnedIoJobs)
    }
    @Test fun atomicStoreRejectsRollbackAndPreservesPriorValue() {
        val store=PortableAtomicStateStore<String>()
        assertTrue(store.save("core",2,"good"))
        assertFalse(store.save("core",1,"bad"))
        assertEquals("good",store.load("core"))
        assertTrue(store.save("core",2,"same-version"))
        assertEquals("same-version",store.load("core"))
    }
    @Test fun defaultsAndIdentityRemainStable() {
        assertEquals("android",PortableIdentity.platformKey("ANDROID"))
        assertEquals("tablet",PortableIdentity.normalizeDeviceClass("Tablet"))
        assertEquals("postlain.default",PortableThemeDefaults.value().id)
        assertEquals(3,PortableSceneDefaults.horizontalShade().size)
        assertEquals(3,PortableSceneDefaults.bottomShade().size)
    }
}

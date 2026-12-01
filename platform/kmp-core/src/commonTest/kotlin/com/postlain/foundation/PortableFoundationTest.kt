package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PortableFoundationTest {
    @Test fun idsAndCapabilities() {
        assertTrue(PortableFoundation.validId("postlain.core"))
        assertFalse(PortableFoundation.validId("Invalid Name"))
        assertTrue(PortableFoundation.validCapability("graphics.driver","AVAILABLE","RUNTIME_PROBE","verified"))
        assertFalse(PortableFoundation.validCapability("graphics.driver","AVAILABLE","POLICY","assumed"))
        assertTrue(PortableFoundation.supportsContract(1,2,setOf("graphics"),1,1,setOf("graphics")))
        assertFalse(PortableFoundation.supportsContract(1,0,setOf("graphics"),1,1,setOf("graphics")))
    }
    @Test fun bounds() {
        PortableFoundation.requirePlatformSchema(1)
        PortableFoundation.requireStateBounds("postlain",1,0)
        assertFailsWith<IllegalArgumentException>{PortableFoundation.requirePlatformSchema(2)}
        assertFailsWith<IllegalArgumentException>{PortableFoundation.requireStateBounds("postlain",1,524289)}
        assertFailsWith<IllegalArgumentException>{PortableFoundation.requireDigestHex("bad")}
        PortableFoundation.requireDigestHex("a".repeat(64))
    }
    @Test fun cloudAndUpdate() {
        assertEquals(CloudNegotiation.COMPATIBLE,PortableCloudPolicy.negotiate(1,1))
        assertEquals(CloudNegotiation.CLIENT_UPGRADE_REQUIRED,PortableCloudPolicy.negotiate(2,2))
        assertEquals(UpdateDisposition.DEFER_ACTIVE_MEDIA,
            PortableUpdatePolicy.evaluate(true,true,false,false,false,true,true))
        assertEquals(UpdateDisposition.PROCEED,
            PortableUpdatePolicy.evaluate(true,false,false,false,false,true,true))
        assertFailsWith<IllegalStateException>{PortableCloudPolicy.requireSignedData(true,false)}
    }
    @Test fun presenceIsExplicit() {
        val state=PortablePresenceState()
        assertFalse(state.configure("PUBLIC",false,true))
        assertTrue(state.configure("FRIENDS",true,true))
        assertTrue(state.publishAllowed(true))
        state.revoke()
        assertFalse(state.publishAllowed(true))
    }
}

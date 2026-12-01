package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortablePayloadOwnershipTest {
    @Test fun sizePolicyIsFailClosed() {
        assertFalse(PortablePayloadPolicy.withinBounds(0,10))
        assertFalse(PortablePayloadPolicy.withinBounds(11,10))
        assertTrue(PortablePayloadPolicy.withinBounds(10,10))
        assertFalse(PortablePayloadPolicy.catalogChunkAllowed(262144,1))
        assertTrue(PortablePayloadPolicy.catalogChunkAllowed(262143,1))
    }
    @Test fun signatureAndEncodingStayStable() {
        assertEquals("000f80ff",PortablePayloadPolicy.lowerHex(byteArrayOf(0,15,-128,-1)))
        assertEquals("postlain.lingua.v1\nvi-VN\n3\nabc\n",
            PortablePayloadPolicy.linguaSigningMessage("vi-VN",3,"abc"))
        assertFalse(PortablePayloadPolicy.validLinguaEnvelope("vi",1,1,"a".repeat(64),"sig","key"))
        assertFalse(PortablePayloadPolicy.validLinguaEnvelope("vi",1,2,"X".repeat(64),"sig","key"))
        assertTrue(PortablePayloadPolicy.validLinguaEnvelope("vi",1,2,"a".repeat(64),"sig","key"))
    }
    @Test fun capabilityIdentityAndFailureCounterArePortable() {
        assertTrue(PortableCapabilityPolicy.validBinding("os.network","os.network"))
        assertFalse(PortableCapabilityPolicy.validBinding("x","y"))
        val failures = PortableFailureCounter()
        failures.record()
        assertEquals(1L,failures.value())
    }
}

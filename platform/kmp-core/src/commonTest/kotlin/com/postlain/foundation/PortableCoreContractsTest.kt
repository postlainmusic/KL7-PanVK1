package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortableCoreContractsTest {
    @Test fun contractValidationRejectsInvalidAndOversizedFeatureSets() {
        assertTrue(PortableCoreContracts.validFoundation(1, 0, setOf("lang", "home.focus")))
        assertFalse(PortableCoreContracts.validFoundation(0, 0, setOf("lang")))
        assertFalse(PortableCoreContracts.validFoundation(1, -1, emptySet()))
        assertFalse(PortableCoreContracts.validFoundation(1, 0, null))
        assertFalse(PortableCoreContracts.validFoundation(1, 0, setOf("NOT_VALID")))
        assertFalse(PortableCoreContracts.validFoundation(1, 0, (0..128).map { "f$it" }.toSet()))
    }

    @Test fun portResultRequiresReasonAndCannotClaimAvailable() {
        assertFalse(PortableCoreContracts.validUnavailable("AVAILABLE", "yes"))
        assertFalse(PortableCoreContracts.validUnavailable(null, "reason"))
        assertFalse(PortableCoreContracts.validUnavailable("UNKNOWN", " "))
        assertTrue(PortableCoreContracts.validUnavailable("RESTRICTED", "user action required"))
    }

    @Test fun statePayloadEqualityComparesSchemaAndBytes() {
        assertTrue(PortableCoreContracts.samePayload("home", 1, byteArrayOf(1, 2), "home", 1, byteArrayOf(1, 2)))
        assertFalse(PortableCoreContracts.samePayload("home", 1, byteArrayOf(1), "home", 2, byteArrayOf(1)))
        assertFalse(PortableCoreContracts.samePayload("home", 1, byteArrayOf(1), "home", 1, byteArrayOf(2)))
    }

    @Test fun linguaRevisionIsMonotonicAndStableForSameSelection() {
        val session = PortableLocaleSession("en")
        assertFalse(session.select("en"))
        assertEquals(0L, session.revision())
        assertTrue(session.select("vi-VN"))
        assertEquals("vi-VN", session.selected())
        assertEquals(1L, session.revision())
        assertFalse(session.select("vi-VN"))
        assertEquals(2L, session.notifyChanged())
    }
}

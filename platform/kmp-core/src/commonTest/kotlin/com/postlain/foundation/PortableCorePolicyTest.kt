package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PortableCorePolicyTest {
    @Test fun schemaChecks() {
        PortableCorePolicy.requireExperienceCompatibility(1, 1, 1)
        assertFailsWith<IllegalArgumentException> {
            PortableCorePolicy.requireExperienceCompatibility(2, 1, 1)
        }
        assertFailsWith<IllegalArgumentException> {
            PortableCorePolicy.requireExperienceCompatibility(1, 2, 1)
        }
        assertFailsWith<IllegalArgumentException> {
            PortableCorePolicy.requireExperienceCompatibility(1, 0, 1)
        }
    }

    @Test fun otaIsAlwaysFailClosed() {
        assertEquals(ActivationDecision.REJECT_UNVERIFIED,
            PortableCorePolicy.activationDecision(false, true, false))
        assertEquals(ActivationDecision.REQUIRE_APK,
            PortableCorePolicy.activationDecision(true, false, false))
        assertEquals(ActivationDecision.DEFER_ACTIVE_SESSION,
            PortableCorePolicy.activationDecision(true, true, true))
        assertEquals(ActivationDecision.HOT_RELOAD,
            PortableCorePolicy.activationDecision(true, true, false))
    }

    @Test fun semanticVersionCompatibility() {
        assertTrue(PortableCorePolicy.compatibleContract(1, 2, 1, 1))
        assertTrue(PortableCorePolicy.compatibleContract(1, 1, 1, 1))
        assertFalse(PortableCorePolicy.compatibleContract(1, 1, 1, 2))
        assertFalse(PortableCorePolicy.compatibleContract(2, 2, 1, 2))
        assertFalse(PortableCorePolicy.compatibleContract(1, -1, 1, 0))
    }
}

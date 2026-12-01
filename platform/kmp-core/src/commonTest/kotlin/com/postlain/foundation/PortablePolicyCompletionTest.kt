package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortablePolicyCompletionTest {
    @Test fun safePreferenceFallbackIsOrderedAndDeterministic() {
        assertEquals(listOf("vi-VN" to "postlain.alt",
            "fr" to "postlain.default","en" to "postlain.default"),
            PortablePreferenceRecovery.candidates("vi-VN","postlain.alt","fr","postlain.default","en"))
        assertEquals(2,PortablePreferenceRecovery.candidates(null,null,null,"postlain.default","en").size)
    }
    @Test fun inputContractsFailClosedAcrossHosts() {
        assertTrue(PortableInputSemantics.validCommand("CONTROLLER","NEXT_SECTION"))
        assertFalse(PortableInputSemantics.validCommand("CONTROLLER","ROOT"))
        assertFalse(PortableInputSemantics.validCommand(null,"BACK"))
        assertFalse(PortableInputSemantics.validCommand("UNKNOWN","BACK"))
    }
}

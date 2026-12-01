package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortableDomainValidationTest {
 @Test fun boundedData() {
  assertTrue(PortableDomainValidation.validContentId("game:abc"))
  assertFalse(PortableDomainValidation.validContentId("../game"))
  assertTrue(PortableDomainValidation.validContentMetadata("Game","local","GAME"))
  assertFalse(PortableDomainValidation.validContentMetadata("Game",null,"GAME"))
  assertTrue(PortableDomainValidation.validOutboxEvent("session:1","SESSION_HINT",1))
  assertFalse(PortableDomainValidation.validOutboxEvent("bad id","SESSION_HINT",1))
  assertFalse(PortableDomainValidation.validGraphicsIdentifier(""))
  assertTrue(PortableDomainValidation.validGraphicsIdentifier("mali-g57"))
  assertFalse(PortableDomainValidation.validFailureDetail(" ",256))
 }
 @Test fun preferenceCodecPreservesSchema() {
  val encoded=PortablePreferenceCodec.encode(1,"vi","postlain.default")
  assertEquals("vi" to "postlain.default",PortablePreferenceCodec.decode(encoded,1))
  assertEquals(null,PortablePreferenceCodec.decode(encoded,2))
  assertEquals(null,PortablePreferenceCodec.decode("broken",1))
 }
}

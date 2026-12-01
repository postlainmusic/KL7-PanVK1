package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortableCatalogStoreTest {
 @Test fun lookupAndFallback() {
  val c=PortableCatalogStore()
  c.register("en",mapOf("nav.home" to "HOME","hello" to "Hello"),false)
  c.register("vi",mapOf("nav.home" to "TRANG CHỦ"),false)
  c.register("sr-Latn",mapOf("hello" to "Zdravo"),false)
  c.register("en",mapOf("system.ok" to "Ready"),true)
  assertEquals(listOf("en","sr-Latn","vi"),c.catalogTags())
  assertEquals("TRANG CHỦ",c.resolve("vi","vi","","nav.home","en"))
  assertEquals("Zdravo",c.resolve("sr-Latn-RS","sr","Latn","hello","en"))
  assertEquals("Ready",c.resolve("vi","vi","","system.ok","en"))
  assertEquals("missing",c.resolve("vi","vi","","missing","en"))
  assertTrue(c.hasMessage("vi","en","hello"))
  assertFalse(c.hasMessage("vi","en","unknown"))
 }
}
